package cn.iocoder.yudao.module.tms.controller.admin.md.vehicle.vo;

import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.framework.dict.validation.InDict;
import cn.iocoder.yudao.module.tms.enums.DictTypeConstants;
import cn.iocoder.yudao.module.tms.enums.md.TmsOwnershipTypeEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsVehicleCategoryEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsVehicleTypeEnum;
import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - 车辆新增/修改 Request VO")
@Data
public class TmsVehicleSaveReqVO {

    @Schema(description = "编号", example = "1024")
    private Long id;

    @Schema(description = "车牌号", requiredMode = Schema.RequiredMode.REQUIRED, example = "NO202612240001")
    @NotBlank(message = "车牌号不能为空")
    @Size(max = 16, message = "车牌号长度不能超过 16 个字符")
    private String plateNo;

    @Schema(description = "颜色，字典 tms_plate_color", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "颜色不能为空")
    @InDict(type = DictTypeConstants.PLATE_COLOR)
    private Integer plateColor;

    @Schema(description = "类别，参见 TmsVehicleCategoryEnum 枚举",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "类别不能为空")
    @InEnum(TmsVehicleCategoryEnum.class)
    private Integer vehicleCategory;

    @Schema(description = "归属，参见 TmsOwnershipTypeEnum 枚举",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "归属不能为空")
    @InEnum(TmsOwnershipTypeEnum.class)
    private Integer ownershipType;

    @Schema(description = "承运商编号", example = "1024")
    private Long carrierId;

    @Schema(description = "车型字典，字典 tms_vehicle_type",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "车型不能为空")
    @InDict(type = DictTypeConstants.VEHICLE_TYPE)
    private Integer vehicleType;

    @Schema(description = "车长", example = "10.500")
    @DecimalMin(value = "0", message = "车长不能小于 0")
    @Digits(integer = 4, fraction = 2, message = "车长最多 2 位小数")
    private BigDecimal vehicleLength;

    @Schema(description = "核载吨位", example = "10.500")
    @DecimalMin(value = "0", message = "核载吨位不能小于 0")
    @Digits(integer = 7, fraction = 3, message = "核载吨位最多 3 位小数")
    private BigDecimal loadWeight;

    @Schema(description = "核载方数", example = "10.500")
    @DecimalMin(value = "0", message = "核载方数不能小于 0")
    @Digits(integer = 7, fraction = 3, message = "核载方数最多 3 位小数")
    private BigDecimal loadVolume;

    @Schema(description = "总质量", example = "10.500")
    @DecimalMin(value = "0", message = "总质量不能小于 0")
    @Digits(integer = 7, fraction = 3, message = "总质量最多 3 位小数")
    private BigDecimal grossWeight;

    @Schema(description = "准牵引总质量", example = "10.500")
    @DecimalMin(value = "0", message = "准牵引总质量不能小于 0")
    @Digits(integer = 7, fraction = 3, message = "准牵引总质量最多 3 位小数")
    private BigDecimal tractionWeight;

    @Schema(description = "默认挂车编号", example = "1024")
    private Long defaultTrailerId;

    @Schema(description = "车辆识别代号", example = "车辆识别代号")
    @Size(max = 32, message = "车辆识别代号长度不能超过 32 个字符")
    private String vin;

    @Schema(description = "备注", example = "随便")
    @Size(max = 500, message = "备注长度不能超过 500 个字符")
    private String remark;

    @AssertTrue(message = "外协时，需要选择承运商")
    @JsonIgnore
    public boolean isCarrierIdValid() {
        return ObjUtil.notEqual(ownershipType, TmsOwnershipTypeEnum.OUTSOURCE.getType()) || carrierId != null;
    }

    @AssertTrue(message = "核载吨位需要大于 0")
    @JsonIgnore
    public boolean isLoadWeightValid() {
        // 牵引车的装载能力取挂车，核载吨位可为空
        boolean tractor = TmsVehicleCategoryEnum.MAIN.getCategory().equals(vehicleCategory)
                && TmsVehicleTypeEnum.TRACTOR.getType().equals(vehicleType);
        return tractor || (loadWeight != null && loadWeight.signum() > 0);
    }

}
