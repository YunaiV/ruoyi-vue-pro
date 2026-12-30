package cn.iocoder.yudao.module.tms.service.finance.fee.bo;

import lombok.Data;

/**
 * TMS 毛利统计 BO
 *
 * 金额单位：分
 *
 * @author 芋道源码
 */
@Data
public class TmsProfitStatRespBO {

    /**
     * 有效订单数
     */
    private Integer orderCount;
    /**
     * 成本已归集的订单数
     */
    private Integer costedOrderCount;
    /**
     * 应收
     */
    private Long receivableAmount;
    /**
     * 直属应付
     */
    private Long directCost;
    /**
     * 共享应付的均摊成本
     */
    private Long allocatedCost;
    /**
     * 成本已归集订单的毛利合计
     */
    private Long costedProfit;

}
