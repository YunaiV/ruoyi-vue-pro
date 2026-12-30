package cn.iocoder.yudao.module.tms.controller.admin.portal.shipper.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - 货主端托运订单分页 Response VO")
@Data
public class ShipperPortalOrderPageRespVO {

    @Schema(description = "订单编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "订单号", requiredMode = Schema.RequiredMode.REQUIRED, example = "TO202612240001")
    private String orderNo;

    @Schema(description = "委托单号", example = "CK2612091")
    private String customerOrderNo;

    @Schema(description = "货主名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "华东特种钢材")
    private String customerName;

    @Schema(description = "订单状态，参见 TmsOrderStatusEnum 枚举",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "5")
    private Integer status;

    @Schema(description = "始发城市", example = "上海市")
    private String originCity;

    @Schema(description = "目的城市", example = "苏州市")
    private String destinationCity;

    @Schema(description = "收货方", example = "苏州总装厂")
    private String consigneeName;

    @Schema(description = "货物名称", example = "热轧卷板")
    private String goodsName;

    @Schema(description = "总件数", requiredMode = Schema.RequiredMode.REQUIRED, example = "18")
    private Integer totalCount;

    @Schema(description = "总重量，单位：吨", requiredMode = Schema.RequiredMode.REQUIRED, example = "100.000")
    private BigDecimal totalWeight;

    @Schema(description = "总体积，单位：方", requiredMode = Schema.RequiredMode.REQUIRED, example = "30.500")
    private BigDecimal totalVolume;

    @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime createTime;

}
