package cn.iocoder.yudao.module.ai1.tool;

import cn.iocoder.yudao.module.ai1.dal.dataobject.session.AiSessionMessageDO;
import cn.iocoder.yudao.module.ai1.util.AiAskQuestionUtils;
import com.google.common.collect.ImmutableList;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.messages.part.MessagePart;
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
    /**
     * 是否走 OpenAI 官方 Responses 路由：只有该路由记录模型输出分块与执行完的工具批次（供 ask_question 保存、续接回放），
     * 其它平台不记录，避免额外的内存与落库开销
     */
    private final boolean responsesRoute;

    public AiToolCallCaptureManager(ToolCallingManager delegate, AiToolContext context) {
        this(delegate, context, false);
    }

    public AiToolCallCaptureManager(ToolCallingManager delegate, AiToolContext context, boolean responsesRoute) {
        this.delegate = delegate;
        this.context = context;
        this.responsesRoute = responsesRoute;
    }

    @Override
    public List<ToolDefinition> resolveToolDefinitions(ToolCallingChatOptions chatOptions) {
        return delegate.resolveToolDefinitions(chatOptions);
    }

    @Override
    public ToolExecutionResult executeToolCalls(Prompt prompt, ChatResponse chatResponse) {
        // 1. 执行前记录这批原始调用，供 ask_question 读取
        capture(chatResponse);
        try {
            // 2. 执行全部委托给原 manager；记录执行完的这批输出项与工具结果，之后追加后台子 Agent 的通知
            ToolExecutionResult result = delegate.executeToolCalls(prompt, chatResponse);
            recordCompleted(result);
            return appendNotice(result);
        } finally {
            // 3. 执行结束后清除，避免下一批误用
            clear();
        }
    }

    @Override
    public ToolExecutionResult executeToolCalls(Prompt prompt, ChatResponse chatResponse, ToolCallDecisions decisions) {
        // 1. 执行前记录这批原始调用，供 ask_question 读取
        capture(chatResponse);
        try {
            // 2. 执行全部委托给原 manager；记录执行完的这批输出项与工具结果，之后追加后台子 Agent 的通知
            ToolExecutionResult result = delegate.executeToolCalls(prompt, chatResponse, decisions);
            recordCompleted(result);
            return appendNotice(result);
        } finally {
            // 3. 执行结束后清除，避免下一批误用
            clear();
        }
    }

    /**
     * 追加后台子 Agent 的通知：排在这批工具结果之后，作为下一次模型请求的输入，不改写任何工具结果
     *
     * 直接返回、已登记待回答提问时不读取：本轮即将结束，通知保留到之后的轮次
     */
    private ToolExecutionResult appendNotice(ToolExecutionResult result) {
        // 1. 没有通知来源、直接返回、待回答提问时，本批不追加
        if (context.getNoticeSource() == null || result.returnDirect() || context.isAskPending()) {
            return result;
        }
        // 2. 取一条待处理的通知；没有时原样返回
        Message notice = context.getNoticeSource().poll();
        if (notice == null) {
            return result;
        }
        // 3. 追加到工具结果之后，作为下一次模型请求的输入
        List<Message> history = new ArrayList<>(result.conversationHistory());
        history.add(notice);
        return ToolExecutionResult.builder().conversationHistory(history).returnDirect(false).build();
    }

    /**
     * 记录这批工具调用：与 DefaultToolCallingManager 一致，取第一个带工具调用的结果
     *
     * OpenAI Responses 路由时同时记录该结果的全部输出分块（SDK 聚合后的完整分块，按原顺序）：reasoning 加密内容此时已经在里面，
     * ask_question 据此保存续接时需要回放的输出项
     */
    private void capture(ChatResponse chatResponse) {
        // 0. 工具循环进入新的一轮：是否超出最大迭代轮数由 AiToolCallbackRecorder 判定
        context.getIteration().incrementAndGet();
        // 1. 取第一个带工具调用的结果，复制一份，不受后续改动影响
        List<AssistantMessage.ToolCall> toolCalls = Collections.emptyList();
        List<MessagePart> outputParts = Collections.emptyList();
        if (chatResponse != null && chatResponse.getResults() != null) {
            for (Generation generation : chatResponse.getResults()) {
                if (generation != null && generation.getOutput() != null && generation.getOutput().hasToolCalls()) {
                    toolCalls = ImmutableList.copyOf(generation.getOutput().getToolCalls());
                    outputParts = responsesRoute ? ImmutableList.copyOf(generation.getOutput().getParts()) : Collections.emptyList();
                    break;
                }
            }
        }
        // 2. 记到工具上下文；没有工具调用时记为空列表
        context.getCurrentToolCalls().set(toolCalls);
        context.getCurrentOutputParts().set(outputParts);
    }

    /**
     * 记录执行完的这批工具：模型输出项（reasoning、正文、工具调用）与工具结果按原顺序追加到 {@link AiToolContext#getCompletedResponsesItems()}，
     * 之后发起 ask_question 时一并保存，回答后续接按原顺序回放
     *
     * 直接返回、已登记待回答提问（即提问所在的这批）时不记录：本轮即将结束，提问这批由 ask_question 自己保存
     */
    private void recordCompleted(ToolExecutionResult result) {
        if (!responsesRoute || result == null || result.returnDirect() || context.isAskPending()) {
            return;
        }
        ToolResponseMessage toolResponseMessage = null;
        for (Message message : result.conversationHistory()) {
            if (message instanceof ToolResponseMessage) {
                toolResponseMessage = (ToolResponseMessage) message;
            }
        }
        List<AiSessionMessageDO.ResponsesItem> batch = AiAskQuestionUtils.buildResponsesBatchItems(
                context.getCurrentOutputParts().get(), toolResponseMessage);
        if (batch.isEmpty()) {
            return;
        }
        List<AiSessionMessageDO.ResponsesItem> items = new ArrayList<>(context.getCompletedResponsesItems().get());
        items.addAll(batch);
        context.getCompletedResponsesItems().set(items);
    }

    /**
     * 清除这批工具调用的记录
     */
    private void clear() {
        context.getCurrentToolCalls().set(Collections.emptyList());
        context.getCurrentOutputParts().set(Collections.emptyList());
    }

}
