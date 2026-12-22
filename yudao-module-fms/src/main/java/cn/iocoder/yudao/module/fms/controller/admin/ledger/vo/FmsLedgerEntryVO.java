package cn.iocoder.yudao.module.fms.controller.admin.ledger.vo;

import cn.iocoder.yudao.module.fms.dal.dataobject.voucher.FmsVoucherEntryDO;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * FMS 账簿凭证分录 VO
 *
 * @author 芋道源码
 */
@Schema(description = "管理后台 - FMS 账簿凭证分录 VO")
@Data
public class FmsLedgerEntryVO {

    @Schema(description = "分录编号", example = "1024")
    private Long entryId;
    @Schema(description = "凭证编号", example = "1024")
    private Long voucherId;
    @Schema(description = "科目编号", example = "1024")
    private Long subjectId;
    @Schema(description = "凭证日期")
    private LocalDateTime voucherTime;
    @Schema(description = "凭证号", example = "1")
    private Integer voucherNumber;
    @Schema(description = "凭证字名称", example = "记")
    private String voucherWordName;
    @Schema(description = "摘要内容", example = "支付办公用品款")
    private String digest;
    @Schema(description = "借方金额", example = "205.00")
    private BigDecimal debitAmount;
    @Schema(description = "贷方金额", example = "205.00")
    private BigDecimal creditAmount;
    @Schema(description = "数量", example = "10")
    private BigDecimal quantity;
    @Schema(description = "单价", example = "20.50")
    private BigDecimal unitPrice;
    @Schema(description = "显示顺序", example = "10")
    private Integer sort;
    @Schema(description = "辅助核算组合编号", example = "2048")
    private Long assistCombinationId;
    @Schema(description = "辅助核算项目数组")
    private List<FmsVoucherEntryDO.AuxiliaryItem> auxiliaries;

}
