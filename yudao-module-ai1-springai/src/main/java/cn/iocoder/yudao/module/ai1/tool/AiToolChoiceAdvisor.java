package cn.iocoder.yudao.module.ai1.tool;

import cn.iocoder.yudao.module.ai1.util.AiChatUtils;
import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.api.CallAdvisor;
import org.springframework.ai.chat.client.advisor.api.CallAdvisorChain;
import org.springframework.ai.chat.client.advisor.api.StreamAdvisor;
import org.springframework.ai.chat.client.advisor.api.StreamAdvisorChain;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.core.Ordered;
import reactor.core.publisher.Flux;

/**
 * 工具选择策略的 Advisor：每次模型请求之前，按 Agent 的配置设置 tool_choice
 *
 * 1. 顺序为 {@link #ORDER}，位于 ToolCallingAdvisor 之内，工具循环的每一轮模型请求都会经过一次
 * 2. 策略由 {@link AiToolContext#getToolChoiceStrategy()} 给出：配置为「必须使用 / 指定工具」且已达最大迭代轮数时，
 *    改为「不使用」，让模型基于已有结果收尾
 * 3. 各平台的发送规则见 {@link AiChatUtils#applyToolChoice}；不需要设置时请求原样传递
 *
 * @author 芋道源码
 */
public class AiToolChoiceAdvisor implements CallAdvisor, StreamAdvisor {

    /**
     * 顺序：在 ToolCallingAdvisor 之内、请求日志的采集 Advisor 之前
     */
    public static final int ORDER = Ordered.LOWEST_PRECEDENCE - 2;

    /**
     * 本次回复的工具上下文
     */
    private final AiToolContext context;

    public AiToolChoiceAdvisor(AiToolContext context) {
        this.context = context;
    }

    @Override
    public ChatClientResponse adviseCall(ChatClientRequest chatClientRequest, CallAdvisorChain callAdvisorChain) {
        return callAdvisorChain.nextCall(apply(chatClientRequest));
    }

    @Override
    public Flux<ChatClientResponse> adviseStream(ChatClientRequest chatClientRequest, StreamAdvisorChain streamAdvisorChain) {
        return streamAdvisorChain.nextStream(apply(chatClientRequest));
    }

    /**
     * 按工具选择策略改写请求的模型参数；不需要改写时返回原请求
     */
    private ChatClientRequest apply(ChatClientRequest request) {
        ChatOptions options = request.prompt().getOptions();
        ChatOptions applied = AiChatUtils.applyToolChoice(options, context.getToolChoiceStrategy(), context.getToolChoiceName());
        if (applied == options) {
            return request;
        }
        return request.mutate().prompt(request.prompt().mutate().chatOptions(applied).build()).build();
    }

    @Override
    public String getName() {
        return "AiToolChoiceAdvisor";
    }

    @Override
    public int getOrder() {
        return ORDER;
    }

}
