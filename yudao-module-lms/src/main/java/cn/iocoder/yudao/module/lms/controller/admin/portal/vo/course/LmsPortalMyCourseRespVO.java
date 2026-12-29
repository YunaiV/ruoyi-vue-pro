package cn.iocoder.yudao.module.lms.controller.admin.portal.vo.course;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - LMS 我的课程 Response VO")
@Data
public class LmsPortalMyCourseRespVO {

    @Schema(description = "选课编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long enrollmentId;

    @Schema(description = "课程编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long courseId;

    @Schema(description = "课程名称", example = "信息安全必修课")
    private String courseName;

    @Schema(description = "封面图地址", example = "https://www.iocoder.cn/a.png")
    private String coverUrl;

    @Schema(description = "课时总数", example = "10")
    private Integer lessonCount;

    @Schema(description = "计划编号，0 表示自主选课", requiredMode = Schema.RequiredMode.REQUIRED, example = "0")
    private Long planId;

    @Schema(description = "计划名称", example = "新员工入职培训")
    private String planName;

    @Schema(description = "选课状态，参见 LmsEnrollmentStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "10")
    private Integer status;

    @Schema(description = "进度百分比", requiredMode = Schema.RequiredMode.REQUIRED, example = "60.00")
    private BigDecimal progress;

    @Schema(description = "完成课时数", requiredMode = Schema.RequiredMode.REQUIRED, example = "6")
    private Integer finishedLessonCount;

    @Schema(description = "最近学习课时编号", example = "1024")
    private Long lastLessonId;

    @Schema(description = "截止时间")
    private LocalDateTime deadline;

    @Schema(description = "最近学习时间")
    private LocalDateTime lastStudyTime;

    @Schema(description = "完成时间")
    private LocalDateTime finishTime;

    @Schema(description = "是否已收藏", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
    private Boolean favorite;

}
