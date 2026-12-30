package cn.iocoder.yudao.module.exam.controller.admin.question.vo;

import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.exam.enums.question.ExamQuestionDifficultyEnum;
import cn.iocoder.yudao.module.exam.enums.question.ExamQuestionTypeEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "管理后台 - 考试试题 AI 出题 Request VO")
@Data
public class ExamQuestionAiGenerateReqVO {

    @Schema(description = "出题主题、知识点或背景材料", requiredMode = Schema.RequiredMode.REQUIRED, example = "消防安全基础知识")
    @NotBlank(message = "出题主题不能为空")
    @Size(max = 500, message = "出题主题不能超过 500 个字符")
    private String topic;

    @Schema(description = "题型，参见 ExamQuestionTypeEnum 枚举；为空时综合出题", example = "1")
    @InEnum(ExamQuestionTypeEnum.class)
    private Integer type;

    @Schema(description = "难度，参见 ExamQuestionDifficultyEnum 枚举；为空时不限", example = "2")
    @InEnum(ExamQuestionDifficultyEnum.class)
    private Integer difficulty;

    @Schema(description = "生成题数", requiredMode = Schema.RequiredMode.REQUIRED, example = "5")
    @NotNull(message = "生成题数不能为空")
    @Min(value = 1, message = "生成题数不能小于 1")
    @Max(value = 20, message = "生成题数不能大于 20")
    private Integer count;

    @Schema(description = "额外要求", example = "结合办公场景")
    @Size(max = 500, message = "额外要求不能超过 500 个字符")
    private String requirement;

}
