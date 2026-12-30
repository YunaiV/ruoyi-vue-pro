package cn.iocoder.yudao.module.tms.controller.admin.portal.shipper.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - 货主端运费对账 Response VO")
@Data
public class ShipperPortalStatementRespVO extends ShipperPortalStatementPageRespVO {

    @Schema(description = "优惠调差，单位：分", requiredMode = Schema.RequiredMode.REQUIRED, example = "-20000")
    private Long adjustTotal;

    @Schema(description = "异议说明", example = "单价不一致")
    private String disputeReason;

    @Schema(description = "异议时间")
    private LocalDateTime disputeTime;

}
