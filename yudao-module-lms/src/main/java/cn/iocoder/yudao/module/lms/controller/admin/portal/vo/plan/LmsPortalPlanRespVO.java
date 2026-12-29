package cn.iocoder.yudao.module.lms.controller.admin.portal.vo.plan;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - LMS 我的计划 Response VO")
@Data
public class LmsPortalPlanRespVO {

    @Schema(description = "计划编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long planId;

    @Schema(description = "计划名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "新员工入职培训")
    private String name;

    @Schema(description = "封面地址", example = "https://www.iocoder.cn/a.png")
    private String coverUrl;

    @Schema(description = "简介", example = "入职第一课")
    private String description;

    @Schema(description = "班务公告", example = "周五统一开班")
    private String notice;

    @Schema(description = "班务公告发布时间")
    private LocalDateTime noticeTime;

    @Schema(description = "培训方式，参见 LmsPlanTrainModeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer trainMode;

    @Schema(description = "开始时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime startTime;

    @Schema(description = "结束时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime endTime;

    @Schema(description = "计划状态，参见 LmsPlanStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer planStatus;

    @Schema(description = "学员状态，参见 LmsPlanUserStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer status;

    @Schema(description = "入班来源，参见 LmsPlanUserSourceEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer source;

    @Schema(description = "必修进度", requiredMode = Schema.RequiredMode.REQUIRED, example = "60")
    private Integer progress;

    @Schema(description = "结业时间")
    private LocalDateTime finishTime;

    @Schema(description = "课程清单", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<Course> courses;

    @Schema(description = "排课清单", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<Schedule> schedules;

    @Schema(description = "课程")
    @Data
    public static class Course {

        @Schema(description = "课程编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
        private Long courseId;

        @Schema(description = "课程名称", example = "信息安全必修课")
        private String courseName;

        @Schema(description = "是否必修", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
        private Boolean required;

        @Schema(description = "选课编号", example = "1024")
        private Long enrollmentId;

        @Schema(description = "选课状态，参见 LmsEnrollmentStatusEnum 枚举", example = "10")
        private Integer status;

        @Schema(description = "进度百分比", example = "60.00")
        private BigDecimal progress;

    }

    @Schema(description = "排课")
    @Data
    public static class Schedule {

        @Schema(description = "排课编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
        private Long id;

        @Schema(description = "日程标题", requiredMode = Schema.RequiredMode.REQUIRED, example = "开班典礼")
        private String title;

        @Schema(description = "排课类型，参见 LmsPlanScheduleTypeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
        private Integer type;

        @Schema(description = "是否必到场次", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
        private Boolean required;

        @Schema(description = "开始时间", requiredMode = Schema.RequiredMode.REQUIRED)
        private LocalDateTime startTime;

        @Schema(description = "结束时间", requiredMode = Schema.RequiredMode.REQUIRED)
        private LocalDateTime endTime;

        @Schema(description = "讲师姓名", example = "张三")
        private String lecturerName;

        @Schema(description = "线下地点", example = "A 座 301")
        private String location;

        @Schema(description = "参会链接", example = "https://meeting.example.com/1")
        private String joinUrl;

        @Schema(description = "回放地址", example = "https://meeting.example.com/replay/1")
        private String replayUrl;

        @Schema(description = "排课状态，参见 LmsPlanScheduleStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "0")
        private Integer status;

        @Schema(description = "本人考勤状态，参见 LmsAttendanceStatusEnum 枚举，为空表示未签到", example = "1")
        private Integer attendanceStatus;

        @Schema(description = "当前是否允许签到", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
        private Boolean signInOpen;

    }

}
