package cn.iocoder.yudao.module.ai1.tool;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.ai1.service.session.runtime.AiSessionMessagePartBuffer;
import cn.iocoder.yudao.module.ai1.util.AiSessionUtils;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.ai.tool.metadata.ToolMetadata;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CancellationException;

/**
 * 工具调用记录器：包装本次回复的每个 {@link ToolCallback}，把调用过程登记为 tool 分块
 *
 * 1. 开始执行时缓冲已冻结（已停止），不再调用原工具，避免停止后继续产生副作用
 * 2. 每条回复的工具调用总次数有上限，超出后不执行，直接提示模型基于已有信息回答
 * 3. 原工具异常时登记失败并原样抛出；返回值原样交给模型，展示副本另行截断
 *
 * @author 芋道源码
 */
@Slf4j
// TODO @AI：lombok 简化？
public class AiToolCallbackRecorder implements ToolCallback {

    /**
     * 统计每条回复工具调用总次数的键
     */
    static final String TOTAL_CALL_COUNT_KEY = "*";

    // TODO @AI：变量注释，补齐；
    private final ToolCallback delegate;
    private final AiSessionMessagePartBuffer buffer;
    private final AiToolContext context;
    private final int maxCallsPerReply;
    private final String title;

    // TODO @AI：lombok 简化？
    public AiToolCallbackRecorder(ToolCallback delegate, AiSessionMessagePartBuffer buffer, AiToolContext context,
                                  int maxCallsPerReply, String title) {
        this.delegate = delegate;
        this.buffer = buffer;
        this.context = context;
        this.maxCallsPerReply = maxCallsPerReply;
        this.title = title;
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
    // TODO @AI：方法内注释；
    public static List<ToolCallback> wrap(List<ToolCallback> toolCallbacks, AiSessionMessagePartBuffer buffer,
                                          AiToolContext context, int maxCallsPerReply, Map<String, String> titles) {
        List<ToolCallback> result = new ArrayList<>(toolCallbacks.size());
        for (ToolCallback toolCallback : toolCallbacks) {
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

    // TODO @AI：1.1 1.2 1.3 2. 这样会不会更整体点噢？
    @Override
    public String call(String toolInput, ToolContext toolContext) {
        String name = getToolDefinition().name();
        // 1. 已停止：不执行原工具
        if (buffer.isFrozen()) {
            throw new CancellationException("生成已停止");
        }
        // 2. 超出每条回复的调用上限：登记失败，提示模型直接回答
        if (context.incrementCallCount(TOTAL_CALL_COUNT_KEY) > maxCallsPerReply) {
            String message = StrUtil.format("本条回复的工具调用次数已达上限（{} 次），请基于已有信息直接回答", maxCallsPerReply);
            String partId = buffer.startTool(name, title, AiSessionUtils.sanitizeToolInput(toolInput));
            buffer.finishTool(partId, false, null, message);
            return message;
        }
        // 3. 登记开始；开始前被冻结时不执行
        String partId = buffer.startTool(name, title, AiSessionUtils.sanitizeToolInput(toolInput));
        if (partId == null) {
            throw new CancellationException("生成已停止");
        }
        // 4. 执行原工具，登记结果
        try {
            String result = toolContext != null ? delegate.call(toolInput, toolContext) : delegate.call(toolInput);
            buffer.finishTool(partId, true, result, null);
            return result;
        } catch (RuntimeException ex) {
            log.warn("[call][助手消息({}) 工具({}) 执行失败]", context.getMessageId(), name, ex);
            buffer.finishTool(partId, false, null, StrUtil.blankToDefault(ex.getMessage(), ex.getClass().getSimpleName()));
            throw ex;
        }
    }

}
