package cn.iocoder.yudao.module.ai.service.workflow.node.impl;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.ai.dal.dataobject.model.AiModelDO;
import cn.iocoder.yudao.module.ai.enums.model.AiModelTypeEnum;
import cn.iocoder.yudao.module.ai.enums.requestlog.AiRequestLogBizTypeEnum;
import cn.iocoder.yudao.module.ai.enums.requestlog.AiRequestLogStatusEnum;
import cn.iocoder.yudao.module.ai.service.model.AiModelService;
import cn.iocoder.yudao.module.ai.service.requestlog.AiRequestLogService;
import cn.iocoder.yudao.module.ai.service.requestlog.dto.AiRequestLogCreateReqDTO;
import cn.iocoder.yudao.module.ai.service.workflow.graph.AiWorkflowRunGraph;
import cn.iocoder.yudao.module.ai.service.workflow.node.AiWorkflowNodeContext;
import com.alibaba.fastjson2.JSONObject;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;

import java.util.Collections;
import java.util.Map;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.ai.enums.ErrorCodeConstants.MODEL_USE_TYPE_ERROR;
import static cn.iocoder.yudao.module.ai.enums.ErrorCodeConstants.WORKFLOW_EXECUTE_FAIL;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * {@link AiWorkflowLlmNodeHandler} 的单元测试：输入渲染、Prompt 与模型参数回落、用量输出、模型类型校验、
 * 每次调用写请求日志（成功、失败，写日志失败不影响结果）、超时与重试的默认值
 *
 * @author 芋道源码
 */
public class AiWorkflowLlmNodeHandlerTest extends BaseMockitoUnitTest {

    @InjectMocks
    private AiWorkflowLlmNodeHandler handler;

    @Mock
    private AiModelService modelService;
    @Mock
    private AiRequestLogService requestLogService;

    @Test
    public void testBuildInputs() {
        // 准备参数：系统提示词渲染后为空
        AiWorkflowNodeContext context = context("{\"modelId\":3,\"systemPrompt\":\"{{start.none}}\","
                + "\"userPrompt\":\"问题：{{start.question}}\",\"temperature\":0.2,\"maxTokens\":128}");

        // 调用
        Map<String, Object> inputs = handler.buildInputs(context);
        // 断言：系统提示词为空时置为 null
        assertEquals(3L, inputs.get("modelId"));
        assertNull(inputs.get("systemPrompt"));
        assertEquals("问题：退货", inputs.get("userPrompt"));
        assertEquals(0.2, inputs.get("temperature"));
        assertEquals(128, inputs.get("maxTokens"));
    }

    @Test
    public void testExecute_success() {
        // 准备参数：温度、最大 Token 数未配置
        AiWorkflowNodeContext context = context("{\"modelId\":3,\"systemPrompt\":\"你是客服\",\"userPrompt\":\"问题：{{start.question}}\"}");
        Map<String, Object> inputs = handler.buildInputs(context);
        // mock 方法：对话模型可用，回复「您好」；请求日志已采集到用量
        AiModelDO model = chatModelDO();
        when(modelService.validateModel(3L)).thenReturn(model);
        ChatModel chatModel = mock(ChatModel.class);
        when(modelService.getChatModel(3L)).thenReturn(chatModel);
        when(chatModel.call(any(Prompt.class))).thenReturn(
                new ChatResponse(Collections.singletonList(new Generation(new AssistantMessage("您好")))));
        AiRequestLogCreateReqDTO requestLog = new AiRequestLogCreateReqDTO().setInputTokens(10L).setOutputTokens(5L);
        when(requestLogService.buildCreateReqDTO(any(), eq(1L), eq(AiRequestLogBizTypeEnum.WORKFLOW), eq(100L), eq(model)))
                .thenReturn(requestLog);

        // 调用
        Map<String, Object> outputs = handler.execute(context, inputs).getOutputs();
        // 断言：输出文本与用量
        assertEquals("您好", outputs.get("text"));
        Map<?, ?> usage = (Map<?, ?>) outputs.get("usage");
        assertEquals(10L, usage.get("promptTokens"));
        assertEquals(5L, usage.get("completionTokens"));
        assertEquals(15L, usage.get("totalTokens"));
        // 断言：Prompt 带系统提示词，温度、最大 Token 数取模型配置
        ArgumentCaptor<Prompt> promptCaptor = ArgumentCaptor.forClass(Prompt.class);
        verify(chatModel).call(promptCaptor.capture());
        Prompt prompt = promptCaptor.getValue();
        assertEquals("你是客服", prompt.getSystemMessage().getText());
        assertEquals("问题：退货", prompt.getUserMessage().getText());
        assertEquals(0.7, prompt.getOptions().getTemperature());
        assertEquals(256, prompt.getOptions().getMaxTokens());
        // 断言：请求日志为成功
        verify(requestLogService).createRequestLog(requestLog);
        assertEquals(AiRequestLogStatusEnum.SUCCESS.getStatus(), requestLog.getStatus());
        assertNull(requestLog.getErrorMessage());
    }

    @Test
    public void testExecute_configOverrideAndLogFail() {
        // 准备参数：配置了温度、最大 Token 数，没有系统提示词
        AiWorkflowNodeContext context = context("{\"modelId\":3,\"userPrompt\":\"hi\",\"temperature\":0.1,\"maxTokens\":64}");
        Map<String, Object> inputs = handler.buildInputs(context);
        // mock 方法：用量未知；写请求日志失败
        AiModelDO model = chatModelDO();
        when(modelService.validateModel(3L)).thenReturn(model);
        ChatModel chatModel = mock(ChatModel.class);
        when(modelService.getChatModel(3L)).thenReturn(chatModel);
        when(chatModel.call(any(Prompt.class))).thenReturn(
                new ChatResponse(Collections.singletonList(new Generation(new AssistantMessage("ok")))));
        when(requestLogService.buildCreateReqDTO(any(), any(), any(), any(), any())).thenReturn(new AiRequestLogCreateReqDTO());
        doThrow(new IllegalStateException("数据库不可用")).when(requestLogService).createRequestLog(any());

        // 调用
        Map<String, Object> outputs = handler.execute(context, inputs).getOutputs();
        // 断言：写日志失败不影响节点结果，用量未知时合计为空
        assertEquals("ok", outputs.get("text"));
        assertNull(((Map<?, ?>) outputs.get("usage")).get("totalTokens"));
        // 断言：Prompt 没有系统消息，温度、最大 Token 数取节点配置
        ArgumentCaptor<Prompt> promptCaptor = ArgumentCaptor.forClass(Prompt.class);
        verify(chatModel).call(promptCaptor.capture());
        Prompt prompt = promptCaptor.getValue();
        assertEquals(1, prompt.getInstructions().size());
        assertEquals(0.1, prompt.getOptions().getTemperature());
        assertEquals(64, prompt.getOptions().getMaxTokens());
    }

    @Test
    public void testExecute_maxTokensExceedModelLimit() {
        // 准备参数：节点配置的最大 Token 数超过模型的输出上限（256）
        AiWorkflowNodeContext context = context("{\"modelId\":3,\"userPrompt\":\"hi\",\"maxTokens\":4096}");
        // mock 方法
        ChatModel chatModel = mockChatModel(chatModelDO());

        // 调用
        handler.execute(context, handler.buildInputs(context));
        // 断言：取模型上限
        ArgumentCaptor<Prompt> promptCaptor = ArgumentCaptor.forClass(Prompt.class);
        verify(chatModel).call(promptCaptor.capture());
        assertEquals(256, promptCaptor.getValue().getOptions().getMaxTokens());
    }

    @Test
    public void testExecute_maxTokensNotPositive() {
        // 准备参数：绕过校验的节点配置为 0
        AiWorkflowNodeContext context = context("{\"modelId\":3,\"userPrompt\":\"hi\",\"maxTokens\":0}");
        // mock 方法：历史数据里模型的输出上限为 0
        ChatModel chatModel = mockChatModel(chatModelDO().setMaxOutputTokens(0));

        // 调用
        handler.execute(context, handler.buildInputs(context));
        // 断言：都按没有配置处理，不下发 0
        ArgumentCaptor<Prompt> promptCaptor = ArgumentCaptor.forClass(Prompt.class);
        verify(chatModel).call(promptCaptor.capture());
        assertNull(promptCaptor.getValue().getOptions().getMaxTokens());
    }

    @Test
    public void testExecute_modelFail() {
        // 准备参数
        AiWorkflowNodeContext context = context("{\"modelId\":3,\"userPrompt\":\"hi\"}");
        Map<String, Object> inputs = handler.buildInputs(context);
        // mock 方法：模型调用失败
        AiModelDO model = chatModelDO();
        when(modelService.validateModel(3L)).thenReturn(model);
        ChatModel chatModel = mock(ChatModel.class);
        when(modelService.getChatModel(3L)).thenReturn(chatModel);
        IllegalStateException error = new IllegalStateException("限流");
        when(chatModel.call(any(Prompt.class))).thenThrow(error);
        AiRequestLogCreateReqDTO requestLog = new AiRequestLogCreateReqDTO();
        when(requestLogService.buildCreateReqDTO(any(), any(), any(), any(), any())).thenReturn(requestLog);

        // 调用，并断言异常：原样抛出，由执行器按重试次数重试
        IllegalStateException ex = assertThrows(IllegalStateException.class, () -> handler.execute(context, inputs));
        // 断言
        assertSame(error, ex);
        // 断言：请求日志为失败，带错误信息
        verify(requestLogService).createRequestLog(requestLog);
        assertEquals(AiRequestLogStatusEnum.FAIL.getStatus(), requestLog.getStatus());
        assertEquals("限流", requestLog.getErrorMessage());
    }

    @Test
    public void testExecute_notChatModel() {
        // 准备参数
        AiWorkflowNodeContext context = context("{\"modelId\":3,\"userPrompt\":\"hi\"}");
        Map<String, Object> inputs = handler.buildInputs(context);
        // mock 方法：模型不是对话模型
        when(modelService.validateModel(3L)).thenReturn(chatModelDO().setType(AiModelTypeEnum.EMBEDDING.getType()));

        // 调用，并断言异常
        assertServiceException(() -> handler.execute(context, inputs), MODEL_USE_TYPE_ERROR);
        // 断言
        verify(modelService, never()).getChatModel(any());
        verifyNoInteractions(requestLogService);
    }

    @Test
    public void testExecute_userPromptBlank() {
        // 准备参数：用户提示词引用不存在的变量
        AiWorkflowNodeContext context = context("{\"modelId\":3,\"userPrompt\":\"{{start.none}}\"}");
        Map<String, Object> inputs = handler.buildInputs(context);

        // 调用，并断言异常
        ServiceException ex = assertThrows(ServiceException.class, () -> handler.execute(context, inputs));
        // 断言
        assertEquals(WORKFLOW_EXECUTE_FAIL.getCode(), ex.getCode());
        assertEquals("用户提示词渲染后为空", ex.getMessage());
        // 断言
        verifyNoInteractions(modelService, requestLogService);
    }

    @Test
    public void testTimeoutAndRetries() {
        assertEquals(120, handler.getTimeoutSeconds(context("{}").getNode()));
        assertEquals(30, handler.getTimeoutSeconds(context("{\"timeoutSeconds\":30}").getNode()));
        assertEquals(0, handler.getMaxRetries(context("{}").getNode()));
        assertEquals(1, handler.getMaxRetries(context("{\"maxRetries\":1}").getNode()));
        // 绕过校验的配置：按校验器的上下界归一
        assertEquals(300, handler.getTimeoutSeconds(context("{\"timeoutSeconds\":9999}").getNode()));
        assertEquals(1, handler.getTimeoutSeconds(context("{\"timeoutSeconds\":0}").getNode()));
        assertEquals(2, handler.getMaxRetries(context("{\"maxRetries\":9}").getNode()));
        assertEquals(0, handler.getMaxRetries(context("{\"maxRetries\":-1}").getNode()));
    }

    /**
     * 给定模型可用，回复「ok」；请求日志的用量未知
     */
    private ChatModel mockChatModel(AiModelDO model) {
        when(modelService.validateModel(3L)).thenReturn(model);
        ChatModel chatModel = mock(ChatModel.class);
        when(modelService.getChatModel(3L)).thenReturn(chatModel);
        when(chatModel.call(any(Prompt.class))).thenReturn(
                new ChatResponse(Collections.singletonList(new Generation(new AssistantMessage("ok")))));
        when(requestLogService.buildCreateReqDTO(any(), any(), any(), any(), any())).thenReturn(new AiRequestLogCreateReqDTO());
        return chatModel;
    }

    private static AiModelDO chatModelDO() {
        return AiModelDO.builder().id(3L).type(AiModelTypeEnum.CHAT.getType()).platform("OPENAI").model("gpt-4o-mini")
                .temperature(0.7).maxOutputTokens(256).build();
    }

    private static AiWorkflowNodeContext context(String config) {
        AiWorkflowRunGraph.Node node = new AiWorkflowRunGraph.Node("llm_1", "llm", null, JSONObject.parseObject(config));
        return new AiWorkflowNodeContext(100L, 1L, 1L, node,
                Collections.<String, Object>singletonMap("start", Collections.singletonMap("question", "退货")));
    }

}
