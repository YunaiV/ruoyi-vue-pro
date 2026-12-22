package cn.iocoder.yudao.module.promotion.controller.app.coupon.vo.coupon;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import jakarta.validation.constraints.NotNull;

@Schema(description = "用户 App - 优惠券领取 Request VO")
@Data
public class AppCouponTakeReqVO {

    @Schema(description = "优惠券模板编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "优惠劵模板编号不能为空")
    private Long templateId;

}
