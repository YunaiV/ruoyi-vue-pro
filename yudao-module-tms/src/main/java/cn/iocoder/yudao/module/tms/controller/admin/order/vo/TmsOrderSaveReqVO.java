package cn.iocoder.yudao.module.tms.controller.admin.order.vo;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.framework.dict.validation.InDict;
import cn.iocoder.yudao.framework.ip.core.utils.AreaUtils;
import cn.iocoder.yudao.module.tms.enums.DictTypeConstants;
import cn.iocoder.yudao.module.tms.enums.md.TmsSettlementMethodEnum;
import cn.iocoder.yudao.module.tms.enums.order.TmsMeasureTypeEnum;
import cn.iocoder.yudao.module.tms.enums.order.TmsTransportModeEnum;
import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.anyMatch;

@Schema(description = "管理后台 - 运输订单新增/修改 Request VO")
@Data
public class TmsOrderSaveReqVO {

    @Schema(description = "编号", example = "1024")
    private Long id;

    @Schema(description = "货主客户编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "货主客户编号不能为空")
    private Long customerId;

    @Schema(description = "业务模式，参见 TmsTransportModeEnum 枚举",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "业务模式不能为空")
    @InEnum(TmsTransportModeEnum.class)
    private Integer transportMode;

    @Schema(description = "主计量维度，参见 TmsMeasureTypeEnum 枚举",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "主计量维度不能为空")
    @InEnum(TmsMeasureTypeEnum.class)
    private Integer measureType;

    @Schema(description = "外部/客户委托单号", example = "NO202612240001")
    @Size(max = 64, message = "外部/客户委托单号长度不能超过 64 个字符")
    private String sourceNo;

    @Schema(description = "货物类型，字典 tms_goods_type", example = "1")
    private Integer goodsType;

    @Schema(description = "要求提货时间")
    private LocalDateTime requirePickupTime;

    @Schema(description = "要求送达时间")
    private LocalDateTime requireDeliveryTime;

    @Schema(description = "要求车型，字典 tms_vehicle_type", example = "1")
    @InDict(type = DictTypeConstants.VEHICLE_TYPE)
    private Integer requireVehicleType;

    @Schema(description = "发货单位/人快照", requiredMode = Schema.RequiredMode.REQUIRED, example = "华东特种钢材")
    @NotBlank(message = "发货单位/人不能为空")
    @Size(max = 128, message = "发货单位/人长度不能超过 128 个字符")
    private String senderName;

    @Schema(description = "发货联系人", example = "发货联系人")
    @Size(max = 64, message = "发货联系人长度不能超过 64 个字符")
    private String senderContact;

    @Schema(description = "发货联系电话", requiredMode = Schema.RequiredMode.REQUIRED, example = "15601691300")
    @NotBlank(message = "发货联系电话不能为空")
    @Size(max = 32, message = "发货联系电话长度不能超过 32 个字符")
    private String senderMobile;

    @Schema(description = "发货省市区编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "发货省市区编号不能为空")
    private Integer senderAreaId;

    @Schema(description = "发货详细地址", requiredMode = Schema.RequiredMode.REQUIRED, example = "富锦路 888 号")
    @NotBlank(message = "发货详细地址不能为空")
    @Size(max = 256, message = "发货详细地址长度不能超过 256 个字符")
    private String senderAddress;

    @Schema(description = "收货单位/人快照", requiredMode = Schema.RequiredMode.REQUIRED, example = "华东特种钢材")
    @NotBlank(message = "收货单位/人不能为空")
    @Size(max = 128, message = "收货单位/人长度不能超过 128 个字符")
    private String receiverName;

    @Schema(description = "收货联系人", example = "收货联系人")
    @Size(max = 64, message = "收货联系人长度不能超过 64 个字符")
    private String receiverContact;

    @Schema(description = "收货联系电话", requiredMode = Schema.RequiredMode.REQUIRED, example = "15601691300")
    @NotBlank(message = "收货联系电话不能为空")
    @Size(max = 32, message = "收货联系电话长度不能超过 32 个字符")
    private String receiverMobile;

    @Schema(description = "收货省市区编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "收货省市区编号不能为空")
    private Integer receiverAreaId;

    @Schema(description = "收货详细地址", requiredMode = Schema.RequiredMode.REQUIRED, example = "富锦路 888 号")
    @NotBlank(message = "收货详细地址不能为空")
    @Size(max = 256, message = "收货详细地址长度不能超过 256 个字符")
    private String receiverAddress;

    @Schema(description = "结算方式，参见 TmsSettlementMethodEnum 枚举", example = "1")
    @InEnum(TmsSettlementMethodEnum.class)
    private Integer settlementMethod;

    @Schema(description = "命中应收价格协议编号快照", example = "1024")
    private Long priceAgreementId;

    @Schema(description = "计划应收，单位：分", example = "780000")
    @PositiveOrZero(message = "计划应收不能小于 0")
    private Long receivableAmount;

    @Schema(description = "货主可见备注", example = "随便")
    @Size(max = 512, message = "货主可见备注长度不能超过 512 个字符")
    private String customerRemark;

    @Schema(description = "内部备注", example = "随便")
    @Size(max = 512, message = "内部备注长度不能超过 512 个字符")
    private String remark;

    @Schema(description = "货物明细", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "货物明细不能为空")
    @Valid
    private List<Item> items;

    @AssertTrue(message = "发货地区不存在")
    @JsonIgnore
    public boolean isSenderAreaIdValid() {
        return senderAreaId == null || AreaUtils.getArea(senderAreaId) != null;
    }

    @AssertTrue(message = "收货地区不存在")
    @JsonIgnore
    public boolean isReceiverAreaIdValid() {
        return receiverAreaId == null || AreaUtils.getArea(receiverAreaId) != null;
    }

    @AssertTrue(message = "要求送达时间不能早于要求提货时间")
    @JsonIgnore
    public boolean isRequireDeliveryTimeValid() {
        return requirePickupTime == null || requireDeliveryTime == null
                || !requireDeliveryTime.isBefore(requirePickupTime);
    }

    @AssertTrue(message = "大宗订单的主计量需要是重量")
    @JsonIgnore
    public boolean isMeasureTypeValid() {
        return measureType == null || ObjUtil.notEqual(transportMode, TmsTransportModeEnum.BULK.getMode())
                || TmsMeasureTypeEnum.WEIGHT.getType().equals(measureType);
    }

    @AssertTrue(message = "货物明细的主计量合计需要大于 0")
    @JsonIgnore
    public boolean isItemsMeasureValid() {
        if (measureType == null || CollUtil.isEmpty(items)) {
            return true;
        }
        if (TmsMeasureTypeEnum.WEIGHT.getType().equals(measureType)) {
            return anyMatch(items, item -> item.getWeight() == null || item.getWeight().signum() > 0);
        }
        if (TmsMeasureTypeEnum.VOLUME.getType().equals(measureType)) {
            return anyMatch(items, item -> item.getVolume() == null || item.getVolume().signum() > 0);
        }
        return anyMatch(items, item -> item.getCount() == null || item.getCount() > 0);
    }

    @Schema(description = "管理后台 - 运输订单货物明细 Request VO")
    @Data
    public static class Item {

        @Schema(description = "编号", example = "1024")
        private Long id;

        @Schema(description = "外部物料编码", example = "外部物料编码")
        @Size(max = 64, message = "外部物料编码长度不能超过 64 个字符")
        private String goodsCode;

        @Schema(description = "货物名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "华东特种钢材")
        @NotBlank(message = "货物名称不能为空")
        @Size(max = 128, message = "货物名称长度不能超过 128 个字符")
        private String goodsName;

        @Schema(description = "规格型号", example = "规格型号")
        @Size(max = 128, message = "规格型号长度不能超过 128 个字符")
        private String goodsStandard;

        @Schema(description = "包装方式", example = "包装方式")
        @Size(max = 32, message = "包装方式长度不能超过 32 个字符")
        private String packageType;

        @Schema(description = "件数", requiredMode = Schema.RequiredMode.REQUIRED, example = "10")
        @NotNull(message = "件数不能为空")
        @Min(value = 0, message = "件数不能小于 0")
        private Integer count;

        @Schema(description = "重量", requiredMode = Schema.RequiredMode.REQUIRED, example = "10.500")
        @NotNull(message = "重量不能为空")
        @DecimalMin(value = "0", message = "重量不能小于 0")
        @Digits(integer = 9, fraction = 3, message = "重量最多 3 位小数")
        private BigDecimal weight;

        @Schema(description = "体积", requiredMode = Schema.RequiredMode.REQUIRED, example = "10.500")
        @NotNull(message = "体积不能为空")
        @DecimalMin(value = "0", message = "体积不能小于 0")
        @Digits(integer = 9, fraction = 3, message = "体积最多 3 位小数")
        private BigDecimal volume;

        @Schema(description = "行金额，单位：分", example = "1024")
        private Long amount;

    }

}
