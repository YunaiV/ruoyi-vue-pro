package cn.iocoder.yudao.module.ai.service.model;

import cn.hutool.extra.spring.SpringUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.ai.controller.admin.model.vo.provider.AiModelProviderConnectRespVO;
import cn.iocoder.yudao.module.ai.controller.admin.model.vo.provider.AiModelProviderSaveReqVO;
import cn.iocoder.yudao.module.ai.dal.dataobject.model.AiModelDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.model.AiModelProviderDO;
import cn.iocoder.yudao.module.ai.dal.mysql.model.AiModelMapper;
import cn.iocoder.yudao.module.ai.dal.mysql.model.AiModelProviderMapper;
import cn.iocoder.yudao.module.ai.enums.model.AiModelTypeEnum;
import cn.iocoder.yudao.module.ai.enums.model.AiPlatformEnum;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.AiModelFactory;
import com.google.common.collect.ImmutableMap;
import io.agentscope.core.model.ChatResponse;
import io.agentscope.core.model.GenerateOptions;
import io.agentscope.core.model.Model;
import io.agentscope.core.model.transport.HttpTransportException;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.transaction.support.TransactionTemplate;
import reactor.core.publisher.Flux;

import java.util.Arrays;
import java.util.Collections;
import java.util.Map;

import static cn.iocoder.yudao.module.ai.enums.ErrorCodeConstants.MODEL_PROVIDER_PLATFORM_REASONING_INCOMPATIBLE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link AiModelProviderServiceImpl} 的单元测试：变更平台或思考参数的发送路由时复核模型的思考配置、连通测试的模型选择与提示
 *
 * @author 芋道源码
 */
public class AiModelProviderServiceImplTest extends BaseMockitoUnitTest {

    private static final Long PROVIDER_ID = 1L;
    private static final String API_KEY = "sk-abcdefghijklmnopqrstuvwxyz";
    private static final String RELAY_URL = "https://relay.example.com/v1";

    @InjectMocks
    private AiModelProviderServiceImpl modelProviderService;

    @Mock
    private AiModelProviderMapper modelProviderMapper;
    @Mock
    private AiModelMapper modelMapper;
    @Mock
    private AiModelFactory modelFactory;
    @Mock
    private TransactionTemplate transactionTemplate;

    @Test
    public void testUpdateModelProvider_platformReasoningIncompatible() {
        // mock 数据：OpenAI 供应商下的模型配置了 reasoning_effort
        mockProvider(AiPlatformEnum.OPENAI);
        when(modelMapper.selectListByProviderId(PROVIDER_ID)).thenReturn(Collections.singletonList(buildReasoningModel("gpt-5")));

        // 调用，并断言异常：阿里巴巴的思考参数只认 enable_thinking、thinking_budget
        ServiceException ex = assertThrows(ServiceException.class, () -> modelProviderService.updateModelProvider(
                buildSaveReqVO(AiPlatformEnum.ALIBABA)));
        // 断言
        assertEquals(MODEL_PROVIDER_PLATFORM_REASONING_INCOMPATIBLE.getCode(), ex.getCode());
        assertTrue(ex.getMessage().contains("gpt-5"), ex.getMessage());
        // 断言：供应商与模型都没有更新
        verify(modelProviderMapper, never()).updateForSave(any());
        verify(modelMapper, never()).updateListByProviderId(anyLong(), any());
    }

    @Test
    public void testUpdateModelProvider_platformReasoningCompatible() {
        // mock 数据：思考参数在新平台（同为 OpenAI 路由）仍适用；未配置思考的模型不校验
        mockProvider(AiPlatformEnum.OPENAI);
        when(modelMapper.selectListByProviderId(PROVIDER_ID)).thenReturn(Arrays.asList(buildReasoningModel("gpt-5"),
                new AiModelDO().setName("whisper").setType(AiModelTypeEnum.ASR.getType())));

        // 调用
        modelProviderService.updateModelProvider(buildSaveReqVO(AiPlatformEnum.AZURE));
        // 断言：平台同步到其下的模型
        verify(modelProviderMapper).updateForSave(any());
        verify(modelMapper).updateListByProviderId(eq(PROVIDER_ID),
                argThat(model -> AiPlatformEnum.AZURE.getPlatform().equals(model.getPlatform())));
    }

    @Test
    public void testUpdateModelProvider_urlPlaceholderSwitchToResponses() {
        try (MockedStatic<SpringUtil> spring = mockStatic(SpringUtil.class)) {
            // mock 数据：中转地址的供应商，模型配置了中转可用、Responses 发不出的 thinking
            spring.when(() -> SpringUtil.getBean(ConfigurableEnvironment.class))
                    .thenReturn(environment(ImmutableMap.of("AI_OPENAI_URL", "https://api.openai.com/v1")));
            mockProvider(AiPlatformEnum.OPENAI, RELAY_URL);
            when(modelMapper.selectListByProviderId(PROVIDER_ID)).thenReturn(Collections.singletonList(
                    buildReasoningModel("gpt-5", "thinking", "enabled")));
            // 准备参数：地址改为占位符，解析后是官方端点，切换为 Responses
            AiModelProviderSaveReqVO reqVO = buildSaveReqVO(AiPlatformEnum.OPENAI);
            reqVO.setApiKey(API_KEY);
            reqVO.setUrl("${AI_OPENAI_URL}");

            // 调用，并断言异常：按 Responses 复核，提示模型与参数
            ServiceException ex = assertThrows(ServiceException.class, () -> modelProviderService.updateModelProvider(reqVO));
            assertEquals(MODEL_PROVIDER_PLATFORM_REASONING_INCOMPATIBLE.getCode(), ex.getCode());
            assertTrue(ex.getMessage().contains("gpt-5") && ex.getMessage().contains("thinking"), ex.getMessage());
            verify(modelProviderMapper, never()).updateForSave(any());
        }
    }

    @Test
    public void testUpdateModelProvider_routeUnchanged() {
        // mock 数据：中转地址的供应商，模型配置了 thinking
        mockProvider(AiPlatformEnum.OPENAI, RELAY_URL);
        when(modelMapper.selectListByProviderId(PROVIDER_ID)).thenReturn(Collections.singletonList(
                buildReasoningModel("gpt-5", "thinking", "enabled")));
        // 准备参数：换成另一个中转地址，仍走 Chat Completions
        AiModelProviderSaveReqVO reqVO = buildSaveReqVO(AiPlatformEnum.OPENAI);
        reqVO.setApiKey(API_KEY);
        reqVO.setUrl("https://relay2.example.com/v1");

        // 调用
        modelProviderService.updateModelProvider(reqVO);
        // 断言：路由不变，不按 Responses 复核，正常更新
        verify(modelProviderMapper).updateForSave(any());
    }

    @Test
    public void testUpdateModelProvider_connectionUnchanged() {
        // mock 数据
        mockProvider(AiPlatformEnum.OPENAI, RELAY_URL);
        // 准备参数：只修改名称
        AiModelProviderSaveReqVO reqVO = buildSaveReqVO(AiPlatformEnum.OPENAI);
        reqVO.setApiKey(API_KEY);
        reqVO.setName("新名称");
        reqVO.setUrl(RELAY_URL);

        // 调用
        modelProviderService.updateModelProvider(reqVO);
        // 断言：连接配置不变，不查询、不复核模型
        verify(modelMapper, never()).selectListByProviderId(anyLong());
        verify(modelProviderMapper).updateForSave(any());
    }

    @Test
    public void testUpdateModelProvider_oldPlaceholderMissingToResponses() {
        try (MockedStatic<SpringUtil> spring = mockStatic(SpringUtil.class)) {
            // mock 数据：旧地址引用的环境变量未注入；模型的思考参数在 Responses 可用
            spring.when(() -> SpringUtil.getBean(ConfigurableEnvironment.class)).thenReturn(environment(ImmutableMap.of()));
            mockProvider(AiPlatformEnum.OPENAI, "${AI_MISSING_OLD_URL}");
            when(modelMapper.selectListByProviderId(PROVIDER_ID)).thenReturn(Collections.singletonList(buildReasoningModel("gpt-5")));
            // 准备参数：改为官方端点（默认地址）
            AiModelProviderSaveReqVO reqVO = buildSaveReqVO(AiPlatformEnum.OPENAI);
            reqVO.setApiKey(API_KEY);

            // 调用
            modelProviderService.updateModelProvider(reqVO);
            // 断言：旧配置无法解析不阻止修正，按 Responses 复核通过后更新
            verify(modelProviderMapper).updateForSave(any());
        }
    }

    @Test
    public void testUpdateModelProvider_oldPlaceholderMissingResponsesIncompatible() {
        try (MockedStatic<SpringUtil> spring = mockStatic(SpringUtil.class)) {
            // mock 数据：旧地址引用的环境变量未注入；模型配置了 Responses 发不出的 thinking
            spring.when(() -> SpringUtil.getBean(ConfigurableEnvironment.class)).thenReturn(environment(ImmutableMap.of()));
            mockProvider(AiPlatformEnum.OPENAI, "${AI_MISSING_OLD_URL}");
            when(modelMapper.selectListByProviderId(PROVIDER_ID)).thenReturn(Collections.singletonList(
                    buildReasoningModel("gpt-5", "thinking", "enabled")));
            // 准备参数：改为官方端点（默认地址），确定走 Responses
            AiModelProviderSaveReqVO reqVO = buildSaveReqVO(AiPlatformEnum.OPENAI);
            reqVO.setApiKey(API_KEY);

            // 调用，并断言异常：仍按 Responses 检查不兼容的参数
            ServiceException ex = assertThrows(ServiceException.class, () -> modelProviderService.updateModelProvider(reqVO));
            assertEquals(MODEL_PROVIDER_PLATFORM_REASONING_INCOMPATIBLE.getCode(), ex.getCode());
            assertTrue(ex.getMessage().contains("thinking"), ex.getMessage());
            verify(modelProviderMapper, never()).updateForSave(any());
        }
    }

    @Test
    public void testUpdateModelProvider_newPlaceholderMissing() {
        try (MockedStatic<SpringUtil> spring = mockStatic(SpringUtil.class)) {
            // mock 数据：中转地址的供应商，模型配置了 thinking
            spring.when(() -> SpringUtil.getBean(ConfigurableEnvironment.class)).thenReturn(environment(ImmutableMap.of()));
            mockProvider(AiPlatformEnum.OPENAI, RELAY_URL);
            when(modelMapper.selectListByProviderId(PROVIDER_ID)).thenReturn(Collections.singletonList(
                    buildReasoningModel("gpt-5", "thinking", "enabled")));
            // 准备参数：预置部署后才注入的地址变量
            AiModelProviderSaveReqVO reqVO = buildSaveReqVO(AiPlatformEnum.OPENAI);
            reqVO.setApiKey(API_KEY);
            reqVO.setUrl("${AI_MISSING_NEW_URL}");

            // 调用
            modelProviderService.updateModelProvider(reqVO);
            // 断言：未注入的变量按不走 Responses 处理，不报错，可以保存
            verify(modelProviderMapper).updateForSave(any());
        }
    }

    @Test
    public void testTestModelProvider_failHintModelLabel() {
        // mock 数据：需要自行部署模型的平台，未添加模型时创建客户端失败
        mockProvider(AiPlatformEnum.AZURE);
        when(modelFactory.getOrCreateChatModel(any(), any(), any(), any(), any()))
                .thenThrow(new IllegalArgumentException("deployment is required, key " + API_KEY));

        // 调用
        AiModelProviderConnectRespVO result = modelProviderService.testModelProvider(PROVIDER_ID);
        // 断言：不回传原文，提示带上本次使用的平台默认模型
        assertFalse(result.getConnectable());
        assertNull(result.getHttpCode());
        assertTrue(result.getMessage().contains("IllegalArgumentException"), result.getMessage());
        assertTrue(result.getMessage().contains("以及平台默认模型是否可用"), result.getMessage());
        assertFalse(result.getMessage().contains(API_KEY));
    }

    @Test
    public void testTestModelProvider_platformDefaultModel() {
        // mock 数据：没有启用的对话模型；供应商配置了请求 Header
        Map<String, String> headers = ImmutableMap.of("X-App", "yudao", "X-Session", "{session}");
        mockProvider(AiPlatformEnum.OPENAI, null, headers);
        Model chatModel = mockChatModel(headers, Flux.empty());

        // 调用
        AiModelProviderConnectRespVO result = modelProviderService.testModelProvider(PROVIDER_ID);
        // 断言：用供应商自己的密钥、Header 创建客户端，无会话；提示使用平台默认模型
        assertTrue(result.getConnectable());
        assertEquals(200, result.getHttpCode());
        assertEquals("连通正常：对话调用成功（平台默认模型）", result.getMessage());
        // 断言：按供应商查询启用的对话模型，没有时不带 GenerateOptions
        verify(modelMapper).selectFirstByProviderIdAndTypeAndStatus(eq(PROVIDER_ID),
                eq(AiModelTypeEnum.CHAT.getType()), eq(CommonStatusEnum.ENABLE.getStatus()));
        verify(chatModel).stream(argThat(messages -> messages.size() == 1
                && "hi".equals(messages.get(0).getTextContent())), isNull(), isNull());
    }

    @Test
    public void testTestModelProvider_enabledChatModel() {
        // mock 数据：供应商下启用的对话模型
        mockProvider(AiPlatformEnum.OPENAI);
        mockEnabledChatModel("gpt-4o-mini");
        Model chatModel = mockChatModel(null, Flux.empty());

        // 调用
        AiModelProviderConnectRespVO result = modelProviderService.testModelProvider(PROVIDER_ID);
        // 断言：提示带上实际使用的模型；GenerateOptions 带上型号
        assertTrue(result.getConnectable());
        assertEquals("连通正常：对话调用成功（模型(gpt-4o-mini)）", result.getMessage());
        ArgumentCaptor<GenerateOptions> optionsCaptor = ArgumentCaptor.forClass(GenerateOptions.class);
        verify(chatModel).stream(any(), isNull(), optionsCaptor.capture());
        assertEquals("gpt-4o-mini", optionsCaptor.getValue().getModelName());
    }

    @Test
    public void testTestModelProvider_enabledChatModelFail() {
        // mock 数据：供应商下启用的对话模型，调用返回 HTTP 404
        mockProvider(AiPlatformEnum.OPENAI);
        mockEnabledChatModel("gpt-not-exists");
        mockChatModel(null, Flux.error(new HttpTransportException("HTTP request failed with status 404", 404,
                "model not found, key " + API_KEY)));

        // 调用
        AiModelProviderConnectRespVO result = modelProviderService.testModelProvider(PROVIDER_ID);
        // 断言：不回传原文，提示带上实际使用的模型
        assertFalse(result.getConnectable());
        assertEquals(404, result.getHttpCode());
        assertEquals("调用失败：HTTP 404，请检查服务地址、Header，以及模型(gpt-not-exists)是否可用", result.getMessage());
    }

    private void mockProvider(AiPlatformEnum platform) {
        mockProvider(platform, null);
    }

    private void mockProvider(AiPlatformEnum platform, String url) {
        mockProvider(platform, url, null);
    }

    private void mockProvider(AiPlatformEnum platform, String url, Map<String, String> headers) {
        when(modelProviderMapper.selectById(PROVIDER_ID)).thenReturn(new AiModelProviderDO().setId(PROVIDER_ID)
                .setName("供应商").setPlatform(platform.getPlatform()).setApiKey(API_KEY).setUrl(url).setHeaders(headers)
                .setStatus(CommonStatusEnum.ENABLE.getStatus()));
    }

    private void mockEnabledChatModel(String model) {
        when(modelMapper.selectFirstByProviderIdAndTypeAndStatus(eq(PROVIDER_ID), eq(AiModelTypeEnum.CHAT.getType()),
                eq(CommonStatusEnum.ENABLE.getStatus()))).thenReturn(new AiModelDO().setProviderId(PROVIDER_ID)
                .setModel(model).setType(AiModelTypeEnum.CHAT.getType()).setStatus(CommonStatusEnum.ENABLE.getStatus()));
    }

    /**
     * 模拟 OpenAI 供应商的对话客户端：流式响应由参数指定
     */
    private Model mockChatModel(Map<String, String> headers, Flux<ChatResponse> response) {
        Model chatModel = mock(Model.class);
        when(modelFactory.getOrCreateChatModel(AiPlatformEnum.OPENAI, API_KEY, null, headers, null)).thenReturn(chatModel);
        when(chatModel.stream(any(), any(), any())).thenReturn(response);
        return chatModel;
    }

    private static AiModelProviderSaveReqVO buildSaveReqVO(AiPlatformEnum platform) {
        AiModelProviderSaveReqVO reqVO = new AiModelProviderSaveReqVO();
        reqVO.setId(PROVIDER_ID);
        reqVO.setName("供应商");
        reqVO.setPlatform(platform.getPlatform());
        reqVO.setStatus(CommonStatusEnum.ENABLE.getStatus());
        return reqVO;
    }

    /**
     * 构建配置了 OpenAI 思考参数（reasoning_effort）的对话模型
     */
    private static AiModelDO buildReasoningModel(String name) {
        return buildReasoningModel(name, "reasoning_effort", "high");
    }

    /**
     * 构建配置了单个思考参数的对话模型
     */
    private static AiModelDO buildReasoningModel(String name, String key, Object value) {
        AiModelDO.ReasoningLevel level = AiModelDO.ReasoningLevel.builder().level("high")
                .options(Collections.singletonMap(key, value)).build();
        return new AiModelDO().setName(name).setType(AiModelTypeEnum.CHAT.getType())
                .setReasoningConfig(AiModelDO.ReasoningConfig.builder().defaultLevel("high")
                        .levels(Collections.singletonList(level)).build());
    }

    private static MockEnvironment environment(Map<String, Object> systemEnvironment) {
        MockEnvironment environment = new MockEnvironment();
        environment.getPropertySources().addLast(new MapPropertySource(
                StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME, systemEnvironment));
        return environment;
    }

}
