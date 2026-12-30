package cn.iocoder.yudao.module.lms.controller.admin.portal.vo.catalog;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - LMS 开放报名计划 Response VO")
@Data
public class LmsPortalPlanCatalogRespVO {

    @Schema(description = "计划编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "计划名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "新员工入职培训")
    private String name;

    @Schema(description = "封面地址", example = "https://www.iocoder.cn/a.png")
    private String coverUrl;

    @Schema(description = "简介", example = "入职第一课")
    private String description;

    @Schema(description = "培训方式，参见 LmsPlanTrainModeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer trainMode;

    @Schema(description = "开始时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime startTime;

    @Schema(description = "结束时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime endTime;

    @Schema(description = "报名截止时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime enrollEndTime;

    @Schema(description = "开班后是否允许延迟报名", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
    private Boolean allowLateEnroll;

    @Schema(description = "名额上限，0 表示不限", requiredMode = Schema.RequiredMode.REQUIRED, example = "50")
    private Integer maxCount;

    @Schema(description = "已占名额人数", requiredMode = Schema.RequiredMode.REQUIRED, example = "20")
    private Integer enrolledCount;

    @Schema(description = "本人学员状态，参见 LmsPlanUserStatusEnum 枚举，为空表示未报名", example = "1")
    private Integer planUserStatus;

    @Schema(description = "本人入班来源，参见 LmsPlanUserSourceEnum 枚举", example = "2")
    private Integer planUserSource;

    // ========== 仅详情返回 ==========

    @Schema(description = "计划图文详情", example = "<p>详情</p>")
    private String content;

    @Schema(description = "课程清单")
    private List<Course> courses;

    @Schema(description = "排课清单，不含参会链接")
    private List<Schedule> schedules;

    @Schema(description = "课程")
    @Data
    public static class Course {

        @Schema(description = "课程编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
        private Long courseId;

        @Schema(description = "课程名称", example = "信息安全必修课")
        private String courseName;

        @Schema(description = "课时总数", example = "10")
        private Integer lessonCount;

        @Schema(description = "完课奖励学分", example = "1.5")
        private BigDecimal credit;

        @Schema(description = "是否必修", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
        private Boolean required;

    }

    @Schema(description = "排课")
    @Data
    public static class Schedule {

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

    }

}
