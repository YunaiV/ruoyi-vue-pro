package cn.iocoder.yudao.module.tms.service.transit.track;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.tms.controller.admin.transit.track.vo.TmsTrackTrailRespVO;
import cn.iocoder.yudao.module.tms.controller.admin.transit.track.vo.TmsTrackTripPageReqVO;
import cn.iocoder.yudao.module.tms.dal.dataobject.dispatch.trip.TmsTripDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.transit.track.TmsTrackEventDO;

import java.util.Collection;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMultiMap;

/**
 * TMS 在途跟踪 Service 接口
 *
 * @author 芋道源码
 */
public interface TmsTrackEventService {

    /**
     * 停滞超时的小时数
     */
    int DELAYED_HOURS = 4;

    /**
     * 创建在途节点，仅由运输执行调用
     *
     * @param event 在途节点
     * @return 编号
     */
    Long createTrackEvent(TmsTrackEventDO event);

    /**
     * 获得在途车次分页
     *
     * @param pageReqVO 分页查询
     * @return 派车单分页
     */
    PageResult<TmsTripDO> getTrackTripPage(TmsTrackTripPageReqVO pageReqVO);

    /**
     * 获得派车单的在途节点列表，按发生时间升序
     *
     * @param tripIds 派车单编号数组
     * @return 在途节点列表
     */
    List<TmsTrackEventDO> getTrackEventListByTripIds(Collection<Long> tripIds);

    /**
     * 获得派车单的在途节点 Map
     *
     * @param tripIds 派车单编号数组
     * @return 在途节点 Map，key 为派车单编号，值按发生时间升序
     */
    default Map<Long, List<TmsTrackEventDO>> getTrackEventMapByTripIds(Collection<Long> tripIds) {
        return convertMultiMap(getTrackEventListByTripIds(tripIds), TmsTrackEventDO::getTripId);
    }

    /**
     * 获得派车单的轨迹，使用带经纬度的在途节点连线
     *
     * @param tripId 派车单编号
     * @return 轨迹
     */
    TmsTrackTrailRespVO getTrackTrail(Long tripId);

}
