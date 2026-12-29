package cn.iocoder.yudao.module.exam.controller.admin.portal.vo.answer;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.ToString;

@Schema(description = "管理后台 - 考试中心的开考 Request VO")
@Data
public class ExamPortalAnswerStartReqVO {

    @Schema(description = "考试编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "考试编号不能为空")
    private Long examinationId;

    @Schema(description = "考场口令", example = "123456")
    @Size(max = 32, message = "考场口令长度不能超过 32 个字符")
    @ToString.Exclude
    private String password;

}
