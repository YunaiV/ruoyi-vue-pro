package cn.iocoder.yudao.module.tms.service.portal.driver;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.ip.core.utils.AreaUtils;
import cn.iocoder.yudao.module.tms.controller.admin.dispatch.trip.vo.TmsTripDepartReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.dispatch.trip.vo.TmsTripStopArriveReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.dispatch.trip.vo.TmsTripStopFinishReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.portal.driver.vo.DriverPortalCargoRespVO;
import cn.iocoder.yudao.module.tms.controller.admin.portal.driver.vo.DriverPortalPodSubmitReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.portal.driver.vo.DriverPortalStopArriveReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.portal.driver.vo.DriverPortalStopCompleteReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.portal.driver.vo.DriverPortalStopRespVO;
import cn.iocoder.yudao.module.tms.controller.admin.portal.driver.vo.DriverPortalTaskDepartReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.portal.driver.vo.DriverPortalTaskPageReqVO;
import cn.iocoder.yudao.module.tms.dal.dataobject.dispatch.trip.TmsTripDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.dispatch.trip.TmsTripOrderDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.dispatch.trip.TmsTripStopDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.order.TmsOrderDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.order.TmsOrderItemDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.transit.receipt.TmsReceiptDO;
import cn.iocoder.yudao.module.tms.enums.dispatch.TmsTripStatusEnum;
import cn.iocoder.yudao.module.tms.enums.dispatch.TmsTripStopStatusEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsPartyTypeEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsSettlementMethodEnum;
import cn.iocoder.yudao.module.tms.enums.order.TmsTransportModeEnum;
import cn.iocoder.yudao.module.tms.enums.transit.TmsReceiptStatusEnum;
import cn.iocoder.yudao.module.tms.service.dispatch.trip.TmsTripService;
import cn.iocoder.yudao.module.tms.service.md.partyuser.TmsPartyUserService;
import cn.iocoder.yudao.module.tms.service.order.TmsOrderService;
import cn.iocoder.yudao.module.tms.service.transit.execution.TmsTransitExecutionService;
import cn.iocoder.yudao.module.tms.service.transit.receipt.TmsReceiptService;
import cn.iocoder.yudao.module.tms.util.TmsTripUtils;
import com.google.common.annotations.VisibleForTesting;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMultiMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.findFirst;
import static cn.iocoder.yudao.module.tms.enums.ErrorCodeConstants.*;

/**
 * 司机端出车任务 Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Validated
public class DriverPortalTaskServiceImpl implements DriverPortalTaskService {

    @Resource
    private TmsPartyUserService partyUserService;
    @Resource
    private TmsTripService tripService;
    @Resource
    private TmsOrderService orderService;
    @Resource
    private TmsTransitExecutionService transitExecutionService;
    @Resource
    private TmsReceiptService receiptService;

    // ==================== 打卡 ====================

    @Override
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public void departTask(DriverPortalTaskDepartReqVO reqVO, Long userId) {
        // 1. 校验任务属于当前司机
        TmsTripDO trip = getTask(reqVO.getTripId(), userId);

        // 2. 发车
        TmsTripDepartReqVO departReqVO = new TmsTripDepartReqVO().setId(trip.getId());
        transitExecutionService.departTrip(departReqVO, userId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public void arriveStop(DriverPortalStopArriveReqVO reqVO, Long userId) {
        // 1.1 校验任务属于当前司机
        TmsTripDO trip = getTask(reqVO.getTripId(), userId);
        // 1.2 校验站点是当前应到站
        validateCurrentStop(trip.getId(), reqVO.getStopId());

        // 2. 到达站点
        TmsTripStopArriveReqVO arriveReqVO = new TmsTripStopArriveReqVO().setStopId(reqVO.getStopId())
                .setLongitude(reqVO.getLongitude()).setLatitude(reqVO.getLatitude());
        transitExecutionService.arriveTripStop(arriveReqVO, userId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public void completeStop(DriverPortalStopCompleteReqVO reqVO, Long userId) {
        // 1.1 校验任务属于当前司机
        TmsTripDO trip = getTask(reqVO.getTripId(), userId);
        // 1.2 校验站点是当前作业站，并且已到达
        TmsTripStopDO stop = validateCurrentStop(trip.getId(), reqVO.getStopId());
        if (ObjUtil.notEqual(stop.getStatus(), TmsTripStopStatusEnum.ARRIVED.getStatus())) {
            throw exception(TRIP_STOP_STATUS_NOT_ALLOW, "完成");
        }

        // 2. 完成装卸
        List<TmsTripStopFinishReqVO.Order> orders = convertList(reqVO.getCargos(),
                cargo -> new TmsTripStopFinishReqVO.Order().setOrderId(cargo.getOrderId())
                        .setMeasure(cargo.getQuantity()));
        TmsTripStopFinishReqVO finishReqVO = new TmsTripStopFinishReqVO().setStopId(stop.getId()).setOrders(orders);
        transitExecutionService.finishTripStop(finishReqVO, userId);
    }

    @VisibleForTesting
    TmsTripStopDO validateCurrentStop(Long tripId, Long stopId) {
        List<TmsTripStopDO> stops = tripService.getTripStopListByTripIds(Collections.singleton(tripId));
        TmsTripStopDO stop = findFirst(stops, item -> item.getId().equals(stopId));
        if (stop == null) {
            throw exception(TRIP_STOP_NOT_EXISTS);
        }
        TmsTripStopDO currentStop = findFirst(stops, item -> !TmsTripUtils.isStopFinished(item));
        if (currentStop == null || currentStop.getSort() < stop.getSort()) {
            throw exception(PORTAL_STOP_SKIP_FORBIDDEN);
        }
        return stop;
    }

    // ==================== 回单 ====================

    @Override
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public void submitPod(DriverPortalPodSubmitReqVO reqVO, Long userId) {
        // 1.1 校验任务属于当前司机
        TmsTripDO trip = getTask(reqVO.getTripId(), userId);
        // 1.2 校验订单在该站卸货
        TmsTripOrderDO tripOrder = tripService.validateTripOrderExists(trip.getId(), reqVO.getOrderId());
        if (ObjUtil.notEqual(tripOrder.getUnloadStopId(), reqVO.getStopId())) {
            throw exception(TRIP_ORDER_NOT_EXISTS);
        }
        // 1.3 校验订单已签收
        TmsReceiptDO receipt = receiptService.validateReceiptExists(reqVO.getOrderId(), trip.getId());
        // 1.4 校验资料齐全：大宗需要磅单照片、装货净重、实收净重
        TmsOrderDO order = orderService.validateOrderExists(reqVO.getOrderId());
        TmsReceiptDO updateObj = new TmsReceiptDO().setId(receipt.getId())
                .setSignerName(StrUtil.emptyToNull(reqVO.getSignerName())) // 未填写时，保留签收时登记的签收人
                .setFileUrls(reqVO.getFileUrls())
                .setPoundFileUrls(reqVO.getPoundFileUrls()).setLoadWeight(reqVO.getLoadWeight())
                .setReceiveWeight(reqVO.getReceiveWeight());
        boolean bulk = TmsTransportModeEnum.BULK.getMode().equals(order.getTransportMode());
        if (!receiptService.isReceiptComplete(updateObj, bulk)) {
            throw exception(RECEIPT_BULK_WEIGHT_REQUIRED);
        }

        // 2. 上传回单
        receiptService.uploadReceiptByDriver(updateObj);
    }

    // ==================== 查询 ====================

    @Override
    public TmsTripDO getTask(Long tripId, Long userId) {
        Long driverId = getDriverId(userId);
        TmsTripDO trip = tripId != null ? tripService.getTrip(tripId) : null;
        if (trip == null || ObjUtil.notEqual(trip.getDriverId(), driverId)
                || TmsTripStatusEnum.CANCELED.getStatus().equals(trip.getStatus())) {
            throw exception(TRIP_NOT_EXISTS);
        }
        return trip;
    }

    private Long getDriverId(Long userId) {
        return partyUserService.validateEnabledPartyUser(userId, TmsPartyTypeEnum.DRIVER.getType()).getPartyId();
    }

    @Override
    public PageResult<TmsTripDO> getTaskPage(DriverPortalTaskPageReqVO pageReqVO, Long userId) {
        List<Integer> statuses = TmsTripStatusEnum.ACTIVE_STATUSES;
        if (pageReqVO.getTab() != null) {
            statuses = Collections.singletonList(statuses.get(pageReqVO.getTab() - 1));
        }
        return tripService.getTripPageByDriverId(pageReqVO, getDriverId(userId), statuses);
    }

    @Override
    public Map<Long, List<DriverPortalStopRespVO>> getTaskStopMap(Collection<TmsTripDO> trips) {
        // 1. 批量查询站点、配载、订单、回单
        Set<Long> tripIds = convertSet(trips, TmsTripDO::getId);
        Map<Long, List<TmsTripStopDO>> stopMap = tripService.getTripStopMapByTripIds(tripIds);
        List<TmsTripOrderDO> tripOrders = tripService.getTripOrderListByTripIds(tripIds);
        Map<Long, List<TmsTripOrderDO>> tripOrderMap = convertMultiMap(tripOrders, TmsTripOrderDO::getTripId);
        Set<Long> orderIds = convertSet(tripOrders, TmsTripOrderDO::getOrderId);
        Map<Long, TmsOrderDO> orderMap = orderService.getOrderMap(orderIds);
        Map<Long, List<TmsOrderItemDO>> itemMap = orderService.getOrderItemMapByOrderIds(orderIds);
        List<TmsReceiptDO> receipts = receiptService.getReceiptListByOrderIds(orderIds);
        // 2. 逐站拼接货物
        return convertMap(trips, TmsTripDO::getId, trip -> convertList(
                stopMap.getOrDefault(trip.getId(), Collections.emptyList()), stop -> {
                    List<TmsTripOrderDO> stopTripOrders = TmsTripUtils.getStopTripOrders(stop.getId(),
                            tripOrderMap.getOrDefault(trip.getId(), Collections.emptyList()));
                    return new DriverPortalStopRespVO().setStopId(stop.getId()).setSort(stop.getSort())
                            .setStopType(stop.getType()).setStatus(stop.getStatus())
                            .setAddress(AreaUtils.format(stop.getAreaId(), "") + stop.getAddress())
                            .setContactName(stop.getContactName()).setContactPhone(stop.getContactMobile())
                            .setArriveTime(stop.getArriveTime()).setFinishTime(stop.getFinishTime())
                            .setCargos(convertList(stopTripOrders, tripOrder -> buildCargo(tripOrder,
                                    orderMap.get(tripOrder.getOrderId()), itemMap.get(tripOrder.getOrderId()),
                                    receipts)));
                }));
    }

    private DriverPortalCargoRespVO buildCargo(TmsTripOrderDO tripOrder, TmsOrderDO order,
                                               List<TmsOrderItemDO> items, List<TmsReceiptDO> receipts) {
        DriverPortalCargoRespVO vo = new DriverPortalCargoRespVO().setOrderId(order.getId())
                .setOrderNo(order.getNo()).setGoodsType(order.getGoodsType()).setMeasureType(order.getMeasureType())
                .setGoodsName(items.get(0).getGoodsName() + (items.size() > 1 ? "等" : ""))
                .setQuantity(tripOrder.getLoadedMeasure()).setCount(tripOrder.getLoadedCount())
                .setBulk(TmsTransportModeEnum.BULK.getMode().equals(order.getTransportMode()))
                .setCollectOnDelivery(TmsSettlementMethodEnum.COLLECT.getMethod().equals(order.getSettlementMethod()));
        // 回单状态、驳回原因
        TmsReceiptDO receipt = findFirst(receipts, item -> item.getOrderId().equals(order.getId())
                && item.getTripId().equals(tripOrder.getTripId()));
        if (receipt != null) {
            vo.setPodStatus(receipt.getStatus()).setPodUploaded(CollUtil.isNotEmpty(receipt.getFileUrls()))
                    .setWeighbillUploaded(CollUtil.isNotEmpty(receipt.getPoundFileUrls()));
            if (TmsReceiptStatusEnum.REJECTED.getStatus().equals(receipt.getStatus())) {
                vo.setPodRemark(receipt.getAuditRemark());
            }
        }
        return vo;
    }

}
