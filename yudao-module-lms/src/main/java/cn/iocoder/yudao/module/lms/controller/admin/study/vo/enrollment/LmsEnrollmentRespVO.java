package cn.iocoder.yudao.module.lms.controller.admin.study.vo.enrollment;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - LMS 选课 Response VO")
@Data
public class LmsEnrollmentRespVO {

    @Schema(description = "选课编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "学员用户编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Long userId;

    @Schema(description = "学员昵称", example = "张三")
    private String nickname;

    @Schema(description = "选课时部门编号", example = "1")
    private Long deptId;

    @Schema(description = "部门名称", example = "研发部")
    private String deptName;

    @Schema(description = "课程编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long courseId;

    @Schema(description = "课程名称", example = "信息安全必修课")
    private String courseName;

    @Schema(description = "计划编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "0")
    private Long planId;

    @Schema(description = "计划名称", example = "新员工入职培训")
    private String planName;

    @Schema(description = "选课状态，参见 LmsEnrollmentStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "10")
    private Integer status;

    @Schema(description = "进度百分比", requiredMode = Schema.RequiredMode.REQUIRED, example = "60.00")
    private BigDecimal progress;

    @Schema(description = "完成课时数", requiredMode = Schema.RequiredMode.REQUIRED, example = "6")
    private Integer finishedLessonCount;

    @Schema(description = "课时总数", example = "10")
    private Integer lessonCount;

    @Schema(description = "有效学习时长，单位：秒", requiredMode = Schema.RequiredMode.REQUIRED, example = "3600")
    private Integer effectiveDuration;

    @Schema(description = "截止时间")
    private LocalDateTime deadline;

    @Schema(description = "首次学习时间")
    private LocalDateTime startTime;

    @Schema(description = "最近学习时间")
    private LocalDateTime lastStudyTime;

    @Schema(description = "完成时间")
    private LocalDateTime finishTime;

    @Schema(description = "选课时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime createTime;

}
