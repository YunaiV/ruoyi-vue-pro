package cn.iocoder.yudao.module.lms.controller.admin.study.vo.enrollment;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Schema(description = "管理后台 - LMS 选课操作 Request VO")
@Data
public class LmsEnrollmentIdReqVO {

    @Schema(description = "选课编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "选课编号不能为空")
    private Long id;

}
