package cn.iocoder.yudao.module.tms.controller.admin.finance.payment.vo;

import cn.iocoder.yudao.framework.excel.core.annotations.DictFormat;
import cn.iocoder.yudao.framework.excel.core.convert.DictConvert;
import cn.iocoder.yudao.module.tms.enums.DictTypeConstants;
import cn.iocoder.yudao.module.tms.framework.excel.core.TmsMoneyConvert;
import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import org.apache.fesod.sheet.annotation.ExcelIgnoreUnannotated;
import org.apache.fesod.sheet.annotation.ExcelProperty;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY;

@Schema(description = "管理后台 - 收付款单 Response VO")
@ExcelIgnoreUnannotated
@Data
public class TmsPaymentRespVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "收付款单号", requiredMode = Schema.RequiredMode.REQUIRED, example = "NO202612240001")
    @ExcelProperty("收付款单号")
    private String no;

    @Schema(description = "方向，参见 TmsFeeDirectionEnum 枚举",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @ExcelProperty(value = "方向", converter = DictConvert.class)
    @DictFormat(DictTypeConstants.FEE_DIRECTION)
    private Integer direction;

    @Schema(description = "往来方类型，参见 TmsPartyTypeEnum 枚举",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @ExcelProperty(value = "往来方类型", converter = DictConvert.class)
    @DictFormat(DictTypeConstants.PARTY_TYPE)
    private Integer partyType;

    @Schema(description = "往来方编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long partyId;

    @Schema(description = "往来方名称快照", requiredMode = Schema.RequiredMode.REQUIRED, example = "华东特种钢材")
    @ExcelProperty("往来方名称")
    private String partyName;

    @Schema(description = "金额，单位：分", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @ExcelProperty(value = "金额（元）", converter = TmsMoneyConvert.class)
    private Long amount;

    @Schema(description = "收付方式，字典 tms_payment_method",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @ExcelProperty(value = "收付方式", converter = DictConvert.class)
    @DictFormat(DictTypeConstants.PAYMENT_METHOD)
    private Integer paymentMethod;

    @Schema(description = "银行流水号", example = "NO202612240001")
    @ExcelProperty("银行流水号")
    private String bankFlowNo;

    @Schema(description = "收付时间", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("收付时间")
    private LocalDateTime paymentTime;

    @Schema(description = "水单凭证地址")
    private List<String> voucherUrls;

    @Schema(description = "状态，参见 TmsPaymentStatusEnum 枚举",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "10")
    @ExcelProperty(value = "状态", converter = DictConvert.class)
    @DictFormat(DictTypeConstants.PAYMENT_STATUS)
    private Integer status;

    @Schema(description = "作废人", example = "1024")
    private Long voidUserId;

    @Schema(description = "作废人名称", example = "张财务")
    private String voidUserName;

    @Schema(description = "作废时间")
    @ExcelProperty("作废时间")
    private LocalDateTime voidTime;

    @Schema(description = "作废原因", example = "现场核实")
    @ExcelProperty("作废原因")
    private String voidReason;

    @Schema(description = "备注", example = "随便")
    @ExcelProperty("备注")
    private String remark;

    @Schema(description = "录入人名称", example = "张财务")
    private String creatorName;

    @Schema(description = "核销明细")
    private List<Item> items;

    @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime createTime;

    @Schema(description = "管理后台 - 核销明细 Response VO")
    @Data
    public static class Item {

        @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
        private Long id;

        @Schema(description = "对账单编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
        private Long statementId;

        @Schema(description = "对账单号", requiredMode = Schema.RequiredMode.REQUIRED, example = "ST202612240001")
        private String statementNo;

        @Schema(description = "账期开始", example = "2026-12-25")
        @JsonFormat(pattern = FORMAT_YEAR_MONTH_DAY)
        private LocalDate periodStart;

        @Schema(description = "账期截止", example = "2026-12-25")
        @JsonFormat(pattern = FORMAT_YEAR_MONTH_DAY)
        private LocalDate periodEnd;

        @Schema(description = "净额，单位：分", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
        private Long netAmount;

        @Schema(description = "已核销金额，单位：分", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
        private Long paidAmount;

        @Schema(description = "结算状态，参见 TmsSettlementStatusEnum 枚举",
                requiredMode = Schema.RequiredMode.REQUIRED, example = "0")
        private Integer settlementStatus;

        @Schema(description = "核销金额，单位：分", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
        private Long amount;

    }

}
