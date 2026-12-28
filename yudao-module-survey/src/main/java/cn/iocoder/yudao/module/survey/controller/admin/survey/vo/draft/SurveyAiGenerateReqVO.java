package cn.iocoder.yudao.module.survey.controller.admin.survey.vo.draft;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "管理后台 - AI 生成题目 Request VO")
@Data
public class SurveyAiGenerateReqVO {

    @Schema(description = "问卷编号，新建问卷时为空", example = "1024")
    private Long id;

    @Schema(description = "需求描述", requiredMode = Schema.RequiredMode.REQUIRED, example = "为餐饮门店设计一份顾客满意度问卷，约 10 题")
    @NotBlank(message = "需求描述不能为空")
    @Size(min = 10, max = 500, message = "需求描述长度为 10 至 500 个字符")
    private String prompt;

    @Schema(description = "使用场景，为空时由模型按需求判断", example = "满意度")
    @Size(max = 50, message = "使用场景长度不能超过 50 个字符")
    private String scene;

    @Schema(description = "题目数量，为空时由模型决定", example = "10")
    @Min(value = 1, message = "题目数量不能小于 1")
    @Max(value = 30, message = "题目数量不能超过 30")
    private Integer questionCount;

}
