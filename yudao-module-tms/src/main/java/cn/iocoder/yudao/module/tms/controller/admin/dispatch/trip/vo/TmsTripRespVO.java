package cn.iocoder.yudao.module.tms.controller.admin.dispatch.trip.vo;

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
import java.util.List;

@Schema(description = "管理后台 - 派车单 Response VO")
@ExcelIgnoreUnannotated
@Data
public class TmsTripRespVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "派车单号", requiredMode = Schema.RequiredMode.REQUIRED, example = "NO202612240001")
    @ExcelProperty("派车单号")
    private String no;

    @Schema(description = "状态，参见 TmsTripStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "10")
    @ExcelProperty(value = "状态", converter = DictConvert.class)
    @DictFormat(DictTypeConstants.TRIP_STATUS)
    private Integer status;

    @Schema(description = "承运商编号", example = "1024")
    private Long carrierId;

    @Schema(description = "承运商名称，自营为空", example = "申通干线外协")
    @ExcelProperty("承运商名称")
    private String carrierName;

    @Schema(description = "主车编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long vehicleId;

    @Schema(description = "主车车牌快照", requiredMode = Schema.RequiredMode.REQUIRED, example = "NO202612240001")
    @ExcelProperty("主车车牌")
    private String vehicleNo;

    @Schema(description = "挂车编号", example = "1024")
    private Long trailerId;

    @Schema(description = "挂车车牌快照", example = "NO202612240001")
    @ExcelProperty("挂车车牌")
    private String trailerNo;

    @Schema(description = "司机编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long driverId;

    @Schema(description = "司机姓名快照", requiredMode = Schema.RequiredMode.REQUIRED, example = "华东特种钢材")
    @ExcelProperty("司机姓名")
    private String driverName;

    @Schema(description = "司机电话快照", example = "15601691300")
    @ExcelProperty("司机电话")
    private String driverMobile;

    @Schema(description = "计划发车时间", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("计划发车时间")
    private LocalDateTime planDepartTime;

    @Schema(description = "实际发车时间")
    @ExcelProperty("实际发车时间")
    private LocalDateTime departTime;

    @Schema(description = "完成时间")
    @ExcelProperty("完成时间")
    private LocalDateTime finishTime;

    @Schema(description = "命中应付价格协议编号快照", example = "1024")
    private Long priceAgreementId;

    @Schema(description = "共享应付总额，单位：分；无成本权限时为空", example = "300000")
    @ExcelProperty(value = "共享应付总额（元）", converter = TmsMoneyConvert.class)
    private Long sharedCost;

    @Schema(description = "作废时间")
    private LocalDateTime cancelTime;

    @Schema(description = "作废原因", example = "现场核实")
    @ExcelProperty("作废原因")
    private String cancelReason;

    @Schema(description = "备注", example = "随便")
    private String remark;

    @Schema(description = "路线摘要", example = "上海市→苏州市")
    @ExcelProperty("路线摘要")
    private String routeSummary;

    @Schema(description = "配载订单数", requiredMode = Schema.RequiredMode.REQUIRED, example = "2")
    @ExcelProperty("配载订单数")
    private Integer orderCount;

    @Schema(description = "实装总重量，单位：吨", example = "10.700")
    @ExcelProperty("实装总重量（吨）")
    private BigDecimal totalWeight;

    @Schema(description = "站点数", requiredMode = Schema.RequiredMode.REQUIRED, example = "3")
    private Integer stopCount;

    @Schema(description = "已完成站点数", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer finishedStopCount;

    @Schema(description = "经停站")
    private List<Stop> stops;

    @Schema(description = "配载订单")
    private List<Order> orders;

    @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime createTime;

    @Schema(description = "管理后台 - 派车单经停站 Response VO")
    @Data
    public static class Stop {

        @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
        private Long id;

        @Schema(description = "站点顺序", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
        private Integer sort;

        @Schema(description = "站点类型，参见 TmsTripStopTypeEnum 枚举",
                requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
        private Integer type;

        @Schema(description = "状态，参见 TmsTripStopStatusEnum 枚举",
                requiredMode = Schema.RequiredMode.REQUIRED, example = "10")
        private Integer status;

        @Schema(description = "地区编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
        private Integer areaId;

        @Schema(description = "地区名称", example = "上海市/上海市/宝山区")
        private String areaName;

        @Schema(description = "详细地址", requiredMode = Schema.RequiredMode.REQUIRED, example = "富锦路 888 号")
        private String address;

        @Schema(description = "联系人", example = "华东特种钢材")
        private String contactName;

        @Schema(description = "联系电话", example = "15601691300")
        private String contactMobile;

        @Schema(description = "计划到达时间")
        private LocalDateTime planArriveTime;

        @Schema(description = "实际到达时间")
        private LocalDateTime arriveTime;

        @Schema(description = "装卸完成时间")
        private LocalDateTime finishTime;

        @Schema(description = "装卸凭证地址")
        private List<String> voucherUrls;

        @Schema(description = "备注", example = "随便")
        private String remark;

        @Schema(description = "关联订单编号", requiredMode = Schema.RequiredMode.REQUIRED)
        private List<Long> orderIds;

    }

    @Schema(description = "管理后台 - 派车单配载订单 Response VO")
    @Data
    public static class Order {

        @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
        private Long id;

        @Schema(description = "订单编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
        private Long orderId;

        @Schema(description = "订单号", requiredMode = Schema.RequiredMode.REQUIRED, example = "TO202612240001")
        private String orderNo;

        @Schema(description = "货主名称快照", requiredMode = Schema.RequiredMode.REQUIRED, example = "华东特种钢材")
        private String customerName;

        @Schema(description = "主计量维度，参见 TmsMeasureTypeEnum 枚举",
                requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
        private Integer measureType;

        @Schema(description = "订单剩余可派量", requiredMode = Schema.RequiredMode.REQUIRED, example = "40.000")
        private BigDecimal remainingMeasure;

        @Schema(description = "装货站编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
        private Long loadStopId;

        @Schema(description = "卸货站编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
        private Long unloadStopId;

        @Schema(description = "本车实装主计量", requiredMode = Schema.RequiredMode.REQUIRED, example = "10.500")
        private BigDecimal loadedMeasure;

        @Schema(description = "实装重量", example = "10.500")
        private BigDecimal loadedWeight;

        @Schema(description = "实装体积", example = "10.500")
        private BigDecimal loadedVolume;

        @Schema(description = "实装件数", example = "1")
        private Integer loadedCount;

        @Schema(description = "实卸主计量", example = "10.500")
        private BigDecimal unloadedMeasure;

        @Schema(description = "均摊成本，单位：分；无成本权限时为空", example = "271000")
        private Long allocatedCost;

        @Schema(description = "回单状态，参见 TmsReceiptStatusEnum 枚举", example = "20")
        private Integer receiptStatus;

        @Schema(description = "备注", example = "随便")
        private String remark;

    }

}
