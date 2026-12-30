package cn.iocoder.yudao.module.tms.controller.admin.portal.shipper.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - 货主端对账明细 Response VO")
@Data
public class ShipperPortalStatementItemRespVO {

    @Schema(description = "订单号", example = "TO202612240001")
    private String orderNo;

    @Schema(description = "委托单号", example = "CK2612091")
    private String customerOrderNo;

    @Schema(description = "签收时间")
    private LocalDateTime signTime;

    @Schema(description = "始发城市", example = "上海市")
    private String originCity;

    @Schema(description = "目的城市", example = "苏州市")
    private String destinationCity;

    @Schema(description = "计费重量，单位：吨", example = "30.000")
    private BigDecimal billingWeight;

    @Schema(description = "计费体积，单位：方", example = "18.500")
    private BigDecimal billingVolume;

    @Schema(description = "费用项目", requiredMode = Schema.RequiredMode.REQUIRED, example = "运费")
    private String feeItemName;

    @Schema(description = "金额，单位：分", requiredMode = Schema.RequiredMode.REQUIRED, example = "780000")
    private Long freightAmount;

}
