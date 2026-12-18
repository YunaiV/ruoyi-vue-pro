package cn.iocoder.yudao.module.ai1.controller.admin.agent.vo;

import cn.iocoder.yudao.module.ai1.dal.dataobject.agent.AiAgentDO;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - AI Agent Response VO")
@Data
public class AiAgentRespVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "内置 Agent 标识，普通 Agent 为空", example = "default")
    private String code;

    @Schema(description = "名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "客服助手")
    private String name;

    @Schema(description = "描述", example = "解答产品使用问题")
    private String description;

    @Schema(description = "头像", example = "https://www.iocoder.cn/1.png")
    private String avatar;

    @Schema(description = "分类，参见 ai1_agent_category 字典", example = "0")
    private Integer category;

    @Schema(description = "排序", example = "0")
    private Integer sort;

    @Schema(description = "所属用户编号", example = "1")
    private Long userId;

    @Schema(description = "是否公开到市场", example = "false")
    private Boolean publicStatus;

    @Schema(description = "状态，参见 CommonStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "0")
    private Integer status;

    @Schema(description = "系统指令", example = "你是一名专业的客服")
    private String systemPrompt;

    @Schema(description = "默认供应商编号；远端 A2A 的 Agent 可为空", example = "1")
    private Long providerId;

    @Schema(description = "默认供应商名称", example = "DeepSeek")
    private String providerName;

    @Schema(description = "默认模型编号；远端 A2A 的 Agent 可为空", example = "1")
    private Long modelId;

    @Schema(description = "默认模型名称", example = "deepseek-v4-pro")
    private String modelName;

    @Schema(description = "温度参数", example = "0.7")
    private Double temperature;

    @Schema(description = "单条回复的最大 Token 数", example = "4096")
    private Integer maxTokens;

    @Schema(description = "欢迎语", example = "你好，我是客服助手")
    private String welcomeMessage;

    @Schema(description = "预设问题")
    private List<String> presetQuestions;

    @Schema(description = "是否启用 Skills", example = "false")
    private Boolean skillEnabled;

    @Schema(description = "Skills 编号集合", example = "[1]")
    private List<Long> skillIds;

    @Schema(description = "是否启用 MCP", example = "false")
    private Boolean mcpEnabled;

    @Schema(description = "MCP 编号集合", example = "[1]")
    private List<Long> mcpIds;

    @Schema(description = "是否启用工具", example = "false")
    private Boolean toolEnabled;

    @Schema(description = "工具编号集合", example = "[1]")
    private List<Long> toolIds;

    @Schema(description = "是否启用工作流", example = "false")
    private Boolean workflowEnabled;

    @Schema(description = "工作流编号集合：已发布的工作流挂载为可调用的工具", example = "[1]")
    private List<Long> workflowIds;

    @Schema(description = "是否启用知识库", example = "false")
    private Boolean knowledgeEnabled;

    @Schema(description = "知识库编号集合", example = "[1, 2]")
    private List<Long> knowledgeBaseIds;

    @Schema(description = "是否启用联网搜索", example = "false")
    private Boolean webSearchEnabled;

    @Schema(description = "是否开启长期记忆", example = "false")
    private Boolean memoryEnabled;

    @Schema(description = "是否启用子 Agent", example = "false")
    private Boolean subAgentEnabled;

    @Schema(description = "子 Agent 编号集合", example = "[1, 2]")
    private List<Long> subAgentIds;

    @Schema(description = "沙箱配置编号；为空表示无沙箱", example = "1")
    private Long sandboxConfigId;

    @Schema(description = "是否开启敏感词过滤", example = "false")
    private Boolean sensitiveFilterEnabled;

    @Schema(description = "敏感词配置编号；开启敏感词过滤时必填", example = "1")
    private Long sensitiveWordConfigId;

    @Schema(description = "Hook 编号数组，按选择顺序执行", example = "[1]")
    private List<Long> hookIds;

    @Schema(description = "版本号", example = "1.0.0")
    private String version;

    @Schema(description = "最大迭代轮数：一条回复里工具循环的轮数上限", example = "10")
    private Integer maxIterations;

    @Schema(description = "是否在对话里展示工具调用的入参与结果", example = "true")
    private Boolean showToolProcess;

    @Schema(description = "工具选择策略，参见 AiToolChoiceStrategyEnum 枚举", example = "1")
    private Integer toolChoiceStrategy;

    @Schema(description = "指定的工具名称；工具选择策略为「指定工具」时必填", example = "order_query")
    private String toolChoiceName;

    @Schema(description = "是否启用任务（todo_write）", example = "true")
    private Boolean taskEnabled;

    @Schema(description = "是否启用向用户提问（ask_question）", example = "true")
    private Boolean askQuestionEnabled;

    @Schema(description = "是否启用上下文压缩", example = "true")
    private Boolean compactionEnabled;

    @Schema(description = "上下文压缩参数；为空或缺省的项沿用全局配置")
    private AiAgentDO.CompactionConfig compactionConfig;

    @Schema(description = "Agent 类型，参见 AiAgentModeEnum 枚举", example = "1")
    private Integer agentMode;

    @Schema(description = "远端 A2A 的连接配置；只在详情里返回给创建者、拥有 ai1:agent:update 权限的用户")
    private AiAgentDO.A2aConfig a2aConfig;

    @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime createTime;

    @Schema(description = "更新时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime updateTime;

}
