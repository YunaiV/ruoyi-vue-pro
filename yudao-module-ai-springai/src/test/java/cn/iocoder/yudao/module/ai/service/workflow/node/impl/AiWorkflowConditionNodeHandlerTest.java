package cn.iocoder.yudao.module.ai.service.workflow.node.impl;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.ai.service.workflow.graph.AiWorkflowRunGraph;
import cn.iocoder.yudao.module.ai.service.workflow.node.AiWorkflowNodeContext;
import cn.iocoder.yudao.module.ai.service.workflow.node.AiWorkflowNodeResult;
import com.alibaba.fastjson2.JSONObject;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.module.ai.enums.ErrorCodeConstants.WORKFLOW_EXECUTE_FAIL;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link AiWorkflowConditionNodeHandler} 的单元测试：比较规则、首个命中、默认分支与出口
 *
 * @author 芋道源码
 */
public class AiWorkflowConditionNodeHandlerTest {

    private final AiWorkflowConditionNodeHandler handler = new AiWorkflowConditionNodeHandler();

    @Test
    public void testCompare() {
        assertTrue(AiWorkflowConditionNodeHandler.compare("1", "EQ", 1.0)); // 数字字符串按数值比较
        assertTrue(AiWorkflowConditionNodeHandler.compare("a", "NE", "b"));
        assertTrue(AiWorkflowConditionNodeHandler.compare(10, "GT", "9.5"));
        assertTrue(AiWorkflowConditionNodeHandler.compare("3", "LTE", 3));
        assertTrue(AiWorkflowConditionNodeHandler.compare(ImmutableList.of("x", "y"), "CONTAINS", "y")); // 数组按元素
        assertFalse(AiWorkflowConditionNodeHandler.compare(ImmutableList.of("xy"), "CONTAINS", "y"));
        assertTrue(AiWorkflowConditionNodeHandler.compare("请转人工处理", "CONTAINS", "转人工"));
        assertTrue(AiWorkflowConditionNodeHandler.compare("hello", "STARTS_WITH", "he"));
        assertTrue(AiWorkflowConditionNodeHandler.compare(ImmutableMap.of(), "EMPTY", null));
        assertTrue(AiWorkflowConditionNodeHandler.compare("", "EMPTY", null));
        assertTrue(AiWorkflowConditionNodeHandler.compare(ImmutableList.of(1), "NOT_EMPTY", null));
        ServiceException exception = assertThrows(ServiceException.class,
                () -> AiWorkflowConditionNodeHandler.compare("abc", "GT", 1));
        assertEquals(WORKFLOW_EXECUTE_FAIL.getCode(), exception.getCode());
        assertEquals("比较方式(GT)要求两边都是数字，实际为(abc)、(1)", exception.getMessage());
    }

    @Test
    public void testExecute_firstMatchAndDefault() {
        AiWorkflowRunGraph.Node node = new AiWorkflowRunGraph.Node("cond_1", "condition", null, JSONObject.parseObject(
                "{\"cases\":[{\"id\":\"vip\",\"logic\":\"OR\",\"conditions\":["
                        + "{\"left\":\"{{start.tags}}\",\"operator\":\"CONTAINS\",\"right\":\"vip\"},"
                        + "{\"left\":\"{{start.level}}\",\"operator\":\"GTE\",\"right\":\"3\"}]},"
                        + "{\"id\":\"named\",\"conditions\":[{\"left\":\"{{start.name}}\",\"operator\":\"NOT_EMPTY\"}]}]}"));

        // 第一个分支命中：OR 的第一个条件为真，短路，不再求值非数字的 level
        AiWorkflowNodeResult result = handler.execute(context(node, ImmutableMap.of("level", "", "tags", ImmutableList.of("vip"), "name", "")), null);
        assertEquals("vip", result.getOutputs().get("branch"));
        assertEquals("case:vip", AiWorkflowRunGraph.getConditionHandle(result.getOutputs()));
        List<?> cases = (List<?>) result.getInputs().get("cases");
        assertEquals(1, cases.size()); // 命中后不再求值后续分支
        assertEquals(1, ((List<?>) ((Map<?, ?>) cases.get(0)).get("conditions")).size());

        // 第二个分支命中
        result = handler.execute(context(node, ImmutableMap.of("level", 1, "tags", ImmutableList.of(), "name", "芋艿")), null);
        assertEquals("named", result.getOutputs().get("branch"));

        // 都不命中，走默认分支
        result = handler.execute(context(node, ImmutableMap.of("level", 1, "tags", ImmutableList.of(), "name", "")), null);
        assertEquals("default", result.getOutputs().get("branch"));
        assertEquals("default", AiWorkflowRunGraph.getConditionHandle(result.getOutputs()));

        // 需要比较数字时不是数字：节点失败
        ServiceException exception = assertThrows(ServiceException.class,
                () -> handler.execute(context(node, ImmutableMap.of("level", "高", "tags", ImmutableList.of(), "name", "")), null));
        assertEquals(WORKFLOW_EXECUTE_FAIL.getCode(), exception.getCode());
        assertTrue(exception.getMessage().startsWith("比较方式(GTE)要求两边都是数字"), exception.getMessage());
    }

    private static AiWorkflowNodeContext context(AiWorkflowRunGraph.Node node, Map<String, Object> startOutput) {
        return new AiWorkflowNodeContext(1L, 1L, 1L, node, ImmutableMap.of("start", startOutput));
    }

}
