package cn.iocoder.yudao.module.promotion.controller.admin.coupon.vo.coupon;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - 优惠券 Response VO")
@Data
public class CouponRespVO {

    @Schema(description = "优惠券编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    // ========== 基本信息 BEGIN ==========
    @Schema(description = "优惠券模板编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long templateId;

    @Schema(description = "优惠券名", requiredMode = Schema.RequiredMode.REQUIRED, example = "春节送送送")
    private String name;

    @Schema(description = "优惠券状态，参见 CouponStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer status;
    // ========== 基本信息 END ==========

    // ========== 领取情况 BEGIN ==========
    @Schema(description = "用户编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Long userId;

    @Schema(description = "领取方式，参见 CouponTakeTypeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer takeType;
    // ========== 领取情况 END ==========

    // ========== 使用规则 BEGIN ==========
    @Schema(description = "是否设置满多少金额可用，单位：分；0 - 不限制", requiredMode = Schema.RequiredMode.REQUIRED, example = "100")
    private Integer usePrice;

    @Schema(description = "固定日期 - 生效开始时间")
    private LocalDateTime validStartTime;

    @Schema(description = "固定日期 - 生效结束时间")
    private LocalDateTime validEndTime;

    @Schema(description = "商品范围，参见 PromotionProductScopeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer productScope;

    @Schema(description = "商品范围编号的数组", example = "1,3")
    private List<Long> productScopeValues;
    // ========== 使用规则 END ==========

    // ========== 使用效果 BEGIN ==========
    @Schema(description = "优惠类型，参见 PromotionDiscountTypeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer discountType;

    @Schema(description = "折扣百分比，例如说 80% 为 80", example = "80")
    private Integer discountPercent;

    @Schema(description = "优惠金额，单位：分", example = "10")
    private Integer discountPrice;

    @Schema(description = "折扣上限，单位：分，仅在 discountType 为 PERCENT 使用", example = "100")
    private Integer discountLimitPrice;
    // ========== 使用效果 END ==========

    // ========== 使用情况 BEGIN ==========
    @Schema(description = "使用订单号", example = "4096")
    private Long useOrderId;

    @Schema(description = "使用时间")
    private LocalDateTime useTime;
    // ========== 使用情况 END ==========

    @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime createTime;

}
