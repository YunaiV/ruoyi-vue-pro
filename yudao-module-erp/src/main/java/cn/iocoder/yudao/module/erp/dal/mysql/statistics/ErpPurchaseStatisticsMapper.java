package cn.iocoder.yudao.module.erp.dal.mysql.statistics;

import cn.iocoder.yudao.framework.common.util.date.LocalDateTimeUtils;
import cn.iocoder.yudao.module.erp.controller.admin.statistics.vo.purchase.ErpPurchaseTimeSummaryRespVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * ERP 采购统计 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface ErpPurchaseStatisticsMapper {

    /**
     * 查询采购金额：已审核采购入库的总金额之和，减去已审核采购退货的总金额之和
     *
     * @param beginTime 开始时间，包含；按入库时间、退货时间统计
     * @param endTime 结束时间，不包含；为空时不限制
     * @return 采购金额，没有数据时为 0
     */
    BigDecimal selectPurchasePrice(@Param("beginTime") LocalDateTime beginTime,
                                   @Param("endTime") LocalDateTime endTime);

    /**
     * 按月查询采购金额：每月已审核采购入库的总金额之和，减去已审核采购退货的总金额之和
     *
     * @param timeRanges 每个月的时间范围，不能为空；包含开始时间，不包含结束时间
     * @return 有数据的月份的采购金额，不保证顺序；没有数据的月份不返回
     */
    List<ErpPurchaseTimeSummaryRespVO> selectPurchaseTimeSummaryList(
            @Param("timeRanges") List<LocalDateTimeUtils.TimeRange> timeRanges);

}
