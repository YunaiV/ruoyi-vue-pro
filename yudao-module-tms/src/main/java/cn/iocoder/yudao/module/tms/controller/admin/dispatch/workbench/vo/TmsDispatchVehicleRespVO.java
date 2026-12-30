package cn.iocoder.yudao.module.tms.controller.admin.dispatch.workbench.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

@Schema(description = "管理后台 - 可派车辆 Response VO")
@Data
public class TmsDispatchVehicleRespVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "车牌号", requiredMode = Schema.RequiredMode.REQUIRED, example = "NO202612240001")
    private String plateNo;

    @Schema(description = "类别，参见 TmsVehicleCategoryEnum 枚举",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer vehicleCategory;

    @Schema(description = "归属，参见 TmsOwnershipTypeEnum 枚举",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer ownershipType;

    @Schema(description = "承运商编号", example = "1024")
    private Long carrierId;

    @Schema(description = "车型字典，字典 tms_vehicle_type",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer vehicleType;

    @Schema(description = "车长", example = "10.500")
    private BigDecimal vehicleLength;

    @Schema(description = "核载吨位", example = "10.500")
    private BigDecimal loadWeight;

    @Schema(description = "核载方数", example = "10.500")
    private BigDecimal loadVolume;

    @Schema(description = "默认挂车编号", example = "1024")
    private Long defaultTrailerId;

    @Schema(description = "是否可派", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
    private Boolean dispatchable;

    @Schema(description = "禁派或提醒原因", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<String> reasons;

}
