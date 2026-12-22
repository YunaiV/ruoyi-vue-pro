package cn.iocoder.yudao.module.fms.controller.admin.ledger.vo.detail;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import org.apache.fesod.sheet.annotation.ExcelIgnoreUnannotated;
import org.apache.fesod.sheet.annotation.ExcelProperty;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * FMS 明细账导出 Response VO
 *
 * @author 芋道源码
 */
@Schema(description = "管理后台 - FMS 明细账导出 Response VO")
@Data
@ExcelIgnoreUnannotated
public class FmsLedgerDetailExportRespVO {

    @Schema(description = "科目", example = "1001 库存现金")
    @ExcelProperty("科目")
    private String subject;

    @Schema(description = "记账日期")
    @ExcelProperty("日期")
    private LocalDate accountDate;

    @Schema(description = "凭证字号", example = "记-1")
    @ExcelProperty("凭证字号")
    private String voucherNumber;

    @Schema(description = "摘要", example = "报销办公用品")
    @ExcelProperty("摘要")
    private String digest;

    @Schema(description = "借方金额", example = "205.00")
    @ExcelProperty("借方")
    private BigDecimal debitAmount;

    @Schema(description = "贷方金额", example = "205.00")
    @ExcelProperty("贷方")
    private BigDecimal creditAmount;

    @Schema(description = "余额方向", example = "借")
    @ExcelProperty("方向")
    private String balanceDirection;

    @Schema(description = "余额", example = "100.00")
    @ExcelProperty("余额")
    private BigDecimal balance;

}
