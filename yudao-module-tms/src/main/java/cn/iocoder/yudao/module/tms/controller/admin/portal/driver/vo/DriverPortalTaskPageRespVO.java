package cn.iocoder.yudao.module.tms.controller.admin.portal.driver.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - 司机端任务分页 Response VO")
@Data
public class DriverPortalTaskPageRespVO {

    @Schema(description = "任务编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long tripId;

    @Schema(description = "派车单号", requiredMode = Schema.RequiredMode.REQUIRED, example = "TR202612240001")
    private String tripNo;

    @Schema(description = "车牌", requiredMode = Schema.RequiredMode.REQUIRED, example = "沪B88210")
    private String vehiclePlate;

    @Schema(description = "始发城市", example = "上海市")
    private String originCity;

    @Schema(description = "目的城市", example = "苏州市")
    private String destinationCity;

    @Schema(description = "计划发车时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime planDepartTime;

    @Schema(description = "站点数", requiredMode = Schema.RequiredMode.REQUIRED, example = "3")
    private Integer stopCount;

    @Schema(description = "已完成站点数", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer finishedStopCount;

    @Schema(description = "任务状态，参见 TmsTripStatusEnum 枚举",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "20")
    private Integer portalStatus;

}
