package cn.iocoder.yudao.module.tms.controller.admin.order.vo;

import cn.iocoder.yudao.framework.excel.core.annotations.DictFormat;
import cn.iocoder.yudao.framework.excel.core.convert.DictConvert;
import cn.iocoder.yudao.module.tms.enums.DictTypeConstants;
import cn.iocoder.yudao.module.tms.framework.excel.core.TmsMoneyConvert;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import org.apache.fesod.sheet.annotation.ExcelIgnoreUnannotated;
import org.apache.fesod.sheet.annotation.ExcelProperty;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - 运输订单 Response VO")
@ExcelIgnoreUnannotated
@Data
public class TmsOrderRespVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "运输订单号", requiredMode = Schema.RequiredMode.REQUIRED, example = "NO202612240001")
    @ExcelProperty("运输订单号")
    private String no;

    @Schema(description = "业务模式，参见 TmsTransportModeEnum 枚举",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @ExcelProperty(value = "业务模式", converter = DictConvert.class)
    @DictFormat(DictTypeConstants.TRANSPORT_MODE)
    private Integer transportMode;

    @Schema(description = "来源，参见 TmsOrderSourceTypeEnum 枚举",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @ExcelProperty(value = "来源", converter = DictConvert.class)
    @DictFormat(DictTypeConstants.ORDER_SOURCE_TYPE)
    private Integer sourceType;

    @Schema(description = "外部/客户委托单号", example = "NO202612240001")
    @ExcelProperty("外部/客户委托单号")
    private String sourceNo;

    @Schema(description = "货主客户编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long customerId;

    @Schema(description = "货主名称快照", requiredMode = Schema.RequiredMode.REQUIRED, example = "华东特种钢材")
    @ExcelProperty("货主名称")
    private String customerName;

    @Schema(description = "货物类型，字典 tms_goods_type", example = "1")
    @ExcelProperty(value = "货物类型", converter = DictConvert.class)
    @DictFormat(DictTypeConstants.GOODS_TYPE)
    private Integer goodsType;

    @Schema(description = "要求提货时间")
    @ExcelProperty("要求提货时间")
    private LocalDateTime requirePickupTime;

    @Schema(description = "要求送达时间")
    @ExcelProperty("要求送达时间")
    private LocalDateTime requireDeliveryTime;

    @Schema(description = "要求车型，字典 tms_vehicle_type", example = "1")
    private Integer requireVehicleType;

    @Schema(description = "货主可见备注", example = "随便")
    private String customerRemark;

    @Schema(description = "内部备注", example = "随便")
    private String remark;

    @Schema(description = "发货单位/人快照", requiredMode = Schema.RequiredMode.REQUIRED, example = "华东特种钢材")
    private String senderName;

    @Schema(description = "发货联系人", example = "发货联系人")
    private String senderContact;

    @Schema(description = "发货联系电话", requiredMode = Schema.RequiredMode.REQUIRED, example = "15601691300")
    private String senderMobile;

    @Schema(description = "发货省市区编号", example = "1")
    private Integer senderAreaId;

    @Schema(description = "发货省市区快照", example = "华东特种钢材")
    @ExcelProperty("发货省市区")
    private String senderAreaName;

    @Schema(description = "发货详细地址", requiredMode = Schema.RequiredMode.REQUIRED, example = "富锦路 888 号")
    @ExcelProperty("发货详细地址")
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
    @ExcelProperty("收货省市区")
    private String receiverAreaName;

    @Schema(description = "收货详细地址", requiredMode = Schema.RequiredMode.REQUIRED, example = "富锦路 888 号")
    @ExcelProperty("收货详细地址")
    private String receiverAddress;

    @Schema(description = "主计量维度，参见 TmsMeasureTypeEnum 枚举",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer measureType;

    @Schema(description = "原计划总件数快照", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @ExcelProperty("原计划总件数")
    private Integer plannedCount;

    @Schema(description = "原计划总重量快照", requiredMode = Schema.RequiredMode.REQUIRED, example = "10.500")
    @ExcelProperty("原计划总重量（吨）")
    private BigDecimal plannedWeight;

    @Schema(description = "原计划总体积快照", requiredMode = Schema.RequiredMode.REQUIRED, example = "10.500")
    @ExcelProperty("原计划总体积（方）")
    private BigDecimal plannedVolume;

    @Schema(description = "当前有效计划主计量", requiredMode = Schema.RequiredMode.REQUIRED, example = "10.500")
    @ExcelProperty("当前有效计划主计量")
    private BigDecimal plannedMeasure;

    @Schema(description = "已派主计量", requiredMode = Schema.RequiredMode.REQUIRED, example = "10.500")
    @ExcelProperty("已派主计量")
    private BigDecimal dispatchedMeasure;

    @Schema(description = "命中应收价格协议编号快照", example = "1024")
    private Long priceAgreementId;

    @Schema(description = "计划应收估价，单位：分", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @ExcelProperty(value = "计划应收估价（元）", converter = TmsMoneyConvert.class)
    private Long receivableAmount;

    @Schema(description = "结算方式，参见 TmsSettlementMethodEnum 枚举",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @ExcelProperty(value = "结算方式", converter = DictConvert.class)
    @DictFormat(DictTypeConstants.SETTLEMENT_METHOD)
    private Integer settlementMethod;

    @Schema(description = "应收结算状态，参见 TmsSettlementStatusEnum 枚举",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "0")
    @ExcelProperty(value = "应收结算状态", converter = DictConvert.class)
    @DictFormat(DictTypeConstants.SETTLEMENT_STATUS)
    private Integer settlementStatus;

    @Schema(description = "执行状态，参见 TmsOrderStatusEnum 枚举",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "5")
    @ExcelProperty(value = "执行状态", converter = DictConvert.class)
    @DictFormat(DictTypeConstants.ORDER_STATUS)
    private Integer status;

    @Schema(description = "取消或结清余量原因", example = "现场核实")
    private String cancelReason;

    @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("创建时间")
    private LocalDateTime createTime;

}
