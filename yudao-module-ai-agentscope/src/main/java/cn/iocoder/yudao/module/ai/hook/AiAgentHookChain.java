package cn.iocoder.yudao.module.ai.hook;

import cn.hutool.core.util.StrUtil;
import lombok.extern.slf4j.Slf4j;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * AI Agent Hook 链：一条回复里，按 Agent 的选择顺序依次执行各个 Hook
 *
 * 1. 每条回复创建一个，由会话运行时在模型执行前后调用、由工具调用记录器在工具执行前后调用
 * 2. 单个 Hook 抛出异常或超时时记录日志并跳过，继续执行之后的 Hook
 *
 * @author 芋道源码
 */
@Slf4j
public class AiAgentHookChain {

    /**
     * 没有 Hook 的链
     */
    public static final AiAgentHookChain EMPTY = new AiAgentHookChain(Collections.emptyMap(), Runnable::run,
            null, null, null, null, null);

    /**
     * Hook 拒绝执行工具时，返回给模型的结果；占位符是拒绝原因
     */
    static final String REJECT_MESSAGE = "工具调用被 Hook 拒绝：{}";

    /**
     * Hook 名称 → Hook，按执行顺序
     */
    private final Map<String, AiAgentHook> hooks;
    /**
     * Hook 的执行方式：负责超时控制，失败时抛出异常
     */
    private final Consumer<Runnable> invoker;

    /**
     * 租户编号：以下编号都传给 {@link AiHookContext}，供 Hook 读取
     */
    private final Long tenantId;
    /**
     * 会话用户编号
     */
    private final Long userId;
    /**
     * Agent 编号
     */
    private final Long agentId;
    /**
     * 会话编号
     */
    private final Long sessionId;
    /**
     * 本次回复的消息编号
     */
    private final Long messageId;

    public AiAgentHookChain(Map<String, AiAgentHook> hooks, Consumer<Runnable> invoker,
                            Long tenantId, Long userId, Long agentId, Long sessionId, Long messageId) {
        this.hooks = new LinkedHashMap<>(hooks);
        this.invoker = invoker;
        this.tenantId = tenantId;
        this.userId = userId;
        this.agentId = agentId;
        this.sessionId = sessionId;
        this.messageId = messageId;
    }

    public boolean isEmpty() {
        return hooks.isEmpty();
    }

    /**
     * 模型执行前
     *
     * @param systemPrompt 系统指令
     * @param userText     用户输入，可为空
     * @return 系统指令：Hook 改写后的结果；改成空时保留原系统指令
     */
    public String beforeModel(String systemPrompt, String userText) {
        if (hooks.isEmpty()) {
            return systemPrompt;
        }
        AiHookContext context = newContext().initModel(systemPrompt, userText, null);
        hooks.forEach((name, hook) -> run(name, "beforeModel", () -> hook.beforeModel(context)));
        return StrUtil.blankToDefault(context.getSystemPrompt(), systemPrompt);
    }

    /**
     * 模型执行后
     *
     * @param responseText 回复正文
     */
    public void afterModel(String responseText) {
        if (hooks.isEmpty()) {
            return;
        }
        AiHookContext context = newContext().initModel(null, null, responseText);
        hooks.forEach((name, hook) -> run(name, "afterModel", () -> hook.afterModel(context)));
    }

    /**
     * 执行工具：执行前后依次调用各个 Hook
     *
     * @param toolName  工具名
     * @param toolInput 工具入参，JSON 字符串
     * @param call      工具的执行：入参是（可能被 Hook 改写的）工具入参，返回工具结果
     * @return 工具结果：Hook 改写后的结果；被拒绝时是拒绝原因
     */
    public String aroundTool(String toolName, String toolInput, Function<String, String> call) {
        if (hooks.isEmpty()) {
            return call.apply(toolInput);
        }
        // 1. 工具调用前：有 Hook 拒绝时不再调用之后的 Hook，也不执行工具
        AiHookContext context = newContext().initTool(toolName, toolInput);
        for (Map.Entry<String, AiAgentHook> entry : hooks.entrySet()) {
            run(entry.getKey(), "beforeTool", () -> entry.getValue().beforeTool(context));
            if (context.isRejected()) {
                log.info("[aroundTool][助手消息({}) 工具({}) 被 Hook({}) 拒绝，原因({})]", messageId, toolName, entry.getKey(),
                        context.getRejectReason());
                return StrUtil.format(REJECT_MESSAGE, StrUtil.blankToDefault(context.getRejectReason(), "未说明原因"));
            }
        }
        // 2. 执行工具：入参改成空时保留原入参
        String result = call.apply(StrUtil.blankToDefault(context.getToolInput(), toolInput));
        // 3. 工具调用后
        context.setToolResult(result);
        hooks.forEach((name, hook) -> run(name, "afterTool", () -> hook.afterTool(context)));
        // 结果改成 null 时保留原结果
        return context.getToolResult() != null ? context.getToolResult() : result;
    }

    /**
     * 创建本次回复的 Hook 上下文
     *
     * @return Hook 上下文
     */
    private AiHookContext newContext() {
        return new AiHookContext(tenantId, userId, agentId, sessionId, messageId);
    }

    /**
     * 执行一个 Hook 的某个阶段：异常只记日志并跳过，不影响回复
     *
     * @param name   Hook 名称
     * @param stage  阶段，用于日志
     * @param action Hook 的执行
     */
    private void run(String name, String stage, Runnable action) {
        try {
            invoker.accept(action);
        } catch (RuntimeException e) {
            log.warn("[run][助手消息({}) Hook({}) 执行阶段({}) 失败，已跳过]", messageId, name, stage, e);
        }
    }

}
