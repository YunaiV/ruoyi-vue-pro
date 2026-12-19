package cn.iocoder.yudao.module.ai1.service.session.runtime;

import cn.iocoder.yudao.module.ai1.tool.AiToolContext;
import cn.iocoder.yudao.module.ai1.util.AiChatUtils;
import io.agentscope.core.agent.Agent;
import io.agentscope.core.agent.RuntimeContext;
import io.agentscope.core.event.AgentEvent;
import io.agentscope.core.event.RequestStopEvent;
import io.agentscope.core.message.Msg;
import io.agentscope.core.middleware.ActingInput;
import io.agentscope.core.middleware.MiddlewareBase;
import io.agentscope.core.middleware.ReasoningInput;
import io.agentscope.core.model.GenerateOptions;
import reactor.core.publisher.Flux;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Function;

/**
 * 会话回复的 AgentScope 中间件：把平台的回合规则接入 HarnessAgent（内部的 ReActAgent 循环）的工具执行阶段与模型请求阶段
 *
 * 1. 工具抛出未处理的异常：{@link cn.iocoder.yudao.module.ai1.tool.AiToolCallbackRecorder} 把它记到
 *    {@link AiToolContext#getFatalError()}，本批工具结束后以该异常终止本轮，整条回复按失败收尾，不再请求模型
 * 2. ask_question 已登记提问：本批工具结束后请求停止，本轮按成功收尾，等用户回答后续接
 * 3. 这批工具的原始调用：执行前记到 {@link AiToolContext#getCurrentToolCalls()}，执行后清空
 * 4. 后台子 Agent 的通知：每批工具执行之后读取一次，读到的通知接在这批工具结果之后，之后每次模型请求都带上
 * 5. 最大迭代轮数、工具选择策略：每批工具执行之前轮数加一；每次模型请求之前按 Agent 的配置设置 tool_choice
 *
 * 有状态：每次回复创建一个实例
 *
 * @author 芋道源码
 */
public class AiSessionAgentMiddleware implements MiddlewareBase {

    /**
     * 请求停止的原因：ask_question 已登记提问
     */
    static final String STOP_REASON_ASK = "ask_question";

    private final AiToolContext toolContext;

    /**
     * 已读取的通知，按读取顺序排列
     */
    private final List<Notice> notices = new ArrayList<>();

    public AiSessionAgentMiddleware(AiToolContext toolContext) {
        this.toolContext = toolContext;
    }

    @Override
    public Flux<AgentEvent> onActing(Agent agent, RuntimeContext ctx, ActingInput input,
                                     Function<ActingInput, Flux<AgentEvent>> next) {
        return Flux.defer(() -> {
            // 0. 登记这批工具的原始调用：ask_question、子 Agent 工具据此判断同批还有哪些调用
            toolContext.getCurrentToolCalls().set(input.toolCalls() != null ? input.toolCalls() : Collections.emptyList());
            // 工具循环进入新的一轮：是否超出最大迭代轮数由 AiToolCallbackRecorder 判定
            toolContext.getIteration().incrementAndGet();
            return next.apply(input);
        }).concatWith(Flux.defer(() -> {
            toolContext.getCurrentToolCalls().set(Collections.emptyList());
            // 1. 工具抛出未处理的异常：终止本轮
            Throwable fatalError = toolContext.getFatalError().get();
            if (fatalError != null) {
                return Flux.error(fatalError);
            }
            // 2. 已向用户提问：请求停止，已完成的工具结果由 ReActAgent 保留
            if (toolContext.isAskPending()) {
                return Flux.just(new RequestStopEvent(STOP_REASON_ASK));
            }
            // 3. 读取后台子 Agent 的通知：位置在下一次模型请求时确定
            if (toolContext.getNoticeSource() != null) {
                Msg notice = toolContext.getNoticeSource().poll();
                if (notice != null) {
                    synchronized (notices) {
                        notices.add(new Notice(notice));
                    }
                }
            }
            return Flux.empty();
        }));
    }

    @Override
    public Flux<AgentEvent> onReasoning(Agent agent, RuntimeContext ctx, ReasoningInput input,
                                        Function<ReasoningInput, Flux<AgentEvent>> next) {
        // 1. 工具选择策略：按 Agent 的配置设置 tool_choice，作用于本条回复的每次模型请求；
        // 配置为「必须使用 / 指定工具」且已达最大迭代轮数时，toolContext 给出的是「不使用」，让模型基于已有结果收尾
        GenerateOptions options = AiChatUtils.applyToolChoice(input.options(), input.tools(),
                toolContext.getToolChoiceStrategy(), toolContext.getToolChoiceName());
        // 2. 后台子 Agent 的通知
        List<Msg> messages;
        synchronized (notices) {
            if (notices.isEmpty()) {
                return next.apply(options == input.options() ? input
                        : new ReasoningInput(input.messages(), input.tools(), options));
            }
            // 通知不在 ReActAgent 自己的上下文里：按读取时的位置插回，之后的消息顺延
            messages = new ArrayList<>(input.messages());
            int inserted = 0;
            for (Notice notice : notices) {
                if (notice.index < 0) {
                    notice.index = input.messages().size();
                }
                messages.add(Math.min(notice.index + inserted, messages.size()), notice.message);
                inserted++;
            }
        }
        return next.apply(new ReasoningInput(messages, input.tools(), options));
    }

    /**
     * 一条通知及其在 ReActAgent 上下文里的位置
     */
    private static final class Notice {

        private final Msg message;
        /**
         * 读取之后第一次模型请求时，ReActAgent 上下文的消息数；尚未确定时为 -1
         */
        private int index = -1;

        private Notice(Msg message) {
            this.message = message;
        }

    }

}
