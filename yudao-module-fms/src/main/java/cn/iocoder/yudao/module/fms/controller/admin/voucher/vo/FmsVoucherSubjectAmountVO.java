package cn.iocoder.yudao.module.fms.controller.admin.voucher.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

/**
 * FMS 凭证科目发生额 VO
 *
 * @author 芋道源码
 */
@Schema(description = "管理后台 - FMS 凭证科目发生额 VO")
@Data
public class FmsVoucherSubjectAmountVO {

    @Schema(description = "科目编号", example = "1024")
    private Long subjectId;
    @Schema(description = "借方发生额", example = "205.00")
    private BigDecimal debitAmount;
    @Schema(description = "贷方发生额", example = "205.00")
    private BigDecimal creditAmount;

}
