package cn.iocoder.yudao.module.ai1.tool;

import cn.iocoder.yudao.module.ai1.dal.dataobject.session.AiSessionMessageDO;
import cn.iocoder.yudao.module.ai1.enums.session.AiSessionMessageToolStatusEnum;
import cn.iocoder.yudao.module.ai1.service.session.runtime.AiSessionMessagePartBuffer;
import org.junit.jupiter.api.Test;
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
