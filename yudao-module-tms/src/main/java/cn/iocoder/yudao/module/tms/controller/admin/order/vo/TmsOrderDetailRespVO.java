package cn.iocoder.yudao.module.tms.controller.admin.order.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - 运输订单详情 Response VO")
@Data
public class TmsOrderDetailRespVO extends TmsOrderRespVO {

    @Schema(description = "货物明细", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<Item> items;

    @Schema(description = "关联派车单", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<Trip> trips;

    @Schema(description = "关联异常", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<ExceptionItem> exceptions;

    @Schema(description = "命中协议单号", example = "PA-2026-08")
    private String priceAgreementNo;

    @Schema(description = "是否可查看毛利", example = "true")
    private Boolean profitVisible;

    @Schema(description = "单票毛利")
    private Profit profit;

    @Schema(description = "管理后台 - 运输订单货物明细 Response VO")
    @Data
    public static class Item {

        @Schema(description = "编号", example = "1024")
        private Long id;

        @Schema(description = "外部物料编码", example = "外部物料编码")
        private String goodsCode;

        @Schema(description = "货物名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "华东特种钢材")
        private String goodsName;

        @Schema(description = "规格型号", example = "规格型号")
        private String goodsStandard;

        @Schema(description = "包装方式", example = "包装方式")
        private String packageType;

        @Schema(description = "件数", requiredMode = Schema.RequiredMode.REQUIRED, example = "10")
        private Integer count;

        @Schema(description = "重量", requiredMode = Schema.RequiredMode.REQUIRED, example = "10.500")
        private BigDecimal weight;

        @Schema(description = "体积", requiredMode = Schema.RequiredMode.REQUIRED, example = "10.500")
        private BigDecimal volume;

        @Schema(description = "行金额，单位：分", example = "1024")
        private Long amount;

    }

    @Schema(description = "管理后台 - 订单关联派车单 Response VO")
    @Data
    public static class Trip {

        @Schema(description = "派车单编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
        private Long tripId;

        @Schema(description = "派车单号", requiredMode = Schema.RequiredMode.REQUIRED, example = "NO202612240001")
        private String no;

        @Schema(description = "状态，参见 TmsTripStatusEnum 枚举",
                requiredMode = Schema.RequiredMode.REQUIRED, example = "10")
        private Integer status;

        @Schema(description = "承运商名称", example = "申通干线外协")
        private String carrierName;

        @Schema(description = "主车车牌快照", requiredMode = Schema.RequiredMode.REQUIRED, example = "NO202612240001")
        private String vehicleNo;

        @Schema(description = "司机姓名快照", requiredMode = Schema.RequiredMode.REQUIRED, example = "华东特种钢材")
        private String driverName;

        @Schema(description = "本车实装量", example = "30.000")
        private BigDecimal loadedMeasure;

        @Schema(description = "均摊成本，单位：分", example = "271000")
        private Long allocatedCost;

        @Schema(description = "回单状态，参见 TmsReceiptStatusEnum 枚举", example = "20")
        private Integer receiptStatus;

        @Schema(description = "计划发车时间", requiredMode = Schema.RequiredMode.REQUIRED)
        private LocalDateTime planDepartTime;

    }

    @Schema(description = "管理后台 - 订单关联异常 Response VO")
    @Data
    public static class ExceptionItem {

        @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
        private Long id;

        @Schema(description = "异常单号", requiredMode = Schema.RequiredMode.REQUIRED, example = "NO202612240001")
        private String no;

        @Schema(description = "异常类型，参见 TmsExceptionTypeEnum 枚举",
                requiredMode = Schema.RequiredMode.REQUIRED, example = "10")
        private Integer type;

        @Schema(description = "状态，参见 TmsExceptionStatusEnum 枚举",
                requiredMode = Schema.RequiredMode.REQUIRED, example = "0")
        private Integer status;

        @Schema(description = "发生时间", requiredMode = Schema.RequiredMode.REQUIRED)
        private LocalDateTime occurTime;

        @Schema(description = "异常描述", requiredMode = Schema.RequiredMode.REQUIRED, example = "异常描述")
        private String description;

        @Schema(description = "责任方类型，参见 TmsExceptionLiableTypeEnum 枚举", example = "10")
        private Integer liableType;

    }

    @Schema(description = "管理后台 - 单票毛利 Response VO")
    @Data
    public static class Profit {

        @Schema(description = "订单应收，单位：分", requiredMode = Schema.RequiredMode.REQUIRED, example = "780000")
        private Long receivableAmount;

        @Schema(description = "直属应付，单位：分", requiredMode = Schema.RequiredMode.REQUIRED, example = "-20000")
        private Long directCost;

        @Schema(description = "均摊成本，单位：分", requiredMode = Schema.RequiredMode.REQUIRED, example = "542000")
        private Long allocatedCost;

        @Schema(description = "单票毛利，单位：分", requiredMode = Schema.RequiredMode.REQUIRED, example = "258000")
        private Long profit;

    }

}
