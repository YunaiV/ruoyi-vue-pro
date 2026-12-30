package cn.iocoder.yudao.module.tms.controller.admin.portal.shipper.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - 货主端托运订单 Response VO")
@Data
public class ShipperPortalOrderRespVO extends ShipperPortalOrderPageRespVO {

    @Schema(description = "业务模式，参见 TmsTransportModeEnum 枚举", example = "1")
    private Integer transportMode;

    @Schema(description = "货物类型，字典 tms_goods_type", example = "1")
    private Integer goodsType;

    @Schema(description = "发货单位/人快照", requiredMode = Schema.RequiredMode.REQUIRED, example = "华东特种钢材")
    private String senderName;

    @Schema(description = "发货联系人", example = "发货联系人")
    private String senderContact;

    @Schema(description = "发货联系电话", requiredMode = Schema.RequiredMode.REQUIRED, example = "15601691300")
    private String senderMobile;

    @Schema(description = "发货省市区编号", example = "1")
    private Integer senderAreaId;

    @Schema(description = "发货省市区快照", example = "华东特种钢材")
    private String senderAreaName;

    @Schema(description = "发货详细地址", requiredMode = Schema.RequiredMode.REQUIRED, example = "富锦路 888 号")
    private String senderAddress;

    @Schema(description = "收货单位/人快照", requiredMode = Schema.RequiredMode.REQUIRED, example = "华东特种钢材")
    private String receiverName;

    @Schema(description = "收货联系人", example = "收货联系人")
    private String receiverContact;

    @Schema(description = "收货联系电话", requiredMode = Schema.RequiredMode.REQUIRED, example = "15601691300")
    private String receiverMobile;

    @Schema(description = "收货省市区编号", example = "1")
    private Integer receiverAreaId;

    @Schema(description = "收货省市区快照", example = "华东特种钢材")
    private String receiverAreaName;

    @Schema(description = "收货详细地址", requiredMode = Schema.RequiredMode.REQUIRED, example = "富锦路 888 号")
    private String receiverAddress;

    @Schema(description = "要求提货时间")
    private LocalDateTime requirePickupTime;

    @Schema(description = "要求送达时间")
    private LocalDateTime requireDeliveryTime;

    @Schema(description = "货物明细", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<Goods> goods;

    @Schema(description = "声明货值，单位：分", example = "1000000")
    private Long declaredValue;

    @Schema(description = "货主可见备注", example = "随便")
    private String customerRemark;

    @Schema(description = "已配载批次数", requiredMode = Schema.RequiredMode.REQUIRED, example = "2")
    private Integer loadedCount;

    @Schema(description = "已签收批次数", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer signedCount;

    @Schema(description = "管理后台 - 货主端货物明细 Response VO")
    @Data
    public static class Goods {

        @Schema(description = "货物名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "热轧卷板")
        private String goodsName;

        @Schema(description = "规格型号", example = "3.0mm")
        private String goodsStandard;

        @Schema(description = "包装方式", example = "钢卷")
        private String packageType;

        @Schema(description = "件数", requiredMode = Schema.RequiredMode.REQUIRED, example = "10")
        private Integer count;

        @Schema(description = "重量，单位：吨", requiredMode = Schema.RequiredMode.REQUIRED, example = "60.000")
        private BigDecimal weight;

        @Schema(description = "体积，单位：方", requiredMode = Schema.RequiredMode.REQUIRED, example = "18.500")
        private BigDecimal volume;

    }

}
