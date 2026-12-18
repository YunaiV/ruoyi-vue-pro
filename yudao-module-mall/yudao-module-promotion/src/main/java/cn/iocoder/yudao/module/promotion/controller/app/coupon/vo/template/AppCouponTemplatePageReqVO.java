package cn.iocoder.yudao.module.promotion.controller.app.coupon.vo.template;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.promotion.enums.common.PromotionProductScopeEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "用户 App - 优惠券模板分页 Request VO")
@Data
public class AppCouponTemplatePageReqVO extends PageParam {

    @Schema(description = "商品范围，参见 PromotionProductScopeEnum 枚举", example = "1")
    @InEnum(value = PromotionProductScopeEnum.class, message = "商品范围，必须是 {value}")
    private Integer productScope;

    @Schema(description = "商品 SPU 编号", example = "1")
    private Long spuId;

}
