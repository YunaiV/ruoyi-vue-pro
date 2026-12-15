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
    /**
     * 技能更新：ZIP、Git 导入覆盖已有的同名技能时也需要
     */
    String SKILL_UPDATE = "ai1:skill:update";

    // ========== 工作流 ==========

    /**
     * 工作流管理：拥有该权限的管理员可查看租户内全部工作流、运行记录，并下架已公开的工作流
     */
    String WORKFLOW_MANAGE = "ai1:workflow:manage";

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

    // ========== 模型供应商 ==========

    /**
     * 模型供应商更新：拥有该权限的用户可查看完整的密钥、请求头
     */
    String MODEL_PROVIDER_UPDATE = "ai1:model-provider:update";

    // ========== 工具 ==========

    /**
     * 编写 JAVA 脚本（自定义工具、自定义 Hook）：脚本与宿主同一个 JVM，单列权限
     */
    // TODO @AI：不搞这个把？我看目前 js 就没搞，有点过度了；
    String TOOL_JAVA = "ai1:tool:java";

}
