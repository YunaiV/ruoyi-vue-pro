package cn.iocoder.yudao.module.promotion.controller.app.coupon.vo.coupon;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "用户 App - 优惠券 Response VO")
@Data
public class AppCouponRespVO {

    @Schema(description = "优惠券编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Long id;

    @Schema(description = "优惠券名", requiredMode = Schema.RequiredMode.REQUIRED, example = "春节送送送")
    private String name;

    @Schema(description = "优惠券状态，参见 CouponStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer status;

    @Schema(description = "是否设置满多少金额可用，单位：分；0 - 不限制", requiredMode = Schema.RequiredMode.REQUIRED, example = "100")
    private Integer usePrice;

    @Schema(description = "商品范围，参见 PromotionProductScopeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer productScope;

    @Schema(description = "商品范围编号的数组", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private List<Long> productScopeValues;

    @Schema(description = "固定日期 - 生效开始时间")
    private LocalDateTime validStartTime;

    @Schema(description = "固定日期 - 生效结束时间")
    private LocalDateTime validEndTime;

    @Schema(description = "优惠类型，参见 PromotionDiscountTypeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer discountType;

    @Schema(description = "折扣百分比，例如说 80% 为 80", example = "80")
    private Integer discountPercent;

    @Schema(description = "优惠金额，单位：分", example = "10")
    private Integer discountPrice;

    @Schema(description = "折扣上限，单位：分，仅在 discountType 为 PERCENT 使用", example = "100")
    private Integer discountLimitPrice;

}
