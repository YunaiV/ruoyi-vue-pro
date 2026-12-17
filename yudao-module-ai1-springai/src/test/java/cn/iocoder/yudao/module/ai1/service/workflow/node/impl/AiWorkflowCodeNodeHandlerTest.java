package cn.iocoder.yudao.module.ai1.service.workflow.node.impl;

import cn.hutool.core.map.MapUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.ai1.framework.ai.config.YudaoAiProperties;
import cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowRunGraph;
import cn.iocoder.yudao.module.ai1.service.workflow.node.AiWorkflowNodeContext;
import cn.iocoder.yudao.module.ai1.service.workflow.node.AiWorkflowNodeResult;
import com.alibaba.fastjson2.JSONObject;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Spy;

import java.util.Arrays;
import java.util.Collections;
import java.util.Map;

import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.WORKFLOW_EXECUTE_FAIL;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link AiWorkflowCodeNodeHandler} 的单元测试：JSON 转换成功、拒绝宿主访问、超时与指令预算、返回值、配置的执行限制
 *
 * @author 芋道源码
 */
public class AiWorkflowCodeNodeHandlerTest extends BaseMockitoUnitTest {

    @InjectMocks
    private AiWorkflowCodeNodeHandler handler;

    @Spy
    private YudaoAiProperties aiProperties = new YudaoAiProperties();

    @Test
    public void testExecute_success() {
        // 准备参数：输入变量整串引用保留类型（数组、数字），混合文本按渲染
        AiWorkflowNodeContext context = context("{\"inputs\":[{\"name\":\"items\",\"value\":\"{{start.items}}\"},"
                        + "{\"name\":\"rate\",\"value\":\"{{start.rate}}\"},{\"name\":\"title\",\"value\":\"标题：{{start.name}}\"}],"
                        + "\"code\":\"function main(input) {\\n  const total = input.items.reduce((sum, item) => sum + item.price, 0);\\n"
                        + "  return { total: total * input.rate, title: input.title, count: input.items.length };\\n}\"}",
                MapUtil.<String, Object>builder("items", Arrays.asList(Collections.singletonMap("price", 2),
                        Collections.singletonMap("price", 3))).put("rate", 10).put("name", "订单").build());

        // 调用
        Map<String, Object> inputs = handler.buildInputs(context);
        AiWorkflowNodeResult result = handler.execute(context, inputs);
        // 断言
        assertEquals(10, inputs.get("rate"));
        assertEquals("标题：订单", inputs.get("title"));
        assertEquals(50, ((Number) result.getOutputs().get("total")).intValue());
        assertEquals("标题：订单", result.getOutputs().get("title"));
        assertEquals(2, ((Number) result.getOutputs().get("count")).intValue());
    }

    @Test
    public void testExecute_hostAccessDenied() {
        // Java 类、Packages、宿主对象均不可用
        assertFail("function main(input) { return { v: java.lang.System.getProperty('user.home') } }", "第 1 行");
        assertFail("function main(input) { return { v: Packages.java.io.File } }", "第 1 行");
        assertFail("function main(input) { return { v: JavaImporter } }", "第 1 行");
        assertFail("function main(input) { return { v: getClass } }", "第 1 行");
        assertFail("function main(input) { return { v: typeof load + typeof print + readFile('/etc/passwd') } }", "第 1 行");
        // 修改封存的标准对象失败，不影响下一次执行
        assertFail("function main(input) { Object.prototype.polluted = 1; return {} }", "第 1 行");
        AiWorkflowNodeContext context = context("{\"code\":\"function main(input) { return { v: typeof ({}).polluted } }\"}", Collections.<String, Object>emptyMap());
        assertEquals("undefined", handler.execute(context, handler.buildInputs(context)).getOutputs().get("v"));
    }

    @Test
    public void testExecute_timeoutAndBudget() {
        // 死循环：在时间预算内失败，脚本的 catch、finally 拦不住
        long start = System.currentTimeMillis();
        ServiceException exception = assertThrows(ServiceException.class, () -> execute(
                "function main(input) { while (true) { try { } catch (e) { } finally { } } }", 1));
        assertEquals(WORKFLOW_EXECUTE_FAIL.getCode(), exception.getCode());
        assertTrue(exception.getMessage().contains("超时") || exception.getMessage().contains("指令上限"), exception.getMessage());
        assertTrue(System.currentTimeMillis() - start < 5000);
        // 正则灾难性回溯：回溯计入指令预算
        start = System.currentTimeMillis();
        exception = assertThrows(ServiceException.class, () -> execute(
                "function main(input) { return { v: /^(a+)+$/.test('a'.repeat(40) + 'b') } }", 1));
        assertTrue(exception.getMessage().contains("超时") || exception.getMessage().contains("指令上限"), exception.getMessage());
        assertTrue(System.currentTimeMillis() - start < 5000);
        // 无限递归（含尾调用、经由 apply）：超过栈深
        assertFail("function f(n) { return f(n + 1) } function main(input) { return { v: f(0) } }", "");
        assertFail("function f(n) { return n + f(n + 1) } function main(input) { return { v: f(0) } }", "");
        assertFail("function f(n) { return f.apply(null, [n + 1]) } function main(input) { return { v: f(0) } }", "");
    }

    @Test
    public void testExecute_invalidResult() {
        assertFail("function main(input) { return [1, 2] }", "必须返回对象");
        assertFail("function main(input) { return 'text' }", "必须返回对象");
        assertFail("function main(input) { }", "必须返回对象");
        assertFail("var x = 1", "没有定义 function main");
        assertFail("function main(input) { throw new Error('业务错误') }", "业务错误");
        assertFail("function main(input) { return { v: 'x'.repeat(70000) } }", "超过 65536 字符");
        assertFail("function main(input) { return {", "第 1 行");
    }

    @Test
    public void testExecute_existingContextRejected() {
        // 当前线程已有其它 ContextFactory 的 Context：不复用它（ClassShutter、观察器都不是专用的），直接拒绝
        org.mozilla.javascript.Context.enter();
        try {
            assertFail("function main(input) { return {} }", "已有 Rhino Context");
        } finally {
            org.mozilla.javascript.Context.exit();
        }
        // 退出后恢复正常
        AiWorkflowNodeContext context = context("{\"code\":\"function main(input) { return { ok: true } }\"}", Collections.<String, Object>emptyMap());
        assertEquals(true, handler.execute(context, handler.buildInputs(context)).getOutputs().get("ok"));
    }

    @Test
    public void testGetTimeoutSeconds() {
        assertEquals(5, handler.getTimeoutSeconds(node("{}")));
        assertEquals(5, handler.getTimeoutSeconds(node("{\"timeoutSeconds\":60}"))); // 按校验器上限归一
        assertEquals(1, handler.getTimeoutSeconds(node("{\"timeoutSeconds\":0}")));
    }

    @Test
    public void testExecute_configuredLimits() {
        // yudao.ai1.workflow.code 配置生效：默认超时、返回值长度、栈深
        YudaoAiProperties.Workflow.Code limits = aiProperties.getWorkflow().getCode();
        limits.setTimeoutSeconds(2);
        limits.setMaxResultLength(10);
        limits.setMaxStackDepth(8);
        assertEquals(2, handler.getTimeoutSeconds(node("{}")));
        assertFail("function main(input) { return { v: 'x'.repeat(20) } }", "超过 10 字符");
        assertFail("function f(n) { return n <= 0 ? 0 : 1 + f(n - 1) } function main(input) { return { v: f(20) } }", "");
    }

    private void assertFail(String code, String messagePart) {
        ServiceException exception = assertThrows(ServiceException.class, () -> execute(code, null));
        assertEquals(WORKFLOW_EXECUTE_FAIL.getCode(), exception.getCode());
        assertTrue(exception.getMessage().contains(messagePart), exception.getMessage());
    }

    private AiWorkflowNodeResult execute(String code, Integer timeoutSeconds) {
        JSONObject config = new JSONObject();
        config.put("code", code);
        config.put("timeoutSeconds", timeoutSeconds);
        AiWorkflowNodeContext context = context(config.toJSONString(), Collections.<String, Object>emptyMap());
        return handler.execute(context, handler.buildInputs(context));
    }

    private static AiWorkflowRunGraph.Node node(String config) {
        return new AiWorkflowRunGraph.Node("code_1", "code", null, JSONObject.parseObject(config));
    }

    private static AiWorkflowNodeContext context(String config, Map<String, Object> startOutput) {
        return new AiWorkflowNodeContext(1L, 1L, 1L, node(config), Collections.<String, Object>singletonMap("start", startOutput));
    }

}
