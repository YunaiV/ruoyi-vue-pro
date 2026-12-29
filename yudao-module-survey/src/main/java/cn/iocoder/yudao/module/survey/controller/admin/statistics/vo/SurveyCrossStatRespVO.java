package cn.iocoder.yudao.module.survey.controller.admin.statistics.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.List;

@Schema(description = "管理后台 - 问卷交叉分析 Response VO")
@Data
public class SurveyCrossStatRespVO {

    @Schema(description = "有效样本数：同时答了行变量与列变量的答卷", requiredMode = Schema.RequiredMode.REQUIRED, example = "100")
    private Long sampleCount;

    @Schema(description = "行变量标题", requiredMode = Schema.RequiredMode.REQUIRED, example = "您的性别")
    private String rowTitle;

    @Schema(description = "列变量标题", requiredMode = Schema.RequiredMode.REQUIRED, example = "是否满意")
    private String colTitle;

    @Schema(description = "列定义", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<Col> cols;

    @Schema(description = "行列表", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<Row> rows;

    @Schema(description = "交叉表的列")
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Col {

        @Schema(description = "列变量的取值", requiredMode = Schema.RequiredMode.REQUIRED, example = "q_2_o1")
        private String key;

        @Schema(description = "列名", requiredMode = Schema.RequiredMode.REQUIRED, example = "满意")
        private String label;

    }

    @Schema(description = "交叉表的行")
    @Data
    public static class Row {

        @Schema(description = "行变量的取值", requiredMode = Schema.RequiredMode.REQUIRED, example = "q_1_o1")
        private String key;

        @Schema(description = "行名", requiredMode = Schema.RequiredMode.REQUIRED, example = "男")
        private String label;

        @Schema(description = "本行去重答卷数", requiredMode = Schema.RequiredMode.REQUIRED, example = "40")
        private Long total;

        @Schema(description = "单元格，与列一一对应", requiredMode = Schema.RequiredMode.REQUIRED)
        private List<Cell> cells;

    }

    @Schema(description = "交叉表的单元格")
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Cell {

        @Schema(description = "答卷数", requiredMode = Schema.RequiredMode.REQUIRED, example = "30")
        private Long count;

        @Schema(description = "占本行的比例，0 至 1", requiredMode = Schema.RequiredMode.REQUIRED, example = "0.75")
        private BigDecimal rowRate;

        @Schema(description = "占本列的比例，0 至 1", requiredMode = Schema.RequiredMode.REQUIRED, example = "0.6")
        private BigDecimal colRate;

    }

}
