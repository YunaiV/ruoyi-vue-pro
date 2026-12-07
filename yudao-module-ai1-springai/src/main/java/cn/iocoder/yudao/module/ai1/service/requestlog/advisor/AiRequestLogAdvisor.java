package cn.iocoder.yudao.module.ai1.service.requestlog.advisor;

import cn.iocoder.yudao.module.ai1.service.requestlog.AiRequestLogService;
import cn.iocoder.yudao.module.ai1.service.requestlog.dto.AiRequestLogCreateReqDTO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.api.CallAdvisor;
import org.springframework.ai.chat.client.advisor.api.CallAdvisorChain;
import org.springframework.ai.chat.client.advisor.api.StreamAdvisor;
import org.springframework.ai.chat.client.advisor.api.StreamAdvisorChain;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.StreamingChatModel;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.core.Ordered;
import reactor.core.publisher.Flux;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * 请求日志的采集 Advisor：按「每一次模型调用」为一轮，采集用量与响应元数据到同一个请求日志的创建快照
 *
 * 不在 ChatClient 外层采集的原因：Spring AI 2.x 的 ToolCallingAdvisor 会把后续轮次的响应改写为各轮累计用量（原生用量为 null），
 * 流式末轮没有用量时还会补发累计用量；外层采集会重复计数，并丢失缓存读取
 *
 * 1. ChatClient（同步、流式）：顺序为 {@link #ORDER}，位于 ToolCallingAdvisor 之内、ChatModelCallAdvisor / ChatModelStreamAdvisor
 *    （{@link Ordered#LOWEST_PRECEDENCE}）之前，工具调用的每一轮模型调用都会经过一次，看到的是模型返回的原生响应
 * 2. 直接调用 ChatModel：使用 {@link #call(ChatModel, Prompt)}、{@link #stream(StreamingChatModel, Prompt)}，每次调用为一轮
 * 3. 轮次按调用次数分配，不按厂商的响应编号推断；轮次开始即登记，没有响应或没有返回用量的轮次，缓存读取保持未知
 * 4. 流式回调可能在 Reactor 线程执行，与调用方通过创建快照的对象锁同步；调用方结束后、读取用量与写入请求日志前调用 {@link #close()}，
 *    之后迟到的响应不再写入
 * 5. 只观察、不改写请求与响应，不影响工具调用、错误与取消；采集失败不影响生成
 *
 * 有状态：每次业务请求创建一个实例，不能注册为共享的单例
 *
 * @author 芋道源码
 */
@Slf4j
public class AiRequestLogAdvisor implements CallAdvisor, StreamAdvisor, AutoCloseable {

    /**
     * 顺序：紧挨 ChatModelCallAdvisor / ChatModelStreamAdvisor 之前
     */
    public static final int ORDER = Ordered.LOWEST_PRECEDENCE - 1;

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
     * 是否已关闭：读写都在 {@link #createReqDTO} 的锁内
     */
    private boolean closed;

    public AiRequestLogAdvisor(AiRequestLogService requestLogService, AiRequestLogCreateReqDTO createReqDTO) {
        this.requestLogService = requestLogService;
        this.createReqDTO = createReqDTO;
    }

    // ========== ChatClient ==========

    @Override
    public ChatClientResponse adviseCall(ChatClientRequest chatClientRequest, CallAdvisorChain callAdvisorChain) {
        String roundKey = startRound();
        ChatClientResponse response = callAdvisorChain.nextCall(chatClientRequest);
        if (response != null && response.chatResponse() != null) {
            collect(response.chatResponse(), roundKey);
        }
        return response;
    }

    @Override
    public Flux<ChatClientResponse> adviseStream(ChatClientRequest chatClientRequest, StreamAdvisorChain streamAdvisorChain) {
        // 订阅时调用（每一轮模型调用一次）
        String roundKey = startRound();
        return streamAdvisorChain.nextStream(chatClientRequest).doOnNext(response -> {
            if (response.chatResponse() != null) {
                collect(response.chatResponse(), roundKey);
            }
        });
    }

    // ========== 直接调用 ChatModel ==========

    /**
     * 同步调用模型一次，并采集响应；模型的异常原样抛出
     */
    public ChatResponse call(ChatModel chatModel, Prompt prompt) {
        String roundKey = startRound();
        ChatResponse response = chatModel.call(prompt);
        collect(response, roundKey);
        return response;
    }

    /**
     * 流式调用模型一次：每个 chunk 先采集、再交给下游；创建流时的同步异常原样抛出
     */
    public Flux<ChatResponse> stream(StreamingChatModel chatModel, Prompt prompt) {
        String roundKey = startRound();
        return chatModel.stream(prompt).doOnNext(response -> collect(response, roundKey));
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

    @Override
    public String getName() {
        return "AiRequestLogAdvisor";
    }

    @Override
    public int getOrder() {
        return ORDER;
    }

}
