package cn.iocoder.yudao.module.ai1.service.session.runtime;

import cn.iocoder.yudao.module.ai1.enums.session.AiSessionMessagePartTypeEnum;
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
import lombok.extern.slf4j.Slf4j;

import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BiConsumer;

/**
 * 会话的单轮流式模型调用：发起一次流式请求，正文、思考的增量按到达顺序交给调用方，阻塞等待本轮的完整响应
 *
 * 1. 每段增量交出之前、等待期间（每 {@link #WAIT_INTERVAL_MS} 毫秒）各校验一次执行状态；校验不通过（停止）或等待线程被中断时结束等待
 * 2. 上游给出终态（完整响应、错误）或结束等待时先关闭，之后到达的增量直接丢弃，并取消上游的流；
 *    停止、中断时先关闭、取消上游，再等正在交出的增量交完才返回，取消不受在途写入（如写结果流）阻塞，也从不持锁取消
 * 3. 交出增量失败（含执行状态校验不通过）时结束本轮，由等待方抛出原异常；上游报错时 RuntimeException 原样抛出，其它包成 IllegalStateException
 * 4. 返回上游给出的原始完整响应，不做加工：用量、元数据由调用方按轮采集
 *
 * 每次调用新建一个实例，同时作为上游的回调，不能复用
 *
 * @author 芋道源码
 */
@Slf4j
final class AiSessionStreamingCall implements StreamingChatResponseHandler {

    /**
     * 等待模型流式响应时，校验执行状态的间隔，单位：毫秒
     */
    private static final long WAIT_INTERVAL_MS = 100;

    /**
     * 执行状态校验：已停止时抛出异常
     */
    private final Runnable activeChecker;
    /**
     * 增量的接收方：分块类型（text、reasoning）、增量
     */
    private final BiConsumer<String, String> deltaConsumer;
    private final CompletableFuture<ChatResponse> future = new CompletableFuture<>();
    /**
     * 上游的流式句柄：随第一个带上下文的增量到达；拿到之前结束的，由之后到达的增量补做取消
     */
    private final AtomicReference<StreamingHandle> streamingHandle = new AtomicReference<>();
    /**
     * 交出增量时持有的锁：结束等待时借它等在途的增量交完。不用 this，本对象会交给上游
     */
    private final Object deltaLock = new Object();
    /**
     * 是否已关闭：之后到达的增量不再交出。关闭不需要持锁，交出增量时持锁复查，保证关闭之后不再写入
     */
    private volatile boolean closed;

    private AiSessionStreamingCall(Runnable activeChecker, BiConsumer<String, String> deltaConsumer) {
        this.activeChecker = activeChecker;
        this.deltaConsumer = deltaConsumer;
    }

    /**
     * 调用一次流式模型并等待结束
     *
     * @param chatModel     流式模型
     * @param request       请求
     * @param activeChecker 执行状态校验：已停止时抛出异常，结束本轮
     * @param deltaConsumer 增量的接收方：分块类型、增量；在上游的回调线程中按到达顺序调用
     * @return 本轮的原始完整响应
     */
    static ChatResponse call(StreamingChatModel chatModel, ChatRequest request, Runnable activeChecker,
                             BiConsumer<String, String> deltaConsumer) {
        return new AiSessionStreamingCall(activeChecker, deltaConsumer).execute(chatModel, request);
    }

    private ChatResponse execute(StreamingChatModel chatModel, ChatRequest request) {
        try {
            chatModel.chat(request, this);
            while (true) {
                try {
                    return future.get(WAIT_INTERVAL_MS, TimeUnit.MILLISECONDS);
                } catch (TimeoutException e) {
                    activeChecker.run();
                }
            }
        } catch (CancellationException e) {
            // JDK 25 起，get 不再原样抛出 completeExceptionally 传入的 CancellationException，而是新建一个、以原异常为 cause
            if (e.getCause() instanceof CancellationException) {
                throw (CancellationException) e.getCause();
            }
            throw e;
        } catch (ExecutionException e) {
            if (e.getCause() instanceof RuntimeException) {
                throw (RuntimeException) e.getCause();
            }
            throw new IllegalStateException(e.getCause());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new CancellationException("生成已停止");
        } finally {
            close();
        }
    }

    @Override
    public void onPartialResponse(String partialResponse) {
        appendDelta(AiSessionMessagePartTypeEnum.TEXT.getType(), partialResponse);
    }

    @Override
    public void onPartialResponse(PartialResponse partialResponse, PartialResponseContext context) {
        setStreamingHandle(context != null ? context.streamingHandle() : null);
        appendDelta(AiSessionMessagePartTypeEnum.TEXT.getType(), partialResponse.text());
    }

    @Override
    public void onPartialThinking(PartialThinking partialThinking) {
        appendDelta(AiSessionMessagePartTypeEnum.REASONING.getType(), partialThinking.text());
    }

    @Override
    public void onPartialThinking(PartialThinking partialThinking, PartialThinkingContext context) {
        setStreamingHandle(context != null ? context.streamingHandle() : null);
        appendDelta(AiSessionMessagePartTypeEnum.REASONING.getType(), partialThinking.text());
    }

    @Override
    public void onPartialToolCall(PartialToolCall partialToolCall, PartialToolCallContext context) {
        // 工具调用的增量不交出（以完整响应为准），只记下流式句柄：模型只输出工具调用时，结束之后也能取消上游
        setStreamingHandle(context != null ? context.streamingHandle() : null);
        if (closed) {
            cancelStream();
        }
    }

    @Override
    public void onCompleteResponse(ChatResponse completeResponse) {
        // 先关闭再完成：同步紧跟的迟到增量，在等待方收尾之前也不再交出
        closed = true;
        future.complete(completeResponse);
    }

    @Override
    public void onError(Throwable error) {
        closed = true;
        future.completeExceptionally(error);
    }

    /**
     * 交出一段增量：已关闭时丢弃并取消上游；交出失败时关闭，原异常交给等待方。取消都在锁外
     */
    private void appendDelta(String partType, String text) {
        synchronized (deltaLock) {
            if (!closed) {
                try {
                    activeChecker.run();
                    deltaConsumer.accept(partType, text);
                    return;
                } catch (RuntimeException e) {
                    closed = true;
                    future.completeExceptionally(e);
                }
            }
        }
        cancelStream();
    }

    /**
     * 结束等待：先关闭，上游还没结束（停止、等待被中断）时取消上游的流，再等在途的增量交完
     */
    private void close() {
        closed = true;
        if (!future.isDone()) {
            cancelStream();
        }
        synchronized (deltaLock) {
            // 只为等在途的增量交完：关闭之后才进来的增量持锁复查到已关闭，不会写入
        }
    }

    private void setStreamingHandle(StreamingHandle handle) {
        if (handle != null) {
            streamingHandle.compareAndSet(null, handle);
        }
    }

    /**
     * 取消上游的流式响应：还没拿到句柄时跳过；取消失败只记日志，不覆盖原有的结束原因
     */
    private void cancelStream() {
        StreamingHandle handle = streamingHandle.get();
        if (handle == null) {
            return;
        }
        try {
            handle.cancel();
        } catch (RuntimeException e) {
            log.warn("[cancelStream][取消模型流式响应异常]", e);
        }
    }

}
