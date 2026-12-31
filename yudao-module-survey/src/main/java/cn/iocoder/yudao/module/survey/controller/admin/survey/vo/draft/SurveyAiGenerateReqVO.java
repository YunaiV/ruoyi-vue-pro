package cn.iocoder.yudao.module.survey.controller.admin.survey.vo.draft;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyQuestionTypeEnum;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

@Schema(description = "管理后台 - AI 生成题目 Request VO")
@Data
public class SurveyAiGenerateReqVO {

    @Schema(description = "问卷编号，新建问卷时为空", example = "1024")
    private Long id;

    @Schema(description = "需求描述；传入现有题目时为调整要求", requiredMode = Schema.RequiredMode.REQUIRED, example = "为餐饮门店设计一份顾客满意度问卷，约 10 题")
    @NotBlank(message = "需求描述不能为空")
    @Size(max = 500, message = "需求描述长度不能超过 500 个字符")
    private String prompt;

    @Schema(description = "使用场景，为空时由模型按需求判断", example = "满意度")
    @Size(max = 50, message = "使用场景长度不能超过 50 个字符")
    private String scene;

    @Schema(description = "题目数量，为空时由模型决定", example = "10")
    @Min(value = 1, message = "题目数量不能小于 1")
    @Max(value = 30, message = "题目数量不能超过 30")
    private Integer questionCount;

    @Schema(description = "现有题目列表；非空时，在其基础上按需求描述调整")
    @Size(max = 30, message = "现有题目不能超过 30 道")
    @Valid
    private List<Question> currentQuestions;

    @AssertTrue(message = "需求描述长度不能少于 10 个字符")
    @JsonIgnore
    public boolean isPromptValid() {
        // 调整要求可以很短，例如「精简到 8 道题」
        return StrUtil.isBlank(prompt) || CollUtil.isNotEmpty(currentQuestions) || prompt.length() >= 10;
    }

    @AssertTrue(message = "现有题目的内容过长，请精简后重试")
    @JsonIgnore
    public boolean isCurrentQuestionsValid() {
        return CollUtil.isEmpty(currentQuestions) || JsonUtils.toJsonString(currentQuestions).length() <= 30000;
    }

    @Schema(description = "现有题目")
    @Data
    @JsonInclude(JsonInclude.Include.NON_NULL) // 作为提示词的一部分，减少无效内容
    public static class Question {

        @Schema(description = "题型编码", requiredMode = Schema.RequiredMode.REQUIRED, example = "radio")
        @NotBlank(message = "题型不能为空")
        @InEnum(SurveyQuestionTypeEnum.class)
        private String type;

        @Schema(description = "标题，纯文本", example = "您对本次服务是否满意？")
        @Size(max = 500, message = "题目标题长度不能超过 500 个字符")
        private String title;

        @Schema(description = "说明，纯文本", example = "请按实际体验选择")
        @Size(max = 500, message = "题目说明长度不能超过 500 个字符")
        private String description;

        @Schema(description = "是否必填", example = "true")
        private Boolean required;

        @Schema(description = "选项列表；矩阵单选、矩阵多选为列", example = "[\"满意\", \"不满意\"]")
        @Size(max = 100, message = "题目选项不能超过 100 个")
        private List<@NotNull(message = "选项不能为空") @Size(max = 200, message = "选项长度不能超过 200 个字符") String> options;

        @Schema(description = "矩阵行列表", example = "[\"服务态度\", \"响应速度\"]")
        @Size(max = 100, message = "矩阵行不能超过 100 个")
        private List<@NotNull(message = "矩阵行不能为空") @Size(max = 200, message = "矩阵行长度不能超过 200 个字符") String> rows;

        @Schema(description = "最小值", example = "1")
        private BigDecimal min;

        @Schema(description = "最大值", example = "5")
        private BigDecimal max;

    }

}
