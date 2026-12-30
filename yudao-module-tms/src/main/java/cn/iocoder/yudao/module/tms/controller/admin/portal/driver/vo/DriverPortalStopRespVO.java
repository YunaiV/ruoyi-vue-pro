package cn.iocoder.yudao.module.tms.controller.admin.portal.driver.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - 司机端站点 Response VO")
@Data
public class DriverPortalStopRespVO {

    @Schema(description = "站点编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long stopId;

    @Schema(description = "站点顺序", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer sort;

    @Schema(description = "站点类型，参见 TmsTripStopTypeEnum 枚举",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer stopType;

    @Schema(description = "站点状态，参见 TmsTripStopStatusEnum 枚举",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "10")
    private Integer status;

    @Schema(description = "地址", requiredMode = Schema.RequiredMode.REQUIRED, example = "上海市宝山区富锦路888号")
    private String address;

    @Schema(description = "联系人", example = "张工")
    private String contactName;

    @Schema(description = "联系电话", example = "13800001024")
    private String contactPhone;

    @Schema(description = "到达时间")
    private LocalDateTime arriveTime;

    @Schema(description = "完成时间")
    private LocalDateTime finishTime;

    @Schema(description = "货物", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<DriverPortalCargoRespVO> cargos;

}
