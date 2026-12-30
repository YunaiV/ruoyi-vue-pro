package cn.iocoder.yudao.module.tms.controller.admin.finance.statement.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY;

@Schema(description = "管理后台 - 对账单 Response VO")
@Data
public class TmsStatementRespVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "对账单号", requiredMode = Schema.RequiredMode.REQUIRED, example = "NO202612240001")
    private String no;

    @Schema(description = "方向，参见 TmsFeeDirectionEnum 枚举",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer direction;

    @Schema(description = "往来方类型，参见 TmsPartyTypeEnum 枚举",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer partyType;

    @Schema(description = "往来方编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long partyId;

    @Schema(description = "往来方名称快照", requiredMode = Schema.RequiredMode.REQUIRED, example = "华东特种钢材")
    private String partyName;

    @Schema(description = "账期开始", requiredMode = Schema.RequiredMode.REQUIRED, example = "2026-12-25")
    @JsonFormat(pattern = FORMAT_YEAR_MONTH_DAY)
    private LocalDate periodStart;

    @Schema(description = "账期截止", requiredMode = Schema.RequiredMode.REQUIRED, example = "2026-12-25")
    @JsonFormat(pattern = FORMAT_YEAR_MONTH_DAY)
    private LocalDate periodEnd;

    @Schema(description = "到期日", example = "2026-12-25")
    @JsonFormat(pattern = FORMAT_YEAR_MONTH_DAY)
    private LocalDate dueDate;

    @Schema(description = "费用合计，单位：分", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long feeAmount;

    @Schema(description = "调差合计，单位：分", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long adjustAmount;

    @Schema(description = "净额，单位：分", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long netAmount;

    @Schema(description = "已核销金额，单位：分", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long paidAmount;

    @Schema(description = "账单状态，参见 TmsStatementStatusEnum 枚举",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "10")
    private Integer status;

    @Schema(description = "结算状态，参见 TmsSettlementStatusEnum 枚举",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "0")
    private Integer settlementStatus;

    @Schema(description = "确认人", example = "1024")
    private Long confirmUserId;

    @Schema(description = "确认人名称", example = "张财务")
    private String confirmUserName;

    @Schema(description = "内部确认时间")
    private LocalDateTime confirmTime;

    @Schema(description = "货主确认状态，参见 TmsCustomerConfirmStatusEnum 枚举",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "0")
    private Integer customerConfirmStatus;

    @Schema(description = "货主异议说明", example = "现场核实")
    private String disputeReason;

    @Schema(description = "货主提异议时间")
    private LocalDateTime disputeTime;

    @Schema(description = "备注", example = "随便")
    private String remark;

    @Schema(description = "对账单明细")
    private List<Item> items;

    @Schema(description = "关联收付款")
    private List<Payment> payments;

    @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime createTime;

    @Schema(description = "管理后台 - 对账单明细 Response VO")
    @Data
    public static class Item {

        @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
        private Long id;

        @Schema(description = "行类型，参见 TmsStatementItemTypeEnum 枚举",
                requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
        private Integer itemType;

        @Schema(description = "费用编号", example = "1024")
        private Long feeId;

        @Schema(description = "金额，单位：分", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
        private Long amount;

        @Schema(description = "调差原因，字典 tms_statement_adjust_reason", example = "1")
        private Integer adjustReason;

        @Schema(description = "说明", example = "随便")
        private String remark;

        @Schema(description = "费用类型，参见 TmsFeeTypeEnum 枚举", example = "10")
        private Integer feeType;

        @Schema(description = "订单号", example = "TO202612240001")
        private String orderNo;

        @Schema(description = "派车单号", example = "TR202612240001")
        private String tripNo;

        @Schema(description = "发生时间")
        private LocalDateTime occurTime;

    }

    @Schema(description = "管理后台 - 对账单关联收付款 Response VO")
    @Data
    public static class Payment {

        @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
        private Long id;

        @Schema(description = "收付款单号", requiredMode = Schema.RequiredMode.REQUIRED, example = "NO202612240001")
        private String no;

        @Schema(description = "状态，参见 TmsPaymentStatusEnum 枚举",
                requiredMode = Schema.RequiredMode.REQUIRED, example = "10")
        private Integer status;

        @Schema(description = "收付方式，字典 tms_payment_method",
                requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
        private Integer paymentMethod;

        @Schema(description = "收付时间", requiredMode = Schema.RequiredMode.REQUIRED)
        private LocalDateTime paymentTime;

        @Schema(description = "本单核销金额，单位：分", requiredMode = Schema.RequiredMode.REQUIRED, example = "500000")
        private Long amount;

    }

}
