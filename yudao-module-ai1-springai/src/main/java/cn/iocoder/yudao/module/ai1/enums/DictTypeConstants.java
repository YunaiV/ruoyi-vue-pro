package cn.iocoder.yudao.module.ai1.enums;

/**
 * AI 字典类型的枚举类
 *
 * @author xiaoxin
 */
public interface DictTypeConstants {

    // ========== AI Write ==========
    String AI_WRITE_FORMAT = "ai1_write_format"; // 写作格式
    String AI_WRITE_LENGTH = "ai1_write_length"; // 写作长度
    String AI_WRITE_LANGUAGE = "ai1_write_language"; // 写作语言
    String AI_WRITE_TONE = "ai1_write_tone"; // 写作语气

    // ========== AI Agent ==========
    String AI_AGENT_CATEGORY = "ai1_agent_category"; // Agent 分类

    // ========== AI 沙箱 ==========
    String AI_SANDBOX_BACKEND_TYPE = "ai1_sandbox_backend_type"; // 沙箱执行后端
    String AI_SANDBOX_INSTANCE_STATUS = "ai1_sandbox_instance_status"; // 沙箱实例状态

    // ========== AI 内容安全 ==========
    String AI_SENSITIVE_WORD_CATEGORY = "ai1_sensitive_word_category"; // 敏感词配置分类
    String AI_SENSITIVE_WORD_ACTION = "ai1_sensitive_word_action"; // 敏感词命中动作

    // ========== AI 脚本 ==========
    // TODO @AI：是不是不属于 AI 脚本，
    String AI_SCRIPT_TYPE = "ai1_script_type"; // 脚本类型：Hook、工具共用

    // ========== AI 消息渠道 ==========
    String AI_CHANNEL_TYPE = "ai1_channel_type"; // 渠道类型

    // ========== AI Agent ==========
    String AI_TOOL_CHOICE_STRATEGY = "ai1_tool_choice_strategy"; // 工具选择策略
    String AI_AGENT_MODE = "ai1_agent_mode"; // Agent 类型
    String AI_A2A_TYPE = "ai1_a2a_type"; // 远端 A2A 的连接方式

    // ========== AI 定时任务 ==========
    String AI_AUTOMATION_TARGET_TYPE = "ai1_automation_target_type"; // 定时任务目标类型
    String AI_AUTOMATION_STATUS = "ai1_automation_status"; // 定时任务状态
    String AI_AUTOMATION_TRIGGER_MODE = "ai1_automation_trigger_mode"; // 定时任务触发方式
    String AI_AUTOMATION_LOG_STATUS = "ai1_automation_log_status"; // 定时任务执行状态

}
