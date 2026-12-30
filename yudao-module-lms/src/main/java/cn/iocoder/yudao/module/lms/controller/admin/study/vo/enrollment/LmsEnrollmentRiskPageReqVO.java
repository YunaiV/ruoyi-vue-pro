package cn.iocoder.yudao.module.lms.controller.admin.study.vo.enrollment;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.lms.enums.study.LmsEnrollmentRiskTypeEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Data;

@Schema(description = "管理后台 - LMS 静默与风险学员分页 Request VO")
@Data
public class LmsEnrollmentRiskPageReqVO extends PageParam {

    @Schema(description = "课程编号", example = "1024")
    private Long courseId;

    @Schema(description = "培训计划编号，0 表示自主选课", example = "1")
    private Long planId;

    @Schema(description = "部门编号，包含子部门", example = "1")
    private Long deptId;

    @Schema(description = "学员昵称，模糊匹配", example = "张")
    private String nickname;

    @Schema(description = "静默天数阈值，为空时默认 7 天", example = "7")
    @Min(value = 1, message = "静默天数阈值不能小于 1")
    @Max(value = 365, message = "静默天数阈值不能大于 365")
    private Integer silentDays;

    @Schema(description = "风险类型，参见 LmsEnrollmentRiskTypeEnum 枚举；为空时返回命中任一风险类型的选课", example = "1")
    @InEnum(value = LmsEnrollmentRiskTypeEnum.class, message = "风险类型必须是 {value}")
    private Integer riskType;

}
