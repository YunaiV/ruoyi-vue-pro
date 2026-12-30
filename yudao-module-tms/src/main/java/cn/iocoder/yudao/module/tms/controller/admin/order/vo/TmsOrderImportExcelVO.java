package cn.iocoder.yudao.module.tms.controller.admin.order.vo;

import cn.iocoder.yudao.framework.excel.core.annotations.DictFormat;
import cn.iocoder.yudao.framework.excel.core.convert.DictConvert;
import cn.iocoder.yudao.module.tms.enums.DictTypeConstants;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import org.apache.fesod.sheet.annotation.ExcelIgnoreUnannotated;
import org.apache.fesod.sheet.annotation.ExcelProperty;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - 运输订单导入 Excel VO")
@ExcelIgnoreUnannotated
@Data
public class TmsOrderImportExcelVO {

    @Schema(description = "Excel 行号，导入时填充", example = "2")
    private Integer rowNo;

    @Schema(description = "货主编码", requiredMode = Schema.RequiredMode.REQUIRED, example = "CU001")
    @ExcelProperty("货主编码")
    private String customerCode;

    @Schema(description = "外部单号，相同时合并为一个订单", example = "CK2612091")
    @ExcelProperty("外部单号")
    private String sourceNo;

    @Schema(description = "业务模式", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @ExcelProperty(value = "业务模式", converter = DictConvert.class)
    @DictFormat(DictTypeConstants.TRANSPORT_MODE)
    private Integer transportMode;

    @Schema(description = "主计量维度", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @ExcelProperty(value = "主计量维度", converter = DictConvert.class)
    @DictFormat(DictTypeConstants.MEASURE_TYPE)
    private Integer measureType;

    @Schema(description = "货物类型", example = "2")
    @ExcelProperty(value = "货物类型", converter = DictConvert.class)
    @DictFormat(DictTypeConstants.GOODS_TYPE)
    private Integer goodsType;

    @Schema(description = "要求车型", example = "4")
    @ExcelProperty(value = "要求车型", converter = DictConvert.class)
    @DictFormat(DictTypeConstants.VEHICLE_TYPE)
    private Integer requireVehicleType;

    @Schema(description = "要求提货时间")
    @ExcelProperty("要求提货时间")
    private LocalDateTime requirePickupTime;

    @Schema(description = "要求送达时间")
    @ExcelProperty("要求送达时间")
    private LocalDateTime requireDeliveryTime;

    @Schema(description = "发货单位", requiredMode = Schema.RequiredMode.REQUIRED, example = "宝钢")
    @ExcelProperty("发货单位")
    private String senderName;

    @Schema(description = "发货联系人", example = "张工")
    @ExcelProperty("发货联系人")
    private String senderContact;

    @Schema(description = "发货电话", requiredMode = Schema.RequiredMode.REQUIRED, example = "15601691300")
    @ExcelProperty("发货电话")
    private String senderMobile;

    @Schema(description = "发货地区", requiredMode = Schema.RequiredMode.REQUIRED, example = "上海市/上海市/宝山区")
    @ExcelProperty("发货地区（省/市/区）")
    private String senderArea;

    @Schema(description = "发货地址", requiredMode = Schema.RequiredMode.REQUIRED, example = "富锦路 888 号")
    @ExcelProperty("发货地址")
    private String senderAddress;

    @Schema(description = "收货单位", requiredMode = Schema.RequiredMode.REQUIRED, example = "苏州总装厂")
    @ExcelProperty("收货单位")
    private String receiverName;

    @Schema(description = "收货联系人", example = "李经理")
    @ExcelProperty("收货联系人")
    private String receiverContact;

    @Schema(description = "收货电话", requiredMode = Schema.RequiredMode.REQUIRED, example = "15601691301")
    @ExcelProperty("收货电话")
    private String receiverMobile;

    @Schema(description = "收货地区", requiredMode = Schema.RequiredMode.REQUIRED, example = "江苏省/苏州市/虎丘区")
    @ExcelProperty("收货地区（省/市/区）")
    private String receiverArea;

    @Schema(description = "收货地址", requiredMode = Schema.RequiredMode.REQUIRED, example = "科技城 1 号")
    @ExcelProperty("收货地址")
    private String receiverAddress;

    @Schema(description = "货物名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "热轧卷板")
    @ExcelProperty("货物名称")
    private String goodsName;

    @Schema(description = "规格型号", example = "3.0mm")
    @ExcelProperty("规格型号")
    private String goodsStandard;

    @Schema(description = "包装方式", example = "钢卷")
    @ExcelProperty("包装方式")
    private String packageType;

    @Schema(description = "件数", example = "10")
    @ExcelProperty("件数")
    private Integer count;

    @Schema(description = "重量，单位：吨", example = "12.500")
    @ExcelProperty("重量（吨）")
    private BigDecimal weight;

    @Schema(description = "体积，单位：方", example = "8.000")
    @ExcelProperty("体积（方）")
    private BigDecimal volume;

    @Schema(description = "运费，单位：元；为空时自动匹配价格协议", example = "7800.00")
    @ExcelProperty("运费（元）")
    private BigDecimal freight;

}
