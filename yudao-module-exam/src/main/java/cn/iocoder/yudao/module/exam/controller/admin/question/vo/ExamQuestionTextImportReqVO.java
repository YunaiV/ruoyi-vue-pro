package cn.iocoder.yudao.module.exam.controller.admin.question.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "管理后台 - 考试试题文本导入 Request VO")
@Data
public class ExamQuestionTextImportReqVO {

    @Schema(description = "题库编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "题库编号不能为空")
    private Long bankId;

    @Schema(description = "试题文本", requiredMode = Schema.RequiredMode.REQUIRED, example = "1. 火警电话是？")
    @NotBlank(message = "试题文本不能为空")
    @Size(max = 100000, message = "试题文本不能超过 100000 个字符")
    private String text;

    @Schema(description = "是否跳过疑似重复的试题", example = "true")
    private Boolean skipDuplicate;

}
