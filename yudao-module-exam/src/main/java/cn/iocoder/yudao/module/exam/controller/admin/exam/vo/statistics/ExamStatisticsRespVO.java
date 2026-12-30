package cn.iocoder.yudao.module.exam.controller.admin.exam.vo.statistics;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.List;

@Schema(description = "管理后台 - 考情统计 Response VO")
@Data
public class ExamStatisticsRespVO {

    @Schema(description = "总体统计", requiredMode = Schema.RequiredMode.REQUIRED)
    private Overview overview;

    @Schema(description = "得分率分段列表", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<ScoreRange> scoreRanges;

    @Schema(description = "部门统计列表，按考生当前的部门统计", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<Dept> depts;

    @Schema(description = "单题统计列表", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<Question> questions;

    @Schema(description = "总体统计")
    @Data
    public static class Overview {

        @Schema(description = "应考人数", requiredMode = Schema.RequiredMode.REQUIRED, example = "120")
        private Integer candidateCount;

        @Schema(description = "实考人数", requiredMode = Schema.RequiredMode.REQUIRED, example = "110")
        private Integer attendCount;

        @Schema(description = "缺考人数", requiredMode = Schema.RequiredMode.REQUIRED, example = "10")
        private Integer absentCount;

        @Schema(description = "及格人数", requiredMode = Schema.RequiredMode.REQUIRED, example = "100")
        private Integer passCount;

        @Schema(description = "不及格人数", requiredMode = Schema.RequiredMode.REQUIRED, example = "9")
        private Integer failCount;

        @Schema(description = "违纪人数", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
        private Integer violationCount;

        @Schema(description = "及格率，单位：%；没有出分的考生时为空", example = "90.91")
        private BigDecimal passRate;

        @Schema(description = "平均分，不包含违纪", example = "82.5")
        private BigDecimal avgScore;

        @Schema(description = "最高分", example = "100")
        private BigDecimal maxScore;

        @Schema(description = "最低分", example = "40")
        private BigDecimal minScore;

        @Schema(description = "总体标准差，不包含违纪；没有出分的考生时为空", example = "12.35")
        private BigDecimal sdScore;

        @Schema(description = "切屏总次数", requiredMode = Schema.RequiredMode.REQUIRED, example = "15")
        private Long switchCount;

        @Schema(description = "监考警告总次数", requiredMode = Schema.RequiredMode.REQUIRED, example = "3")
        private Long warnCount;

    }

    @Schema(description = "得分率分段")
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ScoreRange {

        @Schema(description = "分段名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "60% ~ 70%")
        private String name;

        @Schema(description = "人数", requiredMode = Schema.RequiredMode.REQUIRED, example = "20")
        private Integer count;

    }

    @Schema(description = "部门统计")
    @Data
    public static class Dept {

        @Schema(description = "部门编号", example = "100")
        private Long deptId;

        @Schema(description = "部门名称", example = "生产制造部")
        private String deptName;

        @Schema(description = "应考人数", requiredMode = Schema.RequiredMode.REQUIRED, example = "30")
        private Integer candidateCount;

        @Schema(description = "实考人数", requiredMode = Schema.RequiredMode.REQUIRED, example = "28")
        private Integer attendCount;

        @Schema(description = "及格人数", requiredMode = Schema.RequiredMode.REQUIRED, example = "25")
        private Integer passCount;

        @Schema(description = "及格率，单位：%", example = "89.29")
        private BigDecimal passRate;

        @Schema(description = "平均分", example = "82.5")
        private BigDecimal avgScore;

    }

    @Schema(description = "单题统计")
    @Data
    public static class Question {

        @Schema(description = "试题编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
        private Long questionId;

        @Schema(description = "题型，参见 ExamQuestionTypeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
        private Integer questionType;

        @Schema(description = "题干的纯文本摘要", example = "火警电话是？")
        private String stemText;

        @Schema(description = "已出分的作答数", requiredMode = Schema.RequiredMode.REQUIRED, example = "100")
        private Long answerCount;

        @Schema(description = "满分的作答数", requiredMode = Schema.RequiredMode.REQUIRED, example = "80")
        private Long rightCount;

        @Schema(description = "正确率，单位：%", example = "80")
        private BigDecimal rightRate;

        @Schema(description = "得分率，单位：%", example = "85")
        private BigDecimal scoreRate;

        @Schema(description = "是否已勘误", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
        private Boolean corrected;

    }

}
