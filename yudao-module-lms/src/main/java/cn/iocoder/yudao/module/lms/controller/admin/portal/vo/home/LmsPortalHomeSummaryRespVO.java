package cn.iocoder.yudao.module.lms.controller.admin.portal.vo.home;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY;

@Schema(description = "管理后台 - LMS 学习中心首页汇总 Response VO")
@Data
public class LmsPortalHomeSummaryRespVO {

    @Schema(description = "学习中课程数，包含未开始", requiredMode = Schema.RequiredMode.REQUIRED, example = "3")
    private Integer learningCourseCount;

    @Schema(description = "已完成课程数", requiredMode = Schema.RequiredMode.REQUIRED, example = "8")
    private Integer finishedCourseCount;

    @Schema(description = "累计有效学习时长，单位：秒", requiredMode = Schema.RequiredMode.REQUIRED, example = "36000")
    private Long totalEffectiveDuration;

    @Schema(description = "本年度学分", requiredMode = Schema.RequiredMode.REQUIRED, example = "12.5")
    private BigDecimal yearCredit;

    @Schema(description = "有效证书数，不含已撤销与已过期", requiredMode = Schema.RequiredMode.REQUIRED, example = "2")
    private Long certificateCount;

    @Schema(description = "连续学习天数，截止今天或昨天", requiredMode = Schema.RequiredMode.REQUIRED, example = "5")
    private Integer streakDays;

    @Schema(description = "继续学习的课程，没有未完成课程时为空")
    private CourseCard resumeCourse;

    @Schema(description = "学习中的课程", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<CourseCard> learningCourses;

    @Schema(description = "近期排课", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<ScheduleItem> upcomingSchedules;

    @Schema(description = "近 90 天学习热力图，只包含有学习的日期", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<DailyActivity> activityHeatmap;

    @Schema(description = "课程卡片")
    @Data
    public static class CourseCard {

        @Schema(description = "选课编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
        private Long enrollmentId;

        @Schema(description = "课程编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
        private Long courseId;

        @Schema(description = "课程名称", example = "信息安全必修课")
        private String courseName;

        @Schema(description = "封面图地址", example = "https://www.iocoder.cn/a.png")
        private String coverUrl;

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

        @Schema(description = "课时总数", example = "10")
        private Integer lessonCount;

        @Schema(description = "最近学习课时编号", example = "1024")
        private Long lastLessonId;

        @Schema(description = "最近学习课时名称", example = "第一课")
        private String lastLessonName;

        @Schema(description = "最近学习时间")
        private LocalDateTime lastStudyTime;

    }

    @Schema(description = "近期排课")
    @Data
    public static class ScheduleItem {

        @Schema(description = "排课编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
        private Long scheduleId;

        @Schema(description = "计划编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
        private Long planId;

        @Schema(description = "计划名称", example = "新员工入职培训")
        private String planName;

        @Schema(description = "日程标题", requiredMode = Schema.RequiredMode.REQUIRED, example = "开班典礼")
        private String title;

        @Schema(description = "排课类型，参见 LmsPlanScheduleTypeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
        private Integer type;

        @Schema(description = "开始时间", requiredMode = Schema.RequiredMode.REQUIRED)
        private LocalDateTime startTime;

        @Schema(description = "结束时间", requiredMode = Schema.RequiredMode.REQUIRED)
        private LocalDateTime endTime;

        @Schema(description = "线下地点", example = "A 座 301")
        private String location;

        @Schema(description = "直播参会链接", example = "https://meeting.example.com/1")
        private String liveUrl;

        @Schema(description = "本人考勤状态，参见 LmsAttendanceStatusEnum 枚举，为空表示未签到", example = "1")
        private Integer attendanceStatus;

        @Schema(description = "当前是否允许签到", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
        private Boolean signInOpen;

    }

    @Schema(description = "每日学习活跃")
    @Data
    public static class DailyActivity {

        @Schema(description = "日期", requiredMode = Schema.RequiredMode.REQUIRED, example = "2026-12-01")
        @JsonFormat(pattern = FORMAT_YEAR_MONTH_DAY)
        private LocalDate date;

        @Schema(description = "活跃课时数", requiredMode = Schema.RequiredMode.REQUIRED, example = "3")
        private Integer count;

    }

}
