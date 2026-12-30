package cn.iocoder.yudao.module.ai.tool;

import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.ai.hook.AiAgentHookChain;
import cn.iocoder.yudao.module.ai.service.session.runtime.AiSessionMessagePartBuffer;
import cn.iocoder.yudao.module.ai.util.AiCommonUtils;
import cn.iocoder.yudao.module.ai.util.AiSessionUtils;
import lombok.extern.slf4j.Slf4j;
import org.springaicommunity.agent.tools.ToolCallListener;
import org.springaicommunity.agent.tools.ToolCallListeners;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.ai.tool.execution.ToolExecutionException;
import org.springframework.ai.tool.metadata.ToolMetadata;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CancellationException;

/**
 * 工具调用记录器：包装本次回复的每个 {@link ToolCallback}，把调用过程登记为 tool 分块
 *
 * 运行时只经它包装一次，是工具执行的唯一入口：
 * 1. 前置门控：缓冲已冻结（已停止）时不执行；每条回复的工具调用总次数超出上限时，登记失败并提示模型基于已有信息回答，不执行原工具
 * 2. 通过门控后，交给 {@link ToolCallListeners} 包装的原工具执行：beforeCall 再次检查冻结并登记开始，afterCall 登记成功
 *    （连同工具交给记录器的结构化数据），onError 登记失败，afterCompletion 只做不会抛出的清理
 * 3. 原工具异常时原样抛出；失败登记自身出错时挂到原异常的 suppressed 上，不覆盖原异常
 *
 * @author 芋道源码
 */
@Slf4j
public class AiToolCallbackRecorder implements ToolCallback {

    /**
     * 统计每条回复工具调用总次数的键
     */
    static final String TOTAL_CALL_COUNT_KEY = "*";
    /**
     * 用户已允许的调用被 Hook 改写入参时的说明：执行的入参必须与用户允许的一致
     */
    static final String APPROVED_INPUT_CHANGED_MESSAGE = "工具（{}）的入参在用户允许之后被改写，与用户允许的不一致，没有执行";

    /**
     * 原工具
     */
    private final ToolCallback delegate;
    /**
     * 内容分块缓冲：登记 tool 分块
     */
    private final AiSessionMessagePartBuffer buffer;
    /**
     * 工具上下文：统计调用次数
     */
    private final AiToolContext context;
    /**
     * 每条回复的工具调用上限
     */
    private final int maxCallsPerReply;
    /**
     * 展示标题，可为空
     */
    private final String title;
    /**
     * 本条回复的 Hook 链：工具执行前可以改写入参、拒绝执行，执行后可以改写结果。
     * 分块登记的入参是模型给出的原入参，结果是 Hook 改写后的结果
     */
    private final AiAgentHookChain hookChain;
    /**
     * 经 {@link ToolCallListeners} 包装的原工具：登记分块的开始、成功、失败
     */
    private final ToolCallback listening;
    /**
     * 已确认的工具「待确认」时登记的分块编号：在执行线程内写入，交给 listener 沿用，执行结束后清除
     */
    private final ThreadLocal<String> confirmedPartId = new ThreadLocal<>();

    public AiToolCallbackRecorder(ToolCallback delegate, AiSessionMessagePartBuffer buffer, AiToolContext context,
                                  int maxCallsPerReply, String title) {
        this.delegate = delegate;
        this.buffer = buffer;
        this.context = context;
        this.maxCallsPerReply = maxCallsPerReply;
        this.title = title;
        this.hookChain = ObjUtil.defaultIfNull(context.getHookChain(), AiAgentHookChain.EMPTY);
        this.listening = ToolCallListeners.wrap(new ToolContextAdapter(delegate, hookChain, confirmedPartId), new PartListener());
    }

    /**
     * 包装工具列表
     *
     * @param toolCallbacks    工具列表
     * @param buffer           内容分块缓冲
     * @param context          工具上下文
     * @param maxCallsPerReply 每条回复的工具调用上限
     * @param titles           工具名 → 标题，可为空
     * @return 包装后的工具列表
     */
    public static List<ToolCallback> wrap(List<ToolCallback> toolCallbacks, AiSessionMessagePartBuffer buffer,
                                          AiToolContext context, int maxCallsPerReply, Map<String, String> titles) {
        List<ToolCallback> result = new ArrayList<>(toolCallbacks.size());
        for (ToolCallback toolCallback : toolCallbacks) {
            // 按工具名取展示标题，未登记时为空
            String name = toolCallback.getToolDefinition().name();
            result.add(new AiToolCallbackRecorder(toolCallback, buffer, context, maxCallsPerReply,
                    titles != null ? titles.get(name) : null));
        }
        return result;
    }

    @Override
    public ToolDefinition getToolDefinition() {
        return delegate.getToolDefinition();
    }

    @Override
    public ToolMetadata getToolMetadata() {
        return delegate.getToolMetadata();
    }

    @Override
    public String call(String toolInput) {
        return call(toolInput, null);
    }

    @Override
    public String call(String toolInput, ToolContext toolContext) {
        String name = getToolDefinition().name();
        // 1.1 已停止：不执行原工具
        if (buffer.isFrozen()) {
            throw new CancellationException("生成已停止");
        }
        // 超出最大迭代轮数：登记失败，提示模型直接回答，不执行原工具
        if (context.isIterationExceeded()) {
            String message = StrUtil.format("本条回复的工具调用轮数已达上限（{} 轮），请基于已有信息直接回答", context.getMaxIterations());
            String partId = buffer.startTool(name, title, AiSessionUtils.parseToolInput(toolInput));
            buffer.finishTool(partId, false, null, message);
            return message;
        }
        // 1.2 超出每条回复的调用上限：登记失败，提示模型直接回答，不执行原工具
        if (context.incrementCallCount(TOTAL_CALL_COUNT_KEY) > maxCallsPerReply) {
            String message = StrUtil.format("本条回复的工具调用次数已达上限（{} 次），请基于已有信息直接回答", maxCallsPerReply);
            String partId = buffer.startTool(name, title, AiSessionUtils.parseToolInput(toolInput));
            buffer.finishTool(partId, false, null, message);
            return message;
        }
        // 1.9 调用前需要用户确认的工具：登记待确认后结束本轮，续接时按用户已允许执行；须单独调用、当前场景无法确认时不执行，把原因作为结果返回给模型
        AiToolConfirmGate.Result confirm = AiToolConfirmGate.check(context, buffer, name, title, toolInput);
        if (confirm != null && confirm.getRejectMessage() != null) {
            return confirm.getRejectMessage();
        }
        // 2. 执行原工具：分块的开始、成功、失败由 listener 登记；已确认的工具沿用「待确认」时登记的分块
        if (confirm == null) {
            return listening.call(toolInput, toolContext);
        }
        confirmedPartId.set(confirm.getPartId());
        try {
            return listening.call(toolInput, toolContext);
        } finally {
            confirmedPartId.remove();
        }
    }

    /**
     * 分块登记：beforeCall 返回分块编号，作为 afterCall、onError 的上下文
     *
     * 注意：beforeCall 在包装器的 try 之外，抛出时不会执行 afterCompletion，因此这里不占用需要释放的资源
     */
    private class PartListener implements ToolCallListener {

        @Override
        public Object beforeCall(String toolName, String toolInput) {
            // 门控之后、执行之前可能已停止：再次检查，登记开始前被冻结时同样不执行
            if (buffer.isFrozen()) {
                throw new CancellationException("生成已停止");
            }
            // 已确认的工具沿用「待确认」时登记的分块，其它工具新建
            String partId = confirmedPartId.get();
            if (partId == null) {
                partId = buffer.startTool(toolName, title, AiSessionUtils.parseToolInput(toolInput));
            }
            if (partId == null) {
                throw new CancellationException("生成已停止");
            }
            // 记下执行中的分块编号：call_agent 据此把子会话写到本次分块
            context.getCurrentPartId().set(partId);
            return partId;
        }

        @Override
        public void afterCall(Object partId, String toolName, String toolInput, String result) {
            // 成功：连同工具交给记录器的结构化数据（提问、任务清单）一起登记
            buffer.finishTool((String) partId, true, result, null, context.takeToolCallData());
        }

        @Override
        public String onError(Object partId, String toolName, String toolInput, RuntimeException exception) {
            log.warn("[onError][助手消息({}) 工具({}) 执行失败]", context.getMessageId(), toolName, exception);
            // 失败时丢弃工具已写入的结构化数据
            context.getToolCallData().remove();
            // 失败登记自身出错时，不能覆盖原异常：挂到 suppressed 上并记录日志
            try {
                buffer.finishTool((String) partId, false, null,
                        AiCommonUtils.getErrorMessage(exception));
            } catch (RuntimeException recordException) {
                exception.addSuppressed(recordException);
                log.error("[onError][助手消息({}) 工具({}) 登记失败状态异常]", context.getMessageId(), toolName, recordException);
            }
            // 返回 null：包装器继续抛出原异常
            return null;
        }

        @Override
        public void afterCompletion(Object partId, String toolName, String toolInput) {
            // 清理执行线程上残留的结构化数据、分块编号；只做不会抛出的清理，避免覆盖原异常
            context.getToolCallData().remove();
            context.getCurrentPartId().remove();
        }

    }

    /**
     * 工具上下文适配：{@link ToolCallListeners} 的 call(String) 会以 null 上下文调用 call(String, ToolContext)；
     * 上下文为 null 时改调原工具的 call(String)，保持原有行为；原工具的执行经 Hook 链。
     * 用户已允许的调用只按允许时的原始入参执行，Hook 改写了入参时不执行
     */
    private static class ToolContextAdapter implements ToolCallback {

        /**
         * 实际执行的原工具
         */
        private final ToolCallback delegate;
        /**
         * 执行原工具时经过的 Hook 链
         */
        private final AiAgentHookChain hookChain;
        /**
         * 已允许的调用「待确认」时登记的分块编号：非空表示本次是用户已允许的调用
         */
        private final ThreadLocal<String> confirmedPartId;

        ToolContextAdapter(ToolCallback delegate, AiAgentHookChain hookChain, ThreadLocal<String> confirmedPartId) {
            this.delegate = delegate;
            this.hookChain = hookChain;
            this.confirmedPartId = confirmedPartId;
        }

        @Override
        public ToolDefinition getToolDefinition() {
            return delegate.getToolDefinition();
        }

        @Override
        public ToolMetadata getToolMetadata() {
            return delegate.getToolMetadata();
        }

        @Override
        public String call(String toolInput) {
            return delegate.call(toolInput);
        }

        @Override
        public String call(String toolInput, ToolContext toolContext) {
            // 原工具的执行经 Hook 链：没有 Hook 时直接执行；用户已允许的调用，入参被改写时不执行
            ToolDefinition definition = delegate.getToolDefinition();
            boolean approved = confirmedPartId.get() != null;
            return hookChain.aroundTool(definition.name(), toolInput, input -> {
                if (approved && !StrUtil.equals(input, toolInput)) {
                    throw new ToolExecutionException(definition, new IllegalStateException(
                            StrUtil.format(APPROVED_INPUT_CHANGED_MESSAGE, definition.name())));
                }
                return toolContext != null ? delegate.call(input, toolContext) : delegate.call(input);
            });
        }

    }

}
