package cn.iocoder.yudao.module.tms.controller.admin.finance.fee.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - 费用汇总 Response VO")
@Data
public class TmsFeeSummaryRespVO {

    @Schema(description = "笔数", requiredMode = Schema.RequiredMode.REQUIRED, example = "10")
    private Long count;

    @Schema(description = "正向合计，单位：分", requiredMode = Schema.RequiredMode.REQUIRED, example = "780000")
    private Long positiveAmount;

    @Schema(description = "扣款合计，单位：分", requiredMode = Schema.RequiredMode.REQUIRED, example = "-50000")
    private Long deductAmount;

    @Schema(description = "净额，单位：分", requiredMode = Schema.RequiredMode.REQUIRED, example = "730000")
    private Long netAmount;

}
