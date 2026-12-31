package cn.iocoder.yudao.module.ai.service.creation.mindmap;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.ai.controller.admin.creation.mindmap.vo.AiMindMapGenerateReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.creation.mindmap.vo.AiMindMapGenerateRespVO;
import cn.iocoder.yudao.module.ai.dal.dataobject.creation.mindmap.AiMindMapDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.model.AiModelDO;
import cn.iocoder.yudao.module.ai.dal.mysql.creation.mindmap.AiMindMapMapper;
import cn.iocoder.yudao.module.ai.enums.ErrorCodeConstants;
import cn.iocoder.yudao.module.ai.enums.model.AiModelTypeEnum;
import cn.iocoder.yudao.module.ai.enums.model.AiPlatformEnum;
import cn.iocoder.yudao.module.ai.enums.requestlog.AiRequestLogStatusEnum;
import cn.iocoder.yudao.module.ai.service.model.AiModelService;
import cn.iocoder.yudao.module.ai.service.requestlog.AiRequestLogServiceImpl;
import cn.iocoder.yudao.module.ai.service.requestlog.dto.AiRequestLogCreateReqDTO;
import cn.iocoder.yudao.module.ai.util.AiChatUtils;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.StreamingChatModel;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.response.ChatResponse;
import dev.langchain4j.model.chat.response.StreamingChatResponseHandler;
import dev.langchain4j.model.output.TokenUsage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;

import java.time.Duration;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * {@link AiMindMapServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
public class AiMindMapServiceImplTest extends BaseMockitoUnitTest {

    /**
     * 租户编号
     */
    private static final Long TENANT_ID = 1L;
    /**
     * 用户编号
     */
    private static final Long USER_ID = 1L;
    /**
     * 模型编号
     */
    private static final Long MODEL_ID = 10L;
    /**
     * 测试用的模型标识
     */
    private static final String MODEL = "gpt-4o-mini";
    /**
     * 思维导图编号：mock insert 时分配
     */
    private static final Long MIND_MAP_ID = 100L;
    /**
     * 等待流式结果的超时时间
     */
    private static final Duration TIMEOUT = Duration.ofSeconds(10);

    @InjectMocks
    private AiMindMapServiceImpl mindMapService;

    @Mock
    private AiModelService modalService;
    @Mock
    private AiMindMapMapper mindMapMapper;
    /**
     * 请求日志：真实构建、更新快照，仅 mock 创建，不访问数据库
     */
    @Spy
    private AiRequestLogServiceImpl requestLogService;

    private StreamingChatModel chatModel;

    @BeforeEach
    public void setUp() {
        TenantContextHolder.setTenantId(TENANT_ID);
        // mock 模型：用户所选的对话模型
        AiModelDO model = AiModelDO.builder().id(MODEL_ID).platform(AiPlatformEnum.OPENAI.getPlatform())
                .model(MODEL).type(AiModelTypeEnum.CHAT.getType()).build();
        lenient().when(modalService.validateModel(MODEL_ID)).thenReturn(model);
        chatModel = mock(StreamingChatModel.class);
        lenient().when(modalService.getChatModel(MODEL_ID)).thenReturn(chatModel);
        // mock 插入：分配思维导图编号
        lenient().doAnswer(invocation -> {
            AiMindMapDO mindMap = invocation.getArgument(0);
            mindMap.setId(MIND_MAP_ID);
            return 1;
        }).when(mindMapMapper).insert(any(AiMindMapDO.class));
        // mock 请求日志创建
        lenient().doNothing().when(requestLogService).createRequestLog(any(AiRequestLogCreateReqDTO.class));
    }

    @AfterEach
    public void after() {
        TenantContextHolder.clear();
    }

    @Test
    public void testGenerateMindMap_success() {
        // mock 方法：LangChain4j 只在完成响应中返回用量
        mockChat(handler -> {
            handler.onPartialResponse("# Java");
            handler.onPartialResponse("\n## 基础");
            handler.onCompleteResponse(complete("# Java\n## 基础", new TokenUsage(10, 5, 15)));
        });

        // 调用
        List<CommonResult<AiMindMapGenerateRespVO>> results = generate();
        // 断言：正文
        assertEquals(3, results.size());
        assertTrue(results.stream().allMatch(CommonResult::isSuccess));
        assertEquals("# Java\n## 基础", joinData(results));
        // 断言：每帧返回当前用量快照；增量帧时用量未知，完成时的空内容帧携带最终用量
        assertFrame(results.get(0), "# Java", null, null, null);
        assertFrame(results.get(1), "\n## 基础", null, null, null);
        assertFrame(results.get(2), "", 10L, 5L, 15L);
        // 断言：请求日志与业务快照
        assertFinish(AiRequestLogStatusEnum.SUCCESS, "# Java\n## 基础", null, 10L, 5L, 15L);
    }

    @Test
    public void testGenerateMindMap_unknownAndRealZeroUsage() {
        // 调用：完成响应不带用量
        mockChat(handler -> {
            handler.onPartialResponse("unknown");
            handler.onCompleteResponse(complete("unknown", null));
        });
        List<CommonResult<AiMindMapGenerateRespVO>> results = generate();
        // 断言：未知为 null，不补 0
        assertEquals("unknown", joinData(results));
        assertFrame(CollUtil.getLast(results), "", null, null, null);
        String unknownRequestId = assertFinish(AiRequestLogStatusEnum.SUCCESS, "unknown", null, null, null, null);

        // 清理调用记录，避免与第二次调用混淆
        clearInvocations(mindMapMapper, requestLogService);

        // 调用：真实 0 用量
        mockChat(handler -> {
            handler.onPartialResponse("zero");
            handler.onCompleteResponse(complete("zero", new TokenUsage(0, 0, 0)));
        });
        results = generate();
        // 断言：真实 0 保留为 0
        assertEquals("zero", joinData(results));
        assertFrame(CollUtil.getLast(results), "", 0L, 0L, 0L);
        String zeroRequestId = assertFinish(AiRequestLogStatusEnum.SUCCESS, "zero", null, 0L, 0L, 0L);
        assertNotEquals(unknownRequestId, zeroRequestId);
    }

    @Test
    public void testGenerateMindMap_partialUsage() {
        // 调用：原生用量只返回输入，输出未知
        mockChat(handler -> {
            handler.onPartialResponse("partial");
            handler.onCompleteResponse(complete("partial", new TokenUsage(9, null, null)));
        });
        List<CommonResult<AiMindMapGenerateRespVO>> results = generate();
        // 断言：只知道其中一项，合计仍未知，不按 0 补齐
        assertEquals("partial", joinData(results));
        assertFrame(CollUtil.getLast(results), "", 9L, null, null);
        assertFinish(AiRequestLogStatusEnum.SUCCESS, "partial", null, 9L, null, null);
    }

    @Test
    public void testGenerateMindMap_streamError() {
        // mock 方法：收到增量后出错（LangChain4j 出错时没有完成响应，用量未知）
        mockChat(handler -> {
            handler.onPartialResponse("partial");
            handler.onError(new RuntimeException("stream-error"));
        });

        // 调用
        List<CommonResult<AiMindMapGenerateRespVO>> results = generate();
        // 断言：错误流返回 error CommonResult
        assertEquals(2, results.size());
        assertTrue(results.get(0).isSuccess());
        assertFrame(results.get(0), "partial", null, null, null);
        assertFalse(results.get(1).isSuccess());
        assertEquals(ErrorCodeConstants.MIND_MAP_GENERATE_FAIL.getCode(), results.get(1).getCode());
        assertEquals("思维导图生成失败：stream-error", results.get(1).getMsg()); // 带出上游原因
        // 断言：失败状态
        assertFinish(AiRequestLogStatusEnum.FAIL, null, "stream-error", null, null, null);
    }

    @Test
    public void testGenerateMindMap_selectedModelWithoutRole() {
        // 调用
        mockChat(handler -> {
            handler.onPartialResponse("# 主题");
            handler.onCompleteResponse(complete("# 主题", new TokenUsage(1, 1, 2)));
        });
        generate();
        // 断言：只校验用户所选模型，不查询“导图助手”角色、不回落默认模型
        verify(modalService).validateModel(MODEL_ID);
        verify(modalService, never()).getRequiredDefaultModel(any());
        verify(modalService, never()).getModel(any());
        // 断言：系统提示词使用内置文本，需求原文作为 user 消息，不套模板
        ArgumentCaptor<ChatRequest> requestCaptor = ArgumentCaptor.forClass(ChatRequest.class);
        verify(chatModel).chat(requestCaptor.capture(), any(StreamingChatResponseHandler.class));
        List<ChatMessage> messages = requestCaptor.getValue().messages();
        assertEquals(2, messages.size());
        assertInstanceOf(SystemMessage.class, messages.get(0));
        assertEquals(AiMindMapServiceImpl.SYSTEM_MESSAGE, AiChatUtils.getText(messages.get(0)));
        assertTrue(AiChatUtils.getText(messages.get(0)).startsWith(" 你是一位非常优秀的思维导图助手"));
        assertInstanceOf(UserMessage.class, messages.get(1));
        assertEquals("Java 学习路线", AiChatUtils.getText(messages.get(1)));
    }

    @Test
    public void testGenerateMindMap_modelNotChat() {
        // mock 方法：所选模型不是对话模型
        when(modalService.validateModel(MODEL_ID)).thenReturn(AiModelDO.builder().id(MODEL_ID)
                .platform(AiPlatformEnum.OPENAI.getPlatform()).model(MODEL).type(AiModelTypeEnum.IMAGE.getType()).build());

        // 调用
        CommonResult<AiMindMapGenerateRespVO> result = generateFail();
        // 断言：返回错误帧
        assertEquals(ErrorCodeConstants.MODEL_USE_TYPE_ERROR.getCode(), result.getCode());
        // 断言：流开始前拒绝，不插入记录、不调用模型
        verify(mindMapMapper, never()).insert(any(AiMindMapDO.class));
        verify(modalService, never()).getChatModel(any());
    }

    @Test
    public void testGenerateMindMap_modelDisabled() {
        // mock 方法：所选模型已禁用
        when(modalService.validateModel(MODEL_ID)).thenThrow(exception(ErrorCodeConstants.MODEL_DISABLE));

        // 调用
        CommonResult<AiMindMapGenerateRespVO> result = generateFail();
        // 断言：原因作为错误帧返回，不回落其它模型
        assertEquals(ErrorCodeConstants.MODEL_DISABLE.getCode(), result.getCode());
        verify(modalService, never()).getRequiredDefaultModel(any());
        verify(mindMapMapper, never()).insert(any(AiMindMapDO.class));
    }

    @Test
    public void testGenerateMindMap_blankErrorMessage() {
        // 调用：异常消息为空
        mockChat(handler -> handler.onError(new IllegalStateException()));
        List<CommonResult<AiMindMapGenerateRespVO>> results = generate();
        // 断言：回落为异常类名
        assertEquals("思维导图生成失败：java.lang.IllegalStateException", results.get(0).getMsg());
        assertFinish(AiRequestLogStatusEnum.FAIL, null, "java.lang.IllegalStateException", null, null, null);
    }

    @Test
    public void testGenerateMindMap_cancel() {
        // mock 方法：收到增量后流不结束，由订阅方取消（未收到完成响应，用量未知）
        mockChat(handler -> handler.onPartialResponse("cancel"));

        // 调用
        List<CommonResult<AiMindMapGenerateRespVO>> results = mindMapService.generateMindMap(buildReqVO(), USER_ID)
                .take(1).collectList().block(TIMEOUT);
        // 断言：正文
        assertNotNull(results);
        assertEquals(1, results.size());
        assertFrame(results.get(0), "cancel", null, null, null);
        // 断言：取消状态
        assertFinish(AiRequestLogStatusEnum.CANCEL, null, null, null, null, null);
    }

    @Test
    public void testGenerateMindMap_streamFactoryThrow() {
        // mock 方法：模型调用同步抛错
        doThrow(new IllegalStateException("sync-error")).when(chatModel)
                .chat(any(ChatRequest.class), any(StreamingChatResponseHandler.class));

        // 调用：Flux.create 在订阅时调用模型，同步异常转为错误帧
        List<CommonResult<AiMindMapGenerateRespVO>> results = generate();
        // 断言：返回错误帧，带出原因
        assertEquals(1, results.size());
        assertFalse(results.get(0).isSuccess());
        assertEquals(ErrorCodeConstants.MIND_MAP_GENERATE_FAIL.getCode(), results.get(0).getCode());
        assertEquals("思维导图生成失败：sync-error", results.get(0).getMsg());
        // 断言：失败状态，用量未知
        assertFinish(AiRequestLogStatusEnum.FAIL, null, "sync-error", null, null, null);
    }

    @Test
    public void testGenerateMindMap_requestLogCreateFail() {
        // mock 方法：请求日志创建抛错
        doThrow(new RuntimeException("store-error")).when(requestLogService)
                .createRequestLog(any(AiRequestLogCreateReqDTO.class));

        // 调用
        mockChat(handler -> {
            handler.onPartialResponse("kept");
            handler.onCompleteResponse(complete("kept", new TokenUsage(2, 1, 3)));
        });
        List<CommonResult<AiMindMapGenerateRespVO>> results = generate();
        // 断言：正文不受影响
        assertTrue(results.stream().allMatch(CommonResult::isSuccess));
        assertEquals("kept", joinData(results));
        assertFrame(CollUtil.getLast(results), "", 2L, 1L, 3L);
        // 断言：仍尝试创建一次日志，业务结果与用量照常更新
        assertFinish(AiRequestLogStatusEnum.SUCCESS, "kept", null, 2L, 1L, 3L);
    }

    private List<CommonResult<AiMindMapGenerateRespVO>> generate() {
        List<CommonResult<AiMindMapGenerateRespVO>> results = mindMapService.generateMindMap(buildReqVO(), USER_ID)
                .collectList().block(TIMEOUT);
        assertNotNull(results);
        return results;
    }

    /**
     * 调用并断言流开始前失败：只返回一个错误帧
     */
    private CommonResult<AiMindMapGenerateRespVO> generateFail() {
        List<CommonResult<AiMindMapGenerateRespVO>> results = mindMapService.generateMindMap(buildReqVO(), USER_ID)
                .collectList().block(TIMEOUT);
        assertNotNull(results);
        assertEquals(1, results.size());
        assertFalse(results.get(0).isSuccess());
        return results.get(0);
    }

    private static AiMindMapGenerateReqVO buildReqVO() {
        AiMindMapGenerateReqVO reqVO = new AiMindMapGenerateReqVO();
        reqVO.setPrompt("Java 学习路线");
        reqVO.setModelId(MODEL_ID);
        return reqVO;
    }

    /**
     * mock 流式调用：由回调驱动 handler 的增量、完成与错误
     */
    private void mockChat(Consumer<StreamingChatResponseHandler> callback) {
        doAnswer(invocation -> {
            callback.accept(invocation.getArgument(1));
            return null;
        }).when(chatModel).chat(any(ChatRequest.class), any(StreamingChatResponseHandler.class));
    }

    private static ChatResponse complete(String text, TokenUsage usage) {
        return ChatResponse.builder().id("ut-response").modelName(MODEL)
                .aiMessage(AiMessage.from(text)).tokenUsage(usage).build();
    }

    private static String joinData(List<CommonResult<AiMindMapGenerateRespVO>> results) {
        return results.stream().map(result -> result.getData().getContent()).collect(Collectors.joining());
    }

    /**
     * 断言流式返回的一帧：业务编号、本次内容片段、当前用量快照
     */
    private static void assertFrame(CommonResult<AiMindMapGenerateRespVO> result, String content,
                                    Long inputTokens, Long outputTokens, Long totalTokens) {
        assertTrue(result.isSuccess());
        AiMindMapGenerateRespVO frame = result.getData();
        assertEquals(MIND_MAP_ID, frame.getId());
        assertEquals(content, frame.getContent());
        assertEquals(inputTokens, frame.getInputTokens());
        assertEquals(outputTokens, frame.getOutputTokens());
        assertEquals(totalTokens, frame.getTotalTokens());
    }

    /**
     * 断言插入、请求日志创建、业务更新各恰好一次，且日志与业务快照一致
     *
     * @return 本次请求编号
     */
    private String assertFinish(AiRequestLogStatusEnum status, String generatedContent, String errorMessage,
                                Long inputTokens, Long outputTokens, Long totalTokens) {
        // 断言：插入思维导图
        ArgumentCaptor<AiMindMapDO> insertCaptor = ArgumentCaptor.forClass(AiMindMapDO.class);
        verify(mindMapMapper).insert(insertCaptor.capture());
        AiMindMapDO mindMap = insertCaptor.getValue();
        assertEquals(MIND_MAP_ID, mindMap.getId());
        assertEquals(USER_ID, mindMap.getUserId());
        assertNotNull(mindMap.getPrompt());
        assertEquals(AiPlatformEnum.OPENAI.getPlatform(), mindMap.getPlatform());
        assertEquals(MODEL_ID, mindMap.getModelId());
        assertEquals(MODEL, mindMap.getModel());
        assertEquals(36, StrUtil.length(mindMap.getRequestId()));

        // 断言：请求日志恰好创建一次
        ArgumentCaptor<AiRequestLogCreateReqDTO> requestLogCaptor = ArgumentCaptor.forClass(AiRequestLogCreateReqDTO.class);
        verify(requestLogService).createRequestLog(requestLogCaptor.capture());
        AiRequestLogCreateReqDTO requestLog = requestLogCaptor.getValue();
        assertEquals(mindMap.getRequestId(), requestLog.getRequestId());
        assertEquals(3, requestLog.getBizType().intValue()); // 思维导图
        assertEquals(MIND_MAP_ID, requestLog.getBizId());
        assertEquals(USER_ID, requestLog.getUserId());
        assertEquals(TENANT_ID, requestLog.getTenantId());
        assertEquals(AiPlatformEnum.OPENAI.getPlatform(), requestLog.getPlatform());
        assertEquals(MODEL_ID, requestLog.getModelId());
        assertEquals(MODEL, requestLog.getModel());
        assertEquals(status.getStatus(), requestLog.getStatus());
        assertEquals(errorMessage, requestLog.getErrorMessage());
        assertNotNull(requestLog.getBeginTime());
        assertEquals(inputTokens, requestLog.getInputTokens());
        assertEquals(outputTokens, requestLog.getOutputTokens());
        assertEquals(totalTokens, requestLog.getTotalTokens());

        // 断言：业务结果恰好更新一次，用量与日志一致
        ArgumentCaptor<AiMindMapDO> updateCaptor = ArgumentCaptor.forClass(AiMindMapDO.class);
        verify(mindMapMapper).updateById(updateCaptor.capture());
        AiMindMapDO updateObj = updateCaptor.getValue();
        assertEquals(MIND_MAP_ID, updateObj.getId());
        assertEquals(generatedContent, updateObj.getGeneratedContent());
        assertEquals(errorMessage, updateObj.getErrorMessage());
        assertEquals(inputTokens, updateObj.getInputTokens());
        assertEquals(outputTokens, updateObj.getOutputTokens());
        assertEquals(totalTokens, updateObj.getTotalTokens());
        assertEquals(USER_ID.toString(), updateObj.getUpdater());
        return mindMap.getRequestId();
    }

}
