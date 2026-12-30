package cn.iocoder.yudao.module.tms.dal.mysql.dispatch.trip;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.MPJLambdaWrapperX;
import cn.iocoder.yudao.module.tms.dal.dataobject.dispatch.trip.TmsTripDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.dispatch.trip.TmsTripOrderDO;
import cn.iocoder.yudao.module.tms.enums.dispatch.TmsTripStatusEnum;
import org.apache.ibatis.annotations.Mapper;

import java.util.Collection;
import java.util.List;

/**
 * TMS 派车单配载订单 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface TmsTripOrderMapper extends BaseMapperX<TmsTripOrderDO> {

    default List<TmsTripOrderDO> selectListByTripIds(Collection<Long> tripIds) {
        return selectList(new LambdaQueryWrapperX<TmsTripOrderDO>()
                .in(TmsTripOrderDO::getTripId, tripIds)
                .orderByAsc(TmsTripOrderDO::getId));
    }

    default List<TmsTripOrderDO> selectListByOrderIds(Collection<Long> orderIds) {
        return selectList(new LambdaQueryWrapperX<TmsTripOrderDO>()
                .in(TmsTripOrderDO::getOrderId, orderIds)
                .orderByAsc(TmsTripOrderDO::getId));
    }

    default List<TmsTripOrderDO> selectActiveListByOrderIds(Collection<Long> orderIds) {
        return selectJoinList(TmsTripOrderDO.class, new MPJLambdaWrapperX<TmsTripOrderDO>()
                .selectAll(TmsTripOrderDO.class)
                .innerJoin(TmsTripDO.class, TmsTripDO::getId, TmsTripOrderDO::getTripId)
                .in(TmsTripDO::getStatus, TmsTripStatusEnum.ACTIVE_STATUSES)
                .in(TmsTripOrderDO::getOrderId, orderIds)
                .orderByAsc(TmsTripOrderDO::getId));
    }

}
