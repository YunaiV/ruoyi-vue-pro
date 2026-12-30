package cn.iocoder.yudao.module.tms.controller.admin.dispatch.trip.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - TMS 派车单操作日志 Response VO")
@Data
public class TmsTripOperateLogRespVO {

    @Schema(description = "日志编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "操作人名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "芋道源码")
    private String userName;

    @Schema(description = "操作名", requiredMode = Schema.RequiredMode.REQUIRED, example = "改派")
    private String subType;

    @Schema(description = "操作内容", requiredMode = Schema.RequiredMode.REQUIRED, example = "改派车辆沪A60002")
    private String action;

    @Schema(description = "操作时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime createTime;

}
