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
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.Arrays;
import java.util.Collections;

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
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link AiModelProviderServiceImpl} 的单元测试：变更平台时复核模型的思考配置、连通测试失败的提示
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
    public void testTestModelProvider_failHintModelTest() {
        // mock 方法：需要自行部署模型的平台，未添加模型时创建客户端失败
        mockProvider(AiPlatformEnum.AZURE);
        when(modelFactory.getOrCreateChatModel(any(), any(), any(), any(), any()))
                .thenThrow(new IllegalArgumentException("deployment is required, key " + API_KEY));

        // 调用
        AiModelProviderConnectRespVO result = modelProviderService.testModelProvider(PROVIDER_ID);
        // 断言：不回传原文，提示改为在模型管理中测试具体模型
        assertFalse(result.getConnectable());
        assertNull(result.getHttpCode());
        assertTrue(result.getMessage().contains("IllegalArgumentException"), result.getMessage());
        assertTrue(result.getMessage().contains("在模型管理中测试具体模型"), result.getMessage());
        assertFalse(result.getMessage().contains(API_KEY));
    }

    private void mockProvider(AiPlatformEnum platform) {
        when(modelProviderMapper.selectById(PROVIDER_ID)).thenReturn(new AiModelProviderDO().setId(PROVIDER_ID)
                .setName("供应商").setPlatform(platform.getPlatform()).setApiKey(API_KEY)
                .setStatus(CommonStatusEnum.ENABLE.getStatus()));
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
