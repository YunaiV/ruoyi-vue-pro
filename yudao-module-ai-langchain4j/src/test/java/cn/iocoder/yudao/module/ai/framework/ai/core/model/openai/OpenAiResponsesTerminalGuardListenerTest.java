package cn.iocoder.yudao.module.ai.framework.ai.core.model.openai;

import cn.iocoder.yudao.module.ai.util.AiChatUtils;
import com.google.common.collect.ImmutableList;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.http.client.sse.ServerSentEvent;
import dev.langchain4j.http.client.sse.ServerSentEventContext;
import dev.langchain4j.http.client.sse.ServerSentEventListener;
import dev.langchain4j.http.client.sse.ServerSentEventParsingHandle;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.openai.OpenAiChatRequestParameters;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link OpenAiResponsesTerminalGuardListener} 的单元测试类：流在终态之前关闭时补一次失败通知，其余情况原样转发
 *
 * @author 芋道源码
 */
public class OpenAiResponsesTerminalGuardListenerTest {

    /**
     * 等待结果的超时时间
     */
    private static final Duration TIMEOUT = Duration.ofSeconds(10);

    @Test
    public void testOnClose_withoutTerminal() {
        // 准备参数：只收到增量事件
        RecordingListener delegate = new RecordingListener();
        OpenAiResponsesTerminalGuardListener listener = new OpenAiResponsesTerminalGuardListener(delegate);

        // 调用
        listener.onEvent(new ServerSentEvent("response.output_text.delta", "{\"type\":\"response.output_text.delta\"}"),
                new ServerSentEventContext(new TestHandle(false)));
        listener.onClose();
        listener.onClose();
        // 断言：补一次失败通知，关闭原样转发
        assertEquals(1, delegate.events.get());
        assertEquals(1, delegate.errors.size());
        assertInstanceOf(IllegalStateException.class, delegate.errors.get(0));
        assertEquals(2, delegate.closes.get());
    }

    @Test
    public void testOnClose_afterTerminal() {
        // 调用：按 data 的 type 识别终态（event 名缺省）
        RecordingListener completed = new RecordingListener();
        OpenAiResponsesTerminalGuardListener completedListener = new OpenAiResponsesTerminalGuardListener(completed);
        completedListener.onEvent(new ServerSentEvent(null, "{\"type\":\"response.completed\",\"response\":{}}"),
                new ServerSentEventContext(new TestHandle(false)));
        completedListener.onClose();
        RecordingListener failed = new RecordingListener();
        OpenAiResponsesTerminalGuardListener failedListener = new OpenAiResponsesTerminalGuardListener(failed);
        failedListener.onEvent(new ServerSentEvent("response.error", "{\"type\":\"response.error\",\"error\":{}}"));
        failedListener.onClose();
        // 断言：已到终态，关闭时不再通知
        assertTrue(completed.errors.isEmpty());
        assertTrue(failed.errors.isEmpty());
        assertEquals(1, completed.closes.get());
        assertEquals(1, failed.closes.get());
    }

    @Test
    public void testOnClose_terminalNameOnly() {
        // 调用：event 名是终态，但 data 为空、与 type 不符、或是截断的 JSON（LangChain4j 解析时抛出）
        List<RecordingListener> delegates = ImmutableList.of(new RecordingListener(), new RecordingListener(),
                new ThrowingListener());
        List<String> dataList = ImmutableList.of("", "{\"type\":\"response.output_text.delta\"}",
                "{\"type\":\"response.completed\",\"response\":{");
        for (int i = 0; i < delegates.size(); i++) {
            OpenAiResponsesTerminalGuardListener listener = new OpenAiResponsesTerminalGuardListener(delegates.get(i));
            ServerSentEvent event = new ServerSentEvent("response.completed", dataList.get(i));
            try {
                listener.onEvent(event, new ServerSentEventContext(new TestHandle(false)));
            } catch (IllegalStateException ignored) {
                // 与 SSE 解析器一致：监听器的异常被忽略
            }
            listener.onClose();
        }
        // 断言：都不算终态，关闭时各补一次失败通知
        for (RecordingListener delegate : delegates) {
            assertEquals(1, delegate.errors.size());
            assertTrue(delegate.errors.get(0).getMessage().contains("结束事件"));
        }
    }

    @Test
    public void testOnEvent_error() {
        // 调用：顶层 error 事件（LangChain4j 不处理），之后关闭
        RecordingListener flat = new RecordingListener();
        OpenAiResponsesTerminalGuardListener flatListener = new OpenAiResponsesTerminalGuardListener(flat);
        flatListener.onEvent(new ServerSentEvent("error", "{\"type\":\"error\",\"message\":\"限流\"}"),
                new ServerSentEventContext(new TestHandle(false)));
        flatListener.onClose();
        RecordingListener nested = new RecordingListener();
        OpenAiResponsesTerminalGuardListener nestedListener = new OpenAiResponsesTerminalGuardListener(nested);
        nestedListener.onEvent(new ServerSentEvent(null, "{\"type\":\"error\",\"error\":{\"message\":\"过载\"}}"),
                new ServerSentEventContext(new TestHandle(false)));
        nestedListener.onClose();
        // 调用：已取消时不通知
        RecordingListener cancelled = new RecordingListener();
        OpenAiResponsesTerminalGuardListener cancelledListener = new OpenAiResponsesTerminalGuardListener(cancelled);
        cancelledListener.onEvent(new ServerSentEvent(null, "{\"type\":\"error\"}"),
                new ServerSentEventContext(new TestHandle(true)));
        cancelledListener.onClose();
        // 断言：只失败一次，带上错误信息
        assertEquals(1, flat.errors.size());
        assertTrue(flat.errors.get(0).getMessage().contains("限流"));
        assertEquals(1, nested.errors.size());
        assertTrue(nested.errors.get(0).getMessage().contains("过载"));
        assertTrue(cancelled.errors.isEmpty());
    }

    @Test
    public void testOnError_notRepeated() {
        // 调用：HTTP 层已回调失败，之后关闭、再次失败
        RecordingListener delegate = new RecordingListener();
        OpenAiResponsesTerminalGuardListener listener = new OpenAiResponsesTerminalGuardListener(delegate);
        listener.onError(new RuntimeException("io"));
        listener.onClose();
        listener.onError(new RuntimeException("again"));
        // 断言：只通知一次
        assertEquals(1, delegate.errors.size());
        assertEquals("io", delegate.errors.get(0).getMessage());
    }

    @Test
    public void testOnClose_cancelled() {
        // 调用：调用方已取消（停止生成），流随之关闭
        RecordingListener delegate = new RecordingListener();
        OpenAiResponsesTerminalGuardListener listener = new OpenAiResponsesTerminalGuardListener(delegate);
        listener.onEvent(new ServerSentEvent("response.output_text.delta", "{}"),
                new ServerSentEventContext(new TestHandle(true)));
        listener.onClose();
        // 断言：不补失败通知
        assertTrue(delegate.errors.isEmpty());
        assertEquals(1, delegate.closes.get());
    }

    @Test
    public void testChat_truncatedStream() throws Exception {
        // 准备参数：中转截断，只返回 reasoning 与正文增量，没有 response.completed
        String completed = OpenAiResponsesSseFixture.response("resp_1", "gpt-5").reasoning("rs_1", "enc-1", "想")
                .text("msg_1", "半句").completed(1, 0, 1, 0);
        String truncated = completed.substring(0, completed.lastIndexOf("event: response.completed"));
        try (OpenAiResponsesStubServer server = OpenAiResponsesStubServer.start(truncated)) {
            OpenAiResponsesDelegateStreamingChatModel model = new OpenAiResponsesDelegateStreamingChatModel(
                    extraBody -> OpenAiResponsesDelegateStreamingChatModel.buildClient(server.url("/v1"), "fake-key",
                            null, "gpt-5-mini", extraBody, TIMEOUT), false);
            OpenAiResponsesDelegateStreamingChatModelTest.RecordingHandler handler =
                    new OpenAiResponsesDelegateStreamingChatModelTest.RecordingHandler();

            // 调用：有界等待
            model.chat(ChatRequest.builder().messages(UserMessage.from("你好"))
                    .parameters(OpenAiChatRequestParameters.builder().modelName("gpt-5").build()).build(), handler);
            ExecutionException exception = assertThrows(ExecutionException.class, handler::await);
            // 断言：增量照常回调；流关闭时明确失败，且只通知一次
            assertEquals(ImmutableList.of("半句"), handler.texts);
            assertTrue(exception.getCause().getMessage().contains("结束事件"), exception.getCause().getMessage());
            TimeUnit.MILLISECONDS.sleep(200);
            assertEquals(1, handler.errors.size());

            // 调用：同步调用同样以异常结束，不会一直等待
            CompletableFuture<Throwable> call = CompletableFuture.supplyAsync(() -> {
                try {
                    AiChatUtils.call(model, ImmutableList.of(UserMessage.from("你好")),
                            OpenAiChatRequestParameters.builder().modelName("gpt-5").build());
                    return null;
                } catch (Throwable ex) {
                    return ex;
                }
            });
            assertNotNull(call.get(TIMEOUT.getSeconds(), TimeUnit.SECONDS));
        }
    }

    /**
     * 记录回调的监听器
     */
    private static class RecordingListener implements ServerSentEventListener {

        /**
         * 收到的事件数量
         */
        private final AtomicInteger events = new AtomicInteger();
        /**
         * 收到的关闭次数
         */
        private final AtomicInteger closes = new AtomicInteger();
        /**
         * 收到的异常
         */
        private final List<Throwable> errors = new CopyOnWriteArrayList<>();

        @Override
        public void onEvent(ServerSentEvent event) {
            events.incrementAndGet();
        }

        @Override
        public void onError(Throwable error) {
            errors.add(error);
        }

        @Override
        public void onClose() {
            closes.incrementAndGet();
        }

    }

    /**
     * 处理事件时抛出的监听器：模拟 LangChain4j 解析截断的 JSON 失败
     */
    private static class ThrowingListener extends RecordingListener {

        @Override
        public void onEvent(ServerSentEvent event, ServerSentEventContext context) {
            throw new IllegalStateException("截断的 JSON");
        }

    }

    /**
     * 固定是否已取消的解析句柄
     */
    private static class TestHandle implements ServerSentEventParsingHandle {

        /**
         * 是否已取消
         */
        private final boolean cancelled;

        TestHandle(boolean cancelled) {
            this.cancelled = cancelled;
        }

        @Override
        public void cancel() {
        }

        @Override
        public boolean isCancelled() {
            return cancelled;
        }

    }

}
