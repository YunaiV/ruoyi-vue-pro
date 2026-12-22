package cn.iocoder.yudao.module.ai.hook;

import lombok.Getter;
import lombok.extern.slf4j.Slf4j;

/**
 * AI Agent Hook 上下文：同一个阶段里，Agent 选用的各个 Hook 依次拿到同一个上下文，前一个 Hook 的改写对后一个可见
 *
 * @author 芋道源码
 */
@Getter
@Slf4j
public class AiHookContext {

    /**
     * 租户编号
     */
    private final Long tenantId;
    /**
     * 会话的用户编号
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
     * 助手消息编号
     */
    private final Long messageId;

    /**
     * 系统指令：模型执行前可以改写
     */
    private String systemPrompt;
    /**
     * 用户输入：模型执行前可以读取；回答提问后的续接、后台子 Agent 结束后的续轮没有用户输入，为空
     */
    private String userText;
    /**
     * 回复正文：模型执行后可以读取
     */
    private String responseText;

    /**
     * 工具名：工具调用前后可以读取
     */
    private String toolName;
    /**
     * 工具入参，JSON 字符串：工具调用前可以改写
     */
    private String toolInput;
    /**
     * 工具结果：工具调用后可以改写
     */
    private String toolResult;
    /**
     * 是否已拒绝执行工具
     */
    private boolean rejected;
    /**
     * 拒绝执行工具的原因
     */
    private String rejectReason;

    AiHookContext(Long tenantId, Long userId, Long agentId, Long sessionId, Long messageId) {
        this.tenantId = tenantId;
        this.userId = userId;
        this.agentId = agentId;
        this.sessionId = sessionId;
        this.messageId = messageId;
    }

    public void setSystemPrompt(String systemPrompt) {
        this.systemPrompt = systemPrompt;
    }

    public void setToolInput(String toolInput) {
        this.toolInput = toolInput;
    }

    public void setToolResult(String toolResult) {
        this.toolResult = toolResult;
    }

    /**
     * 拒绝执行工具：只在工具调用前有效
     *
     * @param reason 拒绝原因，作为工具结果返回给模型
     */
    public void reject(String reason) {
        this.rejected = true;
        this.rejectReason = reason;
    }

    /**
     * 记录一条日志
     *
     * @param message 日志内容
     */
    public void log(String message) {
        log.info("[log][Agent({}) 会话({}) 助手消息({}) 内容({})]", agentId, sessionId, messageId, message);
    }

    AiHookContext initModel(String systemPrompt, String userText, String responseText) {
        this.systemPrompt = systemPrompt;
        this.userText = userText;
        this.responseText = responseText;
        return this;
    }

    AiHookContext initTool(String toolName, String toolInput) {
        this.toolName = toolName;
        this.toolInput = toolInput;
        return this;
    }

}
