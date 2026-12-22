package cn.iocoder.yudao.module.fms.controller.admin.voucher.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import org.apache.fesod.sheet.annotation.ExcelIgnoreUnannotated;
import org.apache.fesod.sheet.annotation.ExcelProperty;
import org.apache.fesod.sheet.annotation.format.DateTimeFormat;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - FMS 凭证导出 Response VO")
@Data
@ExcelIgnoreUnannotated
public class FmsVoucherExportRespVO {

    @Schema(description = "凭证日期", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("日期")
    @DateTimeFormat("yyyy-MM-dd")
    private LocalDateTime voucherTime;

    @Schema(description = "凭证字", requiredMode = Schema.RequiredMode.REQUIRED, example = "记")
    @ExcelProperty("凭证字")
    private String voucherWordName;

    @Schema(description = "凭证号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @ExcelProperty("凭证号")
    private Integer voucherNumber;

    @Schema(description = "摘要", requiredMode = Schema.RequiredMode.REQUIRED, example = "支付办公用品款")
    @ExcelProperty("摘要")
    private String digest;

    @Schema(description = "科目代码", requiredMode = Schema.RequiredMode.REQUIRED, example = "1001")
    @ExcelProperty("科目代码")
    private String subjectCode;

    @Schema(description = "科目名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "库存现金")
    @ExcelProperty("科目名称")
    private String subjectName;

    @Schema(description = "借方金额", requiredMode = Schema.RequiredMode.REQUIRED, example = "205.00")
    @ExcelProperty("借方金额")
    private BigDecimal debitAmount;

    @Schema(description = "贷方金额", requiredMode = Schema.RequiredMode.REQUIRED, example = "205.00")
    @ExcelProperty("贷方金额")
    private BigDecimal creditAmount;

    @Schema(description = "附件数", requiredMode = Schema.RequiredMode.REQUIRED, example = "10")
    @ExcelProperty("附件数")
    private Integer attachmentCount;

    @Schema(description = "制单人", example = "芋道")
    @ExcelProperty("制单人")
    private String creatorUserName;

    @Schema(description = "审核人", example = "芋道")
    @ExcelProperty("审核人")
    private String reviewerUserName;

}
