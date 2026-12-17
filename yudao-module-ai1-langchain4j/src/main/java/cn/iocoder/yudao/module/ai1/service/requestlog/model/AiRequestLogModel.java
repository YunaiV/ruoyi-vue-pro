package cn.iocoder.yudao.module.ai1.service.requestlog.model;

import cn.iocoder.yudao.module.ai1.framework.ai.core.model.DelegatingStreamingChatModel;
import cn.iocoder.yudao.module.ai1.service.requestlog.AiRequestLogService;
import cn.iocoder.yudao.module.ai1.service.requestlog.dto.AiRequestLogCreateReqDTO;
import dev.langchain4j.model.chat.StreamingChatModel;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.response.ChatResponse;
import dev.langchain4j.model.chat.response.CompleteToolCall;
import dev.langchain4j.model.chat.response.PartialResponse;
import dev.langchain4j.model.chat.response.PartialResponseContext;
import dev.langchain4j.model.chat.response.PartialThinking;
import dev.langchain4j.model.chat.response.PartialThinkingContext;
import dev.langchain4j.model.chat.response.PartialToolCall;
import dev.langchain4j.model.chat.response.PartialToolCallContext;
import dev.langchain4j.model.chat.response.StreamingChatResponseHandler;
import lombok.extern.slf4j.Slf4j;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * 采集请求日志的模型包装：包在本次业务请求使用的 LangChain4j {@link StreamingChatModel} 外面，在每一次模型调用的完整响应上采集用量与响应元数据
 *
 * 1. 每调用一次 {@link #chat(ChatRequest, StreamingChatResponseHandler)} 算一轮，轮次键由
 *    {@link AiRequestLogService#setCreateReqDTO(AiRequestLogCreateReqDTO, ChatResponse, String)} 整体替换该轮的用量，多轮之间累加
 * 2. 轮次按调用次数分配，不按厂商的响应编号推断；轮次开始即登记，没有响应或没有返回用量的轮次，缓存读取保持未知
 * 3. 流式回调在 HTTP 客户端线程执行，与调用方通过创建快照的对象锁同步；调用方结束后、读取用量与写入请求日志前调用 {@link #close()}，
 *    之后迟到的响应不再写入
 * 4. 只观察、不改写请求与响应，不影响工具调用、错误与取消；采集失败不影响生成；默认请求参数、供应商、能力取被包装的模型
 *
 * 有状态：每次业务请求创建一个实例，不能注册为共享的单例
 *
 * @author 芋道源码
 */
@Slf4j
public class AiRequestLogModel extends DelegatingStreamingChatModel implements AutoCloseable {

    /**
     * 轮次键前缀
     */
    private static final String ROUND_KEY_PREFIX = "round:";

    private final AiRequestLogService requestLogService;
    /**
     * 请求日志的创建快照，同时作为采集与收尾的同步锁
     */
    private final AiRequestLogCreateReqDTO createReqDTO;

    /**
     * 已开始的模型调用轮数
     */
    private final AtomicInteger roundCount = new AtomicInteger();
    /**
     * 是否已关闭：关闭后迟到的响应不再写入
     */
    private boolean closed;

    /**
     * @param delegate 实际调用的模型
     */
    public AiRequestLogModel(StreamingChatModel delegate, AiRequestLogService requestLogService,
                             AiRequestLogCreateReqDTO createReqDTO) {
        super(delegate);
        this.requestLogService = requestLogService;
        this.createReqDTO = createReqDTO;
    }

    @Override
    public void chat(ChatRequest request, StreamingChatResponseHandler handler) {
        // 轮次开始即登记
        String roundKey = ROUND_KEY_PREFIX + roundCount.incrementAndGet();
        collect(null, roundKey);
        delegate.chat(request, new StreamingChatResponseHandler() {

            @Override
            public void onPartialResponse(String partialResponse) {
                handler.onPartialResponse(partialResponse);
            }

            @Override
            public void onPartialResponse(PartialResponse partialResponse, PartialResponseContext context) {
                handler.onPartialResponse(partialResponse, context);
            }

            @Override
            public void onPartialThinking(PartialThinking partialThinking) {
                handler.onPartialThinking(partialThinking);
            }

            @Override
            public void onPartialThinking(PartialThinking partialThinking, PartialThinkingContext context) {
                handler.onPartialThinking(partialThinking, context);
            }

            @Override
            public void onPartialToolCall(PartialToolCall partialToolCall) {
                handler.onPartialToolCall(partialToolCall);
            }

            @Override
            public void onPartialToolCall(PartialToolCall partialToolCall, PartialToolCallContext context) {
                handler.onPartialToolCall(partialToolCall, context);
            }

            @Override
            public void onCompleteToolCall(CompleteToolCall completeToolCall) {
                handler.onCompleteToolCall(completeToolCall);
            }

            @Override
            public void onCompleteResponse(ChatResponse completeResponse) {
                collect(completeResponse, roundKey);
                handler.onCompleteResponse(completeResponse);
            }

            @Override
            public void onError(Throwable error) {
                handler.onError(error);
            }

        });
    }

    /**
     * 采集一轮的用量与响应元数据；采集失败只记日志，不影响生成
     *
     * @param response 完整响应；轮次开始时为 null
     * @param roundKey 轮次键
     */
    private void collect(ChatResponse response, String roundKey) {
        try {
            synchronized (createReqDTO) {
                if (closed) {
                    return;
                }
                requestLogService.setCreateReqDTO(createReqDTO, response, roundKey);
            }
        } catch (RuntimeException e) {
            log.warn("[collect][请求({}) 采集用量失败]", createReqDTO.getRequestId(), e);
        }
    }

    @Override
    public void close() {
        synchronized (createReqDTO) {
            closed = true;
        }
    }

}
