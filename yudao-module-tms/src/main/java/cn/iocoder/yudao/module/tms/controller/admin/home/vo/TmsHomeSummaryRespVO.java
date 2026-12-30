package cn.iocoder.yudao.module.tms.controller.admin.home.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - TMS 首页运营待办 Response VO")
@Data
public class TmsHomeSummaryRespVO {

    @Schema(description = "今日接单数", requiredMode = Schema.RequiredMode.REQUIRED, example = "34")
    private Long todayOrderCount;

    @Schema(description = "待调度订单数", requiredMode = Schema.RequiredMode.REQUIRED, example = "24")
    private Long pendingDispatchCount;

    @Schema(description = "在途车次数", requiredMode = Schema.RequiredMode.REQUIRED, example = "18")
    private Long inTransitTripCount;

    @Schema(description = "待核收回单数", requiredMode = Schema.RequiredMode.REQUIRED, example = "19")
    private Long pendingPodCount;

    @Schema(description = "未闭环异常数", requiredMode = Schema.RequiredMode.REQUIRED, example = "6")
    private Long openExceptionCount;

    @Schema(description = "临期证照数", requiredMode = Schema.RequiredMode.REQUIRED, example = "7")
    private Long licenseExpiringCount;

    @Schema(description = "过期证照数", requiredMode = Schema.RequiredMode.REQUIRED, example = "3")
    private Long licenseExpiredCount;

    @Schema(description = "证照预警列表，过期优先，最多 10 条", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<TmsHomeLicenseRespVO> licenseWarnings;

    @Schema(description = "统计时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime statTime;

}
