package cn.iocoder.yudao.module.tms.controller.admin.home.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - TMS 首页经营数据 Response VO")
@Data
public class TmsHomeFinanceRespVO {

    @Schema(description = "月份", requiredMode = Schema.RequiredMode.REQUIRED, example = "2026-12")
    private String month;

    @Schema(description = "应收总额，单位：分", requiredMode = Schema.RequiredMode.REQUIRED, example = "28460000")
    private Long receivableAmount;

    @Schema(description = "应付总额（含均摊成本），单位：分", requiredMode = Schema.RequiredMode.REQUIRED, example = "21145000")
    private Long payableAmount;

    @Schema(description = "单票平均毛利，单位：分；无已归集成本时为空", example = "61992")
    private Long avgProfitPerTicket;

    @Schema(description = "有效订单数", requiredMode = Schema.RequiredMode.REQUIRED, example = "124")
    private Integer ticketCount;

    @Schema(description = "成本已归集订单数", requiredMode = Schema.RequiredMode.REQUIRED, example = "118")
    private Integer costedTicketCount;

    @Schema(description = "统计时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime statTime;

}
