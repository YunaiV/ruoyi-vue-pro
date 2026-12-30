package cn.iocoder.yudao.module.tms.controller.admin.dispatch.trip.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "管理后台 - 派车单改派 Request VO")
@Data
public class TmsTripReassignReqVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "编号不能为空")
    private Long id;

    @Schema(description = "承运商编号", example = "1024")
    private Long carrierId;

    @Schema(description = "主车编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "主车编号不能为空")
    private Long vehicleId;

    @Schema(description = "挂车编号", example = "1024")
    private Long trailerId;

    @Schema(description = "司机编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "司机编号不能为空")
    private Long driverId;

    @Schema(description = "改派原因", requiredMode = Schema.RequiredMode.REQUIRED, example = "车辆故障")
    @NotBlank(message = "改派原因不能为空")
    @Size(max = 255, message = "改派原因长度不能超过 255 个字符")
    private String reason;

    @Schema(description = "是否已确认提醒", example = "true")
    private Boolean confirmWarnings;

}
