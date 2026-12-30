package cn.iocoder.yudao.module.tms.controller.admin.finance.statement.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - 待出账费用 Response VO")
@Data
public class TmsStatementCandidateFeeRespVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "订单编号", example = "1024")
    private Long orderId;

    @Schema(description = "订单号", example = "TO202612240001")
    private String orderNo;

    @Schema(description = "车次编号", example = "1024")
    private Long tripId;

    @Schema(description = "派车单号", example = "TR202612240001")
    private String tripNo;

    @Schema(description = "费用类型，参见 TmsFeeTypeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "10")
    private Integer feeType;

    @Schema(description = "来源，参见 TmsFeeSourceTypeEnum 枚举",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer sourceType;

    @Schema(description = "金额，单位：分", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long amount;

    @Schema(description = "发生时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime occurTime;

    @Schema(description = "备注", example = "随便")
    private String remark;

    @Schema(description = "是否可入账", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
    private Boolean selectable;

    @Schema(description = "不可入账原因", example = "回单未核收")
    private String blockReason;

}
