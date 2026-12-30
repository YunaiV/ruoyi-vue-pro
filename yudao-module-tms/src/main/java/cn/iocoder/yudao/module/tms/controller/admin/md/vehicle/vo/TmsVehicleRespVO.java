package cn.iocoder.yudao.module.tms.controller.admin.md.vehicle.vo;

import cn.iocoder.yudao.framework.excel.core.annotations.DictFormat;
import cn.iocoder.yudao.framework.excel.core.convert.DictConvert;
import cn.iocoder.yudao.module.tms.enums.DictTypeConstants;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import org.apache.fesod.sheet.annotation.ExcelIgnoreUnannotated;
import org.apache.fesod.sheet.annotation.ExcelProperty;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - 车辆 Response VO")
@ExcelIgnoreUnannotated
@Data
public class TmsVehicleRespVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "车牌号", requiredMode = Schema.RequiredMode.REQUIRED, example = "NO202612240001")
    @ExcelProperty("车牌号")
    private String plateNo;

    @Schema(description = "颜色，字典 tms_plate_color", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @ExcelProperty(value = "颜色", converter = DictConvert.class)
    @DictFormat(DictTypeConstants.PLATE_COLOR)
    private Integer plateColor;

    @Schema(description = "类别，参见 TmsVehicleCategoryEnum 枚举",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @ExcelProperty(value = "类别", converter = DictConvert.class)
    @DictFormat(DictTypeConstants.VEHICLE_CATEGORY)
    private Integer vehicleCategory;

    @Schema(description = "归属，参见 TmsOwnershipTypeEnum 枚举",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @ExcelProperty(value = "归属", converter = DictConvert.class)
    @DictFormat(DictTypeConstants.OWNERSHIP_TYPE)
    private Integer ownershipType;

    @Schema(description = "承运商编号", example = "1024")
    private Long carrierId;

    @Schema(description = "承运商名称", example = "申通干线外协")
    @ExcelProperty("承运商名称")
    private String carrierName;

    @Schema(description = "车型字典，字典 tms_vehicle_type",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @ExcelProperty(value = "车型", converter = DictConvert.class)
    @DictFormat(DictTypeConstants.VEHICLE_TYPE)
    private Integer vehicleType;

    @Schema(description = "车长", example = "10.500")
    @ExcelProperty("车长")
    private BigDecimal vehicleLength;

    @Schema(description = "核载吨位", example = "10.500")
    @ExcelProperty("核载吨位")
    private BigDecimal loadWeight;

    @Schema(description = "核载方数", example = "10.500")
    @ExcelProperty("核载方数")
    private BigDecimal loadVolume;

    @Schema(description = "总质量", example = "10.500")
    @ExcelProperty("总质量")
    private BigDecimal grossWeight;

    @Schema(description = "准牵引总质量", example = "10.500")
    @ExcelProperty("准牵引总质量")
    private BigDecimal tractionWeight;

    @Schema(description = "默认挂车编号", example = "1024")
    private Long defaultTrailerId;

    @Schema(description = "默认挂车车牌", example = "沪B6612挂")
    private String defaultTrailerPlateNo;

    @Schema(description = "车辆识别代号", example = "车辆识别代号")
    @ExcelProperty("车辆识别代号")
    private String vin;

    @Schema(description = "状态，参见 CommonStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @ExcelProperty(value = "状态", converter = DictConvert.class)
    @DictFormat(cn.iocoder.yudao.module.system.enums.DictTypeConstants.COMMON_STATUS)
    private Integer status;

    @Schema(description = "备注", example = "随便")
    private String remark;

    @Schema(description = "证照状态，参见 TmsCertStateEnum 枚举", example = "0")
    private Integer certState;

    @Schema(description = "证照剩余天数，过期为负数", example = "17")
    private Integer certRemainDays;

    @Schema(description = "是否可派", example = "true")
    private Boolean dispatchable;

    @Schema(description = "禁派或提醒原因")
    private List<String> reasons;

    @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("创建时间")
    private LocalDateTime createTime;

}
