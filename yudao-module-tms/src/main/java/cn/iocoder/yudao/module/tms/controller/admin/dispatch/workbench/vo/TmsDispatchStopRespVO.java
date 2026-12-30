package cn.iocoder.yudao.module.tms.controller.admin.dispatch.workbench.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - 经停站预览 Response VO")
@Data
public class TmsDispatchStopRespVO {

    @Schema(description = "站点顺序", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer sort;

    @Schema(description = "站点类型，参见 TmsTripStopTypeEnum 枚举",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer type;

    @Schema(description = "地区编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer areaId;

    @Schema(description = "地区名称", example = "上海市/上海市/宝山区")
    private String areaName;

    @Schema(description = "详细地址", requiredMode = Schema.RequiredMode.REQUIRED, example = "富锦路 888 号")
    private String address;

    @Schema(description = "联系人", example = "华东特种钢材")
    private String contactName;

    @Schema(description = "联系电话", example = "15601691300")
    private String contactMobile;

    @Schema(description = "计划到达时间")
    private LocalDateTime planArriveTime;

    @Schema(description = "关联订单编号", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<Long> orderIds;

}
