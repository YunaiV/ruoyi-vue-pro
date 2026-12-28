package cn.iocoder.yudao.module.exam.controller.admin.paper.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Schema(description = "管理后台 - 考试试卷抽题余量 Response VO")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ExamPaperRuleStockRespVO {

    @Schema(description = "符合规则的启用试题数", requiredMode = Schema.RequiredMode.REQUIRED, example = "36")
    private Integer totalCount;

    @Schema(description = "扣除固定题、其它重叠规则后的可用数", requiredMode = Schema.RequiredMode.REQUIRED, example = "28")
    private Integer availableCount;

    @Schema(description = "是否充足", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
    private Boolean enough;

}
