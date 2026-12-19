package cn.iocoder.yudao.module.promotion.controller.app.coupon.vo.coupon;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.promotion.enums.coupon.CouponStatusEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "用户 App - 优惠券分页 Request VO")
@Data
public class AppCouponPageReqVO extends PageParam {

    @Schema(description = "优惠券状态，参见 CouponStatusEnum 枚举", example = "1")
    @InEnum(value = CouponStatusEnum.class, message = "优惠劵状态，必须是 {value}")
    private Integer status;

}
