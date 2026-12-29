package cn.iocoder.yudao.module.survey.controller.admin.survey.vo.quota;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Schema(description = "管理后台 - 问卷名额校准 Response VO")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class SurveyOptionQuotaReconcileRespVO {

    @Schema(description = "题目 Key", requiredMode = Schema.RequiredMode.REQUIRED, example = "q_1")
    private String questionKey;
    @Schema(description = "名额类型，参见 SurveyOptionQuotaTypeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer type;
    @Schema(description = "名额项 Key，选项为选项 Key，矩阵格为行 Key:列 Key，预约时段为 yyyyMMdd:HHmm-HHmm", requiredMode = Schema.RequiredMode.REQUIRED, example = "q_1_o1")
    private String itemKey;

    @Schema(description = "校准前的已占用数量", requiredMode = Schema.RequiredMode.REQUIRED, example = "20")
    private Integer before;

    @Schema(description = "校准后的已占用数量", requiredMode = Schema.RequiredMode.REQUIRED, example = "19")
    private Integer after;

    @Schema(description = "名额上限", requiredMode = Schema.RequiredMode.REQUIRED, example = "100")
    private Integer limitCount;

}
