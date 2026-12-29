package cn.iocoder.yudao.module.lms.controller.admin.plan.vo.course;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - LMS 培训计划课程 Response VO")
@Data
public class LmsPlanCourseRespVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "计划编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long planId;

    @Schema(description = "课程编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long courseId;

    @Schema(description = "课程名称", example = "信息安全必修课")
    private String courseName;

    @Schema(description = "课程状态，参见 LmsCourseStatusEnum 枚举", example = "1")
    private Integer courseStatus;

    @Schema(description = "课时总数", example = "10")
    private Integer lessonCount;

    @Schema(description = "完课奖励学分", example = "1.5")
    private BigDecimal credit;

    @Schema(description = "是否必修", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
    private Boolean required;

    @Schema(description = "学习顺序", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer sort;

    @Schema(description = "课程截止时间")
    private LocalDateTime deadlineTime;

}
