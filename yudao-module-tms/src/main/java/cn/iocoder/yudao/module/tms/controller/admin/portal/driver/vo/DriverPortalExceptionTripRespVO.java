package cn.iocoder.yudao.module.tms.controller.admin.portal.driver.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - 司机端可上报任务 Response VO")
@Data
public class DriverPortalExceptionTripRespVO {

    @Schema(description = "任务编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long tripId;

    @Schema(description = "派车单号", requiredMode = Schema.RequiredMode.REQUIRED, example = "TR202612240001")
    private String tripNo;

    @Schema(description = "车牌", requiredMode = Schema.RequiredMode.REQUIRED, example = "沪B88210")
    private String vehiclePlate;

    @Schema(description = "站点", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<DriverPortalStopRespVO> stops;

}
