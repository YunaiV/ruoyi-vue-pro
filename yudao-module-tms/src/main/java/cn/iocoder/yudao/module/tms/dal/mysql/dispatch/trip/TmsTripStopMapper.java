package cn.iocoder.yudao.module.tms.dal.mysql.dispatch.trip;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.tms.dal.dataobject.dispatch.trip.TmsTripStopDO;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.util.Collection;
import java.util.List;

/**
 * TMS 派车单经停站 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface TmsTripStopMapper extends BaseMapperX<TmsTripStopDO> {

    default List<TmsTripStopDO> selectListByTripIds(Collection<Long> tripIds) {
        return selectList(new LambdaQueryWrapperX<TmsTripStopDO>()
                .in(TmsTripStopDO::getTripId, tripIds)
                .orderByAsc(TmsTripStopDO::getTripId)
                .orderByAsc(TmsTripStopDO::getSort));
    }

    default int deleteListByTripId(Long tripId) {
        return delete(TmsTripStopDO::getTripId, tripId);
    }

    default int updateByIdAndStatus(Long id, Integer status, TmsTripStopDO updateObj) {
        return update(updateObj, new LambdaUpdateWrapper<TmsTripStopDO>()
                .eq(TmsTripStopDO::getId, id)
                .eq(TmsTripStopDO::getStatus, status));
    }

}
