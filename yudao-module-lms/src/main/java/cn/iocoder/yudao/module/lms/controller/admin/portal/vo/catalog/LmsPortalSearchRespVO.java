package cn.iocoder.yudao.module.lms.controller.admin.portal.vo.catalog;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - LMS 学习中心统一检索 Response VO")
@Data
public class LmsPortalSearchRespVO {

    @Schema(description = "命中的课程列表", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<CourseItem> courses;

    @Schema(description = "命中的课时列表", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<LessonItem> lessons;

    @Schema(description = "命中的培训计划列表", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<PlanItem> plans;

    @Schema(description = "课程")
    @Data
    public static class CourseItem {

        @Schema(description = "课程编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
        private Long id;

        @Schema(description = "课程名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "信息安全必修课")
        private String name;

        @Schema(description = "封面图 URL", example = "https://www.iocoder.cn/a.png")
        private String coverUrl;

        @Schema(description = "课程短简介", example = "全员必修")
        private String introduction;

        @Schema(description = "课时总数", requiredMode = Schema.RequiredMode.REQUIRED, example = "10")
        private Integer lessonCount;

        @Schema(description = "完课奖励学分", requiredMode = Schema.RequiredMode.REQUIRED, example = "1.5")
        private BigDecimal credit;

        @Schema(description = "学习人次", requiredMode = Schema.RequiredMode.REQUIRED, example = "100")
        private Integer studentCount;

        @Schema(description = "是否即将上线预告中", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
        private Boolean upcoming;

        @Schema(description = "本人有效选课编号，为空表示未选课", example = "2048")
        private Long enrollmentId;

    }

    @Schema(description = "课时")
    @Data
    public static class LessonItem {

        @Schema(description = "课时编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
        private Long lessonId;

        @Schema(description = "课时名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "密码安全")
        private String lessonName;

        @Schema(description = "课时类型，参见 LmsLessonTypeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
        private Integer lessonType;

        @Schema(description = "课时时长，单位：秒", requiredMode = Schema.RequiredMode.REQUIRED, example = "600")
        private Integer duration;

        @Schema(description = "是否允许未选课试看", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
        private Boolean preview;

        @Schema(description = "课程编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "2048")
        private Long courseId;

        @Schema(description = "课程名称", example = "信息安全必修课")
        private String courseName;

        @Schema(description = "章节名称", example = "第一章")
        private String chapterName;

        @Schema(description = "正文命中片段，已去除 HTML 标签", example = "...设置高强度密码...")
        private String snippet;

        @Schema(description = "本人有效选课编号，为空表示未选课", example = "4096")
        private Long enrollmentId;

    }

    @Schema(description = "培训计划")
    @Data
    public static class PlanItem {

        @Schema(description = "计划编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
        private Long id;

        @Schema(description = "计划名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "新员工入职培训")
        private String name;

        @Schema(description = "简介", example = "入职第一课")
        private String description;

        @Schema(description = "培训方式，参见 LmsPlanTrainModeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
        private Integer trainMode;

        @Schema(description = "开始时间", requiredMode = Schema.RequiredMode.REQUIRED)
        private LocalDateTime startTime;

        @Schema(description = "结束时间", requiredMode = Schema.RequiredMode.REQUIRED)
        private LocalDateTime endTime;

        @Schema(description = "已占名额人数", requiredMode = Schema.RequiredMode.REQUIRED, example = "20")
        private Integer enrolledCount;

        @Schema(description = "名额上限，0 表示不限", requiredMode = Schema.RequiredMode.REQUIRED, example = "50")
        private Integer maxCount;

        @Schema(description = "本人学员状态，参见 LmsPlanUserStatusEnum 枚举，为空表示未报名", example = "1")
        private Integer planUserStatus;

    }

}
