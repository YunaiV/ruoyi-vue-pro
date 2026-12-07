package cn.iocoder.yudao.module.erp.dal.mysql.statistics;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.math.BigDecimal;
import java.time.LocalDateTime;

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

}
