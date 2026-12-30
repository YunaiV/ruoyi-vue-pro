package cn.iocoder.yudao.module.tms.controller.admin.order.agreement.vo;

import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.framework.dict.validation.InDict;
import cn.iocoder.yudao.framework.ip.core.utils.AreaUtils;
import cn.iocoder.yudao.module.tms.enums.DictTypeConstants;
import cn.iocoder.yudao.module.tms.enums.finance.TmsFeeDirectionEnum;
import cn.iocoder.yudao.module.tms.enums.order.TmsPriceTypeEnum;
import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Schema(description = "管理后台 - 价格协议新增/修改 Request VO")
@Data
public class TmsPriceAgreementSaveReqVO {

    @Schema(description = "编号", example = "1024")
    private Long id;

    @Schema(description = "协议名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "华东特种钢材")
    @NotBlank(message = "协议名称不能为空")
    @Size(max = 128, message = "协议名称长度不能超过 128 个字符")
    private String name;

    @Schema(description = "协议方向，参见 TmsFeeDirectionEnum 枚举",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "协议方向不能为空")
    @InEnum(TmsFeeDirectionEnum.class)
    private Integer direction;

    @Schema(description = "往来对象编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "往来对象编号不能为空")
    private Long partnerId;

    @Schema(description = "生效开始日期", requiredMode = Schema.RequiredMode.REQUIRED, example = "2026-12-25")
    @NotNull(message = "生效开始日期不能为空")
    private LocalDate effectiveStartDate;

    @Schema(description = "生效结束日期", requiredMode = Schema.RequiredMode.REQUIRED, example = "2026-12-25")
    @NotNull(message = "生效结束日期不能为空")
    private LocalDate effectiveEndDate;

    @Schema(description = "备注", example = "随便")
    @Size(max = 500, message = "备注长度不能超过 500 个字符")
    private String remark;

    @Schema(description = "保存后是否立即启用", example = "true")
    private Boolean enable;

    @Schema(description = "协议明细", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "协议明细不能为空")
    @Valid
    private List<Item> items;

    @AssertTrue(message = "生效结束日期不能早于开始日期")
    @JsonIgnore
    public boolean isEffectiveDateValid() {
        return effectiveStartDate == null || effectiveEndDate == null
                || !effectiveEndDate.isBefore(effectiveStartDate);
    }

    @Schema(description = "管理后台 - 价格协议明细 Request VO")
    @Data
    public static class Item {

        @Schema(description = "编号", example = "1024")
        private Long id;

        @Schema(description = "排序", example = "1")
        private Integer sort;

        @Schema(description = "始发地区编号", example = "1")
        private Integer startAreaId;

        @Schema(description = "目的地区编号", example = "1")
        private Integer endAreaId;

        @Schema(description = "货物类型，字典 tms_goods_type", example = "1")
        private Integer goodsType;

        @Schema(description = "车型，字典 tms_vehicle_type", example = "1")
        @InDict(type = DictTypeConstants.VEHICLE_TYPE)
        private Integer vehicleType;

        @Schema(description = "计价方式，参见 TmsPriceTypeEnum 枚举",
                requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
        @NotNull(message = "计价方式不能为空")
        @InEnum(TmsPriceTypeEnum.class)
        private Integer priceType;

        @Schema(description = "阶梯下限，包含", requiredMode = Schema.RequiredMode.REQUIRED, example = "0")
        @NotNull(message = "阶梯下限不能为空")
        @DecimalMin(value = "0", message = "阶梯下限不能小于 0")
        private BigDecimal measureMin;

        @Schema(description = "阶梯上限", example = "10.500")
        @DecimalMin(value = "0", message = "阶梯上限不能小于 0")
        @Digits(integer = 9, fraction = 3, message = "阶梯上限最多 3 位小数")
        private BigDecimal measureMax;

        @Schema(description = "单价，单位：分", requiredMode = Schema.RequiredMode.REQUIRED, example = "7800")
        @NotNull(message = "单价不能为空")
        @Positive(message = "单价必须大于 0")
        private Long unitPrice;

        @AssertTrue(message = "始发地区不存在")
        @JsonIgnore
        public boolean isStartAreaIdValid() {
            return startAreaId == null || AreaUtils.getArea(startAreaId) != null;
        }

        @AssertTrue(message = "目的地区不存在")
        @JsonIgnore
        public boolean isEndAreaIdValid() {
            return endAreaId == null || AreaUtils.getArea(endAreaId) != null;
        }

    }

}
