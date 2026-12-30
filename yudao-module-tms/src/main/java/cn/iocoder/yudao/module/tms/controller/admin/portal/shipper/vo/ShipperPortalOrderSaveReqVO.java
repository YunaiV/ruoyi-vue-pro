package cn.iocoder.yudao.module.tms.controller.admin.portal.shipper.vo;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.framework.ip.core.utils.AreaUtils;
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

@Schema(description = "管理后台 - 货主端自助下单 Request VO")
@Data
public class ShipperPortalOrderSaveReqVO {

    @Schema(description = "编号", example = "1024")
    private Long id;

    @Schema(description = "委托单号", example = "CK2612091")
    @Size(max = 64, message = "委托单号长度不能超过 64 个字符")
    private String customerOrderNo;

    @Schema(description = "业务模式，参见 TmsTransportModeEnum 枚举", example = "1")
    @InEnum(TmsTransportModeEnum.class)
    private Integer transportMode;

    @Schema(description = "货物类型，字典 tms_goods_type", example = "1")
    private Integer goodsType;

    @Schema(description = "发货地址编号，与手填地址二选一", example = "1024")
    private Long senderAddressId;

    @Schema(description = "发货单位/人快照", example = "华东特种钢材")
    @Size(max = 128, message = "发货单位/人长度不能超过 128 个字符")
    private String senderName;

    @Schema(description = "发货联系人", example = "发货联系人")
    @Size(max = 64, message = "发货联系人长度不能超过 64 个字符")
    private String senderContact;

    @Schema(description = "发货联系电话", example = "15601691300")
    @Size(max = 32, message = "发货联系电话长度不能超过 32 个字符")
    private String senderMobile;

    @Schema(description = "发货省市区编号", example = "1")
    private Integer senderAreaId;

    @Schema(description = "发货详细地址", example = "富锦路 888 号")
    @Size(max = 256, message = "发货详细地址长度不能超过 256 个字符")
    private String senderAddress;

    @Schema(description = "收货地址编号，与手填地址二选一", example = "1024")
    private Long receiverAddressId;

    @Schema(description = "收货单位/人快照", example = "华东特种钢材")
    @Size(max = 128, message = "收货单位/人长度不能超过 128 个字符")
    private String receiverName;

    @Schema(description = "收货联系人", example = "收货联系人")
    @Size(max = 64, message = "收货联系人长度不能超过 64 个字符")
    private String receiverContact;

    @Schema(description = "收货联系电话", example = "15601691300")
    @Size(max = 32, message = "收货联系电话长度不能超过 32 个字符")
    private String receiverMobile;

    @Schema(description = "收货省市区编号", example = "1")
    private Integer receiverAreaId;

    @Schema(description = "收货详细地址", example = "富锦路 888 号")
    @Size(max = 256, message = "收货详细地址长度不能超过 256 个字符")
    private String receiverAddress;

    @Schema(description = "要求提货时间")
    private LocalDateTime requirePickupTime;

    @Schema(description = "要求送达时间")
    private LocalDateTime requireDeliveryTime;

    @Schema(description = "货物明细", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "货物明细不能为空")
    @Valid
    private List<Goods> goods;

    @Schema(description = "声明货值，单位：分", example = "1000000")
    @PositiveOrZero(message = "声明货值不能小于 0")
    private Long declaredValue;

    @Schema(description = "货主可见备注", example = "随便")
    @Size(max = 512, message = "货主可见备注长度不能超过 512 个字符")
    private String customerRemark;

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

    @AssertTrue(message = "请完整填写发货方的单位、电话、地区和详细地址")
    @JsonIgnore
    public boolean isSenderValid() {
        return senderAddressId != null
                || (StrUtil.isAllNotEmpty(senderName, senderMobile, senderAddress) && senderAreaId != null);
    }

    @AssertTrue(message = "请完整填写收货方的单位、电话、地区和详细地址")
    @JsonIgnore
    public boolean isReceiverValid() {
        return receiverAddressId != null
                || (StrUtil.isAllNotEmpty(receiverName, receiverMobile, receiverAddress) && receiverAreaId != null);
    }

    @AssertTrue(message = "要求送达时间不能早于要求提货时间")
    @JsonIgnore
    public boolean isRequireDeliveryTimeValid() {
        return requirePickupTime == null || requireDeliveryTime == null
                || !requireDeliveryTime.isBefore(requirePickupTime);
    }

    @Schema(description = "管理后台 - 货主端货物明细 Request VO")
    @Data
    public static class Goods {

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

    }

}
