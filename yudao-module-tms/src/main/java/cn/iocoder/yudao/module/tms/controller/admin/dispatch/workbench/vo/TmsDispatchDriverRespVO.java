package cn.iocoder.yudao.module.tms.controller.admin.dispatch.workbench.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - 可派司机 Response VO")
@Data
public class TmsDispatchDriverRespVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "姓名", requiredMode = Schema.RequiredMode.REQUIRED, example = "华东特种钢材")
    private String name;

    @Schema(description = "手机号", requiredMode = Schema.RequiredMode.REQUIRED, example = "15601691300")
    private String mobile;

    @Schema(description = "归属，参见 TmsOwnershipTypeEnum 枚举",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer ownershipType;

    @Schema(description = "承运商编号", example = "1024")
    private Long carrierId;

    @Schema(description = "准驾车型，字典 tms_license_type", requiredMode = Schema.RequiredMode.REQUIRED, example = "准驾车型")
    private String licenseType;

    @Schema(description = "默认主车编号", example = "1024")
    private Long defaultVehicleId;

    @Schema(description = "是否可派", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
    private Boolean dispatchable;

    @Schema(description = "禁派或提醒原因", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<String> reasons;

}
