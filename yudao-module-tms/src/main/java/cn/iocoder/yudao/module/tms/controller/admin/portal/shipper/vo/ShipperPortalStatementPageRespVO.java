package cn.iocoder.yudao.module.tms.controller.admin.portal.shipper.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY;

@Schema(description = "管理后台 - 货主端运费对账分页 Response VO")
@Data
public class ShipperPortalStatementPageRespVO {

    @Schema(description = "对账单编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "对账单号", requiredMode = Schema.RequiredMode.REQUIRED, example = "ST202612240001")
    private String statementNo;

    @Schema(description = "货主名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "华东特种钢材")
    private String customerName;

    @Schema(description = "账期开始", requiredMode = Schema.RequiredMode.REQUIRED, example = "2026-12-25")
    @JsonFormat(pattern = FORMAT_YEAR_MONTH_DAY)
    private LocalDate periodStart;

    @Schema(description = "账期截止", requiredMode = Schema.RequiredMode.REQUIRED, example = "2026-12-25")
    @JsonFormat(pattern = FORMAT_YEAR_MONTH_DAY)
    private LocalDate periodEnd;

    @Schema(description = "订单数", requiredMode = Schema.RequiredMode.REQUIRED, example = "14")
    private Integer orderCount;

    @Schema(description = "运费总额，单位：分", requiredMode = Schema.RequiredMode.REQUIRED, example = "4860000")
    private Long freightTotal;

    @Schema(description = "已付金额，单位：分", requiredMode = Schema.RequiredMode.REQUIRED, example = "2000000")
    private Long paidTotal;

    @Schema(description = "确认状态，参见 TmsCustomerConfirmStatusEnum 枚举",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "10")
    private Integer portalStatus;

    @Schema(description = "货主确认时间")
    private LocalDateTime confirmTime;

}
