package cn.iocoder.yudao.module.survey.controller.admin.answer.vo;

import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveySchema;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

@Schema(description = "管理后台 - 答卷详情 Response VO")
@Data
public class SurveyAnswerDetailRespVO extends SurveyAnswerRespVO {

    @Schema(description = "答卷所属版本的问卷内容", requiredMode = Schema.RequiredMode.REQUIRED)
    private SurveySchema schema;

    @Schema(description = "测评结果；未启用测评时为空")
    private Evaluation evaluation;

    @Schema(description = "上一份答卷编号；没有时为空", example = "1023")
    private Long prevId;

    @Schema(description = "下一份答卷编号；没有时为空", example = "1025")
    private Long nextId;

    @Schema(description = "测评结果")
    @Data
    public static class Evaluation {

        @Schema(description = "总分", requiredMode = Schema.RequiredMode.REQUIRED, example = "86.5")
        private BigDecimal total;

        @Schema(description = "理论最高分", requiredMode = Schema.RequiredMode.REQUIRED, example = "100")
        private BigDecimal max;

        @Schema(description = "总分等级名", example = "优秀")
        private String levelName;

        @Schema(description = "维度得分列表", requiredMode = Schema.RequiredMode.REQUIRED)
        private List<Dimension> dimensions;

    }

    @Schema(description = "维度得分")
    @Data
    public static class Dimension {

        @Schema(description = "维度 Key", requiredMode = Schema.RequiredMode.REQUIRED, example = "d_1")
        private String key;

        @Schema(description = "维度名", requiredMode = Schema.RequiredMode.REQUIRED, example = "沟通能力")
        private String name;

        @Schema(description = "得分", requiredMode = Schema.RequiredMode.REQUIRED, example = "18")
        private BigDecimal score;

        @Schema(description = "得分率，0 至 100", example = "90")
        private BigDecimal rate;

        @Schema(description = "维度等级名", example = "优秀")
        private String levelName;

    }

}
