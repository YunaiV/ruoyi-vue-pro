package cn.iocoder.yudao.module.tms.controller.admin.portal.driver.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - 司机端任务 Response VO")
@Data
public class DriverPortalTaskRespVO extends DriverPortalTaskPageRespVO {

    @Schema(description = "发车时间")
    private LocalDateTime departTime;

    @Schema(description = "站点", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<DriverPortalStopRespVO> stops;

    @Schema(description = "下一步动作：DEPART、ARRIVE、COMPLETE、NONE",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "ARRIVE")
    private String nextAction;

    @Schema(description = "下一步站点编号", example = "1024")
    private Long nextStopId;

}
