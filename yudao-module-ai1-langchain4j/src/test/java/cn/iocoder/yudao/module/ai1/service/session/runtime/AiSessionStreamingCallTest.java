package cn.iocoder.yudao.module.ai1.service.session.runtime;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import com.google.common.collect.ImmutableList;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.StreamingChatModel;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.response.ChatResponse;
import dev.langchain4j.model.chat.response.PartialResponse;
import dev.langchain4j.model.chat.response.PartialResponseContext;
import dev.langchain4j.model.chat.response.PartialThinking;
import dev.langchain4j.model.chat.response.PartialThinkingContext;
import dev.langchain4j.model.chat.response.PartialToolCall;
import dev.langchain4j.model.chat.response.PartialToolCallContext;
import dev.langchain4j.model.chat.response.StreamingChatResponseHandler;
import dev.langchain4j.model.chat.response.StreamingHandle;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;

import java.io.IOException;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * {@link AiSessionStreamingCall} 的单元测试：增量顺序、原始响应、异常传递、停止与中断时取消上游、迟到回调
 *
 * @author 芋道源码
 */
public class AiSessionStreamingCallTest extends BaseMockitoUnitTest {

    private static final ChatRequest REQUEST = ChatRequest.builder().messages(UserMessage.from("你好")).build();

    @Mock
    private StreamingChatModel chatModel;
    @Mock
    private StreamingHandle streamingHandle;

    /**
     * 交出的增量：分块类型 + ":" + 增量
     */
    private final List<String> deltas = new CopyOnWriteArrayList<>();
    /**
     * 是否已停止：执行状态校验据此抛出
     */
    private final AtomicBoolean stopped = new AtomicBoolean();
    /**
     * 上游拿到的回调：用于模拟迟到的回调
     */
    private final AtomicReference<StreamingChatResponseHandler> handler = new AtomicReference<>();

    @Test
    public void testCall_success() {
        // mock 方法：思考、正文（带与不带上下文）按顺序到达，最后给出完整响应
        ChatResponse response = ChatResponse.builder().aiMessage(AiMessage.from("你好呀")).build();
        mockChat(h -> {
            h.onPartialThinking(new PartialThinking("想一想"), new PartialThinkingContext(streamingHandle));
            h.onPartialResponse(new PartialResponse("你好"), new PartialResponseContext(streamingHandle));
            h.onPartialResponse("呀");
            h.onCompleteResponse(response);
        });

        // 调用
        ChatResponse result = call();
        // 断言：返回上游的原始响应；增量按到达顺序交出；正常结束不取消上游
        assertSame(response, result);
        assertEquals(ImmutableList.of("reasoning:想一想", "text:你好", "text:呀"), deltas);
        verify(streamingHandle, never()).cancel();
    }

    @Test
    public void testCall_upstreamError() {
        // 调用，并断言异常：上游报 RuntimeException 时原样抛出
        IllegalArgumentException runtimeError = new IllegalArgumentException("上下文过长");
        mockChat(h -> h.onError(runtimeError));
        assertSame(runtimeError, assertThrows(IllegalArgumentException.class, this::call));
        // 调用，并断言异常：其它异常包成 IllegalStateException，原异常作为 cause
        IOException checkedError = new IOException("连接中断");
        mockChat(h -> h.onError(checkedError));
        assertSame(checkedError, assertThrows(IllegalStateException.class, this::call).getCause());
        // 调用，并断言异常：发起请求时直接抛出，原样抛出
        IllegalStateException chatError = new IllegalStateException("请求参数不合法");
        doThrow(chatError).when(chatModel).chat(any(ChatRequest.class), any(StreamingChatResponseHandler.class));
        assertSame(chatError, assertThrows(IllegalStateException.class, this::call));
    }

    @Test
    public void testCall_deltaFailed() {
        // mock 方法：交出第一段增量就失败（例如写结果流失败），上游仍继续回调
        IllegalStateException failure = new IllegalStateException("写入结果流失败");
        mockChat(h -> {
            h.onPartialResponse(new PartialResponse("第一段"), new PartialResponseContext(streamingHandle));
            h.onPartialResponse(new PartialResponse("第二段"), new PartialResponseContext(streamingHandle));
            h.onCompleteResponse(ChatResponse.builder().aiMessage(AiMessage.from("第一段第二段")).build());
        });

        // 调用，并断言异常：原异常交给等待方抛出，迟到的完整响应不覆盖
        assertSame(failure, assertThrows(IllegalStateException.class, () -> AiSessionStreamingCall.call(chatModel, REQUEST,
                this::checkActive, (partType, text) -> {
                    deltas.add(partType + ":" + text);
                    throw failure;
                })));
        // 断言：之后的增量不再交出；失败时、之后到达增量时各取消一次上游
        assertEquals(ImmutableList.of("text:第一段"), deltas);
        verify(streamingHandle, times(2)).cancel();
    }

    @Test
    public void testCall_stoppedWhileWaiting() {
        // mock 方法：收到一段增量后停止，上游迟迟不结束
        mockChat(h -> {
            h.onPartialResponse(new PartialResponse("第一段"), new PartialResponseContext(streamingHandle));
            stopped.set(true);
        });
        doThrow(new IllegalStateException("连接已关闭")).doNothing().when(streamingHandle).cancel();

        // 调用，并断言异常：等待期间校验到停止，按停止抛出；取消失败不覆盖停止原因
        CancellationException ex = assertThrows(CancellationException.class, this::call);
        // 断言
        assertEquals("生成已停止", ex.getMessage());
        verify(streamingHandle).cancel();

        // 调用：迟到的增量、完整响应、错误
        handler.get().onPartialResponse(new PartialResponse("迟到"), new PartialResponseContext(streamingHandle));
        handler.get().onCompleteResponse(ChatResponse.builder().aiMessage(AiMessage.from("第一段迟到")).build());
        handler.get().onError(new IllegalStateException("迟到的错误"));
        // 断言：迟到的增量不再交出，并再次取消上游
        assertEquals(ImmutableList.of("text:第一段"), deltas);
        verify(streamingHandle, times(2)).cancel();
    }

    @Test
    public void testCall_stoppedBeforeHandle() {
        // mock 方法：还没收到任何带上下文的增量就停止，拿不到流式句柄
        mockChat(h -> stopped.set(true));

        // 调用，并断言异常
        assertThrows(CancellationException.class, this::call);
        // 断言：没有句柄，无从取消
        verify(streamingHandle, never()).cancel();

        // 调用：迟到的带上下文的增量，这时才拿到句柄
        handler.get().onPartialResponse(new PartialResponse("迟到"), new PartialResponseContext(streamingHandle));
        // 断言：不交出，用刚拿到的句柄补做取消
        assertTrue(deltas.isEmpty());
        verify(streamingHandle).cancel();
    }

    @Test
    public void testCall_activeCheckerFailedInDelta() {
        // mock 方法：增量到达时已停止，交出前的执行状态校验抛出
        CancellationException stop = new CancellationException("生成已停止");
        mockChat(h -> {
            stopped.set(true);
            h.onPartialResponse(new PartialResponse("第一段"), new PartialResponseContext(streamingHandle));
        });

        // 调用，并断言异常：校验抛出的异常由等待方原样抛出
        assertSame(stop, assertThrows(CancellationException.class, () -> AiSessionStreamingCall.call(chatModel, REQUEST,
                () -> {
                    if (stopped.get()) {
                        throw stop;
                    }
                }, (partType, text) -> deltas.add(partType + ":" + text))));
        // 断言：这段增量不交出；校验失败时取消一次上游，收尾时上游已结束不再重复取消
        assertTrue(deltas.isEmpty());
        verify(streamingHandle).cancel();
    }

    @Test
    public void testCall_lateDeltaAfterTerminal() {
        // mock 方法：完整响应之后，同一线程紧跟着又来了正文、思考的增量（等待方还没收尾）
        ChatResponse response = ChatResponse.builder().aiMessage(AiMessage.from("第一段")).build();
        mockChat(h -> {
            h.onPartialResponse(new PartialResponse("第一段"), new PartialResponseContext(streamingHandle));
            h.onCompleteResponse(response);
            h.onPartialResponse(new PartialResponse("迟到"), new PartialResponseContext(streamingHandle));
            h.onPartialThinking(new PartialThinking("迟到思考"), new PartialThinkingContext(streamingHandle));
        });

        // 调用
        ChatResponse result = call();
        // 断言：返回完整响应；终态之后的增量不交出，各取消一次上游
        assertSame(response, result);
        assertEquals(ImmutableList.of("text:第一段"), deltas);
        verify(streamingHandle, times(2)).cancel();

        // mock 方法：错误之后，同一线程紧跟着又来了增量
        IllegalStateException error = new IllegalStateException("上游中断");
        mockChat(h -> {
            h.onError(error);
            h.onPartialResponse(new PartialResponse("迟到"), new PartialResponseContext(streamingHandle));
        });
        // 调用，并断言异常
        assertSame(error, assertThrows(IllegalStateException.class, this::call));
        // 断言：错误之后的增量同样不交出
        assertEquals(ImmutableList.of("text:第一段"), deltas);
        verify(streamingHandle, times(3)).cancel();
    }

    @Test
    public void testCall_interrupted() {
        // mock 方法：收到一段增量后，等待线程被中断（停止生成）
        mockChat(h -> {
            h.onPartialThinking(new PartialThinking("想一想"), new PartialThinkingContext(streamingHandle));
            Thread.currentThread().interrupt();
        });

        try {
            // 调用，并断言异常
            assertThrows(CancellationException.class, this::call);
            // 断言：保留中断标志，取消上游
            assertTrue(Thread.currentThread().isInterrupted());
            verify(streamingHandle).cancel();
        } finally {
            Thread.interrupted();
        }
    }

    @Test
    public void testCall_toolCallOnlyCancelled() {
        // mock 方法：模型只输出工具调用，期间停止
        mockChat(h -> {
            h.onPartialToolCall(PartialToolCall.builder().index(0).id("call_1").name("send_notice").partialArguments("{")
                    .build(), new PartialToolCallContext(streamingHandle));
            stopped.set(true);
        });

        // 调用，并断言异常
        assertThrows(CancellationException.class, this::call);
        // 断言：工具调用的增量不交出，但记下的句柄能取消上游
        assertTrue(deltas.isEmpty());
        verify(streamingHandle).cancel();

        // 调用：迟到的工具调用增量
        handler.get().onPartialToolCall(PartialToolCall.builder().index(0).id("call_1").name("send_notice")
                .partialArguments("}").build(), new PartialToolCallContext(streamingHandle));
        // 断言：再次取消上游
        verify(streamingHandle, times(2)).cancel();
    }

    @Test
    public void testCall_closeWaitsForInFlightDelta() throws Exception {
        // mock 方法：上游在自己的线程回调，第一段增量交出时阻塞，期间停止
        CountDownLatch entered = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            mockChat(h -> executor.execute(() ->
                    h.onPartialResponse(new PartialResponse("第一段"), new PartialResponseContext(streamingHandle))));

            // 调用：等待方在另一个线程；第一段增量交出中途停止
            Future<?> waiting = executor.submit(() -> AiSessionStreamingCall.call(chatModel, REQUEST, this::checkActive,
                    (partType, text) -> {
                        entered.countDown();
                        awaitQuietly(release);
                        deltas.add(partType + ":" + text);
                    }));
            assertTrue(entered.await(5, TimeUnit.SECONDS));
            stopped.set(true);
            // 断言：停止后先取消上游，不等在途的增量；在途的增量没交完之前，等待方不返回
            verify(streamingHandle, timeout(5000)).cancel();
            assertThrows(TimeoutException.class, () -> waiting.get(300, TimeUnit.MILLISECONDS));

            // 调用：交完这段增量
            release.countDown();
            // 断言：等待方随后按停止结束；这段增量完整交出，之后的增量不再交出
            ExecutionException ex = assertThrows(ExecutionException.class, () -> waiting.get(5, TimeUnit.SECONDS));
            assertInstanceOf(CancellationException.class, ex.getCause());
            handler.get().onPartialResponse(new PartialResponse("第二段"), new PartialResponseContext(streamingHandle));
            assertEquals(ImmutableList.of("text:第一段"), deltas);
        } finally {
            release.countDown();
            executor.shutdownNow();
        }
    }

    // ========== 测试数据 ==========

    /**
     * 上游的流式调用：记下回调，在调用线程中按给定的顺序回调
     */
    private void mockChat(Consumer<StreamingChatResponseHandler> callbacks) {
        doAnswer(invocation -> {
            StreamingChatResponseHandler h = invocation.getArgument(1);
            handler.set(h);
            callbacks.accept(h);
            return null;
        }).when(chatModel).chat(any(ChatRequest.class), any(StreamingChatResponseHandler.class));
    }

    private ChatResponse call() {
        return AiSessionStreamingCall.call(chatModel, REQUEST, this::checkActive,
                (partType, text) -> deltas.add(partType + ":" + text));
    }

    private void checkActive() {
        if (stopped.get()) {
            throw new CancellationException("生成已停止");
        }
    }

    private static void awaitQuietly(CountDownLatch latch) {
        try {
            latch.await(5, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

}
