package cn.iocoder.yudao.module.ai1.tool;

import lombok.RequiredArgsConstructor;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallDecisions;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.ai.model.tool.ToolExecutionResult;
import org.springframework.ai.tool.definition.ToolDefinition;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 记录原始工具调用的 {@link ToolCallingManager}：执行一批工具之前，把模型响应中的调用（编号、名称、入参）记到 {@link AiToolContext}
 *
 * Spring AI 的 ToolContext 不带调用历史，工具回调拿不到模型给出的调用编号；ask_question 需要它在回答后按原 tool call 续接。
 * 通过 ToolCallingAdvisor 的 toolCallingManager 接入，执行逻辑全部委托给原 manager
 *
 * @author 芋道源码
 */
@RequiredArgsConstructor
public class AiToolCallCaptureManager implements ToolCallingManager {

    /**
     * 默认的 manager：与 ChatClient 自动注册的工具循环一致
     */
    public static final ToolCallingManager DEFAULT_DELEGATE = ToolCallingManager.builder().build();

    /**
     * 实际执行工具的 manager
     */
    private final ToolCallingManager delegate;
    /**
     * 本次回复的工具上下文，原始调用记在 {@link AiToolContext#getCurrentToolCalls()}
     */
    private final AiToolContext context;

    @Override
    public List<ToolDefinition> resolveToolDefinitions(ToolCallingChatOptions chatOptions) {
        return delegate.resolveToolDefinitions(chatOptions);
    }

    @Override
    public ToolExecutionResult executeToolCalls(Prompt prompt, ChatResponse chatResponse) {
        // 1. 执行前记录这批原始调用，供 ask_question 读取
        capture(chatResponse);
        try {
            // 2. 执行全部委托给原 manager；之后追加后台子 Agent 的通知
            return appendNotice(delegate.executeToolCalls(prompt, chatResponse));
        } finally {
            // 3. 执行结束后清除，避免下一批误用
            context.getCurrentToolCalls().set(Collections.emptyList());
        }
    }

    @Override
    public ToolExecutionResult executeToolCalls(Prompt prompt, ChatResponse chatResponse, ToolCallDecisions decisions) {
        // 1. 执行前记录这批原始调用，供 ask_question 读取
        capture(chatResponse);
        try {
            // 2. 执行全部委托给原 manager；之后追加后台子 Agent 的通知
            return appendNotice(delegate.executeToolCalls(prompt, chatResponse, decisions));
        } finally {
            // 3. 执行结束后清除，避免下一批误用
            context.getCurrentToolCalls().set(Collections.emptyList());
        }
    }

    /**
     * 追加后台子 Agent 的通知：排在这批工具结果之后，作为下一次模型请求的输入，不改写任何工具结果
     *
     * 直接返回、已登记待回答提问时不读取：本轮即将结束，通知保留到之后的轮次
     */
    // TODO @AI：方法内注释？
    private ToolExecutionResult appendNotice(ToolExecutionResult result) {
        if (context.getNoticeSource() == null || result.returnDirect() || context.isAskPending()) {
            return result;
        }
        Message notice = context.getNoticeSource().poll();
        if (notice == null) {
            return result;
        }
        List<Message> history = new ArrayList<>(result.conversationHistory());
        history.add(notice);
        return ToolExecutionResult.builder().conversationHistory(history).returnDirect(false).build();
    }

    /**
     * 记录这批工具调用：与 DefaultToolCallingManager 一致，取第一个带工具调用的结果
     */
    private void capture(ChatResponse chatResponse) {
        // 1. 取第一个带工具调用的结果，复制一份，不受后续改动影响
        List<AssistantMessage.ToolCall> toolCalls = Collections.emptyList();
        if (chatResponse != null && chatResponse.getResults() != null) {
            for (Generation generation : chatResponse.getResults()) {
                if (generation != null && generation.getOutput() != null && generation.getOutput().hasToolCalls()) {
                    toolCalls = List.copyOf(generation.getOutput().getToolCalls());
                    break;
                }
            }
        }
        // 2. 记到工具上下文；没有工具调用时记为空列表
        context.getCurrentToolCalls().set(toolCalls);
    }

}
