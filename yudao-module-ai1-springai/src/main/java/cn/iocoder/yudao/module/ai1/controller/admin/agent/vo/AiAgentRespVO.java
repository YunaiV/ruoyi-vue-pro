package cn.iocoder.yudao.module.ai1.controller.admin.agent.vo;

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

    @Schema(description = "默认供应商编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Long providerId;

    @Schema(description = "默认供应商名称", example = "DeepSeek")
    private String providerName;

    @Schema(description = "默认模型编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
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

    @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime createTime;

    @Schema(description = "更新时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime updateTime;

}
