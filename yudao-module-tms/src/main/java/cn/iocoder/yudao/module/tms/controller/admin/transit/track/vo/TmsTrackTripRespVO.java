package cn.iocoder.yudao.module.tms.controller.admin.transit.track.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - 在途车次 Response VO")
@Data
public class TmsTrackTripRespVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "派车单号", requiredMode = Schema.RequiredMode.REQUIRED, example = "NO202612240001")
    private String no;

    @Schema(description = "状态，参见 TmsTripStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "10")
    private Integer status;

    @Schema(description = "承运商名称", example = "申通干线外协")
    private String carrierName;

    @Schema(description = "主车车牌快照", requiredMode = Schema.RequiredMode.REQUIRED, example = "NO202612240001")
    private String vehicleNo;

    @Schema(description = "司机姓名快照", requiredMode = Schema.RequiredMode.REQUIRED, example = "华东特种钢材")
    private String driverName;

    @Schema(description = "司机电话快照", example = "15601691300")
    private String driverMobile;

    @Schema(description = "计划发车时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime planDepartTime;

    @Schema(description = "实际发车时间")
    private LocalDateTime departTime;

    @Schema(description = "完成时间")
    private LocalDateTime finishTime;

    @Schema(description = "路线摘要", example = "上海市→苏州市")
    private String routeSummary;

    @Schema(description = "配载订单数", requiredMode = Schema.RequiredMode.REQUIRED, example = "2")
    private Integer orderCount;

    @Schema(description = "站点数", requiredMode = Schema.RequiredMode.REQUIRED, example = "3")
    private Integer stopCount;

    @Schema(description = "已完成站点数", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer finishedStopCount;

    @Schema(description = "最新节点类型，参见 TmsTrackEventTypeEnum 枚举", example = "40")
    private Integer latestEventType;

    @Schema(description = "最新节点时间")
    private LocalDateTime latestEventTime;

    @Schema(description = "最新节点位置", example = "昆山花桥服务区")
    private String latestAddress;

    @Schema(description = "最新节点操作来源，参见 TmsExceptionReportSourceEnum 枚举", example = "10")
    private Integer latestOperatorSource;

    @Schema(description = "是否停滞超时", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
    private Boolean delayed;

}
