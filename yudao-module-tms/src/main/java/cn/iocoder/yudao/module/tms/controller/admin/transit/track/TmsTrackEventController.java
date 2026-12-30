package cn.iocoder.yudao.module.tms.controller.admin.transit.track;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.collection.CollectionUtils;
import cn.iocoder.yudao.framework.common.util.collection.MapUtils;
import cn.iocoder.yudao.framework.common.util.number.NumberUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import cn.iocoder.yudao.module.tms.controller.admin.transit.track.vo.TmsTrackEventCreateReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.transit.track.vo.TmsTrackEventListReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.transit.track.vo.TmsTrackEventRespVO;
import cn.iocoder.yudao.module.tms.controller.admin.transit.track.vo.TmsTrackEventSignReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.transit.track.vo.TmsTrackTrailRespVO;
import cn.iocoder.yudao.module.tms.controller.admin.transit.track.vo.TmsTrackTripPageReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.transit.track.vo.TmsTrackTripRespVO;
import cn.iocoder.yudao.module.tms.dal.dataobject.dispatch.trip.TmsTripDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.dispatch.trip.TmsTripOrderDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.dispatch.trip.TmsTripStopDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.md.carrier.TmsCarrierDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.order.TmsOrderDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.transit.track.TmsTrackEventDO;
import cn.iocoder.yudao.module.tms.enums.dispatch.TmsTripStatusEnum;
import cn.iocoder.yudao.module.tms.service.dispatch.trip.TmsTripService;
import cn.iocoder.yudao.module.tms.service.md.carrier.TmsCarrierService;
import cn.iocoder.yudao.module.tms.service.order.TmsOrderService;
import cn.iocoder.yudao.module.tms.service.transit.execution.TmsTransitExecutionService;
import cn.iocoder.yudao.module.tms.service.transit.track.TmsTrackEventService;
import cn.iocoder.yudao.module.tms.util.TmsTripUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "管理后台 - TMS 在途跟踪")
@RestController
@RequestMapping("/tms/track-event")
@Validated
public class TmsTrackEventController {

    @Resource
    private TmsTrackEventService trackEventService;
    @Resource
    private TmsTransitExecutionService transitExecutionService;
    @Resource
    private TmsTripService tripService;
    @Resource
    private TmsOrderService orderService;
    @Resource
    private TmsCarrierService carrierService;

    @Resource
    private AdminUserApi adminUserApi;

    @GetMapping("/trip-page")
    @Operation(summary = "查询在途车次分页")
    @PreAuthorize("@ss.hasPermission('tms:track-event:query')")
    public CommonResult<PageResult<TmsTrackTripRespVO>> getTrackTripPage(@Valid TmsTrackTripPageReqVO pageReqVO) {
        PageResult<TmsTripDO> pageResult = trackEventService.getTrackTripPage(pageReqVO);
        return success(new PageResult<>(buildTrackTripDetailList(pageResult.getList()), pageResult.getTotal()));
    }

    @GetMapping("/list")
    @Operation(summary = "查询在途节点列表", description = "按发生时间升序")
    @PreAuthorize("@ss.hasPermission('tms:track-event:query')")
    public CommonResult<List<TmsTrackEventRespVO>> getTrackEventList(@Valid TmsTrackEventListReqVO listReqVO) {
        List<TmsTrackEventDO> list = trackEventService.getTrackEventListByTripIds(
                Collections.singleton(listReqVO.getTripId()));
        return success(buildTrackEventDetailList(list));
    }

    @GetMapping("/trail")
    @Operation(summary = "查询车次轨迹")
    @Parameter(name = "tripId", description = "派车单编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('tms:track-event:query')")
    public CommonResult<TmsTrackTrailRespVO> getTrackTrail(@RequestParam("tripId") Long tripId) {
        return success(trackEventService.getTrackTrail(tripId));
    }

    @PostMapping("/create")
    @Operation(summary = "新增在途节点", description = "只支持途经节点")
    @PreAuthorize("@ss.hasPermission('tms:track-event:create')")
    public CommonResult<Long> createTrackEvent(@Valid @RequestBody TmsTrackEventCreateReqVO reqVO) {
        return success(transitExecutionService.createTrackEvent(reqVO, getLoginUserId()));
    }

    @PostMapping("/sign")
    @Operation(summary = "新增签收登记")
    @PreAuthorize("@ss.hasPermission('tms:track-event:sign')")
    public CommonResult<Long> signOrder(@Valid @RequestBody TmsTrackEventSignReqVO reqVO) {
        return success(transitExecutionService.signOrder(reqVO, getLoginUserId()));
    }

    // ========== VO 拼装 ==========

    private List<TmsTrackEventRespVO> buildTrackEventDetailList(List<TmsTrackEventDO> list) {
        if (CollUtil.isEmpty(list)) {
            return Collections.emptyList();
        }
        // 1. 批量查询订单、用户
        Map<Long, TmsOrderDO> orderMap = orderService.getOrderMap(
                convertSet(list, TmsTrackEventDO::getOrderId, event -> event.getOrderId() != null));
        Map<Long, AdminUserRespDTO> userMap = adminUserApi.getUserMap(convertSet(list,
                event -> NumberUtils.parseLong(event.getCreator()), event -> StrUtil.isNotEmpty(event.getCreator())));
        // 2. 拼接结果
        return convertList(list, event -> {
            TmsTrackEventRespVO vo = BeanUtils.toBean(event, TmsTrackEventRespVO.class)
                    .setSupplement(event.getCreateTime().isAfter(event.getEventTime().plusMinutes(30)));
            MapUtils.findAndThen(orderMap, event.getOrderId(), order -> vo.setOrderNo(order.getNo()));
            MapUtils.findAndThen(userMap, NumberUtils.parseLong(event.getCreator()),
                    user -> vo.setOperatorName(user.getNickname()));
            return vo;
        });
    }

    private List<TmsTrackTripRespVO> buildTrackTripDetailList(List<TmsTripDO> list) {
        if (CollUtil.isEmpty(list)) {
            return Collections.emptyList();
        }
        // 1. 批量查询经停站、配载、在途节点、承运商
        Set<Long> tripIds = convertSet(list, TmsTripDO::getId);
        Map<Long, List<TmsTripStopDO>> stopMap = tripService.getTripStopMapByTripIds(tripIds);
        Map<Long, List<TmsTripOrderDO>> tripOrderMap = tripService.getTripOrderMapByTripIds(tripIds);
        Map<Long, List<TmsTrackEventDO>> eventMap = trackEventService.getTrackEventMapByTripIds(tripIds);
        Map<Long, TmsCarrierDO> carrierMap = carrierService.getCarrierMap(
                convertSet(list, TmsTripDO::getCarrierId, trip -> trip.getCarrierId() != null));
        // 2. 拼接结果
        return convertList(list, trip -> {
            List<TmsTripStopDO> stops = stopMap.getOrDefault(trip.getId(), Collections.emptyList());
            TmsTrackTripRespVO vo = BeanUtils.toBean(trip, TmsTrackTripRespVO.class)
                    .setRouteSummary(TmsTripUtils.buildRouteSummary(stops)).setStopCount(stops.size())
                    .setFinishedStopCount((int) CollectionUtils.count(stops, TmsTripUtils::isStopFinished))
                    .setOrderCount(CollUtil.size(tripOrderMap.get(trip.getId())));
            MapUtils.findAndThen(carrierMap, trip.getCarrierId(), carrier -> vo.setCarrierName(carrier.getName()));
            TmsTrackEventDO latestEvent = CollUtil.getLast(eventMap.get(trip.getId()));
            if (latestEvent != null) {
                vo.setLatestEventType(latestEvent.getEventType()).setLatestEventTime(latestEvent.getEventTime())
                        .setLatestAddress(latestEvent.getAddress())
                        .setLatestOperatorSource(latestEvent.getOperatorSource());
            }
            LocalDateTime latestTime = ObjUtil.defaultIfNull(vo.getLatestEventTime(), trip.getDepartTime());
            vo.setDelayed(TmsTripStatusEnum.RUNNING.getStatus().equals(trip.getStatus()) && latestTime
                    .isBefore(LocalDateTime.now().minusHours(TmsTrackEventService.DELAYED_HOURS)));
            return vo;
        });
    }

}
