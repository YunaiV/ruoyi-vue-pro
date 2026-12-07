package cn.iocoder.yudao.module.promotion.controller.admin.coupon.vo.coupon;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - 优惠劵分页的每一项 Response VO")
@Data
public class CouponPageItemRespVO extends CouponRespVO {

    @Schema(description = "用户昵称", example = "老芋艿")
    private String nickname;

}
