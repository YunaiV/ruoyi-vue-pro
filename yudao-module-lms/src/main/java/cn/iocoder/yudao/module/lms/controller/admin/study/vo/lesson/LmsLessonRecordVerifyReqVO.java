package cn.iocoder.yudao.module.lms.controller.admin.study.vo.lesson;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "管理后台 - LMS 课时人工核销 Request VO")
@Data
public class LmsLessonRecordVerifyReqVO {

    @Schema(description = "选课编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "选课编号不能为空")
    private Long enrollmentId;

    @Schema(description = "课时编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "课时编号不能为空")
    private Long lessonId;

    @Schema(description = "核销原因", requiredMode = Schema.RequiredMode.REQUIRED, example = "线下已完成")
    @NotBlank(message = "核销原因不能为空")
    @Size(max = 255, message = "核销原因长度不能超过 255 个字符")
    private String reason;

}
