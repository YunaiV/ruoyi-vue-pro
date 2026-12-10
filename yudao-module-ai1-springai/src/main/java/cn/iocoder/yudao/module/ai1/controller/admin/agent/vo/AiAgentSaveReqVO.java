package cn.iocoder.yudao.module.ai1.controller.admin.agent.vo;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.dict.validation.InDict;
import cn.iocoder.yudao.module.ai1.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai1.enums.DictTypeConstants;
import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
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
    @NotEmpty(message = "名称不能为空")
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

    @Schema(description = "默认供应商编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "默认供应商不能为空")
    private Long providerId;

    @Schema(description = "默认模型编号，必须属于默认供应商", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "默认模型不能为空")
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

    @AssertTrue(message = "预设问题不能为空，每条不超过 100 个字符")
    @JsonIgnore
    public boolean isPresetQuestionsValid() {
        return presetQuestions == null || presetQuestions.stream()
                .allMatch(question -> StrUtil.isNotBlank(question) && question.length() <= PRESET_QUESTION_MAX_LENGTH);
    }

}
