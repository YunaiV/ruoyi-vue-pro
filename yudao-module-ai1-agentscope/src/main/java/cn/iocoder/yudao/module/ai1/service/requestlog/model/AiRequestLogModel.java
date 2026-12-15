package cn.iocoder.yudao.module.ai1.service.requestlog.model;

import cn.iocoder.yudao.module.ai1.service.requestlog.AiRequestLogService;
import cn.iocoder.yudao.module.ai1.service.requestlog.dto.AiRequestLogCreateReqDTO;
import io.agentscope.core.message.Msg;
import io.agentscope.core.model.ChatResponse;
import io.agentscope.core.model.GenerateOptions;
import io.agentscope.core.model.Model;
import io.agentscope.core.model.ToolSchema;
import io.agentscope.core.tool.search.ToolSearchMode;
import lombok.extern.slf4j.Slf4j;
import reactor.core.publisher.Flux;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

/**
 * 采集请求日志的模型包装：包在本次业务请求使用的 AgentScope {@link Model} 外面，在每一次模型调用的原生响应上采集用量与响应元数据
 *
 * 1. ReActAgent 的工具循环里，每一轮推理都会调用一次 {@link #stream(List, List, GenerateOptions)}，这里拿到的是模型扩展返回的原生 chunk
 * 2. 同一轮的流式 chunk 归到同一个轮次键，由 {@link AiRequestLogService#setCreateReqDTO(AiRequestLogCreateReqDTO, ChatResponse, String)}
 *    整体替换该轮的用量，多轮之间累加
 * 3. 轮次按调用次数分配，不按厂商的响应编号推断；轮次开始即登记，没有响应或没有返回用量的轮次，缓存读取保持未知
 * 4. 流式回调可能在 Reactor 线程执行，与调用方通过创建快照的对象锁同步；调用方结束后、读取用量与写入请求日志前调用 {@link #close()}，
 *    之后迟到的响应不再写入
 * 5. 只观察、不改写请求与响应，不影响工具调用、错误与取消；采集失败不影响生成。
 *    {@link #chunkListener} 在采集之后、交给下游之前调用，它抛出的异常会终止本轮模型调用（用于停止生成）
 *
 * 有状态：每次业务请求创建一个实例，不能注册为共享的单例
 *
 * @author 芋道源码
 */
@Slf4j
public class AiRequestLogModel implements Model, AutoCloseable {

    /**
     * 轮次键前缀
     */
    private static final String ROUND_KEY_PREFIX = "round:";

    /**
     * 实际调用的模型
     */
    private final Model delegate;
    private final AiRequestLogService requestLogService;
    /**
     * 请求日志的创建快照，同时作为采集与收尾的同步锁
     */
    private final AiRequestLogCreateReqDTO createReqDTO;
    /**
     * 每个原生 chunk 的监听：按到达顺序调用，可为空
     */
    private final Consumer<ChatResponse> chunkListener;

    /**
     * 已开始的模型调用轮数
     */
    private final AtomicInteger roundCount = new AtomicInteger();
    /**
     * 是否已关闭：读写都在 {@link #createReqDTO} 的锁内
     */
    private boolean closed;

    public AiRequestLogModel(Model delegate, AiRequestLogService requestLogService, AiRequestLogCreateReqDTO createReqDTO) {
        this(delegate, requestLogService, createReqDTO, null);
    }

    public AiRequestLogModel(Model delegate, AiRequestLogService requestLogService, AiRequestLogCreateReqDTO createReqDTO,
                             Consumer<ChatResponse> chunkListener) {
        this.delegate = delegate;
        this.requestLogService = requestLogService;
        this.createReqDTO = createReqDTO;
        this.chunkListener = chunkListener;
    }

    @Override
    public Flux<ChatResponse> stream(List<Msg> messages, List<ToolSchema> tools, GenerateOptions options) {
        // 订阅时登记轮次（每一轮模型调用一次）；创建流时的同步异常原样抛出
        return Flux.defer(() -> {
            String roundKey = startRound();
            return delegate.stream(messages, tools, options).doOnNext(response -> {
                collect(response, roundKey);
                if (chunkListener != null) {
                    chunkListener.accept(response);
                }
            });
        });
    }

    /**
     * 已开始的模型调用轮数
     *
     * @return 轮数
     */
    public int getRoundCount() {
        return roundCount.get();
    }

    @Override
    public String getModelName() {
        return delegate.getModelName();
    }

    @Override
    public boolean observesProviderAttempts() {
        return delegate.observesProviderAttempts();
    }

    @Override
    public ToolSearchMode getToolSearchMode() {
        return delegate.getToolSearchMode();
    }

    @Override
    public boolean supportsNativeStructuredOutput() {
        return delegate.supportsNativeStructuredOutput();
    }

    @Override
    public boolean supportsNativeStructuredOutputWithTools() {
        return delegate.supportsNativeStructuredOutputWithTools();
    }

    @Override
    public boolean supportsToolChoiceSpecific() {
        return delegate.supportsToolChoiceSpecific();
    }

    @Override
    public int getContextWindowSize() {
        return delegate.getContextWindowSize();
    }

    // ========== 采集 ==========

    /**
     * 关闭采集：调用方结束（成功、失败、取消）后、读取用量与写入请求日志前调用
     *
     * 关闭后，上游仍在返回的响应不再写入；与采集同锁，关闭前写入的用量对调用方可见
     */
    @Override
    public void close() {
        synchronized (createReqDTO) {
            closed = true;
        }
    }

    /**
     * 开始一轮模型调用：先登记轮次，使最终没有用量的轮次也能让缓存读取保持未知
     */
    private String startRound() {
        String roundKey = ROUND_KEY_PREFIX + roundCount.incrementAndGet();
        collect(null, roundKey);
        return roundKey;
    }

    /**
     * 把一次模型响应的用量采集到请求日志；已关闭时忽略，采集失败只记录日志
     */
    private void collect(ChatResponse response, String roundKey) {
        synchronized (createReqDTO) {
            if (closed) {
                return;
            }
            try {
                requestLogService.setCreateReqDTO(createReqDTO, response, roundKey);
            } catch (Exception ex) {
                log.warn("[collect][requestId({}) 采集请求日志失败]", createReqDTO.getRequestId(), ex);
            }
        }
    }

}
