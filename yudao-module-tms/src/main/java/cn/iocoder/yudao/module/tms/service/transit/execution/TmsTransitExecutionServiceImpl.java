package cn.iocoder.yudao.module.tms.service.transit.execution;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.exception.ErrorCode;
import cn.iocoder.yudao.framework.ip.core.utils.AreaUtils;
import cn.iocoder.yudao.module.tms.controller.admin.dispatch.trip.vo.TmsTripDepartReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.dispatch.trip.vo.TmsTripStopArriveReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.dispatch.trip.vo.TmsTripStopFinishReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.cert.vo.TmsCertDispatchCheckRespVO;
import cn.iocoder.yudao.module.tms.controller.admin.transit.track.vo.TmsTrackEventCreateReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.transit.track.vo.TmsTrackEventSignReqVO;
import cn.iocoder.yudao.module.tms.dal.dataobject.dispatch.trip.TmsTripDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.dispatch.trip.TmsTripOrderDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.dispatch.trip.TmsTripStopDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.md.partyuser.TmsPartyUserDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.order.TmsOrderDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.transit.receipt.TmsReceiptDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.transit.track.TmsTrackEventDO;
import cn.iocoder.yudao.module.tms.enums.dispatch.TmsTripStatusEnum;
import cn.iocoder.yudao.module.tms.enums.dispatch.TmsTripStopStatusEnum;
import cn.iocoder.yudao.module.tms.enums.dispatch.TmsTripStopTypeEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsPartyTypeEnum;
import cn.iocoder.yudao.module.tms.enums.order.TmsTransportModeEnum;
import cn.iocoder.yudao.module.tms.enums.transit.TmsExceptionReportSourceEnum;
import cn.iocoder.yudao.module.tms.enums.transit.TmsTrackEventTypeEnum;
import cn.iocoder.yudao.module.tms.service.dispatch.trip.TmsTripService;
import cn.iocoder.yudao.module.tms.service.md.cert.TmsCertService;
import cn.iocoder.yudao.module.tms.service.md.partyuser.TmsPartyUserService;
import cn.iocoder.yudao.module.tms.service.order.TmsOrderService;
import cn.iocoder.yudao.module.tms.service.transit.execution.bo.TmsTransitOperateReqBO;
import cn.iocoder.yudao.module.tms.service.transit.receipt.TmsReceiptService;
import cn.iocoder.yudao.module.tms.service.transit.track.TmsTrackEventService;
import cn.iocoder.yudao.module.tms.util.TmsTripUtils;
import com.google.common.annotations.VisibleForTesting;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.anyMatch;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.findFirst;
import static cn.iocoder.yudao.module.tms.enums.ErrorCodeConstants.*;

/**
 * TMS 运输执行 Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Validated
public class TmsTransitExecutionServiceImpl implements TmsTransitExecutionService {

    /**
     * 发生时间允许晚于当前时间的分钟数，兼容终端时钟误差
     */
    private static final int FUTURE_MINUTES = 5;

    @Resource
    private TmsTripService tripService;
    @Resource
    private TmsTrackEventService trackEventService;
    @Resource
    private TmsOrderService orderService;
    @Resource
    private TmsReceiptService receiptService;
    @Resource
    private TmsCertService certService;
    @Resource
    private TmsPartyUserService partyUserService;

    // ==================== 发车 ====================

    @Override
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public void departTrip(TmsTripDepartReqVO reqVO, Long userId) {
        // 1.1 锁定派车单
        TmsTripDO trip = tripService.lockTrip(reqVO.getId());
        // 1.2 校验操作人、发车时间
        TmsTransitOperateReqBO operate = buildOperate(trip, reqVO.getDepartTime(), userId).setRemark(reqVO.getRemark());
        // 1.3 校验派车单待发车
        validateTripStatus(trip, "发车", TmsTripStatusEnum.PENDING_DEPART);
        // 1.4 重新校验运力：派车后证照可能已过期
        TmsCertDispatchCheckRespVO check = certService.checkCapacity(trip.getCarrierId(),
                trip.getVehicleId(), trip.getTrailerId(), trip.getDriverId(), operate.getTime().toLocalDate());
        if (CollUtil.isNotEmpty(check.getBlocks())) {
            throw exception(TRIP_CHECK_FAIL, String.join("；", check.getBlocks()));
        }
        // 1.5 校验车辆、司机没有其它运输中的派车单
        tripService.validateTripCapacityNotRunning(trip);

        // 2.1 更新派车单
        tripService.updateTripDeparted(trip.getId(), operate.getTime());
        // 2.2 登记节点
        insertTrackEvent(trip.getId(), null, TmsTrackEventTypeEnum.DEPART, operate);

        // 3. 更新订单状态
        List<TmsTripOrderDO> tripOrders = getTripOrders(trip.getId());
        orderService.refreshOrderStatus(convertSet(tripOrders, TmsTripOrderDO::getOrderId));
    }

    // ==================== 到达 ====================

    @Override
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public void arriveTripStop(TmsTripStopArriveReqVO reqVO, Long userId) {
        // 1.1 锁定派车单
        TmsTripDO trip = lockTripByStopId(reqVO.getStopId());
        // 1.2 校验操作人、到达时间
        TmsTransitOperateReqBO operate = buildOperate(trip, reqVO.getArriveTime(), userId)
                .setRemark(reqVO.getRemark()).setLongitude(reqVO.getLongitude()).setLatitude(reqVO.getLatitude());

        // 2. 到达
        arriveTripStop0(trip, reqVO.getStopId(), operate, Boolean.TRUE.equals(reqVO.getConfirmSkip()));
    }

    /**
     * 到达站点：校验站点顺序、更新站点状态，并登记到达节点
     *
     * @param trip 派车单
     * @param stopId 站点编号
     * @param operate 操作信息
     * @param confirmSkip 是否确认跳站
     */
    private void arriveTripStop0(TmsTripDO trip, Long stopId, TmsTransitOperateReqBO operate, boolean confirmSkip) {
        // 1.1 校验派车单运输中
        validateTripStatus(trip, "登记到达", TmsTripStatusEnum.RUNNING);
        // 1.2 校验站点待到达
        List<TmsTripStopDO> stops = getTripStops(trip.getId());
        TmsTripStopDO stop = findFirst(stops, item -> item.getId().equals(stopId));
        if (ObjUtil.notEqual(stop.getStatus(), TmsTripStopStatusEnum.PENDING.getStatus())) {
            throw exception(TRIP_STOP_STATUS_NOT_ALLOW, "登记到达");
        }
        // 1.3 校验没有其它站点正在作业
        if (anyMatch(stops, item -> TmsTripStopStatusEnum.ARRIVED.getStatus().equals(item.getStatus()))) {
            throw exception(TRIP_STOP_ANOTHER_ARRIVED);
        }
        // 1.4 跳站时需要确认
        if (!confirmSkip && anyMatch(stops, item -> item.getSort() < stop.getSort()
                && !TmsTripUtils.isStopFinished(item))) {
            throw exception(TRIP_STOP_SKIP_NOT_CONFIRMED);
        }

        // 2.1 更新站点；按待到达状态更新，防止重复打卡
        TmsTripStopDO updateObj = new TmsTripStopDO().setStatus(TmsTripStopStatusEnum.ARRIVED.getStatus())
                .setArriveTime(operate.getTime());
        int updateCount = tripService.updateTripStopByIdAndStatus(stopId, TmsTripStopStatusEnum.PENDING.getStatus(),
                updateObj);
        if (updateCount == 0) {
            throw exception(TRIP_STOP_STATUS_NOT_ALLOW, "登记到达");
        }
        // 2.2 登记节点；没有位置描述时，使用站点地址
        operate.setAddress(StrUtil.emptyToDefault(operate.getAddress(), buildStopAddress(stop)));
        insertTrackEvent(trip.getId(), null, TmsTrackEventTypeEnum.ARRIVE, operate);
    }

    // ==================== 装卸完成 ====================

    @Override
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public void finishTripStop(TmsTripStopFinishReqVO reqVO, Long userId) {
        // 1.1 锁定派车单
        TmsTripDO trip = lockTripByStopId(reqVO.getStopId());
        // 1.2 校验操作人、完成时间
        TmsTransitOperateReqBO operate = buildOperate(trip, reqVO.getFinishTime(), userId)
                .setRemark(reqVO.getRemark()).setFileUrls(reqVO.getVoucherUrls());
        // 1.3 校验派车单运输中
        validateTripStatus(trip, "登记装卸完成", TmsTripStatusEnum.RUNNING);
        // 1.4 校验站点已到达
        TmsTripStopDO stop = getTripStop(trip.getId(), reqVO.getStopId());
        if (ObjUtil.notEqual(stop.getStatus(), TmsTripStopStatusEnum.ARRIVED.getStatus())) {
            throw exception(TRIP_STOP_STATUS_NOT_ALLOW, "完成");
        }
        // 1.5 校验订单属于本站
        List<TmsTripOrderDO> allTripOrders = getTripOrders(trip.getId());
        List<TmsTripOrderDO> tripOrders = TmsTripUtils.getStopTripOrders(stop.getId(), allTripOrders);
        Map<Long, TmsTripStopFinishReqVO.Order> itemMap = convertMap(reqVO.getOrders(),
                TmsTripStopFinishReqVO.Order::getOrderId);
        Set<Long> orderIds = convertSet(tripOrders, TmsTripOrderDO::getOrderId);
        if (!orderIds.containsAll(itemMap.keySet())) {
            throw exception(TRIP_ORDER_NOT_EXISTS);
        }
        // 1.6 锁定本站订单
        List<TmsOrderDO> orders = orderService.lockOrderList(orderIds);
        Map<Long, TmsOrderDO> orderMap = convertMap(orders, TmsOrderDO::getId);

        // 2.1 情况一：装货，按实装量修正配载
        if (TmsTripStopTypeEnum.LOAD.getType().equals(stop.getType())) {
            loadTripOrders(trip, tripOrders, orderMap, itemMap, operate);
        // 2.2 情况二：卸货，登记实卸量，并为未签收的订单建立回单
        } else {
            unloadTripOrders(trip, tripOrders, orderMap, itemMap, operate);
        }

        // 3.1 完成站点；全部站点完成时，完成派车单
        completeTripStop(trip, stop, operate);
        // 3.2 更新订单状态
        orderService.refreshOrderStatus(orderIds);
    }

    /**
     * 装货：按实装量修正配载，并登记装货节点
     *
     * @param trip 派车单
     * @param tripOrders 本站配载
     * @param orderMap 订单 Map，key 为订单编号
     * @param itemMap 实装信息 Map，key 为订单编号
     * @param operate 操作信息
     */
    private void loadTripOrders(TmsTripDO trip, List<TmsTripOrderDO> tripOrders, Map<Long, TmsOrderDO> orderMap,
                                Map<Long, TmsTripStopFinishReqVO.Order> itemMap, TmsTransitOperateReqBO operate) {
        for (TmsTripOrderDO tripOrder : tripOrders) {
            TmsOrderDO order = orderMap.get(tripOrder.getOrderId());
            TmsTripStopFinishReqVO.Order item = itemMap.get(tripOrder.getOrderId());
            if (item != null) {
                if (item.getMeasure().signum() <= 0) {
                    throw exception(TRIP_LOADED_MEASURE_REQUIRED, order.getNo());
                }
                TmsTripOrderDO loadedTripOrder = new TmsTripOrderDO().setLoadedMeasure(item.getMeasure())
                        .setLoadedWeight(item.getWeight()).setLoadedVolume(item.getVolume())
                        .setLoadedCount(item.getCount());
                if (isLoadedChanged(tripOrder, item)) {
                    tripService.updateTripOrderLoaded(order, tripOrder, loadedTripOrder);
                }
            }
            insertTrackEvent(trip.getId(), order.getId(), TmsTrackEventTypeEnum.LOAD, operate);
        }
    }

    private boolean isLoadedChanged(TmsTripOrderDO tripOrder, TmsTripStopFinishReqVO.Order item) {
        return item.getMeasure().compareTo(tripOrder.getLoadedMeasure()) != 0
                || isMeasureChanged(tripOrder.getLoadedWeight(), item.getWeight())
                || isMeasureChanged(tripOrder.getLoadedVolume(), item.getVolume())
                || (item.getCount() != null && ObjUtil.notEqual(item.getCount(), tripOrder.getLoadedCount()));
    }

    private boolean isMeasureChanged(BigDecimal oldMeasure, BigDecimal newMeasure) {
        return newMeasure != null && (oldMeasure == null || oldMeasure.compareTo(newMeasure) != 0);
    }

    /**
     * 卸货：登记实卸量，并为未签收的订单建立回单
     *
     * @param trip 派车单
     * @param tripOrders 本站配载
     * @param orderMap 订单 Map，key 为订单编号
     * @param itemMap 实卸信息 Map，key 为订单编号
     * @param operate 操作信息
     */
    private void unloadTripOrders(TmsTripDO trip, List<TmsTripOrderDO> tripOrders, Map<Long, TmsOrderDO> orderMap,
                                  Map<Long, TmsTripStopFinishReqVO.Order> itemMap, TmsTransitOperateReqBO operate) {
        // 1. 校验本站订单已全部装货
        validateTripOrdersLoaded(trip.getId(), tripOrders, TRIP_STOP_LOAD_NOT_FINISHED);
        // 2. 登记实卸量，并为未签收的订单建立回单；已单独签收的订单跳过
        List<TmsReceiptDO> receipts = receiptService.getReceiptListByTripId(trip.getId());
        Set<Long> signedOrderIds = convertSet(receipts, TmsReceiptDO::getOrderId);
        for (TmsTripOrderDO tripOrder : tripOrders) {
            insertTrackEvent(trip.getId(), tripOrder.getOrderId(), TmsTrackEventTypeEnum.UNLOAD, operate);
            if (signedOrderIds.contains(tripOrder.getOrderId())) {
                continue;
            }
            TmsOrderDO order = orderMap.get(tripOrder.getOrderId());
            TmsTripStopFinishReqVO.Order item = itemMap.get(tripOrder.getOrderId());
            TmsReceiptDO receipt = new TmsReceiptDO().setSignTime(operate.getTime());
            BigDecimal unloadedMeasure = item != null ? item.getMeasure() : tripOrder.getLoadedMeasure();
            signTripOrder(trip, order, tripOrder, receipt, unloadedMeasure, operate);
        }
    }

    @VisibleForTesting
    void validateTripOrdersLoaded(Long tripId, List<TmsTripOrderDO> tripOrders, ErrorCode errorCode) {
        List<TmsTripStopDO> stops = getTripStops(tripId);
        Map<Long, TmsTripStopDO> stopMap = convertMap(stops, TmsTripStopDO::getId);
        if (anyMatch(tripOrders, item -> !TmsTripUtils.isStopFinished(stopMap.get(item.getLoadStopId())))) {
            throw exception(errorCode);
        }
    }

    /**
     * 签收单个订单：建立回单、登记实卸量、登记签收节点
     *
     * @param trip 派车单
     * @param order 订单
     * @param tripOrder 配载
     * @param receipt 签收信息
     * @param unloadedMeasure 实卸主计量
     * @param operate 操作信息
     * @return 回单编号
     */
    private Long signTripOrder(TmsTripDO trip, TmsOrderDO order, TmsTripOrderDO tripOrder, TmsReceiptDO receipt,
                               BigDecimal unloadedMeasure, TmsTransitOperateReqBO operate) {
        // 1. 建立回单
        receipt.setOrderId(order.getId()).setTripId(trip.getId());
        Long receiptId = receiptService.createReceipt(receipt, order);
        // 2. 登记实卸量
        tripService.updateTripOrderUnloadedMeasure(tripOrder.getId(), unloadedMeasure);
        // 3. 登记签收节点
        insertTrackEvent(trip.getId(), order.getId(), TmsTrackEventTypeEnum.SIGN, operate);
        return receiptId;
    }

    /**
     * 完成站点：更新站点状态；全部站点完成时，完成派车单
     *
     * @param trip 派车单
     * @param stop 站点
     * @param operate 操作信息
     */
    private void completeTripStop(TmsTripDO trip, TmsTripStopDO stop, TmsTransitOperateReqBO operate) {
        // 1. 完成站点；按已到达状态更新，防止重复打卡
        TmsTripStopDO updateObj = new TmsTripStopDO().setStatus(TmsTripStopStatusEnum.FINISHED.getStatus())
                .setFinishTime(operate.getTime()).setVoucherUrls(operate.getFileUrls())
                .setRemark(operate.getRemark());
        int updateCount = tripService.updateTripStopByIdAndStatus(stop.getId(),
                TmsTripStopStatusEnum.ARRIVED.getStatus(), updateObj);
        if (updateCount == 0) {
            throw exception(TRIP_STOP_STATUS_NOT_ALLOW, "完成");
        }
        // 2. 全部站点完成时，完成派车单
        List<TmsTripStopDO> stops = getTripStops(trip.getId());
        if (stops.stream().allMatch(TmsTripUtils::isStopFinished)) {
            tripService.updateTripFinished(trip.getId(), operate.getTime());
        }
    }

    // ==================== 在途节点 ====================

    @Override
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public Long createTrackEvent(TmsTrackEventCreateReqVO reqVO, Long userId) {
        // 1.1 锁定派车单
        TmsTripDO trip = tripService.lockTrip(reqVO.getTripId());
        // 1.2 校验操作人、发生时间
        TmsTransitOperateReqBO operate = buildOperate(trip, reqVO.getEventTime(), userId)
                .setRemark(reqVO.getRemark()).setAddress(reqVO.getAddress()).setFileUrls(reqVO.getFileUrls());
        // 1.3 校验代操作备注
        validateProxyRemark(operate);
        // 1.4 校验派车单状态；已完成的派车单允许补录
        validateTripStatus(trip, "登记途经", TmsTripStatusEnum.RUNNING, TmsTripStatusEnum.FINISHED);

        // 2. 登记节点
        return insertTrackEvent(trip.getId(), reqVO.getOrderId(), TmsTrackEventTypeEnum.PASS, operate);
    }

    /**
     * 保证站点已到达；待到达时，自动登记到达
     *
     * @param trip 派车单
     * @param stop 站点
     * @param operate 操作信息
     */
    private void ensureStopArrived(TmsTripDO trip, TmsTripStopDO stop, TmsTransitOperateReqBO operate) {
        validateTripStatus(trip, "登记装卸", TmsTripStatusEnum.RUNNING);
        if (TmsTripStopStatusEnum.PENDING.getStatus().equals(stop.getStatus())) {
            arriveTripStop0(trip, stop.getId(), operate, false);
        }
    }

    // ==================== 签收 ====================

    @Override
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public Long signOrder(TmsTrackEventSignReqVO reqVO, Long userId) {
        // 1.1 锁定派车单
        TmsTripDO trip = tripService.lockTrip(reqVO.getTripId());
        // 1.2 校验操作人、签收时间
        TmsTransitOperateReqBO operate = buildOperate(trip, reqVO.getSignTime(), userId)
                .setRemark(reqVO.getRemark()).setFileUrls(reqVO.getFileUrls());
        // 1.3 校验代操作备注
        validateProxyRemark(operate);
        // 1.4 校验派车单运输中
        validateTripStatus(trip, "签收", TmsTripStatusEnum.RUNNING);
        // 1.5 校验订单在派车单中
        TmsTripOrderDO tripOrder = tripService.validateTripOrderExists(trip.getId(), reqVO.getOrderId());
        // 1.6 校验订单未签收
        if (receiptService.getReceipt(reqVO.getOrderId(), trip.getId()) != null) {
            throw exception(TRACK_SIGN_DUPLICATE);
        }
        // 1.7 校验订单已装货
        validateTripOrdersLoaded(trip.getId(), Collections.singletonList(tripOrder), TRACK_SIGN_NOT_LOADED);
        // 1.8 锁定订单
        List<TmsOrderDO> orders = orderService.lockOrderList(Collections.singleton(reqVO.getOrderId()));
        TmsOrderDO order = CollUtil.getFirst(orders);

        // 2.1 保证已到达卸货站
        TmsTripStopDO unloadStop = getTripStop(trip.getId(), tripOrder.getUnloadStopId());
        ensureStopArrived(trip, unloadStop, operate);
        // 2.2 签收订单
        TmsReceiptDO receipt = buildSignReceipt(reqVO);
        BigDecimal unloadedMeasure = getUnloadedMeasure(reqVO, order, tripOrder);
        Long receiptId = signTripOrder(trip, order, tripOrder, receipt, unloadedMeasure, operate);
        // 2.3 本站订单全部签收时，完成站点
        List<TmsReceiptDO> receipts = receiptService.getReceiptListByTripId(trip.getId());
        Set<Long> signedOrderIds = convertSet(receipts, TmsReceiptDO::getOrderId);
        List<TmsTripOrderDO> allTripOrders = getTripOrders(trip.getId());
        List<TmsTripOrderDO> stopTripOrders = TmsTripUtils.getStopTripOrders(unloadStop.getId(), allTripOrders);
        if (stopTripOrders.stream().allMatch(item -> signedOrderIds.contains(item.getOrderId()))) {
            completeTripStop(trip, unloadStop, operate);
        }

        // 3. 更新订单状态
        orderService.refreshOrderStatus(Collections.singleton(order.getId()));
        return receiptId;
    }

    private TmsReceiptDO buildSignReceipt(TmsTrackEventSignReqVO reqVO) {
        return new TmsReceiptDO().setSignTime(reqVO.getSignTime()).setSignerName(reqVO.getSignerName())
                .setFileUrls(reqVO.getFileUrls()).setPoundFileUrls(reqVO.getPoundFileUrls())
                .setLoadWeight(reqVO.getLoadWeight()).setReceiveWeight(reqVO.getReceiveWeight())
                .setRemark(reqVO.getRemark());
    }

    private BigDecimal getUnloadedMeasure(TmsTrackEventSignReqVO reqVO, TmsOrderDO order, TmsTripOrderDO tripOrder) {
        if (reqVO.getUnloadedMeasure() != null) {
            return reqVO.getUnloadedMeasure();
        }
        // 大宗以实收净重为准
        return TmsTransportModeEnum.BULK.getMode().equals(order.getTransportMode())
                && reqVO.getReceiveWeight() != null ? reqVO.getReceiveWeight() : tripOrder.getLoadedMeasure();
    }

    // ==================== 公共方法 ====================

    private TmsTripDO lockTripByStopId(Long stopId) {
        TmsTripStopDO stop = tripService.validateTripStopExists(stopId);
        return tripService.lockTrip(stop.getTripId());
    }

    private List<TmsTripStopDO> getTripStops(Long tripId) {
        return tripService.getTripStopListByTripIds(Collections.singleton(tripId));
    }

    private TmsTripStopDO getTripStop(Long tripId, Long stopId) {
        return findFirst(getTripStops(tripId), stop -> stop.getId().equals(stopId));
    }

    private List<TmsTripOrderDO> getTripOrders(Long tripId) {
        return tripService.getTripOrderListByTripIds(Collections.singleton(tripId));
    }

    @VisibleForTesting
    void validateTripStatus(TmsTripDO trip, String action, TmsTripStatusEnum... statuses) {
        if (Arrays.stream(statuses).noneMatch(status -> status.getStatus().equals(trip.getStatus()))) {
            throw exception(TRIP_STATUS_NOT_ALLOW, TmsTripStatusEnum.getName(trip.getStatus()), action);
        }
    }

    @VisibleForTesting
    void validateProxyRemark(TmsTransitOperateReqBO operate) {
        if (TmsExceptionReportSourceEnum.DISPATCHER.getSource().equals(operate.getOperatorSource())
                && StrUtil.isEmpty(operate.getRemark())) {
            throw exception(TRACK_EVENT_REMARK_REQUIRED);
        }
    }

    /**
     * 构建操作信息；操作来源由服务端按账号绑定判断，不信任前端传入
     *
     * @param trip 派车单
     * @param time 发生时间，为空时取当前时间
     * @param userId 操作人
     * @return 操作信息
     */
    private TmsTransitOperateReqBO buildOperate(TmsTripDO trip, LocalDateTime time, Long userId) {
        // 1. 判断操作来源：司机只能操作自己当前的派车单，改派后立即失效
        TmsPartyUserDO partyUser = partyUserService.getPartyUserByUserId(userId);
        if (partyUser != null && (ObjUtil.notEqual(partyUser.getPartyType(), TmsPartyTypeEnum.DRIVER.getType())
                || CommonStatusEnum.isDisable(partyUser.getStatus())
                || ObjUtil.notEqual(partyUser.getPartyId(), trip.getDriverId()))) {
            throw exception(TRIP_NOT_EXISTS);
        }
        // 2. 校验发生时间
        LocalDateTime now = LocalDateTime.now();
        if (time != null && time.isAfter(now.plusMinutes(FUTURE_MINUTES))) {
            throw exception(TRACK_EVENT_TIME_INVALID);
        }
        return new TmsTransitOperateReqBO().setTime(ObjUtil.defaultIfNull(time, now))
                .setOperatorSource(partyUser != null ? TmsExceptionReportSourceEnum.DRIVER.getSource()
                        : TmsExceptionReportSourceEnum.DISPATCHER.getSource());
    }

    private Long insertTrackEvent(Long tripId, Long orderId, TmsTrackEventTypeEnum eventType,
                                  TmsTransitOperateReqBO operate) {
        TmsTrackEventDO event = new TmsTrackEventDO().setTripId(tripId).setOrderId(orderId)
                .setEventType(eventType.getType()).setEventTime(operate.getTime())
                .setOperatorSource(operate.getOperatorSource()).setLongitude(operate.getLongitude())
                .setLatitude(operate.getLatitude()).setAddress(operate.getAddress())
                .setFileUrls(operate.getFileUrls()).setRemark(operate.getRemark());
        trackEventService.createTrackEvent(event);
        return event.getId();
    }

    private String buildStopAddress(TmsTripStopDO stop) {
        String address = AreaUtils.format(stop.getAreaId(), "") + stop.getAddress();
        return StrUtil.sub(address, 0, TmsTrackEventDO.ADDRESS_MAX_LENGTH);
    }

}
