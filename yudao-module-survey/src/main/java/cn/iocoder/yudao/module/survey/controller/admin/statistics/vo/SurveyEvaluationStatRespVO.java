package cn.iocoder.yudao.module.survey.controller.admin.statistics.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.List;

@Schema(description = "管理后台 - 问卷测评汇总 Response VO")
@Data
public class SurveyEvaluationStatRespVO {

    @Schema(description = "有测评得分的答卷数", requiredMode = Schema.RequiredMode.REQUIRED, example = "100")
    private Long count;

    @Schema(description = "平均分；没有样本时为空", example = "76.5")
    private BigDecimal avg;

    @Schema(description = "最高分；没有样本时为空", example = "98")
    private BigDecimal max;

    @Schema(description = "最低分；没有样本时为空", example = "32")
    private BigDecimal min;

    @Schema(description = "中位数；没有样本时为空", example = "78")
    private BigDecimal median;

    @Schema(description = "理论最低分", example = "0")
    private BigDecimal theoryMin;

    @Schema(description = "理论最高分", example = "100")
    private BigDecimal theoryMax;

    @Schema(description = "总分直方图，10 段", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<Bucket> histograms;

    @Schema(description = "等级分布", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<Level> levels;

    @Schema(description = "维度均值", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<Dimension> dimensions;

    @Schema(description = "直方图分段，左闭右开，最后一段含上界")
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Bucket {

        @Schema(description = "下界", requiredMode = Schema.RequiredMode.REQUIRED, example = "0")
        private BigDecimal from;

        @Schema(description = "上界", requiredMode = Schema.RequiredMode.REQUIRED, example = "10")
        private BigDecimal to;

        @Schema(description = "答卷数", requiredMode = Schema.RequiredMode.REQUIRED, example = "5")
        private Long count;

    }

    @Schema(description = "等级")
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Level {

        @Schema(description = "等级 Key", requiredMode = Schema.RequiredMode.REQUIRED, example = "l_1")
        private String key;

        @Schema(description = "等级名", requiredMode = Schema.RequiredMode.REQUIRED, example = "优秀")
        private String name;

        @Schema(description = "答卷数", requiredMode = Schema.RequiredMode.REQUIRED, example = "20")
        private Long count;

        @Schema(description = "占比，0 至 1", requiredMode = Schema.RequiredMode.REQUIRED, example = "0.2")
        private BigDecimal rate;

    }

    @Schema(description = "维度")
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Dimension {

        @Schema(description = "维度 Key", requiredMode = Schema.RequiredMode.REQUIRED, example = "d_1")
        private String key;

        @Schema(description = "维度名", requiredMode = Schema.RequiredMode.REQUIRED, example = "沟通能力")
        private String name;

        @Schema(description = "平均得分；没有样本时为空", example = "15.2")
        private BigDecimal avgScore;

        @Schema(description = "满分，即理论最高分", example = "20")
        private BigDecimal maxScore;

        @Schema(description = "平均得分率，0 至 100；没有样本时为空", example = "76")
        private BigDecimal avgRate;

    }

}
