package cn.iocoder.yudao.module.tms.controller.admin.transit.receipt.vo;

import cn.iocoder.yudao.framework.excel.core.annotations.DictFormat;
import cn.iocoder.yudao.framework.excel.core.convert.DictConvert;
import cn.iocoder.yudao.module.tms.enums.DictTypeConstants;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import org.apache.fesod.sheet.annotation.ExcelIgnoreUnannotated;
import org.apache.fesod.sheet.annotation.ExcelProperty;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - 回单 Response VO")
@ExcelIgnoreUnannotated
@Data
public class TmsReceiptRespVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "订单编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long orderId;

    @Schema(description = "订单号", requiredMode = Schema.RequiredMode.REQUIRED, example = "TO202612240001")
    @ExcelProperty("订单号")
    private String orderNo;

    @Schema(description = "业务模式，参见 TmsTransportModeEnum 枚举", example = "3")
    private Integer transportMode;

    @Schema(description = "货主编号", example = "1024")
    private Long customerId;

    @Schema(description = "货主名称", example = "华东特种钢材")
    @ExcelProperty("货主名称")
    private String customerName;

    @Schema(description = "车次编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long tripId;

    @Schema(description = "派车单号", requiredMode = Schema.RequiredMode.REQUIRED, example = "TR202612240001")
    @ExcelProperty("派车单号")
    private String tripNo;

    @Schema(description = "主车车牌", example = "沪B88210")
    @ExcelProperty("主车车牌")
    private String vehicleNo;

    @Schema(description = "司机姓名", example = "王师傅")
    @ExcelProperty("司机姓名")
    private String driverName;

    @Schema(description = "回单状态，参见 TmsReceiptStatusEnum 枚举",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "0")
    @ExcelProperty(value = "回单状态", converter = DictConvert.class)
    @DictFormat(DictTypeConstants.RECEIPT_STATUS)
    private Integer status;

    @Schema(description = "签收时间", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("签收时间")
    private LocalDateTime signTime;

    @Schema(description = "签收人", example = "华东特种钢材")
    @ExcelProperty("签收人")
    private String signerName;

    @Schema(description = "回单照片")
    private List<String> fileUrls;

    @Schema(description = "磅单照片")
    private List<String> poundFileUrls;

    @Schema(description = "装货净重", example = "10.500")
    @ExcelProperty("装货净重")
    private BigDecimal loadWeight;

    @Schema(description = "实收净重", example = "10.500")
    @ExcelProperty("实收净重")
    private BigDecimal receiveWeight;

    @Schema(description = "磅差，实收减装货，单位：吨", example = "-0.150")
    @ExcelProperty("磅差（吨）")
    private BigDecimal diffWeight;

    @Schema(description = "本车实装主计量", example = "30.000")
    private BigDecimal loadedMeasure;

    @Schema(description = "实卸主计量", example = "29.850")
    private BigDecimal unloadedMeasure;

    @Schema(description = "审核人", example = "1024")
    private Long auditUserId;

    @Schema(description = "审核人名称", example = "张财务")
    @ExcelProperty("审核人名称")
    private String auditUserName;

    @Schema(description = "审核时间")
    @ExcelProperty("审核时间")
    private LocalDateTime auditTime;

    @Schema(description = "审核意见", example = "随便")
    @ExcelProperty("审核意见")
    private String auditRemark;

    @Schema(description = "备注", example = "随便")
    private String remark;

    @Schema(description = "受控费用是否已入账", example = "false")
    private Boolean billed;

    @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime createTime;

}
