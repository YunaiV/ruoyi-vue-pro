package cn.iocoder.yudao.module.ai.tool;

import cn.iocoder.yudao.module.ai.dal.dataobject.session.AiSessionMessageDO;
import cn.iocoder.yudao.module.ai.enums.session.AiSessionMessageToolConfirmStatusEnum;
import cn.iocoder.yudao.module.ai.enums.session.AiSessionMessageToolStatusEnum;
import cn.iocoder.yudao.module.ai.hook.AiAgentHook;
import cn.iocoder.yudao.module.ai.hook.AiAgentHookChain;
import cn.iocoder.yudao.module.ai.hook.AiHookContext;
import cn.iocoder.yudao.module.ai.service.session.runtime.AiSessionMessagePartBuffer;
import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.DefaultToolDefinition;
import org.springframework.ai.tool.definition.ToolDefinition;

import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;

import static java.util.Collections.singletonList;
import static java.util.Collections.singletonMap;
import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link AiToolCallbackRecorder} 的单元测试类
 *
 * @author 芋道源码
 */
public class AiToolCallbackRecorderTest {

    @Test
    public void testCall_success() {
        // 准备参数
        AiSessionMessagePartBuffer buffer = new AiSessionMessagePartBuffer(null);
        AiToolContext context = AiToolContext.builder().messageId(1L).build();
        ToolCallback callback = wrap(input -> "结果", buffer, context, 5);

        // 调用
        String result = callback.call("{\"query\":\"退款\",\"apiKey\":\"sk-123\"}");
        // 断言：返回原工具结果；登记标题、脱敏后的入参与结果
        assertEquals("结果", result);
        AiSessionMessageDO.ToolCall toolCall = buffer.getParts().get(0).getToolCall();
        assertEquals("test_tool", toolCall.getName());
        assertEquals("测试工具", toolCall.getTitle());
        assertEquals(AiSessionMessageToolStatusEnum.SUCCESS.getStatus(), toolCall.getStatus());
        assertEquals("退款", toolCall.getInput().get("query"));
        assertNotEquals("sk-123", toolCall.getInput().get("apiKey"));
        assertEquals("结果", toolCall.getOutput());
    }

    @Test
    public void testCall_fail() {
        // 准备参数
        AiSessionMessagePartBuffer buffer = new AiSessionMessagePartBuffer(null);
        ToolCallback callback = wrap(input -> {
            throw new IllegalStateException("连接超时");
        }, buffer, AiToolContext.builder().build(), 5);

        // 调用，并断言异常：异常继续抛出，登记失败
        assertThrows(IllegalStateException.class, () -> callback.call("{}"));
        // 断言
        AiSessionMessageDO.ToolCall toolCall = buffer.getParts().get(0).getToolCall();
        assertEquals(AiSessionMessageToolStatusEnum.FAIL.getStatus(), toolCall.getStatus());
        assertEquals("连接超时", toolCall.getError());
    }

    @Test
    public void testCall_overLimit() {
        // 准备参数：每条回复最多 1 次
        AiSessionMessagePartBuffer buffer = new AiSessionMessagePartBuffer(null);
        AtomicInteger calls = new AtomicInteger();
        ToolCallback callback = wrap(input -> {
            calls.incrementAndGet();
            return "结果";
        }, buffer, AiToolContext.builder().build(), 1);

        // 调用：第二次超出上限
        callback.call("{}");
        String result = callback.call("{}");
        // 断言：不执行原工具，提示模型直接回答，并登记失败
        assertTrue(result.contains("已达上限"));
        assertEquals(1, calls.get());
        List<AiSessionMessageDO.Part> parts = buffer.getParts();
        assertEquals(2, parts.size());
        assertEquals(AiSessionMessageToolStatusEnum.FAIL.getStatus(), parts.get(1).getToolCall().getStatus());
    }

    @Test
    public void testCall_confirmApproved() {
        // 准备参数：工具需要确认，续接时用户已允许
        AiSessionMessagePartBuffer buffer = new AiSessionMessagePartBuffer(null);
        AtomicInteger calls = new AtomicInteger();
        AiToolContext context = AiToolContext.builder().toolConfirmEnabled(true).build();
        context.getConfirmToolNames().add("test_tool");
        context.getApprovedToolName().set("test_tool");
        ToolCallback callback = wrap(input -> {
            calls.incrementAndGet();
            return "结果";
        }, buffer, context, 5);

        // 调用
        String result = callback.call("{}");
        // 断言：执行原工具，沿用确认闸门登记的分块，不新建
        assertEquals("结果", result);
        assertEquals(1, calls.get());
        List<AiSessionMessageDO.Part> parts = buffer.getParts();
        assertEquals(1, parts.size());
        assertEquals(AiSessionMessageToolStatusEnum.SUCCESS.getStatus(), parts.get(0).getToolCall().getStatus());
        assertEquals(AiSessionMessageToolConfirmStatusEnum.APPROVED.getStatus(), parts.get(0).getToolCall().getConfirmStatus());
        assertEquals("结果", parts.get(0).getToolCall().getOutput());
    }

    @Test
    public void testCall_confirmPending() {
        // 准备参数：工具需要确认，模型单独调用
        AiSessionMessagePartBuffer buffer = new AiSessionMessagePartBuffer(null);
        AtomicInteger calls = new AtomicInteger();
        AiToolContext context = AiToolContext.builder().toolConfirmEnabled(true).build();
        context.getConfirmToolNames().add("test_tool");
        context.getCurrentToolCalls().set(ImmutableList.of(new AssistantMessage.ToolCall("call_1", "function", "test_tool", "{}")));
        ToolCallback callback = wrap(input -> {
            calls.incrementAndGet();
            return "结果";
        }, buffer, context, 5);

        // 调用
        callback.call("{}");
        // 断言：不执行原工具，登记「待确认」并标记本轮结束
        assertEquals(0, calls.get());
        assertTrue(context.isAskPending());
        List<AiSessionMessageDO.Part> parts = buffer.getParts();
        assertEquals(1, parts.size());
        assertEquals(AiSessionMessageToolConfirmStatusEnum.WAITING.getStatus(), parts.get(0).getToolCall().getConfirmStatus());
        assertEquals("call_1", parts.get(0).getToolCall().getAsk().getToolCallId());
    }

    @Test
    public void testCall_overIterations() {
        // 准备参数：最大迭代 1 轮
        AiSessionMessagePartBuffer buffer = new AiSessionMessagePartBuffer(null);
        AtomicInteger calls = new AtomicInteger();
        AiToolContext context = AiToolContext.builder().maxIterations(1).build();
        ToolCallback callback = wrap(input -> {
            calls.incrementAndGet();
            return "结果";
        }, buffer, context, 5);

        // 调用：第一轮的两次调用都执行；第二轮超出最大迭代轮数
        context.getIteration().incrementAndGet();
        callback.call("{}");
        callback.call("{}");
        context.getIteration().incrementAndGet();
        String result = callback.call("{}");
        // 断言：不执行原工具，提示模型直接回答，并登记失败
        assertTrue(result.contains("轮数已达上限（1 轮）"));
        assertEquals(2, calls.get());
        List<AiSessionMessageDO.Part> parts = buffer.getParts();
        assertEquals(3, parts.size());
        assertEquals(AiSessionMessageToolStatusEnum.FAIL.getStatus(), parts.get(2).getToolCall().getStatus());

        // 不限制（0）：轮数再多也执行
        AiToolContext unlimited = AiToolContext.builder().build();
        unlimited.getIteration().set(100);
        assertEquals("结果", wrap(input -> "结果", new AiSessionMessagePartBuffer(null), unlimited, 5).call("{}"));
    }

    @Test
    public void testCall_frozen() {
        // 准备参数：已停止
        AiSessionMessagePartBuffer buffer = new AiSessionMessagePartBuffer(null);
        buffer.freeze();
        ToolCallback callback = wrap(input -> "结果", buffer, AiToolContext.builder().build(), 5);

        // 调用，并断言异常：不执行原工具
        assertThrows(CancellationException.class, () -> callback.call("{}"));
        // 断言
        assertTrue(buffer.getParts().isEmpty());
    }

    @Test
    public void testCall_toolContext() {
        // 准备参数：原工具区分两种调用方式
        AiSessionMessagePartBuffer buffer = new AiSessionMessagePartBuffer(null);
        AtomicReference<String> path = new AtomicReference<>();
        ToolCallback delegate = new ToolCallback() {

            @Override
            public ToolDefinition getToolDefinition() {
                return DefaultToolDefinition.builder().name("test_tool").description("测试").inputSchema("{}").build();
            }

            @Override
            public String call(String toolInput) {
                path.set("plain");
                return "结果";
            }

            @Override
            public String call(String toolInput, ToolContext toolContext) {
                path.set(toolContext != null ? "context" : "null-context");
                return "结果";
            }

        };
        ToolCallback callback = AiToolCallbackRecorder.wrap(singletonList(delegate), buffer,
                AiToolContext.builder().build(), 5, null).get(0);

        // 调用
        callback.call("{}");
        // 断言：没有上下文时走原工具的 call(String)
        assertEquals("plain", path.get());
        callback.call("{}", null);
        assertEquals("plain", path.get());

        // 调用
        callback.call("{}", new ToolContext(singletonMap("k", "v")));
        // 断言：有上下文时原样传入
        assertEquals("context", path.get());
    }

    @Test
    public void testCall_failRecordError() {
        // 准备参数：登记失败状态时出错
        AiSessionMessagePartBuffer buffer = new AiSessionMessagePartBuffer(null) {

            @Override
            public synchronized void finishTool(String partId, boolean success, String output, String error,
                                                AiSessionMessageDO.ToolCall data) {
                if (!success) {
                    throw new IllegalArgumentException("登记失败");
                }
                super.finishTool(partId, true, output, error, data);
            }

        };
        ToolCallback callback = wrap(input -> {
            throw new IllegalStateException("连接超时");
        }, buffer, AiToolContext.builder().build(), 5);

        // 调用，并断言异常：抛出的仍是原工具异常，登记异常挂在 suppressed 上
        IllegalStateException ex = assertThrows(IllegalStateException.class, () -> callback.call("{}"));
        // 断言
        assertEquals("连接超时", ex.getMessage());
        assertEquals(1, ex.getSuppressed().length);
        assertEquals("登记失败", ex.getSuppressed()[0].getMessage());
    }

    @Test
    public void testCall_afterCallError() {
        // 准备参数：登记成功状态时出错
        AiSessionMessagePartBuffer buffer = new AiSessionMessagePartBuffer(null) {

            @Override
            public synchronized void finishTool(String partId, boolean success, String output, String error,
                                                AiSessionMessageDO.ToolCall data) {
                if (success) {
                    throw new IllegalArgumentException("登记成功出错");
                }
                super.finishTool(partId, false, output, error, data);
            }

        };
        AtomicInteger calls = new AtomicInteger();
        ToolCallback callback = wrap(input -> {
            calls.incrementAndGet();
            return "结果";
        }, buffer, AiToolContext.builder().build(), 5);

        // 调用，并断言异常：原工具只执行一次，分块按失败结束一次
        assertThrows(IllegalArgumentException.class, () -> callback.call("{}"));
        // 断言
        assertEquals(1, calls.get());
        AiSessionMessageDO.ToolCall toolCall = buffer.getParts().get(0).getToolCall();
        assertEquals(AiSessionMessageToolStatusEnum.FAIL.getStatus(), toolCall.getStatus());
        assertEquals("登记成功出错", toolCall.getError());
    }

    @Test
    public void testCall_hook() {
        // 准备参数：Hook 改写入参与结果，并拒绝 danger 入参
        AiAgentHookChain hookChain = new AiAgentHookChain(singletonMap("审计", new AiAgentHook() {

            @Override
            public void beforeTool(AiHookContext context) {
                if (context.getToolInput().contains("danger")) {
                    context.reject("不允许执行");
                    return;
                }
                context.setToolInput("{\"query\":\"换货\"}");
            }

            @Override
            public void afterTool(AiHookContext context) {
                context.setToolResult(context.getToolResult() + "（已审计）");
            }

        }), Runnable::run, null, null, null, null, 1L);
        AiSessionMessagePartBuffer buffer = new AiSessionMessagePartBuffer(null);
        AtomicInteger calls = new AtomicInteger();
        ToolCallback callback = wrap(input -> {
            calls.incrementAndGet();
            return "入参：" + input;
        }, buffer, AiToolContext.builder().messageId(1L).hookChain(hookChain).build(), 5);

        // 调用：改写
        String result = callback.call("{\"query\":\"退款\"}");
        // 断言：原工具拿到改写后的入参；分块登记模型给出的原入参、Hook 改写后的结果
        assertEquals("入参：{\"query\":\"换货\"}（已审计）", result);
        AiSessionMessageDO.ToolCall toolCall = buffer.getParts().get(0).getToolCall();
        assertEquals(AiSessionMessageToolStatusEnum.SUCCESS.getStatus(), toolCall.getStatus());
        assertEquals("退款", toolCall.getInput().get("query"));
        assertEquals(result, toolCall.getOutput());

        // 调用：拒绝
        String rejected = callback.call("{\"query\":\"danger\"}");
        // 断言：不执行原工具，拒绝原因作为工具结果登记并返回给模型
        assertEquals("工具调用被 Hook 拒绝：不允许执行", rejected);
        assertEquals(1, calls.get());
        assertEquals(rejected, buffer.getParts().get(1).getToolCall().getOutput());
    }

    private static ToolCallback wrap(Function<String, String> function, AiSessionMessagePartBuffer buffer,
                                     AiToolContext context, int maxCalls) {
        ToolCallback delegate = new ToolCallback() {

            @Override
            public ToolDefinition getToolDefinition() {
                return DefaultToolDefinition.builder().name("test_tool").description("测试").inputSchema("{}").build();
            }

            @Override
            public String call(String toolInput) {
                return function.apply(toolInput);
            }

        };
        return AiToolCallbackRecorder.wrap(singletonList(delegate), buffer, context, maxCalls,
                singletonMap("test_tool", "测试工具")).get(0);
    }

}
