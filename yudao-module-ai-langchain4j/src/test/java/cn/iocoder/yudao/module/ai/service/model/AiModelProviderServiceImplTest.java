package cn.iocoder.yudao.module.ai.service.model;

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
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.exception.HttpException;
import dev.langchain4j.model.chat.StreamingChatModel;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.response.ChatResponse;
import dev.langchain4j.model.chat.response.StreamingChatResponseHandler;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.springframework.transaction.support.TransactionTemplate;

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
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link AiModelProviderServiceImpl} 的单元测试：变更平台时复核模型的思考配置、连通测试的模型选择与提示
 *
 * @author 芋道源码
 */
public class AiModelProviderServiceImplTest extends BaseMockitoUnitTest {

    private static final Long PROVIDER_ID = 1L;
    private static final String API_KEY = "sk-abcdefghijklmnopqrstuvwxyz";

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
        // mock 方法：OpenAI 供应商下的模型配置了 reasoning_effort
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
        // mock 方法：思考参数在新平台（同为 OpenAI 路由）仍适用；未配置思考的模型不校验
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
    public void testTestModelProvider_failHintModelLabel() {
        // mock 方法：需要自行部署模型的平台，未添加模型时创建客户端失败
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
        mockProvider(AiPlatformEnum.OPENAI, headers);
        StreamingChatModel chatModel = mockChatModel(headers);

        // 调用
        AiModelProviderConnectRespVO result = modelProviderService.testModelProvider(PROVIDER_ID);
        // 断言：用供应商自己的密钥、Header 创建客户端，无会话；提示使用平台默认模型
        assertTrue(result.getConnectable());
        assertEquals(200, result.getHttpCode());
        assertEquals("连通正常：对话调用成功（平台默认模型）", result.getMessage());
        // 断言：按供应商查询启用的对话模型，没有时不指定模型
        verify(modelMapper).selectFirstByProviderIdAndTypeAndStatus(eq(PROVIDER_ID),
                eq(AiModelTypeEnum.CHAT.getType()), eq(CommonStatusEnum.ENABLE.getStatus()));
        ChatRequest request = captureChatRequest(chatModel);
        assertEquals("hi", ((UserMessage) request.messages().get(0)).singleText());
        assertNull(request.parameters().modelName());
    }

    @Test
    public void testTestModelProvider_enabledChatModel() {
        // mock 数据：供应商下启用的对话模型
        mockProvider(AiPlatformEnum.OPENAI, null);
        mockEnabledChatModel("gpt-4o-mini");
        StreamingChatModel chatModel = mockChatModel(null);

        // 调用
        AiModelProviderConnectRespVO result = modelProviderService.testModelProvider(PROVIDER_ID);
        // 断言：提示带上实际使用的模型；请求参数带上型号
        assertTrue(result.getConnectable());
        assertEquals("连通正常：对话调用成功（模型(gpt-4o-mini)）", result.getMessage());
        assertEquals("gpt-4o-mini", captureChatRequest(chatModel).parameters().modelName());
    }

    @Test
    public void testTestModelProvider_enabledChatModelFail() {
        // mock 方法：供应商下启用的对话模型，调用返回 HTTP 404
        mockProvider(AiPlatformEnum.OPENAI, null);
        mockEnabledChatModel("gpt-not-exists");
        StreamingChatModel chatModel = mock(StreamingChatModel.class);
        when(modelFactory.getOrCreateChatModel(AiPlatformEnum.OPENAI, API_KEY, null, null, null)).thenReturn(chatModel);
        doAnswer(invocation -> {
            StreamingChatResponseHandler handler = invocation.getArgument(1);
            handler.onError(new HttpException(404, "model not found, key " + API_KEY));
            return null;
        }).when(chatModel).chat(any(ChatRequest.class), any(StreamingChatResponseHandler.class));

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

    private void mockProvider(AiPlatformEnum platform, Map<String, String> headers) {
        when(modelProviderMapper.selectById(PROVIDER_ID)).thenReturn(new AiModelProviderDO().setId(PROVIDER_ID)
                .setName("供应商").setPlatform(platform.getPlatform()).setApiKey(API_KEY).setHeaders(headers)
                .setStatus(CommonStatusEnum.ENABLE.getStatus()));
    }

    private void mockEnabledChatModel(String model) {
        when(modelMapper.selectFirstByProviderIdAndTypeAndStatus(eq(PROVIDER_ID), eq(AiModelTypeEnum.CHAT.getType()),
                eq(CommonStatusEnum.ENABLE.getStatus()))).thenReturn(new AiModelDO().setProviderId(PROVIDER_ID)
                .setModel(model).setType(AiModelTypeEnum.CHAT.getType()).setStatus(CommonStatusEnum.ENABLE.getStatus()));
    }

    /**
     * 模拟 OpenAI 供应商的对话客户端：正常完成一次响应
     */
    private StreamingChatModel mockChatModel(Map<String, String> headers) {
        StreamingChatModel chatModel = mock(StreamingChatModel.class);
        when(modelFactory.getOrCreateChatModel(AiPlatformEnum.OPENAI, API_KEY, null, headers, null)).thenReturn(chatModel);
        doAnswer(invocation -> {
            StreamingChatResponseHandler handler = invocation.getArgument(1);
            handler.onCompleteResponse(ChatResponse.builder().aiMessage(AiMessage.from("hello")).build());
            return null;
        }).when(chatModel).chat(any(ChatRequest.class), any(StreamingChatResponseHandler.class));
        return chatModel;
    }

    private static ChatRequest captureChatRequest(StreamingChatModel chatModel) {
        ArgumentCaptor<ChatRequest> captor = ArgumentCaptor.forClass(ChatRequest.class);
        verify(chatModel).chat(captor.capture(), any(StreamingChatResponseHandler.class));
        return captor.getValue();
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
        AiModelDO.ReasoningLevel level = AiModelDO.ReasoningLevel.builder().level("high")
                .options(Collections.<String, Object>singletonMap("reasoning_effort", "high")).build();
        return new AiModelDO().setName(name).setType(AiModelTypeEnum.CHAT.getType())
                .setReasoningConfig(AiModelDO.ReasoningConfig.builder().defaultLevel("high")
                        .levels(Collections.singletonList(level)).build());
    }

}
