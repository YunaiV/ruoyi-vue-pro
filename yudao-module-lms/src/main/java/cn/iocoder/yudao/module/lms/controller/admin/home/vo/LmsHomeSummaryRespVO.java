package cn.iocoder.yudao.module.lms.controller.admin.home.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY;

@Schema(description = "管理后台 - LMS 培训首页汇总 Response VO")
@Data
public class LmsHomeSummaryRespVO {

    @Schema(description = "统计时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime statTime;

    @Schema(description = "已发布课程数", requiredMode = Schema.RequiredMode.REQUIRED, example = "86")
    private Long publishedCourseCount;

    @Schema(description = "本月新增课程数", requiredMode = Schema.RequiredMode.REQUIRED, example = "6")
    private Long newCourseCount;

    @Schema(description = "总课时数", requiredMode = Schema.RequiredMode.REQUIRED, example = "642")
    private Long lessonCount;

    @Schema(description = "启用讲师数", requiredMode = Schema.RequiredMode.REQUIRED, example = "28")
    private Long lecturerCount;

    @Schema(description = "进行中培训计划数", requiredMode = Schema.RequiredMode.REQUIRED, example = "19")
    private Long runningPlanCount;

    @Schema(description = "进行中培训计划的参训人次", requiredMode = Schema.RequiredMode.REQUIRED, example = "1420")
    private Long planUserCount;

    @Schema(description = "培训计划结业率百分比，没有参训记录时为空", example = "82.4")
    private BigDecimal planFinishRate;

    @Schema(description = "年度累计有效学习时长，单位：秒", requiredMode = Schema.RequiredMode.REQUIRED, example = "36000")
    private Long effectiveDuration;

    @Schema(description = "30 天内到期证书数", requiredMode = Schema.RequiredMode.REQUIRED, example = "36")
    private Long expiringCertificateCount;

    @Schema(description = "待批改作业数", requiredMode = Schema.RequiredMode.REQUIRED, example = "18")
    private Long pendingHomeworkCount;

    @Schema(description = "待回复答疑数", requiredMode = Schema.RequiredMode.REQUIRED, example = "9")
    private Long pendingQaCount;

    @Schema(description = "近 30 天趋势", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<Trend> trends;

    @Schema(description = "部门完课率排行", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<DeptRank> deptRanks;

    @Schema(description = "热门课程", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<HotCourse> hotCourses;

    @Schema(description = "每日趋势")
    @Data
    public static class Trend {

        @Schema(description = "日期", requiredMode = Schema.RequiredMode.REQUIRED, example = "2026-12-01")
        @JsonFormat(pattern = FORMAT_YEAR_MONTH_DAY)
        private LocalDate date;

        @Schema(description = "完课人次", requiredMode = Schema.RequiredMode.REQUIRED, example = "10")
        private Long finishCount;

        @Schema(description = "新增选课数", requiredMode = Schema.RequiredMode.REQUIRED, example = "20")
        private Long enrollCount;

    }

    @Schema(description = "部门完课率")
    @Data
    public static class DeptRank {

        @Schema(description = "部门编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
        private Long deptId;

        @Schema(description = "部门名称", example = "研发部")
        private String deptName;

        @Schema(description = "完课人次", requiredMode = Schema.RequiredMode.REQUIRED, example = "10")
        private Long finishCount;

        @Schema(description = "选课人次", requiredMode = Schema.RequiredMode.REQUIRED, example = "20")
        private Long totalCount;

        @Schema(description = "完课率百分比", requiredMode = Schema.RequiredMode.REQUIRED, example = "50.0")
        private BigDecimal finishRate;

    }

    @Schema(description = "热门课程")
    @Data
    public static class HotCourse {

        @Schema(description = "课程编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
        private Long courseId;

        @Schema(description = "课程名称", example = "信息安全必修课")
        private String courseName;

        @Schema(description = "选课人次", requiredMode = Schema.RequiredMode.REQUIRED, example = "842")
        private Long enrollCount;

        @Schema(description = "完课人次", requiredMode = Schema.RequiredMode.REQUIRED, example = "600")
        private Long finishCount;

        @Schema(description = "完课率百分比", requiredMode = Schema.RequiredMode.REQUIRED, example = "71.3")
        private BigDecimal finishRate;

    }

}
