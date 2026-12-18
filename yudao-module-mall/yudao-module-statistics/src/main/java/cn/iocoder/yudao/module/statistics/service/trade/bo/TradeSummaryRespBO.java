package cn.iocoder.yudao.module.statistics.service.trade.bo;

import lombok.Data;

/**
 * 交易统计 Resp BO
 *
 * @author owen
 */
@Data
public class TradeSummaryRespBO {

    /**
     * 数量：创建订单数
     */
    private Integer count;

    /**
     * 合计：订单支付金额，单位：分
     */
    private Integer summary;

}
