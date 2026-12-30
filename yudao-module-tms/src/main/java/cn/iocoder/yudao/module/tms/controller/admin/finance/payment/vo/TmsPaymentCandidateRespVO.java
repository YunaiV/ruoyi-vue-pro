package cn.iocoder.yudao.module.tms.controller.admin.finance.payment.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDate;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY;

@Schema(description = "管理后台 - 待核销对账单 Response VO")
@Data
public class TmsPaymentCandidateRespVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "对账单号", requiredMode = Schema.RequiredMode.REQUIRED, example = "NO202612240001")
    private String no;

    @Schema(description = "账期开始", requiredMode = Schema.RequiredMode.REQUIRED, example = "2026-12-25")
    @JsonFormat(pattern = FORMAT_YEAR_MONTH_DAY)
    private LocalDate periodStart;

    @Schema(description = "账期截止", requiredMode = Schema.RequiredMode.REQUIRED, example = "2026-12-25")
    @JsonFormat(pattern = FORMAT_YEAR_MONTH_DAY)
    private LocalDate periodEnd;

    @Schema(description = "到期日", example = "2026-12-25")
    @JsonFormat(pattern = FORMAT_YEAR_MONTH_DAY)
    private LocalDate dueDate;

    @Schema(description = "净额，单位：分", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long netAmount;

    @Schema(description = "已核销金额，单位：分", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long paidAmount;

    @Schema(description = "未核销金额，单位：分", requiredMode = Schema.RequiredMode.REQUIRED, example = "2860000")
    private Long unpaidAmount;

}
