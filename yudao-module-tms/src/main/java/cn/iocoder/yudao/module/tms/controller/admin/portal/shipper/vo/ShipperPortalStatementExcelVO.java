package cn.iocoder.yudao.module.tms.controller.admin.portal.shipper.vo;

import cn.iocoder.yudao.module.tms.framework.excel.core.TmsMoneyConvert;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import org.apache.fesod.sheet.annotation.ExcelIgnoreUnannotated;
import org.apache.fesod.sheet.annotation.ExcelProperty;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - 货主端对账明细导出 Response VO")
@ExcelIgnoreUnannotated
@Data
public class ShipperPortalStatementExcelVO {

    @Schema(description = "订单号", example = "TO202612240001")
    @ExcelProperty("订单号")
    private String orderNo;

    @Schema(description = "委托单号", example = "CK2612091")
    @ExcelProperty("委托单号")
    private String customerOrderNo;

    @Schema(description = "签收时间")
    @ExcelProperty("签收时间")
    private LocalDateTime signTime;

    @Schema(description = "始发城市", example = "上海市")
    @ExcelProperty("始发城市")
    private String originCity;

    @Schema(description = "目的城市", example = "苏州市")
    @ExcelProperty("目的城市")
    private String destinationCity;

    @Schema(description = "计费重量，单位：吨", example = "30.000")
    @ExcelProperty("计费重量（吨）")
    private BigDecimal billingWeight;

    @Schema(description = "计费体积，单位：方", example = "18.500")
    @ExcelProperty("计费体积（方）")
    private BigDecimal billingVolume;

    @Schema(description = "费用项目", requiredMode = Schema.RequiredMode.REQUIRED, example = "运费")
    @ExcelProperty("费用项目")
    private String feeItemName;

    @Schema(description = "金额，单位：分", requiredMode = Schema.RequiredMode.REQUIRED, example = "780000")
    @ExcelProperty(value = "金额（元）", converter = TmsMoneyConvert.class)
    private Long freightAmount;

}
