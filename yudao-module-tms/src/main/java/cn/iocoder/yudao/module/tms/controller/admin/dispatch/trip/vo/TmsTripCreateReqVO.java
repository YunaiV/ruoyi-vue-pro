package cn.iocoder.yudao.module.tms.controller.admin.dispatch.trip.vo;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.framework.ip.core.utils.AreaUtils;
import cn.iocoder.yudao.module.tms.enums.dispatch.TmsTripStopTypeEnum;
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
import java.time.LocalDateTime;
import java.util.List;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;

@Schema(description = "管理后台 - 新建派车单 Request VO")
@Data
public class TmsTripCreateReqVO {

    @Schema(description = "承运商编号", example = "1024")
    private Long carrierId;

    @Schema(description = "主车编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "主车编号不能为空")
    private Long vehicleId;

    @Schema(description = "挂车编号", example = "1024")
    private Long trailerId;

    @Schema(description = "司机编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "司机编号不能为空")
    private Long driverId;

    @Schema(description = "计划发车时间", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "计划发车时间不能为空")
    private LocalDateTime planDepartTime;

    @Schema(description = "备注", example = "随便")
    @Size(max = 500, message = "备注长度不能超过 500 个字符")
    private String remark;

    @Schema(description = "配载订单", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "配载订单不能为空")
    @Valid
    private List<Order> orders;

    @Schema(description = "经停站，为空时自动生成")
    @Valid
    private List<Stop> stops;

    @Schema(description = "干线应付，单位：分；为空则不生成", example = "300000")
    @Positive(message = "干线应付必须大于 0")
    private Long payableAmount;

    @Schema(description = "命中应付协议编号", example = "1024")
    private Long priceAgreementId;

    @Schema(description = "是否已确认提醒", example = "true")
    private Boolean confirmWarnings;

    @AssertTrue(message = "采用协议价时，干线应付不能为空")
    @JsonIgnore
    public boolean isPayableAmountValid() {
        return priceAgreementId == null || payableAmount != null;
    }

    @AssertTrue(message = "同一订单不能重复配载到一辆车")
    @JsonIgnore
    public boolean isOrdersValid() {
        return CollUtil.isEmpty(orders) || convertSet(orders, Order::getOrderId).size() == orders.size();
    }

    @Schema(description = "管理后台 - 派车单配载订单 Request VO")
    @Data
    public static class Order {

        @Schema(description = "订单编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
        @NotNull(message = "订单编号不能为空")
        private Long orderId;

        @Schema(description = "本车实装主计量", requiredMode = Schema.RequiredMode.REQUIRED, example = "30.000")
        @NotNull(message = "本车实装主计量不能为空")
        @DecimalMin(value = "0", inclusive = false, message = "本车实装主计量必须大于 0")
        @Digits(integer = 9, fraction = 3, message = "本车实装主计量最多 3 位小数")
        private BigDecimal loadedMeasure;

        @Schema(description = "实装重量", example = "10.500")
        @DecimalMin(value = "0", message = "实装重量不能小于 0")
        @Digits(integer = 9, fraction = 3, message = "实装重量最多 3 位小数")
        private BigDecimal loadedWeight;

        @Schema(description = "实装体积", example = "10.500")
        @DecimalMin(value = "0", message = "实装体积不能小于 0")
        @Digits(integer = 9, fraction = 3, message = "实装体积最多 3 位小数")
        private BigDecimal loadedVolume;

        @Schema(description = "实装件数", example = "1")
        @DecimalMin(value = "0", message = "实装件数不能小于 0")
        private Integer loadedCount;

        @Schema(description = "备注", example = "随便")
        @Size(max = 500, message = "备注长度不能超过 500 个字符")
        private String remark;

    }

    @Schema(description = "管理后台 - 派车单经停站 Request VO")
    @Data
    public static class Stop {

        @Schema(description = "站点类型，参见 TmsTripStopTypeEnum 枚举",
                requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
        @NotNull(message = "站点类型不能为空")
        @InEnum(TmsTripStopTypeEnum.class)
        private Integer type;

        @Schema(description = "地区编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
        @NotNull(message = "地区编号不能为空")
        private Integer areaId;

        @Schema(description = "详细地址", requiredMode = Schema.RequiredMode.REQUIRED, example = "富锦路 888 号")
        @NotBlank(message = "详细地址不能为空")
        @Size(max = 255, message = "详细地址长度不能超过 255 个字符")
        private String address;

        @Schema(description = "联系人", example = "华东特种钢材")
        @Size(max = 64, message = "联系人长度不能超过 64 个字符")
        private String contactName;

        @Schema(description = "联系电话", example = "15601691300")
        @Size(max = 20, message = "联系电话长度不能超过 20 个字符")
        private String contactMobile;

        @Schema(description = "计划到达时间")
        private LocalDateTime planArriveTime;

        @Schema(description = "关联订单编号", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotEmpty(message = "关联订单编号不能为空")
        private List<Long> orderIds;

        @AssertTrue(message = "地区不存在")
        @JsonIgnore
        public boolean isAreaIdValid() {
            return areaId == null || AreaUtils.getArea(areaId) != null;
        }

    }

}
