package cn.iocoder.yudao.module.ai1.tool;

import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.ai.model.tool.ToolExecutionResult;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * {@link AiToolCallCaptureManager} 的单元测试：后台子 Agent 的通知排在这批工具结果之后，不改写工具结果；待回答的提问不读取通知
 *
 * @author 芋道源码
 */
public class AiToolCallCaptureManagerTest {

    private final UserMessage question = new UserMessage("调研 A 与 B");
    private final AssistantMessage toolCallMessage = AssistantMessage.builder().content("")
            .toolCalls(ImmutableList.of(new AssistantMessage.ToolCall("call_1", "function", "call_agent", "{}"))).build();
    private final ToolResponseMessage toolResponse = ToolResponseMessage.builder()
            .responses(ImmutableList.of(new ToolResponseMessage.ToolResponse("call_1", "call_agent", "已在后台启动"))).build();

    @Test
    public void testExecuteToolCalls_appendNotice() {
        UserMessage notice = new UserMessage("<task-notification>结果</task-notification>");
        AiToolContext.NoticeSource noticeSource = mock(AiToolContext.NoticeSource.class);
        when(noticeSource.poll()).thenReturn(notice);
        AiToolCallCaptureManager manager = new AiToolCallCaptureManager(mockDelegate(),
                AiToolContext.builder().noticeSource(noticeSource).build());

        ToolExecutionResult result = manager.executeToolCalls(null, null);

        // 原 tool call 与同编号的工具结果相邻、原样保留，通知排在其后
        List<Message> history = result.conversationHistory();
        assertEquals(ImmutableList.of(question, toolCallMessage, toolResponse, notice), history);
        assertFalse(result.returnDirect());
    }

    @Test
    public void testExecuteToolCalls_noNotice() {
        // 没有通知、未开启子 Agent：原结果不变
        AiToolContext.NoticeSource noticeSource = mock(AiToolContext.NoticeSource.class);
        ToolExecutionResult delegateResult = mockDelegate().executeToolCalls(null, null);
        assertSame(delegateResult, new AiToolCallCaptureManager(mockDelegate(delegateResult),
                AiToolContext.builder().noticeSource(noticeSource).build()).executeToolCalls(null, null));
        verify(noticeSource).poll();
        assertSame(delegateResult, new AiToolCallCaptureManager(mockDelegate(delegateResult),
                AiToolContext.builder().build()).executeToolCalls(null, null));
    }

    @Test
    public void testExecuteToolCalls_askPending() {
        // 已登记待回答的提问：不读取通知，结果保留到回答后的续接，接在原工具结果之后
        AiToolContext.NoticeSource noticeSource = mock(AiToolContext.NoticeSource.class);
        AiToolContext context = AiToolContext.builder().noticeSource(noticeSource).build();
        context.getAskPending().set(true);
        ToolExecutionResult delegateResult = mockDelegate().executeToolCalls(null, null);

        assertSame(delegateResult, new AiToolCallCaptureManager(mockDelegate(delegateResult), context)
                .executeToolCalls(null, null));
        verify(noticeSource, never()).poll();
    }

    private ToolCallingManager mockDelegate() {
        return mockDelegate(ToolExecutionResult.builder()
                .conversationHistory(ImmutableList.of(question, toolCallMessage, toolResponse)).build());
    }

    private static ToolCallingManager mockDelegate(ToolExecutionResult result) {
        ToolCallingManager delegate = mock(ToolCallingManager.class);
        when(delegate.executeToolCalls(any(), any())).thenReturn(result);
        return delegate;
    }

}
