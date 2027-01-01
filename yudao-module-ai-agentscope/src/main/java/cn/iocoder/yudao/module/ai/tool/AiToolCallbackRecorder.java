package cn.iocoder.yudao.module.ai.tool;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.ai.hook.AiAgentHookChain;
import cn.iocoder.yudao.module.ai.service.session.runtime.AiSessionMessagePartBuffer;
import cn.iocoder.yudao.module.ai.util.AiCommonUtils;
import cn.iocoder.yudao.module.ai.util.AiSessionUtils;
import io.agentscope.core.message.TextBlock;
import io.agentscope.core.message.ToolResultBlock;
import io.agentscope.core.message.ToolUseBlock;
import io.agentscope.core.tool.AgentTool;
import io.agentscope.core.tool.ToolCallParam;
import lombok.extern.slf4j.Slf4j;
import reactor.core.publisher.Mono;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CancellationException;
import java.util.function.Function;

/**
 * 工具调用记录器：包装本次回复的每个 {@link AgentTool}，把调用过程登记为 tool 分块
 *
 * 运行时只经它包装一次，是工具执行的唯一入口：
 * 1. 前置门控：缓冲已冻结（已停止）、同批已有工具故障时不执行；每条回复的工具调用总次数超出上限时，登记失败并提示模型基于已有信息回答，不执行原工具
 * 2. 通过门控后执行原工具：执行前再次检查冻结并登记开始，成功时登记成功（连同工具交给记录器的结构化数据），失败时登记失败，最后只做不会抛出的清理
 * 3. 原工具抛出 {@link AiToolExecutionException} 时，把错误信息作为工具结果返回给模型；其它异常记到 {@link AiToolContext#getFatalError()}，
 *    由 {@link cn.iocoder.yudao.module.ai.service.session.runtime.AiSessionAgentMiddleware} 结束 Agent、运行时终止本条回复。失败登记自身出错时挂到原异常的 suppressed 上，不覆盖原异常
 *
 * @author 芋道源码
 */
@Slf4j
public class AiToolCallbackRecorder implements AgentTool {

    /**
     * 统计每条回复工具调用总次数的键
     */
    static final String TOTAL_CALL_COUNT_KEY = "*";
    /**
     * 用户已允许的调用被 Hook 改写入参时的说明：执行的入参必须与用户允许的一致
     */
    static final String APPROVED_INPUT_CHANGED_MESSAGE = "工具（{}）的入参在用户允许之后被改写，与用户允许的不一致，没有执行";
    /**
     * Hook 把入参改写成非 JSON 对象时的说明：AgentScope 工具的入参只能是 JSON 对象
     */
    static final String HOOK_INPUT_INVALID_MESSAGE = "工具（{}）的入参被 Hook 改写为非 JSON 对象，没有执行";

    /**
     * 原工具
     */
    private final AgentTool delegate;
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
     * 对外的工具名，可为空
     */
    private final String displayName;

    public AiToolCallbackRecorder(AgentTool delegate, AiSessionMessagePartBuffer buffer, AiToolContext context,
                                  int maxCallsPerReply, String title) {
        this(delegate, buffer, context, maxCallsPerReply, title, null);
    }

    /**
     * @param displayName 分块、Hook、确认闸门使用的工具名；为空时取原工具名。Harness 原生工具据此映射成平台现有的工具名
     */
    public AiToolCallbackRecorder(AgentTool delegate, AiSessionMessagePartBuffer buffer, AiToolContext context,
                                  int maxCallsPerReply, String title, String displayName) {
        this.displayName = displayName;
        this.delegate = delegate;
        this.buffer = buffer;
        this.context = context;
        this.maxCallsPerReply = maxCallsPerReply;
        this.title = title;
        this.hookChain = ObjUtil.defaultIfNull(context.getHookChain(), AiAgentHookChain.EMPTY);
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
    public static List<AgentTool> wrap(List<AgentTool> toolCallbacks, AiSessionMessagePartBuffer buffer,
                                       AiToolContext context, int maxCallsPerReply, Map<String, String> titles) {
        List<AgentTool> result = new ArrayList<>(toolCallbacks.size());
        for (AgentTool toolCallback : toolCallbacks) {
            // 按工具名取展示标题，未登记时为空
            String name = toolCallback.getName();
            result.add(new AiToolCallbackRecorder(toolCallback, buffer, context, maxCallsPerReply,
                    titles != null ? titles.get(name) : null));
        }
        return result;
    }

    @Override
    public String getName() {
        return displayName != null ? displayName : delegate.getName();
    }

    @Override
    public String getDescription() {
        return delegate.getDescription();
    }

    @Override
    public Map<String, Object> getParameters() {
        return delegate.getParameters();
    }

    @Override
    public String getTitle() {
        return title != null ? title : delegate.getTitle();
    }

    @Override
    public boolean isTimeoutManaged() {
        // 工具自行控制超时，不使用 AgentScope 默认的工具超时
        return true;
    }

    @Override
    public Mono<ToolResultBlock> callAsync(ToolCallParam param) {
        return Mono.fromCallable(() -> ToolResultBlock.text(call(AiAgentTool.getToolInput(param), param)));
    }

    /**
     * 执行工具并登记分块
     *
     * @param toolInput 模型给出的入参 JSON 字符串
     * @param param     AgentScope 的工具调用参数；直接调用（不经 Toolkit）时为空，此时原工具必须是 {@link AiAgentTool}
     * @return 发给模型的结果文本
     */
    public String call(String toolInput, ToolCallParam param) {
        return call(toolInput, input -> callDelegate(input, param));
    }

    /**
     * 执行工具并登记分块：门控、确认、Hook、分块登记与 {@link #call(String, ToolCallParam)} 相同，原工具由调用方执行。
     * Harness 原生工具经 {@code AiHarnessToolInterceptor} 逐次进入这里，与平台工具走同一套闸门
     *
     * @param toolInput 模型给出的入参 JSON 字符串
     * @param executor  执行原工具：入参为 Hook 改写后的 JSON 字符串，返回发给模型的结果文本
     * @return 发给模型的结果文本
     */
    public String call(String toolInput, Function<String, String> executor) {
        String name = getName();
        // 1.1 已停止：不执行原工具
        if (buffer.isFrozen()) {
            throw new CancellationException("生成已停止");
        }
        // 1.2 同批前面的工具已出现故障：本条回复即将失败，不再执行、不登记分块
        if (context.getFatalError().get() != null) {
            throw new CancellationException("本条回复生成失败");
        }
        // 超出最大迭代轮数：登记失败，提示模型直接回答，不执行原工具
        if (context.isIterationExceeded()) {
            String message = StrUtil.format("本条回复的工具调用轮数已达上限（{} 轮），请基于已有信息直接回答", context.getMaxIterations());
            String partId = buffer.startTool(name, title, AiSessionUtils.parseToolInput(toolInput));
            buffer.finishTool(partId, false, null, message);
            return message;
        }
        // 1.3 超出每条回复的调用上限：登记失败，提示模型直接回答，不执行原工具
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
        // 2.1 门控之后、执行之前可能已停止：再次检查，登记开始前被冻结时同样不执行
        if (buffer.isFrozen()) {
            throw new CancellationException("生成已停止");
        }
        // 已确认的工具沿用「待确认」时登记的分块，其它工具新建
        String partId = confirm != null ? confirm.getPartId()
                : buffer.startTool(name, title, AiSessionUtils.parseToolInput(toolInput));
        if (partId == null) {
            throw new CancellationException("生成已停止");
        }
        // 2.2 记下执行中的分块编号：call_agent 据此把子会话写到本次分块
        context.getCurrentPartId().set(partId);
        try {
            // 2.3 执行原工具：执行期间登记当前线程，回复停止时由运行时中断，等待中的工具据此停止
            String result;
            context.getToolThreads().enter();
            try {
                // 用户已允许的调用只按允许时的原始入参执行，Hook 改写了入参时不执行
                result = hookChain.aroundTool(name, toolInput, confirm == null ? executor : input -> {
                    if (!StrUtil.equals(input, toolInput)) {
                        throw new AiToolExecutionException(StrUtil.format(APPROVED_INPUT_CHANGED_MESSAGE, name));
                    }
                    return executor.apply(input);
                });
            } finally {
                context.getToolThreads().exit();
            }
            // 2.4 成功：连同工具交给记录器的结构化数据（提问、任务清单）一起登记
            buffer.finishTool(partId, true, result, null, context.takeToolCallData());
            return result;
        } catch (RuntimeException exception) {
            log.warn("[call][助手消息({}) 工具({}) 执行失败]", context.getMessageId(), name, exception);
            // 3.1 失败时丢弃工具已写入的结构化数据
            context.getToolCallData().remove();
            // 3.2 失败登记自身出错时，不能覆盖原异常：挂到 suppressed 上并记录日志
            String message = AiCommonUtils.getErrorMessage(exception);
            try {
                buffer.finishTool(partId, false, null, message);
            } catch (RuntimeException recordException) {
                exception.addSuppressed(recordException);
                log.error("[call][助手消息({}) 工具({}) 登记失败状态异常]", context.getMessageId(), name, recordException);
            }
            // 3.3 模型可以改正的错误：把错误信息作为工具结果返回给模型
            if (exception instanceof AiToolExecutionException) {
                return message;
            }
            // 3.4 工具故障：记下第一个异常，由 AiSessionAgentMiddleware 在这批工具之后结束 Agent，运行时终止本条回复
            context.getFatalError().compareAndSet(null, exception);
            throw exception;
        } finally {
            // 4. 清理执行线程上残留的结构化数据、分块编号；只做不会抛出的清理，避免覆盖原异常
            context.getToolCallData().remove();
            context.getCurrentPartId().remove();
        }
    }

    /**
     * 执行原工具：平台自有工具同步调用；其它 AgentScope 工具取结果里的文本，入参按 Hook 改写后的结果重建 param
     */
    private String callDelegate(String toolInput, ToolCallParam param) {
        if (delegate instanceof AiAgentTool) {
            return ((AiAgentTool) delegate).call(toolInput);
        }
        ToolResultBlock result = delegate.callAsync(buildToolCallParam(toolInput, param)).block();
        if (result == null || CollUtil.isEmpty(result.getOutput())) {
            return "";
        }
        StringBuilder text = new StringBuilder();
        result.getOutput().forEach(block -> {
            if (block instanceof TextBlock) {
                text.append(((TextBlock) block).getText());
            }
        });
        return text.toString();
    }

    /**
     * 按执行入参构建 AgentScope 的工具调用参数
     *
     * 入参未被 Hook 改写时沿用原 param；改写后同时替换 input 与 toolUseBlock（content、input），工具无论读哪一个都拿到同一份入参。
     * 其余字段从原 param 复制：调用编号、工具名、状态、供应商元数据，以及 Agent、运行时上下文、输出通道、异常传播方式保持不变；
     * 改写后的入参已是合法的 JSON 对象，元数据里「模型给出的入参无法解析」的标记不再保留。
     * 用户已允许的调用在 {@link #call(String, Function)} 中已拦截改写，到这里时入参与允许时一致
     *
     * @param toolInput 执行入参 JSON 字符串，可能被 Hook 改写
     * @param param     原工具调用参数
     * @return 工具调用参数
     */
    private ToolCallParam buildToolCallParam(String toolInput, ToolCallParam param) {
        if (StrUtil.equals(toolInput, AiAgentTool.getToolInput(param))) {
            return param;
        }
        // Hook 改写后的入参必须是 JSON 对象，否则无法交给工具执行
        Map<String, Object> input = JsonUtils.parseMap(toolInput);
        if (input == null) {
            throw new AiToolExecutionException(StrUtil.format(HOOK_INPUT_INVALID_MESSAGE, getName()));
        }
        ToolCallParam.Builder builder = ToolCallParam.builder(param).input(input);
        ToolUseBlock toolUse = param.getToolUseBlock();
        if (toolUse != null) {
            Map<String, Object> metadata = new LinkedHashMap<>(toolUse.getMetadata());
            metadata.remove(ToolUseBlock.METADATA_MALFORMED_ARGUMENTS);
            builder.toolUseBlock(ToolUseBlock.builder().id(toolUse.getId()).name(toolUse.getName()).input(input)
                    .content(toolInput).metadata(metadata).state(toolUse.getState()).build());
        }
        return builder.build();
    }

}
