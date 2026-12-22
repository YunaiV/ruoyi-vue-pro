package cn.iocoder.yudao.module.erp.service.statistics;

import cn.iocoder.yudao.module.erp.controller.admin.statistics.vo.purchase.ErpPurchaseTimeSummaryRespVO;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * ERP 采购统计 Service 接口
 *
 * @author 芋道源码
 */
public interface ErpPurchaseStatisticsService {

    /**
     * 查询采购金额
     *
     * 计算逻辑：采购入库的金额 - 采购退货的金额
     *
     * @param beginTime >= 开始时间
     * @param endTime < 结束时间
     * @return 采购金额
     */
    BigDecimal getPurchasePrice(LocalDateTime beginTime, LocalDateTime endTime);

    /**
     * 查询采购时间段统计，按月统计采购金额
     *
     * 计算逻辑：采购入库的金额 - 采购退货的金额
     *
     * @param endMonth 最后一个月，取该时间所在的月份
     * @param count 月份数量，包含最后一个月
     * @return 每个月的采购金额，按月份升序；没有数据的月份，金额为 0
     */
    List<ErpPurchaseTimeSummaryRespVO> getPurchaseTimeSummaryList(LocalDateTime endMonth, Integer count);

}
