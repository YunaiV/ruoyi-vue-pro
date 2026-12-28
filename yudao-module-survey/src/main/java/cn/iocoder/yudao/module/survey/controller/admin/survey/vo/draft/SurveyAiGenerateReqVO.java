package cn.iocoder.yudao.module.survey.controller.admin.survey.vo.draft;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - AI 生成题目 Request VO")
@Data
public class SurveyAiGenerateReqVO {

    @Schema(description = "问卷编号，新建问卷时为空", example = "1024")
    private Long id;

    @Schema(description = "阶段：OUTLINE 生成大纲，QUESTIONS 生成题目", requiredMode = Schema.RequiredMode.REQUIRED, example = "OUTLINE")
    @NotBlank(message = "生成阶段不能为空")
    @Pattern(regexp = "^(OUTLINE|QUESTIONS)$", message = "生成阶段不正确")
    private String stage;

    @Schema(description = "需求描述", requiredMode = Schema.RequiredMode.REQUIRED, example = "为餐饮门店设计一份顾客满意度问卷，约 10 题")
    @NotBlank(message = "需求描述不能为空")
    @Size(min = 10, max = 500, message = "需求描述长度为 10 至 500 个字符")
    private String prompt;

    @Schema(description = "确认后的大纲，QUESTIONS 阶段使用")
    @Valid
    @Size(max = 30, message = "大纲最多 30 道题")
    private List<OutlineItem> outlines;

    @Schema(description = "大纲项")
    @Data
    public static class OutlineItem {

        @Schema(description = "题目标题", requiredMode = Schema.RequiredMode.REQUIRED, example = "您对本次服务的总体评价")
        @NotBlank(message = "大纲标题不能为空")
        @Size(max = 200, message = "大纲标题长度不能超过 200 个字符")
        private String title;

        @Schema(description = "题型，参见 SurveyQuestionTypeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "rate")
        @NotBlank(message = "大纲题型不能为空")
        private String type;

    }

}
