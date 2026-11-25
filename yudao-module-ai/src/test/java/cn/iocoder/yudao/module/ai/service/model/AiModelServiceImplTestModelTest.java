package cn.iocoder.yudao.module.ai.service.model;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.ai.controller.admin.model.vo.model.AiModelTestRespVO;
import cn.iocoder.yudao.module.ai.dal.dataobject.model.AiModelDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.model.AiModelProviderDO;
import cn.iocoder.yudao.module.ai.dal.mysql.model.AiModelMapper;
import cn.iocoder.yudao.module.ai.enums.model.AiModelTypeEnum;
import cn.iocoder.yudao.module.ai.enums.model.AiPlatformEnum;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.AiModelFactory;
import cn.iocoder.yudao.module.ai.service.knowledge.search.AiKnowledgeRerankService;
import cn.iocoder.yudao.module.ai.service.knowledge.search.bo.AiKnowledgeRerankResultBO;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.embedding.EmbeddingModel;

import java.util.List;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.ai.enums.ErrorCodeConstants.MODEL_NOT_EXISTS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

// TODO @AI：按道理说，应该和 AiModelServiceImpl Test 融合噢；
/**
 * {@link AiModelServiceImpl#testModel(Long)} 的单元测试类
 *
 * @author 芋道源码
 */
public class AiModelServiceImplTestModelTest extends BaseMockitoUnitTest {

    private static final Long MODEL_ID = 1L;
    private static final Long PROVIDER_ID = 2L;
    private static final String API_KEY = "sk-secret-123456";

    @InjectMocks
    private AiModelServiceImpl modelService;

    @Mock
    private AiModelProviderService modelProviderService;
    @Mock
    private AiModelMapper modelMapper;
    @Mock
    private AiModelFactory modelFactory;
    @Mock
    private AiKnowledgeRerankService rerankService;

    @Test
    public void testTestModel_chat() {
        // mock 数据
        mockModel(AiModelTypeEnum.CHAT);
        ChatModel chatModel = mock(ChatModel.class);
        when(chatModel.getOptions()).thenReturn(ChatOptions.builder().build());
        when(chatModel.call(any(Prompt.class))).thenReturn(
                new ChatResponse(List.of(new Generation(new AssistantMessage("pong")))));
        when(modelFactory.getOrCreateChatModel(eq(AiPlatformEnum.OPENAI), eq(API_KEY), anyString(), any(), isNull(), isNull()))
                .thenReturn(chatModel);

        // 调用
        AiModelTestRespVO respVO = modelService.testModel(MODEL_ID);
        // 断言
        assertTrue(respVO.getSuccess(), respVO.getMessage());
        assertEquals(AiModelTypeEnum.CHAT.getType(), respVO.getType());
        assertNotNull(respVO.getElapsedMs());
    }

    @Test
    public void testTestModel_chatFailMasksApiKey() {
        // mock 数据：异常消息带密钥
        mockModel(AiModelTypeEnum.CHAT);
        when(modelFactory.getOrCreateChatModel(any(), anyString(), anyString(), any(), any(), any()))
                .thenThrow(new IllegalStateException("401 Unauthorized, key=" + API_KEY));

        // 调用
        AiModelTestRespVO respVO = modelService.testModel(MODEL_ID);
        // 断言：不抛异常，根因脱敏
        assertFalse(respVO.getSuccess());
        assertFalse(respVO.getMessage().contains(API_KEY));
        assertTrue(respVO.getMessage().contains("401 Unauthorized"));
    }

    @Test
    public void testTestModel_embedding() {
        // mock 数据
        mockModel(AiModelTypeEnum.EMBEDDING);
        EmbeddingModel embeddingModel = mock(EmbeddingModel.class);
        when(embeddingModel.embed(anyString())).thenReturn(new float[1024]);
        when(modelFactory.getOrCreateEmbeddingModel(eq(AiPlatformEnum.OPENAI), eq(API_KEY), anyString(), any(), anyString()))
                .thenReturn(embeddingModel);

        // 调用
        AiModelTestRespVO respVO = modelService.testModel(MODEL_ID);
        // 断言：回显实际输出的向量维度
        assertTrue(respVO.getSuccess());
        assertEquals(1024, respVO.getDimension());
    }

    @Test
    public void testTestModel_rerank() {
        // mock 数据：重排成功
        mockModel(AiModelTypeEnum.RERANK);
        AiKnowledgeRerankResultBO ok = new AiKnowledgeRerankResultBO();
        ok.setHits(List.of(new AiKnowledgeRerankResultBO.Hit(), new AiKnowledgeRerankResultBO.Hit()));
        when(rerankService.rerank(eq(MODEL_ID), anyString(), anyMap(), anyInt())).thenReturn(ok);
        // 调用 + 断言
        assertTrue(modelService.testModel(MODEL_ID).getSuccess());

        // mock 数据：重排降级，原因作为失败根因
        AiKnowledgeRerankResultBO degraded = new AiKnowledgeRerankResultBO();
        degraded.setDegraded(true);
        degraded.setDegradeReason("重排服务返回 HTTP 401");
        when(rerankService.rerank(eq(MODEL_ID), anyString(), anyMap(), anyInt())).thenReturn(degraded);
        // 调用 + 断言
        AiModelTestRespVO respVO = modelService.testModel(MODEL_ID);
        assertFalse(respVO.getSuccess());
        assertEquals("重排服务返回 HTTP 401", respVO.getMessage());
    }

    @Test
    public void testTestModel_unsupportedType() {
        // mock 数据
        mockModel(AiModelTypeEnum.IMAGE);

        // 调用 + 断言：不发起调用
        AiModelTestRespVO respVO = modelService.testModel(MODEL_ID);
        assertFalse(respVO.getSuccess());
        verifyNoInteractions(modelFactory, rerankService);
    }

    @Test
    public void testTestModel_notExists() {
        assertServiceException(() -> modelService.testModel(MODEL_ID), MODEL_NOT_EXISTS);
        verifyNoInteractions(modelProviderService, modelFactory, rerankService);
    }

    private void mockModel(AiModelTypeEnum type) {
        when(modelMapper.selectById(MODEL_ID)).thenReturn(new AiModelDO().setId(MODEL_ID).setProviderId(PROVIDER_ID)
                .setPlatform(AiPlatformEnum.OPENAI.getPlatform()).setModel("test-model").setType(type.getType()));
        when(modelProviderService.validateModelProvider(PROVIDER_ID)).thenReturn(new AiModelProviderDO()
                .setId(PROVIDER_ID).setPlatform(AiPlatformEnum.OPENAI.getPlatform())
                .setApiKey(API_KEY).setUrl("https://example.com/v1"));
    }

}
