package cn.iocoder.yudao.module.lms.controller.admin.study.vo.lesson;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Schema(description = "管理后台 - LMS 重置单课时学习记录 Request VO")
@Data
public class LmsLessonRecordResetReqVO {

    @Schema(description = "选课编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "选课编号不能为空")
    private Long enrollmentId;

    @Schema(description = "课时编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "2048")
    @NotNull(message = "课时编号不能为空")
    private Long lessonId;

}
