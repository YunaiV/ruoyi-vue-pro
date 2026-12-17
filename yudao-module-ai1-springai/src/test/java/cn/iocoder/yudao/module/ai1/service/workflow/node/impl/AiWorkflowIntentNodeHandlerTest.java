package cn.iocoder.yudao.module.ai1.service.workflow.node.impl;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowRunGraph;
import cn.iocoder.yudao.module.ai1.service.workflow.node.AiWorkflowNodeContext;
import cn.iocoder.yudao.module.ai1.service.workflow.node.AiWorkflowNodeResult;
import com.alibaba.fastjson2.JSONObject;
import com.google.common.collect.ImmutableMap;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.WORKFLOW_EXECUTE_FAIL;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.WORKFLOW_NODE_OUTPUT_INVALID;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * {@link AiWorkflowIntentNodeHandler} 的单元测试：输入渲染、交给大模型节点的提示词、
 * 按意图编号 / 名称 / default 得到出口、回复无法识别时失败、超时与重试的归一
 *
 * @author 芋道源码
 */
public class AiWorkflowIntentNodeHandlerTest extends BaseMockitoUnitTest {

    private static final String CONFIG = "{\"modelId\":3,\"query\":\"{{start.question}}\",\"instruction\":\"{{start.none}}\","
            + "\"intents\":[{\"id\":\"refund\",\"name\":\" 退款 \",\"description\":\"申请退款、退货\"},{\"id\":\"invoice\",\"name\":\"开票\"}]}";

    @InjectMocks
    private AiWorkflowIntentNodeHandler handler;

    @Mock
    private AiWorkflowLlmNodeHandler llmNodeHandler;

    @Test
    @SuppressWarnings("unchecked")
    public void testExecute_matchById() {
        // 准备参数
        AiWorkflowNodeContext context = context(CONFIG);
        Map<String, Object> inputs = handler.buildInputs(context);
        assertEquals(3L, inputs.get("modelId"));
        assertEquals("我要退货", inputs.get("query"));
        assertNull(inputs.get("instruction"));
        List<Map<String, Object>> intents = (List<Map<String, Object>>) inputs.get("intents");
        assertEquals("退款", intents.get(0).get("name"));
        assertNull(intents.get(1).get("description"));
        // mock 方法
        mockLlm(context, "```json\n{\"intent\": \"refund\", \"reason\": \"用户要退货\"}\n```");

        // 调用
        AiWorkflowNodeResult result = handler.execute(context, inputs);
        // 断言：交给大模型节点的输入
        ArgumentCaptor<Map<String, Object>> llmInputsCaptor = ArgumentCaptor.forClass(Map.class);
        verify(llmNodeHandler).execute(same(context), llmInputsCaptor.capture());
        Map<String, Object> llmInputs = llmInputsCaptor.getValue();
        assertEquals(3L, llmInputs.get("modelId"));
        assertEquals("我要退货", llmInputs.get("userPrompt"));
        assertEquals(0D, llmInputs.get("temperature"));
        String systemPrompt = (String) llmInputs.get("systemPrompt");
        assertTrue(systemPrompt.contains("- 编号：refund；名称：退款；说明：申请退款、退货\n- 编号：invoice；名称：开票\n"), systemPrompt);
        assertTrue(!systemPrompt.contains("# 补充说明"), systemPrompt);
        // 断言：输出与出口
        assertEquals("refund", result.getOutputs().get("branch"));
        assertEquals("退款", result.getOutputs().get("intent"));
        assertEquals("用户要退货", result.getOutputs().get("reason"));
        assertEquals(ImmutableMap.of("totalTokens", 12), result.getOutputs().get("usage"));
        assertEquals("case:refund", AiWorkflowRunGraph.getConditionHandle(result.getOutputs()));
    }

    @Test
    public void testExecute_matchByNameAndDefault() {
        AiWorkflowNodeContext context = context(CONFIG.replace("{{start.none}}", "发票相关的都算开票"));
        Map<String, Object> inputs = handler.buildInputs(context);

        // 模型返回了意图名称
        mockLlm(context, "{\"intent\":\"开票\"}");
        AiWorkflowNodeResult result = handler.execute(context, inputs);
        assertEquals("invoice", result.getOutputs().get("branch"));
        assertEquals("", result.getOutputs().get("reason"));
        ArgumentCaptor<Map<String, Object>> llmInputsCaptor = ArgumentCaptor.forClass(Map.class);
        verify(llmNodeHandler).execute(same(context), llmInputsCaptor.capture());
        assertTrue(((String) llmInputsCaptor.getValue().get("systemPrompt")).contains("\n# 补充说明\n发票相关的都算开票\n"));

        // 不是 JSON，整段文本是意图编号
        mockLlm(context, " refund ");
        assertEquals("refund", handler.execute(context, inputs).getOutputs().get("branch"));

        // 都不匹配：走默认出口
        mockLlm(context, "{\"intent\":\"default\",\"reason\":\"闲聊\"}");
        result = handler.execute(context, inputs);
        assertEquals("default", result.getOutputs().get("branch"));
        assertEquals("", result.getOutputs().get("intent"));
        assertEquals("闲聊", result.getOutputs().get("reason"));
        assertEquals("default", AiWorkflowRunGraph.getConditionHandle(result.getOutputs()));
    }

    @Test
    public void testExecute_fail() {
        AiWorkflowNodeContext context = context(CONFIG);
        Map<String, Object> inputs = handler.buildInputs(context);

        // 回复里的意图不在配置里：节点失败，不静默走默认出口；按可重试的模型输出错误抛出
        mockLlm(context, "{\"intent\":\"complain\"}");
        ServiceException exception = assertThrows(ServiceException.class, () -> handler.execute(context, inputs));
        assertEquals(WORKFLOW_NODE_OUTPUT_INVALID.getCode(), exception.getCode());
        assertEquals("模型回复无法识别出意图：{\"intent\":\"complain\"}", exception.getMessage());
        // 回复为空
        mockLlm(context, "");
        exception = assertThrows(ServiceException.class, () -> handler.execute(context, inputs));
        assertEquals(WORKFLOW_NODE_OUTPUT_INVALID.getCode(), exception.getCode());
    }

    @Test
    public void testExecute_blankQuery() {
        AiWorkflowNodeContext context = context(CONFIG.replace("{{start.question}}", "{{start.none}}"));
        ServiceException exception = assertThrows(ServiceException.class,
                () -> handler.execute(context, handler.buildInputs(context)));
        // 识别内容为空与模型输出无关，重试也不会成功：不按可重试错误抛出
        assertEquals(WORKFLOW_EXECUTE_FAIL.getCode(), exception.getCode());
        assertEquals("识别内容渲染后为空", exception.getMessage());
        verifyNoInteractions(llmNodeHandler);
    }

    @Test
    public void testGetTimeoutSecondsAndMaxRetries() {
        assertEquals(120, handler.getTimeoutSeconds(node("{}")));
        assertEquals(300, handler.getTimeoutSeconds(node("{\"timeoutSeconds\":999}")));
        assertEquals(0, handler.getMaxRetries(node("{}")));
        assertEquals(2, handler.getMaxRetries(node("{\"maxRetries\":9}")));
    }

    private void mockLlm(AiWorkflowNodeContext context, String text) {
        Map<String, Object> outputs = new LinkedHashMap<>();
        outputs.put("text", text);
        outputs.put("usage", ImmutableMap.of("totalTokens", 12));
        when(llmNodeHandler.execute(same(context), anyMap())).thenReturn(AiWorkflowNodeResult.of(outputs));
    }

    private static AiWorkflowRunGraph.Node node(String config) {
        return new AiWorkflowRunGraph.Node("intent_1", "intent", null, JSONObject.parseObject(config));
    }

    private static AiWorkflowNodeContext context(String config) {
        return new AiWorkflowNodeContext(1L, 1L, 1L, node(config), ImmutableMap.of("start", ImmutableMap.of("question", "我要退货")));
    }

}
