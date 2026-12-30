package cn.iocoder.yudao.module.tms.dal.mysql.order;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.tms.dal.dataobject.order.TmsOrderItemDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.Collection;
import java.util.List;

/**
 * TMS 运输订单货物明细 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface TmsOrderItemMapper extends BaseMapperX<TmsOrderItemDO> {

    default List<TmsOrderItemDO> selectListByOrderIds(Collection<Long> orderIds) {
        return selectList(new LambdaQueryWrapperX<TmsOrderItemDO>()
                .in(TmsOrderItemDO::getOrderId, orderIds)
                .orderByAsc(TmsOrderItemDO::getId));
    }

    default int deleteListByOrderId(Long orderId) {
        return delete(TmsOrderItemDO::getOrderId, orderId);
    }

}
