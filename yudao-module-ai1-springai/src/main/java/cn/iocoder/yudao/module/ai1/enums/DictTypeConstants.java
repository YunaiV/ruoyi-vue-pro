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

}
