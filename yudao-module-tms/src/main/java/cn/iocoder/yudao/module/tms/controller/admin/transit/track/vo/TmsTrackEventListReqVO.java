package cn.iocoder.yudao.module.tms.controller.admin.transit.track.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Schema(description = "管理后台 - 在途节点列表 Request VO")
@Data
public class TmsTrackEventListReqVO {

    @Schema(description = "派车单编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "派车单编号不能为空")
    private Long tripId;

}
