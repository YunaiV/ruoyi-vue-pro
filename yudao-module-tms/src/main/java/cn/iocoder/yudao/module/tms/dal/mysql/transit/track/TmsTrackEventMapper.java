package cn.iocoder.yudao.module.tms.dal.mysql.transit.track;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.tms.dal.dataobject.transit.track.TmsTrackEventDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.Collection;
import java.util.List;

/**
 * TMS 在途节点 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface TmsTrackEventMapper extends BaseMapperX<TmsTrackEventDO> {

    default List<TmsTrackEventDO> selectListByTripIds(Collection<Long> tripIds) {
        return selectList(new LambdaQueryWrapperX<TmsTrackEventDO>()
                .in(TmsTrackEventDO::getTripId, tripIds)
                .orderByAsc(TmsTrackEventDO::getEventTime)
                .orderByAsc(TmsTrackEventDO::getId));
    }

}
