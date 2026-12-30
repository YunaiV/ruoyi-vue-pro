package cn.iocoder.yudao.module.tms.controller.admin.md.vehicle.vo;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.framework.dict.validation.InDict;
import cn.iocoder.yudao.module.tms.enums.DictTypeConstants;
import cn.iocoder.yudao.module.tms.enums.md.TmsOwnershipTypeEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsVehicleCategoryEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - 车辆分页 Request VO")
@Data
public class TmsVehiclePageReqVO extends PageParam {

    @Schema(description = "车牌号", example = "NO202612240001")
    private String plateNo;

    @Schema(description = "类别，参见 TmsVehicleCategoryEnum 枚举", example = "1")
    @InEnum(TmsVehicleCategoryEnum.class)
    private Integer vehicleCategory;

    @Schema(description = "归属，参见 TmsOwnershipTypeEnum 枚举", example = "1")
    @InEnum(TmsOwnershipTypeEnum.class)
    private Integer ownershipType;

    @Schema(description = "承运商编号", example = "1024")
    private Long carrierId;

    @Schema(description = "车型字典，字典 tms_vehicle_type", example = "1")
    @InDict(type = DictTypeConstants.VEHICLE_TYPE)
    private Integer vehicleType;

    @Schema(description = "状态，参见 CommonStatusEnum 枚举", example = "1")
    @InEnum(CommonStatusEnum.class)
    private Integer status;

}
