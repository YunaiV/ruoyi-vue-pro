package cn.iocoder.yudao.module.lms.controller.admin.study.vo.enrollment;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - LMS 单课程批量指派学员 Request VO")
@Data
public class LmsEnrollmentAssignReqVO {

    @Schema(description = "课程编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "课程编号不能为空")
    private Long courseId;

    @Schema(description = "学员用户编号列表", requiredMode = Schema.RequiredMode.REQUIRED, example = "[1, 2]")
    @NotEmpty(message = "学员不能为空")
    @Size(max = 500, message = "单次最多指派 500 名学员")
    private List<Long> userIds;

    @Schema(description = "学习截止时间")
    private LocalDateTime deadline;

}
