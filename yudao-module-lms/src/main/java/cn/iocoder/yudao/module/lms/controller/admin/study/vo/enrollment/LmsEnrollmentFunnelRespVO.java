package cn.iocoder.yudao.module.lms.controller.admin.study.vo.enrollment;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

@Schema(description = "管理后台 - LMS 完课转化漏斗 Response VO")
@Data
public class LmsEnrollmentFunnelRespVO {

    @Schema(description = "有效选课总数，不含退课与试学", requiredMode = Schema.RequiredMode.REQUIRED, example = "100")
    private Integer enrolledCount;

    @Schema(description = "已开课人数，即学习中与已完成", requiredMode = Schema.RequiredMode.REQUIRED, example = "80")
    private Integer startedCount;

    @Schema(description = "进度过半人数，即进度不低于 50% 或已完成", requiredMode = Schema.RequiredMode.REQUIRED, example = "60")
    private Integer halfFinishedCount;

    @Schema(description = "已完课人数", requiredMode = Schema.RequiredMode.REQUIRED, example = "40")
    private Integer finishedCount;

    @Schema(description = "开课转化率，单位：%", requiredMode = Schema.RequiredMode.REQUIRED, example = "80.00")
    private BigDecimal startRate;

    @Schema(description = "过半转化率，单位：%", requiredMode = Schema.RequiredMode.REQUIRED, example = "60.00")
    private BigDecimal halfFinishRate;

    @Schema(description = "完课转化率，单位：%", requiredMode = Schema.RequiredMode.REQUIRED, example = "40.00")
    private BigDecimal finishRate;

    @Schema(description = "静默未学人数", requiredMode = Schema.RequiredMode.REQUIRED, example = "10")
    private Integer silentCount;

    @Schema(description = "已逾期人数", requiredMode = Schema.RequiredMode.REQUIRED, example = "5")
    private Integer overdueCount;

    @Schema(description = "临期预警人数", requiredMode = Schema.RequiredMode.REQUIRED, example = "3")
    private Integer expiringCount;

    @Schema(description = "风险总人数，命中任一风险类型的去重选课数", requiredMode = Schema.RequiredMode.REQUIRED, example = "15")
    private Integer riskCount;

    @Schema(description = "生效的静默天数阈值", requiredMode = Schema.RequiredMode.REQUIRED, example = "7")
    private Integer silentDays;

    @Schema(description = "单课程逐课时流失分布，按章节与课时顺序；未传课程编号时为空列表", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<LessonDropoff> lessonDropoffs;

    @Schema(description = "培训计划内逐课程完课分布，按计划课程顺序；未传计划编号或传入课程编号时为空列表", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<CourseDropoff> courseDropoffs;

    @Schema(description = "逐课时流失")
    @Data
    public static class LessonDropoff {

        @Schema(description = "课时编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "2048")
        private Long lessonId;

        @Schema(description = "课时名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "消防器材使用")
        private String lessonName;

        @Schema(description = "章节名称", example = "第一章 消防安全")
        private String chapterName;

        @Schema(description = "开始学习人数", requiredMode = Schema.RequiredMode.REQUIRED, example = "70")
        private Integer startedCount;

        @Schema(description = "完成人数", requiredMode = Schema.RequiredMode.REQUIRED, example = "60")
        private Integer finishedCount;

        @Schema(description = "完成率，单位：%", requiredMode = Schema.RequiredMode.REQUIRED, example = "60.00")
        private BigDecimal finishRate;

        @Schema(description = "流失人数；第 1 课时为有效选课总数减完成人数，后续为上一课时完成人数减本课时完成人数", requiredMode = Schema.RequiredMode.REQUIRED, example = "10")
        private Integer dropoffCount;

    }

    @Schema(description = "计划内逐课程完课")
    @Data
    public static class CourseDropoff {

        @Schema(description = "课程编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
        private Long courseId;

        @Schema(description = "课程名称", example = "信息安全必修课")
        private String courseName;

        @Schema(description = "是否必修", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
        private Boolean required;

        @Schema(description = "有效选课数", requiredMode = Schema.RequiredMode.REQUIRED, example = "100")
        private Integer enrolledCount;

        @Schema(description = "已开课人数", requiredMode = Schema.RequiredMode.REQUIRED, example = "80")
        private Integer startedCount;

        @Schema(description = "已完课人数", requiredMode = Schema.RequiredMode.REQUIRED, example = "40")
        private Integer finishedCount;

        @Schema(description = "完课率，单位：%", requiredMode = Schema.RequiredMode.REQUIRED, example = "40.00")
        private BigDecimal finishRate;

    }

}
