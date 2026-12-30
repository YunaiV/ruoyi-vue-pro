package cn.iocoder.yudao.module.exam.controller.admin.home.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - 考试首页 Response VO；没有考试查询权限时，只返回待阅卷相关的数据")
@Data
public class ExamHomeRespVO {

    // ========== 待阅卷 ==========

    @Schema(description = "待阅卷的答卷数", requiredMode = Schema.RequiredMode.REQUIRED, example = "18")
    private Long markingCount;

    @Schema(description = "待阅卷是否统计全部；否则只统计本人负责的考试", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
    private Boolean markingQueryAll;

    @Schema(description = "待阅卷的考试列表，最多 5 场", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<MarkingExam> markingExams;

    // ========== 概览 ==========

    @Schema(description = "进行中的考试数", example = "3")
    private Integer ongoingExamCount;

    @Schema(description = "正在答题的答卷数", example = "42")
    private Long answeringCount;

    @Schema(description = "启用题库中，启用的试题数", example = "386")
    private Long questionCount;

    @Schema(description = "启用的题库数", example = "4")
    private Integer bankCount;

    @Schema(description = "本月颁发的证书数，不包含已吊销", example = "126")
    private Long monthCertificateCount;

    @Schema(description = "30 天内到期的证书数", example = "5")
    private Long expiringCertificateCount;

    @Schema(description = "近 30 天的趋势")
    private List<Trend> trends;

    @Schema(description = "进行中的考试列表，最多 5 场")
    private List<OngoingExam> ongoingExams;

    @Schema(description = "热门考试列表，最多 5 场")
    private List<HotExam> hotExams;

    @Schema(description = "热门题库列表，最多 5 个")
    private List<HotBank> hotBanks;

    @Schema(description = "趋势")
    @Data
    public static class Trend {

        @Schema(description = "日期，格式为 yyyy-MM-dd", requiredMode = Schema.RequiredMode.REQUIRED, example = "2026-12-24")
        private String date;

        @Schema(description = "参考人次，按交卷时间统计", requiredMode = Schema.RequiredMode.REQUIRED, example = "30")
        private Long submitCount;

        @Schema(description = "已出分的人次", requiredMode = Schema.RequiredMode.REQUIRED, example = "28")
        private Long finishedCount;

        @Schema(description = "及格率，单位：%；当天没有出分时为空，和 0% 区分", example = "92.86")
        private BigDecimal passRate;

    }

    @Schema(description = "进行中的考试")
    @Data
    public static class OngoingExam {

        @Schema(description = "考试编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
        private Long id;

        @Schema(description = "考试名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "安全生产考核")
        private String name;

        @Schema(description = "截止时间", requiredMode = Schema.RequiredMode.REQUIRED)
        private LocalDateTime endTime;

        @Schema(description = "应考人数", requiredMode = Schema.RequiredMode.REQUIRED, example = "120")
        private Long candidateCount;

        @Schema(description = "正在答题的答卷数", requiredMode = Schema.RequiredMode.REQUIRED, example = "34")
        private Long answeringCount;

        @Schema(description = "已交卷的答卷数", requiredMode = Schema.RequiredMode.REQUIRED, example = "68")
        private Long submittedCount;

    }

    @Schema(description = "待阅卷的考试")
    @Data
    public static class MarkingExam {

        @Schema(description = "考试编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
        private Long id;

        @Schema(description = "考试名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "安全生产考核")
        private String name;

        @Schema(description = "待阅卷的答卷数", requiredMode = Schema.RequiredMode.REQUIRED, example = "18")
        private Long markingCount;

        @Schema(description = "最早的交卷时间", requiredMode = Schema.RequiredMode.REQUIRED)
        private LocalDateTime firstSubmitTime;

    }

    @Schema(description = "热门考试")
    @Data
    public static class HotExam {

        @Schema(description = "考试编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
        private Long id;

        @Schema(description = "考试名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "安全生产考核")
        private String name;

        @Schema(description = "参考人数", requiredMode = Schema.RequiredMode.REQUIRED, example = "36")
        private Long attemptUserCount;

        @Schema(description = "收藏人数", requiredMode = Schema.RequiredMode.REQUIRED, example = "12")
        private Long favoriteCount;

    }

    @Schema(description = "热门题库")
    @Data
    public static class HotBank {

        @Schema(description = "题库编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
        private Long id;

        @Schema(description = "题库名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "安全知识题库")
        private String name;

        @Schema(description = "刷题人数", requiredMode = Schema.RequiredMode.REQUIRED, example = "36")
        private Long practiceUserCount;

        @Schema(description = "收藏人数", requiredMode = Schema.RequiredMode.REQUIRED, example = "12")
        private Long favoriteCount;

    }

}
