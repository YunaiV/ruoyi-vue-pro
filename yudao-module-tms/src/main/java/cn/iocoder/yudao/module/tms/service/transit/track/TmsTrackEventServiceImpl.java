package cn.iocoder.yudao.module.tms.service.transit.track;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.tms.controller.admin.transit.track.vo.TmsTrackTrailRespVO;
import cn.iocoder.yudao.module.tms.controller.admin.transit.track.vo.TmsTrackTripPageReqVO;
import cn.iocoder.yudao.module.tms.dal.dataobject.dispatch.trip.TmsTripDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.transit.track.TmsTrackEventDO;
import cn.iocoder.yudao.module.tms.dal.mysql.transit.track.TmsTrackEventMapper;
import cn.iocoder.yudao.module.tms.service.dispatch.trip.TmsTripService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.Collections;
import java.util.List;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.filterList;

/**
 * TMS 在途跟踪 Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Validated
public class TmsTrackEventServiceImpl implements TmsTrackEventService {

    @Resource
    private TmsTrackEventMapper trackEventMapper;

    @Resource
    private TmsTripService tripService;

    @Override
    public Long createTrackEvent(TmsTrackEventDO event) {
        trackEventMapper.insert(event);
        return event.getId();
    }

    @Override
    public PageResult<TmsTripDO> getTrackTripPage(TmsTrackTripPageReqVO pageReqVO) {
        return tripService.getTrackTripPage(pageReqVO, LocalDateTime.now().minusHours(DELAYED_HOURS));
    }

    @Override
    public List<TmsTrackEventDO> getTrackEventListByTripIds(Collection<Long> tripIds) {
        if (CollUtil.isEmpty(tripIds)) {
            return Collections.emptyList();
        }
        return trackEventMapper.selectListByTripIds(tripIds);
    }

    @Override
    public TmsTrackTrailRespVO getTrackTrail(Long tripId) {
        // 1. 校验派车单存在
        tripService.validateTripExists(tripId);
        // 2. 连接带经纬度的在途节点
        List<TmsTrackEventDO> events = filterList(
                trackEventMapper.selectListByTripIds(Collections.singleton(tripId)),
                event -> event.getLongitude() != null && event.getLatitude() != null);
        return new TmsTrackTrailRespVO().setPoints(convertList(events, event ->
                new TmsTrackTrailRespVO.Point().setLongitude(event.getLongitude()).setLatitude(event.getLatitude())
                        .setTime(event.getEventTime()).setAddress(event.getAddress())));
    }

}
