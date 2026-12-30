package cn.iocoder.yudao.module.tms.controller.admin.portal.driver.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - 司机端到站 Request VO")
@Data
public class DriverPortalStopArriveReqVO {

    @Schema(description = "任务编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "任务编号不能为空")
    private Long tripId;

    @Schema(description = "站点编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "站点编号不能为空")
    private Long stopId;

    @Schema(description = "经度", example = "121.102345")
    private BigDecimal longitude;

    @Schema(description = "纬度", example = "31.304512")
    private BigDecimal latitude;

}
