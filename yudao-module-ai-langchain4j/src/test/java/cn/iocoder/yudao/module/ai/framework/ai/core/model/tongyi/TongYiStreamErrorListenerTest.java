package cn.iocoder.yudao.module.ai.framework.ai.core.model.tongyi;

import cn.iocoder.yudao.module.ai.enums.model.AiPlatformEnum;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.openai.OpenAiCompatibleStreamingChatModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.openai.OpenAiResponsesStubServer;
import cn.iocoder.yudao.module.ai.util.AiChatUtils;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.exception.HttpException;
import dev.langchain4j.http.client.sse.ServerSentEvent;
import dev.langchain4j.http.client.sse.ServerSentEventContext;
import dev.langchain4j.http.client.sse.ServerSentEventListener;
import dev.langchain4j.http.client.sse.ServerSentEventParsingHandle;
import dev.langchain4j.model.chat.StreamingChatModel;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.response.ChatResponse;
import dev.langchain4j.model.chat.response.StreamingChatResponseHandler;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link TongYiStreamErrorListener} 的单元测试类：LangChain4j 的 OpenAI 兼容客户端请求本机桩，核对 HTTP 200 流内错误帧的回调
 *
 * @author 芋道源码
 */
public class TongYiStreamErrorListenerTest {

    /**
     * 等待结果的超时时间，单位：秒
     */
    private static final long TIMEOUT_SECONDS = 10;

    /**
     * 文本片段的数据帧
     */
    private static final String CHUNK_TEXT = "data: {\"id\":\"c1\",\"object\":\"chat.completion.chunk\",\"created\":1,\"model\":\"qwen-plus\","
            + "\"choices\":[{\"index\":0,\"delta\":{\"role\":\"assistant\",\"content\":\"半\"},\"finish_reason\":null}]}\n\n";
    /**
     * 结束片段的数据帧
     */
    private static final String CHUNK_FINISH = "data: {\"id\":\"c1\",\"object\":\"chat.completion.chunk\",\"created\":1,\"model\":\"qwen-plus\","
            + "\"choices\":[{\"index\":0,\"delta\":{},\"finish_reason\":\"stop\"}]}\n\ndata: [DONE]\n\n";
    /**
     * 错误信息嵌套在 error 中的响应
     */
    private static final String NESTED_ERROR = "{\"error\":{\"code\":\"context_length_exceeded\","
            + "\"message\":\"Range of input length should be [1, 129024]\",\"type\":\"invalid_request_error\"}}";
    /**
     * 错误信息平铺在顶层的响应
     */
    private static final String FLAT_ERROR = "{\"code\":\"context_length_exceeded\","
            + "\"message\":\"Range of input length should be [1, 129024]\",\"request_id\":\"req-1\"}";

    @Test
    public void testChat_contextLengthExceeded() throws Exception {
        // 准备参数：已输出部分正文后的 error 对象、event: error 的 DashScope 原生错误帧
        try (OpenAiResponsesStubServer server = OpenAiResponsesStubServer.start(
                CHUNK_TEXT + "data: " + NESTED_ERROR + "\n\ndata: [DONE]\n\n",
                "event: error\ndata: " + FLAT_ERROR + "\n\n")) {
            StreamingChatModel model = buildChatModel(server);

            // 调用，并断言：已输出的正文照常回调
            RecordingHandler nested = chat(model);
            assertContextLengthExceeded(nested, NESTED_ERROR);
            assertEquals(Collections.singletonList("半"), nested.texts);
            // 调用，并断言
            assertContextLengthExceeded(chat(model), FLAT_ERROR);
        }
    }

    @Test
    public void testChat_otherFramesUnchanged() throws Exception {
        // 准备参数：限流错误帧、正常输出
        try (OpenAiResponsesStubServer server = OpenAiResponsesStubServer.start(
                "data: {\"error\":{\"code\":\"rate_limit_exceeded\",\"message\":\"Requests rate limit exceeded\"}}\n\ndata: [DONE]\n\n",
                CHUNK_TEXT + CHUNK_FINISH)) {
            StreamingChatModel model = buildChatModel(server);

            // 调用，并断言：限流仍由 LangChain4j 回调失败，不识别为超窗
            ExecutionException exception = assertThrows(ExecutionException.class, chat(model)::await);
            assertFalse(AiChatUtils.isContextLengthExceeded(AiPlatformEnum.ALIBABA, exception.getCause()));
            // 调用，并断言：正常输出照常结束
            assertEquals("半", chat(model).await().aiMessage().text());
        }
    }

    @Test
    public void testOnEvent_cancelAfterContextLengthExceeded() {
        // 准备参数：带解析句柄的上下文
        RecordingListener delegate = new RecordingListener();
        TongYiStreamErrorListener listener = new TongYiStreamErrorListener(delegate);
        RecordingHandle handle = new RecordingHandle();
        ServerSentEventContext context = new ServerSentEventContext(handle);

        // 调用，并断言：普通帧原样转发，不取消
        listener.onEvent(new ServerSentEvent(null, "{\"choices\":[]}"), context);
        assertEquals(1, delegate.events.get());
        assertEquals(0, handle.cancels.get());

        // 调用，并断言：超窗帧只报一次错，随后取消解析
        listener.onEvent(new ServerSentEvent(null, NESTED_ERROR), context);
        assertEquals(1, delegate.errors.size());
        assertEquals(1, handle.cancels.get());
        assertEquals(1, delegate.events.get());

        // 调用，并断言：取消后的后续帧、失败与关闭不再转发，不重复报错
        listener.onEvent(new ServerSentEvent("error", FLAT_ERROR), context);
        listener.onError(new IllegalStateException("closed"));
        listener.onClose();
        assertEquals(1, delegate.errors.size());
        assertEquals(1, handle.cancels.get());
        assertEquals(1, delegate.events.get());
        assertEquals(0, delegate.closes.get());
    }

    /**
     * 断言：以带原错误帧的 HttpException 失败，业务识别为超窗；只通知一次，不再回调结束
     */
    private static void assertContextLengthExceeded(RecordingHandler handler, String data) throws Exception {
        ExecutionException exception = assertThrows(ExecutionException.class, handler::await);
        HttpException error = assertInstanceOf(HttpException.class, exception.getCause());
        assertEquals(data, error.getMessage());
        assertTrue(AiChatUtils.isContextLengthExceeded(AiPlatformEnum.ALIBABA, error));
        TimeUnit.MILLISECONDS.sleep(200);
        assertEquals(1, handler.errors.size());
        assertEquals(0, handler.completes.get());
    }

    private static StreamingChatModel buildChatModel(OpenAiResponsesStubServer server) {
        return OpenAiCompatibleStreamingChatModel.buildChatModel(server.url("/compatible-mode/v1"), "fake-key",
                Collections.<String, String>emptyMap(), Collections.<String, String>emptyMap(), true, "qwen-plus",
                TongYiStreamErrorListener::new);
    }

    private static RecordingHandler chat(StreamingChatModel model) {
        RecordingHandler handler = new RecordingHandler();
        model.chat(ChatRequest.builder().messages(UserMessage.from("你好")).build(), handler);
        return handler;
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
        public void onEvent(ServerSentEvent event, ServerSentEventContext context) {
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
     * 记录取消次数的解析句柄
     */
    private static class RecordingHandle implements ServerSentEventParsingHandle {

        /**
         * 取消次数
         */
        private final AtomicInteger cancels = new AtomicInteger();

        @Override
        public void cancel() {
            cancels.incrementAndGet();
        }

        @Override
        public boolean isCancelled() {
            return cancels.get() > 0;
        }

    }

    /**
     * 记录回调的处理器
     */
    private static class RecordingHandler implements StreamingChatResponseHandler {

        /**
         * 收到的文本片段
         */
        private final List<String> texts = new CopyOnWriteArrayList<>();
        /**
         * 收到的异常
         */
        private final List<Throwable> errors = new CopyOnWriteArrayList<>();
        /**
         * 完成回调的次数
         */
        private final AtomicInteger completes = new AtomicInteger();
        /**
         * 最终结果
         */
        private final CompletableFuture<ChatResponse> future = new CompletableFuture<>();

        @Override
        public void onPartialResponse(String partialResponse) {
            texts.add(partialResponse);
        }

        @Override
        public void onCompleteResponse(ChatResponse completeResponse) {
            completes.incrementAndGet();
            future.complete(completeResponse);
        }

        @Override
        public void onError(Throwable error) {
            errors.add(error);
            future.completeExceptionally(error);
        }

        private ChatResponse await() throws Exception {
            return future.get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
        }

    }

}
