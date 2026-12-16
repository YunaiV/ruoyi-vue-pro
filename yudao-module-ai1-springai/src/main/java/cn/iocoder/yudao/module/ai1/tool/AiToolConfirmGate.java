package cn.iocoder.yudao.module.ai1.tool;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.ai1.dal.dataobject.session.AiSessionMessageDO;
import cn.iocoder.yudao.module.ai1.enums.session.AiSessionMessageToolConfirmStatusEnum;
import cn.iocoder.yudao.module.ai1.service.session.runtime.AiSessionMessagePartBuffer;
import cn.iocoder.yudao.module.ai1.util.AiAskQuestionUtils;
import cn.iocoder.yudao.module.ai1.util.AiSessionUtils;
import lombok.AllArgsConstructor;
import lombok.Getter;
import org.springframework.ai.chat.messages.AssistantMessage;

import java.util.List;
import java.util.concurrent.CancellationException;

/**
 * 工具调用前的用户确认：由 {@link AiToolCallbackRecorder} 在门控之后、执行原工具之前调用
 *
 * 与 ask_question 一样「暂停状态落库 + 续接」，不在执行线程里等待：
 * 1. 工具没有登记到 {@link AiToolContext#getConfirmToolNames()}：不需要确认，直接执行
 * 2. 需要确认、当前场景可以确认（用户会话）：登记「待确认」的 tool 分块，连同模型给出的原始调用保存在分块的 ask 上（confirm 为 true），
 *    并标记本轮有待处理的提问，由 InterruptAdvisor 在下一次模型请求之前结束本轮；用户允许、拒绝后，另起续接占位按原 tool call 继续，
 *    允许时续接任务先执行工具（见 {@link #approve}），拒绝时把原因作为结果
 * 3. 需要确认、当前场景没有用户可以确认（子 Agent、工作流的 Agent 节点）：不执行，把原因作为工具结果返回给模型
 * 4. 必须单独调用：同一批还有其他工具调用、或本轮已登记过提问时不登记、不执行，返回“须单独调用”的结果
 *
 * @author 芋道源码
 */
public class AiToolConfirmGate {

    /**
     * 已登记待确认的返回值：本轮随即结束，不会发给模型
     */
    static final String PENDING_RESULT = "已请求用户确认，等待用户的决定。";

    /**
     * 确认结果
     */
    @Getter
    @AllArgsConstructor
    public static class Result {

        /**
         * 已允许时的分块编号：原工具沿用该分块登记执行结果，不再新建
         */
        private final String partId;
        /**
         * 不执行时返回给模型的说明；已允许时为空
         */
        private final String rejectMessage;

    }

    /**
     * 执行前确认
     *
     * @param context   工具上下文
     * @param buffer    内容分块缓冲
     * @param name      工具名
     * @param title     展示标题，可为空
     * @param toolInput 模型给出的入参 JSON 字符串
     * @return 不需要确认时返回 null；否则返回确认结果
     */
    public static Result check(AiToolContext context, AiSessionMessagePartBuffer buffer,
                               String name, String title, String toolInput) {
        // 1.1 不需要确认
        if (!context.getConfirmToolNames().contains(name)) {
            return null;
        }
        // 1.2 续接时用户已允许的这次调用：沿用新登记的分块执行，标记为已允许
        if (context.takeApprovedToolName(name)) {
            return approve(buffer, name, title, toolInput);
        }
        // 2. 当前场景没有用户可以确认：登记失败，不执行
        if (!context.isToolConfirmEnabled()) {
            return reject(buffer, name, title, toolInput,
                    StrUtil.format("工具（{}）调用前需要用户确认，当前场景无法确认，没有执行。请不要重复调用，改为说明情况", name));
        }
        // 3.1 必须单独调用：同批还有其他调用、拿不到原始调用、或本轮已登记过提问时，不登记、不执行
        List<AssistantMessage.ToolCall> toolCalls = context.getCurrentToolCalls().get();
        AssistantMessage.ToolCall toolCall = CollUtil.getFirst(toolCalls);
        if (CollUtil.size(toolCalls) != 1 || !name.equals(toolCall.name()) || StrUtil.isBlank(toolCall.id())
                || context.isAskPending()) {
            return reject(buffer, name, title, toolInput, StrUtil.format(
                    "工具（{}）调用前需要用户确认，必须单独调用：本次与其他工具同时调用，没有执行。请先根据其他工具的结果继续；仍需要时再单独调用它", name));
        }
        // 3.2 登记「待确认」的分块并下发：原始调用随分块保存，用户确认后按它续接
        String partId = buffer.startTool(name, title, AiSessionUtils.sanitizeToolInput(toolInput), true);
        if (partId == null) {
            throw new CancellationException("生成已停止");
        }
        AiSessionMessageDO.Ask ask = new AiSessionMessageDO.Ask().setConfirm(true)
                .setToolCallId(toolCall.id()).setToolName(toolCall.name()).setArguments(toolCall.arguments())
                .setResponsesItems(AiAskQuestionUtils.buildResponsesItems(
                        context.getCompletedResponsesItems().get(), context.getCurrentOutputParts().get()));
        buffer.updateToolConfirmAsk(partId, ask);
        // 3.3 标记本轮有待处理的提问：InterruptAdvisor 在下一次模型请求之前结束本轮
        context.getAskPending().set(true);
        return new Result(null, PENDING_RESULT);
    }

    /**
     * 续接时执行用户已允许的工具：登记「待确认」后立即改为「已允许」，原工具沿用该分块登记执行结果
     */
    private static Result approve(AiSessionMessagePartBuffer buffer, String name, String title, String toolInput) {
        String partId = buffer.startTool(name, title, AiSessionUtils.sanitizeToolInput(toolInput), true);
        if (partId == null) {
            throw new CancellationException("生成已停止");
        }
        buffer.updateToolConfirm(partId, AiSessionMessageToolConfirmStatusEnum.APPROVED.getStatus());
        return new Result(partId, null);
    }

    /**
     * 不执行：登记失败的分块，把原因作为结果返回给模型
     */
    private static Result reject(AiSessionMessagePartBuffer buffer, String name, String title, String toolInput,
                                 String message) {
        String partId = buffer.startTool(name, title, AiSessionUtils.sanitizeToolInput(toolInput));
        buffer.finishTool(partId, false, null, message);
        return new Result(null, message);
    }

}
