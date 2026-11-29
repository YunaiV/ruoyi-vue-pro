package cn.iocoder.yudao.module.ai1.tool;

import cn.iocoder.yudao.module.ai1.dal.dataobject.session.AiSessionMessageDO;
import cn.iocoder.yudao.module.ai1.enums.session.AiSessionMessageToolStatusEnum;
import cn.iocoder.yudao.module.ai1.service.session.runtime.AiSessionMessagePartBuffer;
import org.junit.jupiter.api.Test;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.DefaultToolDefinition;
import org.springframework.ai.tool.definition.ToolDefinition;

import java.util.List;
import java.util.concurrent.CancellationException;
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

        // 调用，并断言：异常继续抛出，登记失败
        assertThrows(IllegalStateException.class, () -> callback.call("{}"));
        AiSessionMessageDO.ToolCall toolCall = buffer.getParts().get(0).getToolCall();
        assertEquals(AiSessionMessageToolStatusEnum.FAIL.getStatus(), toolCall.getStatus());
        assertEquals("连接超时", toolCall.getError());
    }

    @Test
    public void testCall_overLimit() {
        // 准备参数：每条回复最多 1 次
        AiSessionMessagePartBuffer buffer = new AiSessionMessagePartBuffer(null);
        ToolCallback callback = wrap(input -> "结果", buffer, AiToolContext.builder().build(), 1);

        // 调用：第二次超出上限
        callback.call("{}");
        String result = callback.call("{}");
        // 断言：不执行原工具，提示模型直接回答，并登记失败
        assertTrue(result.contains("已达上限"));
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

        // 调用，并断言：不执行原工具
        assertThrows(CancellationException.class, () -> callback.call("{}"));
        assertTrue(buffer.getParts().isEmpty());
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
