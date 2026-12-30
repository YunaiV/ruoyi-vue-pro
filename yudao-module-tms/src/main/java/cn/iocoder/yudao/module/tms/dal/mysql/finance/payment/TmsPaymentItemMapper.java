package cn.iocoder.yudao.module.tms.dal.mysql.finance.payment;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.tms.dal.dataobject.finance.payment.TmsPaymentItemDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.Collection;
import java.util.List;

/**
 * TMS 收付款核销明细 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface TmsPaymentItemMapper extends BaseMapperX<TmsPaymentItemDO> {

    default List<TmsPaymentItemDO> selectListByPaymentIds(Collection<Long> paymentIds) {
        return selectList(new LambdaQueryWrapperX<TmsPaymentItemDO>()
                .in(TmsPaymentItemDO::getPaymentId, paymentIds)
                .orderByAsc(TmsPaymentItemDO::getId));
    }

    default List<TmsPaymentItemDO> selectListByStatementIds(Collection<Long> statementIds) {
        return selectList(TmsPaymentItemDO::getStatementId, statementIds);
    }

}
