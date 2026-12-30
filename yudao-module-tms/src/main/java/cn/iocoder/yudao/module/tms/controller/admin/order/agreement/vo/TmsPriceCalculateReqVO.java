package cn.iocoder.yudao.module.tms.controller.admin.order.agreement.vo;

import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.framework.dict.validation.InDict;
import cn.iocoder.yudao.module.tms.enums.DictTypeConstants;
import cn.iocoder.yudao.module.tms.enums.finance.TmsFeeDirectionEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

@Schema(description = "管理后台 - 价格试算 Request VO")
@Data
public class TmsPriceCalculateReqVO {

    @Schema(description = "协议方向，参见 TmsFeeDirectionEnum 枚举",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "协议方向不能为空")
    @InEnum(TmsFeeDirectionEnum.class)
    private Integer direction;

    @Schema(description = "往来对象编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "往来对象编号不能为空")
    private Long partnerId;

    @Schema(description = "计价日期", requiredMode = Schema.RequiredMode.REQUIRED, example = "2026-12-25")
    @NotNull(message = "计价日期不能为空")
    private LocalDate bizDate;

    @Schema(description = "始发地区编号", example = "310113")
    private Integer startAreaId;

    @Schema(description = "目的地区编号", example = "320571")
    private Integer endAreaId;

    @Schema(description = "货物类型", example = "2")
    private Integer goodsType;

    @Schema(description = "车型，字典 tms_vehicle_type", example = "4")
    @InDict(type = DictTypeConstants.VEHICLE_TYPE)
    private Integer vehicleType;

    @Schema(description = "重量，单位：吨", example = "100.000")
    private BigDecimal weight;

    @Schema(description = "体积，单位：方", example = "30.500")
    private BigDecimal volume;

    @Schema(description = "件数", example = "10")
    private Integer count;

}
