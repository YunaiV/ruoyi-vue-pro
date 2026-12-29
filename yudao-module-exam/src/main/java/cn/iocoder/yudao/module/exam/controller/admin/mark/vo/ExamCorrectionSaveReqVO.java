package cn.iocoder.yudao.module.exam.controller.admin.mark.vo;

import cn.iocoder.yudao.module.exam.dal.dataobject.question.ExamQuestionDO;
import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "管理后台 - 试题勘误 Request VO")
@Data
public class ExamCorrectionSaveReqVO {

    @Schema(description = "考试编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "考试编号不能为空")
    private Long examinationId;

    @Schema(description = "试题编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "试题编号不能为空")
    private Long questionId;

    @Schema(description = "是否全员满分，包含未作答的考生", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
    @NotNull(message = "是否全员满分不能为空")
    private Boolean fullScore;

    @Schema(description = "修正后的答案，不是全员满分时必填")
    private ExamQuestionDO.StandardAnswer standardAnswer;

    @Schema(description = "勘误原因", requiredMode = Schema.RequiredMode.REQUIRED, example = "教材更新")
    @NotBlank(message = "勘误原因不能为空")
    @Size(max = 200, message = "勘误原因长度不能超过 200 个字符")
    private String reason;

    @AssertTrue(message = "请填写修正后的答案")
    @JsonIgnore
    public boolean isStandardAnswerValid() {
        return !Boolean.FALSE.equals(fullScore) || standardAnswer != null;
    }

}
