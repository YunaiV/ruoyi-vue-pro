package cn.iocoder.yudao.module.tms.controller.admin.dispatch.workbench.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - 待派订单 Response VO")
@Data
public class TmsDispatchOrderRespVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "运输订单号", requiredMode = Schema.RequiredMode.REQUIRED, example = "NO202612240001")
    private String no;

    @Schema(description = "业务模式，参见 TmsTransportModeEnum 枚举",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer transportMode;

    @Schema(description = "外部/客户委托单号", example = "NO202612240001")
    private String sourceNo;

    @Schema(description = "货主客户编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long customerId;

    @Schema(description = "货主名称快照", requiredMode = Schema.RequiredMode.REQUIRED, example = "华东特种钢材")
    private String customerName;

    @Schema(description = "货物类型，字典 tms_goods_type", example = "1")
    private Integer goodsType;

    @Schema(description = "要求提货时间")
    private LocalDateTime requirePickupTime;

    @Schema(description = "要求送达时间")
    private LocalDateTime requireDeliveryTime;

    @Schema(description = "要求车型，字典 tms_vehicle_type", example = "1")
    private Integer requireVehicleType;

    @Schema(description = "内部备注", example = "随便")
    private String remark;

    @Schema(description = "发货单位/人快照", requiredMode = Schema.RequiredMode.REQUIRED, example = "华东特种钢材")
    private String senderName;

    @Schema(description = "发货联系人", example = "发货联系人")
    private String senderContact;

    @Schema(description = "发货联系电话", example = "15601691300")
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

    @Schema(description = "收货联系电话", example = "15601691300")
    private String receiverMobile;

    @Schema(description = "收货省市区编号", example = "1")
    private Integer receiverAreaId;

    @Schema(description = "收货省市区快照", example = "华东特种钢材")
    private String receiverAreaName;

    @Schema(description = "收货详细地址", requiredMode = Schema.RequiredMode.REQUIRED, example = "富锦路 888 号")
    private String receiverAddress;

    @Schema(description = "主计量维度，参见 TmsMeasureTypeEnum 枚举",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer measureType;

    @Schema(description = "原计划总件数快照", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer plannedCount;

    @Schema(description = "原计划总重量快照", requiredMode = Schema.RequiredMode.REQUIRED, example = "10.500")
    private BigDecimal plannedWeight;

    @Schema(description = "原计划总体积快照", requiredMode = Schema.RequiredMode.REQUIRED, example = "10.500")
    private BigDecimal plannedVolume;

    @Schema(description = "当前有效计划主计量", requiredMode = Schema.RequiredMode.REQUIRED, example = "10.500")
    private BigDecimal plannedMeasure;

    @Schema(description = "已派主计量", requiredMode = Schema.RequiredMode.REQUIRED, example = "10.500")
    private BigDecimal dispatchedMeasure;

    @Schema(description = "剩余可派量", requiredMode = Schema.RequiredMode.REQUIRED, example = "40.000")
    private BigDecimal remainingMeasure;

    @Schema(description = "执行状态，参见 TmsOrderStatusEnum 枚举",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "5")
    private Integer status;

}
