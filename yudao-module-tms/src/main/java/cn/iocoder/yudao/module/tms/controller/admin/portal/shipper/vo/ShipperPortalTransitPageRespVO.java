package cn.iocoder.yudao.module.tms.controller.admin.portal.shipper.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - 货主端轨迹分页 Response VO")
@Data
public class ShipperPortalTransitPageRespVO {

    @Schema(description = "订单编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long orderId;

    @Schema(description = "订单号", requiredMode = Schema.RequiredMode.REQUIRED, example = "TO202612240001")
    private String orderNo;

    @Schema(description = "委托单号", example = "CK2612091")
    private String customerOrderNo;

    @Schema(description = "订单状态，参见 TmsOrderStatusEnum 枚举",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "5")
    private Integer status;

    @Schema(description = "始发城市", example = "上海市")
    private String originCity;

    @Schema(description = "目的城市", example = "苏州市")
    private String destinationCity;

    @Schema(description = "最新节点", example = "运输中")
    private String latestNodeName;

    @Schema(description = "最新节点时间")
    private LocalDateTime latestNodeTime;

    @Schema(description = "回单状态：无、审核中、可下载", requiredMode = Schema.RequiredMode.REQUIRED, example = "审核中")
    private String podStatus;

    @Schema(description = "是否有异常", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
    private Boolean hasException;

}
