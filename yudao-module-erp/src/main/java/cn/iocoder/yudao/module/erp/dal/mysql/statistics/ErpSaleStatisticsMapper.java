package cn.iocoder.yudao.module.erp.dal.mysql.statistics;

import cn.iocoder.yudao.framework.common.util.date.LocalDateTimeUtils;
import cn.iocoder.yudao.module.erp.controller.admin.statistics.vo.sale.ErpSaleTimeSummaryRespVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * ERP 销售统计 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface ErpSaleStatisticsMapper {

    /**
     * 查询销售金额：已审核销售出库的总金额之和，减去已审核销售退货的总金额之和
     *
     * @param beginTime 开始时间，包含；按出库时间、退货时间统计
     * @param endTime 结束时间，不包含；为空时不限制
     * @return 销售金额，没有数据时为 0
     */
    BigDecimal selectSalePrice(@Param("beginTime") LocalDateTime beginTime,
                               @Param("endTime") LocalDateTime endTime);

    /**
     * 按月查询销售金额：每月已审核销售出库的总金额之和，减去已审核销售退货的总金额之和
     *
     * @param timeRanges 每个月的时间范围，不能为空；包含开始时间，不包含结束时间
     * @return 有数据的月份的销售金额，不保证顺序；没有数据的月份不返回
     */
    List<ErpSaleTimeSummaryRespVO> selectSaleTimeSummaryList(
            @Param("timeRanges") List<LocalDateTimeUtils.TimeRange> timeRanges);

}
