package cn.iocoder.yudao.module.trade.service.price.calculator;

import cn.iocoder.yudao.module.trade.service.price.bo.TradePriceCalculateReqBO;
import cn.iocoder.yudao.module.trade.service.price.bo.TradePriceCalculateRespBO;

/**
 * 价格计算的计算器接口
 *
 * 优惠计算顺序：
 * 1. <a href="https://help.youzan.com/displaylist/detail_4_4-1-53316">积分抵现、会员价、优惠券、粉丝专享价、满减送哪个优先计算？</a>
 *
 * @author 芋道源码
 */
public interface TradePriceCalculator {

    /**
     * 计算顺序：秒杀活动
     */
    int ORDER_SECKILL_ACTIVITY = 8;
    /**
     * 计算顺序：砍价活动
     */
    int ORDER_BARGAIN_ACTIVITY = 8;
    /**
     * 计算顺序：拼团活动
     */
    int ORDER_COMBINATION_ACTIVITY = 8;
    /**
     * 计算顺序：积分商城活动
     */
    int ORDER_POINT_ACTIVITY = 8;

    /**
     * 计算顺序：限时折扣活动
     */
    int ORDER_DISCOUNT_ACTIVITY = 10;
    /**
     * 计算顺序：满减送活动
     */
    int ORDER_REWARD_ACTIVITY = 20;
    /**
     * 计算顺序：优惠劵
     */
    int ORDER_COUPON = 30;
    /**
     * 计算顺序：积分抵扣
     */
    int ORDER_POINT_USE = 40;
    /**
     * 快递运费的计算
     *
     * 放在各种营销活动、优惠券后面
     */
    int ORDER_DELIVERY = 50;
    /**
     * 赠送积分，放最后
     *
     * 放在 {@link #ORDER_DELIVERY} 后面的原因，是运费也会产生费用，需要赠送对应积分
     */
    int ORDER_POINT_GIVE = 999;

    /**
     * 计算价格，计算结果直接更新到 result 中
     *
     * @param param  价格计算请求
     * @param result 价格计算结果
     */
    void calculate(TradePriceCalculateReqBO param, TradePriceCalculateRespBO result);

}
