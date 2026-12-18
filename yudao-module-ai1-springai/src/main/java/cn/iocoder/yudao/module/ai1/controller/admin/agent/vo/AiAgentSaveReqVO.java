package cn.iocoder.yudao.module.ai1.controller.admin.agent.vo;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.framework.dict.validation.InDict;
import cn.iocoder.yudao.module.ai1.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai1.enums.DictTypeConstants;
import cn.iocoder.yudao.module.ai1.enums.agent.AiAgentModeEnum;
import cn.iocoder.yudao.module.ai1.enums.agent.AiToolChoiceStrategyEnum;
import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - AI Agent 新增/修改（我的）Request VO")
@Data
public class AiAgentSaveReqVO {

    /**
     * 单条预设问题的最大长度
     */
    public static final int PRESET_QUESTION_MAX_LENGTH = 100;

    @Schema(description = "编号", example = "1024")
    private Long id;

    // ========== 基本信息 ==========

    @Schema(description = "名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "客服助手")
    @NotBlank(message = "名称不能为空")
    @Size(max = 64, message = "名称长度不能超过 64 个字符")
    private String name;

    @Schema(description = "描述", example = "解答产品使用问题")
    @Size(max = 500, message = "描述长度不能超过 500 个字符")
    private String description;

    @Schema(description = "头像", example = "https://www.iocoder.cn/1.png")
    private String avatar;

    @Schema(description = "分类，参见 ai1_agent_category 字典", requiredMode = Schema.RequiredMode.REQUIRED, example = "0")
    @NotNull(message = "分类不能为空")
    @InDict(type = DictTypeConstants.AI_AGENT_CATEGORY, message = "分类不正确")
    private Integer category;

    @Schema(description = "排序", example = "0")
    private Integer sort;

    // ========== 模型与行为 ==========

    @Schema(description = "系统指令", example = "你是一名专业的客服")
    @Size(max = 10000, message = "系统指令长度不能超过 10000 个字符")
    private String systemPrompt;

    @Schema(description = "默认供应商编号；Agent 类型为本地 ReAct 时必填", example = "1")
    private Long providerId;

    @Schema(description = "默认模型编号，必须属于默认供应商；Agent 类型为本地 ReAct 时必填", example = "1")
    private Long modelId;

    @Schema(description = "温度参数，为空时使用模型配置", example = "0.7")
    @DecimalMin(value = "0", message = "温度参数不能小于 0")
    @DecimalMax(value = "2", message = "温度参数不能大于 2")
    private Double temperature;

    @Schema(description = "单条回复的最大 Token 数，为空时使用模型配置", example = "4096")
    @Min(value = 1, message = "最大 Token 数必须大于 0")
    private Integer maxTokens;

    // ========== 对话开场 ==========

    @Schema(description = "欢迎语", example = "你好，我是客服助手")
    @Size(max = 500, message = "欢迎语长度不能超过 500 个字符")
    private String welcomeMessage;

    @Schema(description = "预设问题，最多 5 条", example = "[\"如何退款？\"]")
    @Size(max = AiAgentDO.PRESET_QUESTION_MAX_COUNT, message = "预设问题最多 5 条")
    private List<String> presetQuestions;

    // ========== 能力挂载 ==========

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
    @Size(max = 20, message = "Hook 最多选择 20 个")
    private List<Long> hookIds;

    @Schema(description = "版本号；为空时按 1.0.0", example = "1.0.0")
    @Size(max = 32, message = "版本号长度不能超过 32 个字符")
    private String version;

    @Schema(description = "最大迭代轮数：一条回复里工具循环的轮数上限；为空时按 10", example = "10")
    @Min(value = 1, message = "最大迭代轮数不能小于 1")
    @Max(value = 100, message = "最大迭代轮数不能大于 100")
    private Integer maxIterations;

    @Schema(description = "是否在对话里展示工具调用的入参与结果；为空时按展示", example = "true")
    private Boolean showToolProcess;

    @Schema(description = "工具选择策略，参见 AiToolChoiceStrategyEnum 枚举；为空时按自动", example = "1")
    @InEnum(value = AiToolChoiceStrategyEnum.class, message = "工具选择策略必须是 {value}")
    private Integer toolChoiceStrategy;

    @Schema(description = "指定的工具名称；工具选择策略为「指定工具」时必填，只能是已选用的工具", example = "order_query")
    @Size(max = 100, message = "指定的工具名称长度不能超过 100 个字符")
    private String toolChoiceName;

    @Schema(description = "是否启用任务（todo_write）；为空时按启用", example = "true")
    private Boolean taskEnabled;

    @Schema(description = "是否启用向用户提问（ask_question）；为空时按启用", example = "true")
    private Boolean askQuestionEnabled;

    @Schema(description = "是否启用上下文压缩；为空时按启用", example = "true")
    private Boolean compactionEnabled;

    @Schema(description = "上下文压缩参数；为空或缺省的项沿用全局配置，0 表示按模型的上下文窗口自动计算")
    private AiAgentDO.CompactionConfig compactionConfig;

    @Schema(description = "Agent 类型，参见 AiAgentModeEnum 枚举；为空时按本地 ReAct", example = "1")
    @InEnum(value = AiAgentModeEnum.class, message = "Agent 类型必须是 {value}")
    private Integer agentMode;

    @Schema(description = "远端 A2A 的连接配置；Agent 类型为远端 A2A 时必填")
    private AiAgentDO.A2aConfig a2aConfig;

    @AssertTrue(message = "预设问题不能为空，每条不超过 100 个字符")
    @JsonIgnore
    public boolean isPresetQuestionsValid() {
        return presetQuestions == null || presetQuestions.stream()
                .allMatch(question -> StrUtil.isNotBlank(question) && question.length() <= PRESET_QUESTION_MAX_LENGTH);
    }

}
