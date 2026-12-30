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

    @Schema(description = "进行中培训计划数", requiredMode = Schema.RequiredMode.REQUIRED, example = "19")
    private Long runningPlanCount;

    @Schema(description = "培训计划结业率百分比，没有参训记录时为空", example = "82.4")
    private BigDecimal planFinishRate;

    @Schema(description = "年度累计有效学习时长，单位：秒", requiredMode = Schema.RequiredMode.REQUIRED, example = "36000")
    private Long effectiveDuration;

    @Schema(description = "近 30 天趋势", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<Trend> trends;

    @Schema(description = "部门完课率排行", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<DeptRank> deptRanks;

    @Schema(description = "热门课程", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<HotCourse> hotCourses;

    @Schema(description = "学习时长 Top 学员", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<TopLearner> topLearners;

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

    @Schema(description = "学习时长 Top 学员")
    @Data
    public static class TopLearner {

        @Schema(description = "学员用户编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
        private Long userId;

        @Schema(description = "学员昵称", example = "张三")
        private String nickname;

        @Schema(description = "部门名称", example = "研发部")
        private String deptName;

        @Schema(description = "有效学习时长，单位：秒", requiredMode = Schema.RequiredMode.REQUIRED, example = "36000")
        private Long effectiveDuration;

        @Schema(description = "完成课程数", requiredMode = Schema.RequiredMode.REQUIRED, example = "8")
        private Long finishedCourseCount;

        @Schema(description = "选课总数", requiredMode = Schema.RequiredMode.REQUIRED, example = "10")
        private Long totalCourseCount;

    }

}
