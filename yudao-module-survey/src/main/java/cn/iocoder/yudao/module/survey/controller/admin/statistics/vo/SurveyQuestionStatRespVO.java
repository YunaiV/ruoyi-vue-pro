package cn.iocoder.yudao.module.survey.controller.admin.statistics.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.List;

@Schema(description = "管理后台 - 问卷分题统计 Response VO")
@Data
public class SurveyQuestionStatRespVO {

    @Schema(description = "题目 Key", requiredMode = Schema.RequiredMode.REQUIRED, example = "q_1")
    private String questionKey;

    @Schema(description = "标题，纯文本", requiredMode = Schema.RequiredMode.REQUIRED, example = "您的性别")
    private String title;

    @Schema(description = "题型，参见 SurveyQuestionTypeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "radio")
    private String type;

    @Schema(description = "卡片类型，参见 SurveyStatCardEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "CHOICE")
    private String card;

    @Schema(description = "作答人数，即本题有作答的有效答卷数", requiredMode = Schema.RequiredMode.REQUIRED, example = "100")
    private Long answerCount;

    @Schema(description = "任一版本是否可多选；为 true 时各选项占比之和可大于 1", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
    private Boolean multiple;

    @Schema(description = "题目是否已从最新版本删除", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
    private Boolean removed;

    @Schema(description = "是否在公开报表、公开投票结果中展示统计", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
    private Boolean statEnabled;

    @Schema(description = "选项分布，选择卡返回")
    private List<Option> options;

    @Schema(description = "级联各层的选项分布，级联题返回")
    private List<List<Option>> levels;

    @Schema(description = "矩阵分布，矩阵卡返回")
    private Matrix matrix;

    @Schema(description = "评分统计，评分卡返回")
    private Score score;

    @Schema(description = "数值统计，数字卡返回")
    private NumberStat number;

    @Schema(description = "排序统计，排序卡返回")
    private List<Sort> sorts;

    @Schema(description = "最近的作答内容，列表卡返回，最多 20 条")
    private List<SurveyTextStatRespVO> texts;

    @Schema(description = "高频词统计，文本类题目返回，按频次降序，最多 50 项")
    private List<WordItem> words;

    @Schema(description = "选项分布")
    @Data
    public static class Option {

        @Schema(description = "选项 Key", requiredMode = Schema.RequiredMode.REQUIRED, example = "q_1_o1")
        private String key;

        @Schema(description = "选项文案", requiredMode = Schema.RequiredMode.REQUIRED, example = "男")
        private String label;

        @Schema(description = "选择人数", requiredMode = Schema.RequiredMode.REQUIRED, example = "60")
        private Long count;

        @Schema(description = "占作答人数的比例，0 至 1；多选各项之和可大于 1", requiredMode = Schema.RequiredMode.REQUIRED, example = "0.6")
        private BigDecimal rate;

        @Schema(description = "是否已从最新版本删除", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
        private Boolean removed;

    }

    @Schema(description = "矩阵分布")
    @Data
    public static class Matrix {

        @Schema(description = "行列表；矩阵下拉、矩阵数值按「行 - 列」展开为一行", requiredMode = Schema.RequiredMode.REQUIRED)
        private List<MatrixRow> rows;

    }

    @Schema(description = "矩阵行")
    @Data
    public static class MatrixRow {

        @Schema(description = "行 Key；展开时为「行 Key.列 Key」", requiredMode = Schema.RequiredMode.REQUIRED, example = "q_1_r1")
        private String key;

        @Schema(description = "行名", requiredMode = Schema.RequiredMode.REQUIRED, example = "服务态度")
        private String label;

        @Schema(description = "本行作答人数", requiredMode = Schema.RequiredMode.REQUIRED, example = "98")
        private Long answerCount;

        @Schema(description = "行均分；没有分值的题型为空", example = "4.2")
        private BigDecimal avg;

        @Schema(description = "单元格列表", requiredMode = Schema.RequiredMode.REQUIRED)
        private List<Option> cells;

        @Schema(description = "是否已从最新版本删除", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
        private Boolean removed;

    }

    @Schema(description = "评分统计")
    @Data
    public static class Score {

        @Schema(description = "平均分；没有样本时为空", example = "4.2")
        private BigDecimal avg;

        @Schema(description = "中位数；没有样本时为空", example = "4")
        private BigDecimal median;

        @Schema(description = "总体标准差；没有样本时为空", example = "0.8")
        private BigDecimal stdDev;

        @Schema(description = "NPS 净推荐值，-100 至 100；非 NPS 题或没有样本时为空", example = "35.5")
        private BigDecimal nps;

        @Schema(description = "推荐者人数，不低于 promoterMin 分；非 NPS 题为空", example = "50")
        private Long promoters;

        @Schema(description = "中立者人数，介于 detractorMax 与 promoterMin 之间；非 NPS 题为空", example = "30")
        private Long passives;

        @Schema(description = "贬损者人数，不高于 detractorMax 分；非 NPS 题为空", example = "20")
        private Long detractors;

        @Schema(description = "推荐者的最低分，随分值范围变化；非 NPS 题为空", example = "9")
        private Integer promoterMin;

        @Schema(description = "贬损者的最高分，随分值范围变化；非 NPS 题为空", example = "6")
        private Integer detractorMax;

        @Schema(description = "分值分布，按分值升序", requiredMode = Schema.RequiredMode.REQUIRED)
        private List<ScoreItem> distributions;

    }

    @Schema(description = "分值分布")
    @Data
    public static class ScoreItem {

        @Schema(description = "分值", requiredMode = Schema.RequiredMode.REQUIRED, example = "5")
        private BigDecimal value;

        @Schema(description = "人数", requiredMode = Schema.RequiredMode.REQUIRED, example = "40")
        private Long count;

        @Schema(description = "占比，0 至 1", requiredMode = Schema.RequiredMode.REQUIRED, example = "0.4")
        private BigDecimal rate;

    }

    @Schema(description = "数值统计")
    @Data
    public static class NumberStat {

        @Schema(description = "最小值；没有样本时为空", example = "1")
        private BigDecimal min;

        @Schema(description = "最大值；没有样本时为空", example = "99")
        private BigDecimal max;

        @Schema(description = "平均值；没有样本时为空", example = "36.5")
        private BigDecimal avg;

        @Schema(description = "合计；没有样本时为空", example = "3650")
        private BigDecimal sum;

    }

    @Schema(description = "排序统计")
    @Data
    public static class Sort {

        @Schema(description = "选项 Key", requiredMode = Schema.RequiredMode.REQUIRED, example = "q_1_o1")
        private String key;

        @Schema(description = "选项文案", requiredMode = Schema.RequiredMode.REQUIRED, example = "价格")
        private String label;

        @Schema(description = "综合得分：排序题第 1 名计选项总数分、逐名减 1，除以作答人数；比重题为平均比重",
                requiredMode = Schema.RequiredMode.REQUIRED, example = "3.6")
        private BigDecimal score;

        @Schema(description = "平均名次；比重题或没有样本时为空", example = "1.8")
        private BigDecimal avgRank;

        @Schema(description = "各名次人数，下标 0 为第 1 名；比重题为空列表", requiredMode = Schema.RequiredMode.REQUIRED)
        private List<Long> ranks;

        @Schema(description = "是否已从最新版本删除", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
        private Boolean removed;

    }

    @Schema(description = "高频词")
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class WordItem {

        @Schema(description = "词语或短文本", requiredMode = Schema.RequiredMode.REQUIRED, example = "非常满意")
        private String word;

        @Schema(description = "出现次数", requiredMode = Schema.RequiredMode.REQUIRED, example = "12")
        private Long count;

    }

}
