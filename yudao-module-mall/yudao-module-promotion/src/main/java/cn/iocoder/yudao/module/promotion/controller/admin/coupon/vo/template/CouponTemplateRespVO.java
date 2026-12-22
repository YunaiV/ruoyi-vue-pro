package cn.iocoder.yudao.module.promotion.controller.admin.coupon.vo.template;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - 优惠券模板 Response VO")
@Data
public class CouponTemplateRespVO {

    @Schema(description = "模板编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "优惠券名", requiredMode = Schema.RequiredMode.REQUIRED, example = "春节送送送")
    private String name;

    @Schema(description = "优惠券说明", example = "优惠券使用说明")
    private String description;

    @Schema(description = "发行总量，-1 表示不限制发放数量", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Integer totalCount;

    @Schema(description = "每人限领个数，-1 表示不限制", requiredMode = Schema.RequiredMode.REQUIRED, example = "66")
    private Integer takeLimitCount;

    @Schema(description = "领取方式，参见 CouponTakeTypeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer takeType;

    @Schema(description = "是否设置满多少金额可用，单位：分；0 - 不限制", requiredMode = Schema.RequiredMode.REQUIRED, example = "100")
    private Integer usePrice;

    @Schema(description = "商品范围，参见 PromotionProductScopeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer productScope;

    @Schema(description = "商品范围编号的数组", example = "[1, 3]")
    private List<Long> productScopeValues;

    @Schema(description = "生效日期类型，参见 CouponTemplateValidityTypeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer validityType;

    @Schema(description = "固定日期 - 生效开始时间")
    private LocalDateTime validStartTime;

    @Schema(description = "固定日期 - 生效结束时间")
    private LocalDateTime validEndTime;

    @Schema(description = "领取日期 - 开始天数", example = "0")
    private Integer fixedStartTerm;

    @Schema(description = "领取日期 - 结束天数", example = "7")
    private Integer fixedEndTerm;

    @Schema(description = "优惠类型，参见 PromotionDiscountTypeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer discountType;

    @Schema(description = "折扣百分比，例如说 80% 为 80", example = "80")
    private Integer discountPercent;

    @Schema(description = "优惠金额，单位：分", example = "10")
    private Integer discountPrice;

    @Schema(description = "折扣上限，单位：分，仅在 discountType 为 PERCENT 使用", example = "100")
    private Integer discountLimitPrice;

    @Schema(description = "状态，参见 CommonStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer status;

    @Schema(description = "领取优惠券的数量", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Integer takeCount;

    @Schema(description = "使用优惠券的次数", requiredMode = Schema.RequiredMode.REQUIRED, example = "2048")
    private Integer useCount;

    @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime createTime;

}
