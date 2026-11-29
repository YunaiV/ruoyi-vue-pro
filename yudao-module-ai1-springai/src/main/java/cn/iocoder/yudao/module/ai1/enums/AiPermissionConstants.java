package cn.iocoder.yudao.module.ai1.enums;

/**
 * AI 权限标识常量
 *
 * 只收录业务代码中动态校验的权限标识，与菜单配置的权限标识保持一致；接口上的 {@code @PreAuthorize} 仍直接书写权限标识
 *
 * @author 芋道源码
 */
public interface AiPermissionConstants {

    // ========== Agent ==========

    /**
     * Agent 更新：拥有该权限的用户即 Agent 管理员，可管理和使用租户内全部 Agent
     */
    String AGENT_UPDATE = "ai1:agent:update";

    // ========== 技能 ==========

    /**
     * 技能上架、下架市场：拥有该权限的管理员可读取全部技能
     */
    String SKILL_PUBLISH = "ai1:skill:publish";

    // ========== MCP ==========

    /**
     * MCP 创建
     */
    String MCP_CREATE = "ai1:mcp:create";
    /**
     * MCP 更新：含测试连接（/test-connect）
     */
    String MCP_UPDATE = "ai1:mcp:update";
    /**
     * 登记本地进程（stdio）MCP
     */
    String MCP_STDIO = "ai1:mcp:stdio";

}
