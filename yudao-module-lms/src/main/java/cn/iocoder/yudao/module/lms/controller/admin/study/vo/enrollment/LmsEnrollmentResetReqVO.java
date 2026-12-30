package cn.iocoder.yudao.module.lms.controller.admin.study.vo.enrollment;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - LMS 批量重置选课学习记录 Request VO")
@Data
public class LmsEnrollmentResetReqVO {

    @Schema(description = "选课编号列表", requiredMode = Schema.RequiredMode.REQUIRED, example = "[1024, 1025]")
    @NotEmpty(message = "选课编号不能为空")
    @Size(max = 100, message = "单次最多重置 100 条选课")
    private List<Long> ids;

}
