package cn.iocoder.yudao.module.tms.controller.admin.finance.fee.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - 毛利汇总 Response VO")
@Data
public class TmsProfitSummaryRespVO {

    @Schema(description = "有效订单数", requiredMode = Schema.RequiredMode.REQUIRED, example = "124")
    private Integer orderCount;

    @Schema(description = "成本已归集订单数", requiredMode = Schema.RequiredMode.REQUIRED, example = "118")
    private Integer costedOrderCount;

    @Schema(description = "总应收，单位：分", requiredMode = Schema.RequiredMode.REQUIRED, example = "28460000")
    private Long receivableAmount;

    @Schema(description = "总应付（含均摊成本），单位：分", requiredMode = Schema.RequiredMode.REQUIRED, example = "21145000")
    private Long payableAmount;

    @Schema(description = "综合毛利，单位：分", requiredMode = Schema.RequiredMode.REQUIRED, example = "7315000")
    private Long profit;

}
