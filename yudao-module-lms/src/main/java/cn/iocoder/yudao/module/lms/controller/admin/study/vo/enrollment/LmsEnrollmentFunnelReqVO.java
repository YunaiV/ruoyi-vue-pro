package cn.iocoder.yudao.module.lms.controller.admin.study.vo.enrollment;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Data;

@Schema(description = "管理后台 - LMS 完课转化漏斗 Request VO")
@Data
public class LmsEnrollmentFunnelReqVO {

    @Schema(description = "课程编号；传入时返回逐课时流失分布", example = "1024")
    private Long courseId;

    @Schema(description = "培训计划编号；传入且未传课程编号时返回计划内逐课程完课分布", example = "1")
    private Long planId;

    @Schema(description = "部门编号，包含子部门", example = "1")
    private Long deptId;

    @Schema(description = "静默天数阈值，为空时默认 7 天", example = "7")
    @Min(value = 1, message = "静默天数阈值不能小于 1")
    @Max(value = 365, message = "静默天数阈值不能大于 365")
    private Integer silentDays;

}
