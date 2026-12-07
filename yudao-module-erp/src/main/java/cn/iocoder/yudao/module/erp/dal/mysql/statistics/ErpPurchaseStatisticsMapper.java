package cn.iocoder.yudao.module.erp.dal.mysql.statistics;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.math.BigDecimal;
import java.time.LocalDateTime;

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

}
