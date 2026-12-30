package cn.iocoder.yudao.module.lms.controller.admin.study.vo.enrollment;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - LMS 修改选课截止时间 Request VO")
@Data
public class LmsEnrollmentUpdateDeadlineReqVO {

    @Schema(description = "选课编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "选课编号不能为空")
    private Long id;

    @Schema(description = "学习截止时间；为空表示不限")
    private LocalDateTime deadline;

}
