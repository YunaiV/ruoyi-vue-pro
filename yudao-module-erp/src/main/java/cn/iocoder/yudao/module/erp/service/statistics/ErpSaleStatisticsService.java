package cn.iocoder.yudao.module.erp.service.statistics;

import cn.iocoder.yudao.module.erp.controller.admin.statistics.vo.sale.ErpSaleTimeSummaryRespVO;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * ERP 销售统计 Service 接口
 *
 * @author 芋道源码
 */
public interface ErpSaleStatisticsService {

    /**
     * 查询销售金额
     *
     * 计算逻辑：销售出库的金额 - 销售退货的金额
     *
     * @param beginTime >= 开始时间
     * @param endTime < 结束时间
     * @return 销售金额
     */
    BigDecimal getSalePrice(LocalDateTime beginTime, LocalDateTime endTime);

    /**
     * 查询销售时间段统计，按月统计销售金额
     *
     * 计算逻辑：销售出库的金额 - 销售退货的金额
     *
     * @param endMonth 最后一个月，取该时间所在的月份
     * @param count 月份数量，包含最后一个月
     * @return 每个月的销售金额，按月份升序；没有数据的月份，金额为 0
     */
    List<ErpSaleTimeSummaryRespVO> getSaleTimeSummaryList(LocalDateTime endMonth, Integer count);

}
