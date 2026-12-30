package cn.iocoder.yudao.module.tms.service.portal.shipper;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.io.FileUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.date.LocalDateTimeUtils;
import cn.iocoder.yudao.module.infra.api.file.FileApi;
import cn.iocoder.yudao.module.tms.controller.admin.portal.shipper.vo.ShipperPortalExceptionRespVO;
import cn.iocoder.yudao.module.tms.controller.admin.portal.shipper.vo.ShipperPortalPodRespVO;
import cn.iocoder.yudao.module.tms.controller.admin.portal.shipper.vo.ShipperPortalTimelineRespVO;
import cn.iocoder.yudao.module.tms.dal.dataobject.dispatch.trip.TmsTripDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.dispatch.trip.TmsTripOrderDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.dispatch.trip.TmsTripStopDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.order.TmsOrderDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.transit.exception.TmsExceptionDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.transit.receipt.TmsReceiptDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.transit.track.TmsTrackEventDO;
import cn.iocoder.yudao.module.tms.enums.transit.TmsExceptionStatusEnum;
import cn.iocoder.yudao.module.tms.enums.transit.TmsTrackEventTypeEnum;
import cn.iocoder.yudao.module.tms.service.dispatch.trip.TmsTripService;
import cn.iocoder.yudao.module.tms.service.transit.exception.TmsExceptionService;
import cn.iocoder.yudao.module.tms.service.transit.receipt.TmsReceiptService;
import cn.iocoder.yudao.module.tms.service.transit.track.TmsTrackEventService;
import cn.iocoder.yudao.module.tms.util.TmsTripUtils;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.time.LocalDateTime;
import java.util.ArrayList;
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
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.filterList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.findFirst;
import static cn.iocoder.yudao.module.tms.enums.ErrorCodeConstants.*;

/**
 * 货主端轨迹与回单 Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Validated
public class ShipperPortalTransitServiceImpl implements ShipperPortalTransitService {

    /**
     * 读取文件的大小上限，单位：字节
     */
    private static final long READ_MAX_BYTES = 50L * 1024 * 1024;

    @Resource
    private ShipperPortalOrderService shipperPortalOrderService;
    @Resource
    private TmsTripService tripService;
    @Resource
    private TmsTrackEventService trackEventService;
    @Resource
    private TmsReceiptService receiptService;
    @Resource
    private TmsExceptionService exceptionService;

    @Resource
    private FileApi fileApi;

    // ==================== 时间轴 ====================

    @Override
    public Map<Long, List<ShipperPortalTimelineRespVO>> getTimelineMap(Collection<TmsOrderDO> orders) {
        // 1. 批量查询批次、站点、节点、签收
        Set<Long> orderIds = convertSet(orders, TmsOrderDO::getId);
        List<TmsTripOrderDO> tripOrders = tripService.getActiveTripOrderListByOrderIds(orderIds);
        Map<Long, List<TmsTripOrderDO>> tripOrderMap = convertMultiMap(tripOrders, TmsTripOrderDO::getOrderId);
        Set<Long> tripIds = convertSet(tripOrders, TmsTripOrderDO::getTripId);
        Map<Long, TmsTripDO> tripMap = tripService.getTripMap(tripIds);
        List<TmsTripStopDO> stops = tripService.getTripStopListByTripIds(tripIds);
        Map<Long, TmsTripStopDO> stopMap = convertMap(stops, TmsTripStopDO::getId);
        Map<Long, List<TmsTrackEventDO>> eventMap = trackEventService.getTrackEventMapByTripIds(tripIds);
        List<TmsReceiptDO> receipts = receiptService.getReceiptListByOrderIds(orderIds);
        // 2. 逐个订单拼接批次
        return convertMap(orders, TmsOrderDO::getId, order -> {
            List<ShipperPortalTimelineRespVO> list = new ArrayList<>();
            List<TmsTripOrderDO> orderTripOrders = tripOrderMap.getOrDefault(order.getId(), Collections.emptyList());
            for (TmsTripOrderDO tripOrder : orderTripOrders) {
                TmsReceiptDO receipt = findFirst(receipts, item -> item.getOrderId().equals(order.getId())
                        && item.getTripId().equals(tripOrder.getTripId()));
                List<TmsTrackEventDO> events = eventMap.getOrDefault(tripOrder.getTripId(), Collections.emptyList());
                List<ShipperPortalTimelineRespVO.Node> nodes = buildTimelineNodes(tripOrder,
                        tripMap.get(tripOrder.getTripId()), stopMap, events, receipt);
                list.add(new ShipperPortalTimelineRespVO().setBatchIndex(list.size() + 1)
                        .setBatchQuantity(tripOrder.getLoadedMeasure()).setMeasureType(order.getMeasureType())
                        .setNodes(nodes));
            }
            return list;
        });
    }

    /**
     * 构建单个批次的时间轴节点
     *
     * @param tripOrder 配载
     * @param trip 派车单
     * @param stopMap 站点 Map，key 为站点编号
     * @param events 派车单的在途节点
     * @param receipt 回单，可为空
     * @return 时间轴节点列表
     */
    private List<ShipperPortalTimelineRespVO.Node> buildTimelineNodes(TmsTripOrderDO tripOrder, TmsTripDO trip,
                                                                      Map<Long, TmsTripStopDO> stopMap,
                                                                      List<TmsTrackEventDO> events,
                                                                      TmsReceiptDO receipt) {
        TmsTripStopDO loadStop = stopMap.get(tripOrder.getLoadStopId());
        TmsTripStopDO unloadStop = stopMap.get(tripOrder.getUnloadStopId());
        String loadCity = TmsTripUtils.getCityName(loadStop.getAreaId());
        String unloadCity = TmsTripUtils.getCityName(unloadStop.getAreaId());
        List<ShipperPortalTimelineRespVO.Node> nodes = new ArrayList<>();
        // 1. 发车、提货
        nodes.add(buildTimelineNode(TmsTrackEventTypeEnum.DEPART, "已安排发车", null, trip.getDepartTime()));
        nodes.add(buildTimelineNode(TmsTrackEventTypeEnum.LOAD, "已提货", loadCity, loadStop.getFinishTime()));
        // 2. 途经：提货后、到达卸货站前的最新节点；位置描述可能涉及其他货主，不返回
        List<TmsTrackEventDO> passEvents = filterList(events,
                event -> TmsTrackEventTypeEnum.PASS.getType().equals(event.getEventType())
                        && (event.getOrderId() == null || event.getOrderId().equals(tripOrder.getOrderId()))
                        && isTimeBetween(event.getEventTime(), loadStop.getFinishTime(), unloadStop.getArriveTime()));
        TmsTrackEventDO passEvent = CollUtil.getLast(passEvents);
        if (passEvent != null) {
            nodes.add(buildTimelineNode(TmsTrackEventTypeEnum.PASS, "运输中", null, passEvent.getEventTime()));
        }
        // 3. 到达、签收
        nodes.add(buildTimelineNode(TmsTrackEventTypeEnum.ARRIVE, "已到达目的地", unloadCity,
                unloadStop.getArriveTime()));
        nodes.add(buildTimelineNode(TmsTrackEventTypeEnum.SIGN, "已签收", unloadCity,
                receipt != null ? receipt.getSignTime() : null));
        return nodes;
    }

    /**
     * 判断时间是否在范围内，包含边界
     *
     * @param time 时间
     * @param startTime 开始时间，为空时不在范围内
     * @param endTime 结束时间，为空时不限制
     * @return 是否在范围内
     */
    private boolean isTimeBetween(LocalDateTime time, LocalDateTime startTime, LocalDateTime endTime) {
        return startTime != null && LocalDateTimeUtils.isAfterOrEqual(time, startTime)
                && (endTime == null || LocalDateTimeUtils.isBeforeOrEqual(time, endTime));
    }

    private ShipperPortalTimelineRespVO.Node buildTimelineNode(TmsTrackEventTypeEnum type, String name, String city,
                                                               LocalDateTime time) {
        return new ShipperPortalTimelineRespVO.Node().setNodeType(type.getType()).setNodeName(name).setCity(city)
                .setNodeTime(time).setFinished(time != null);
    }

    // ==================== 电子回单 ====================

    @Override
    public List<ShipperPortalPodRespVO> getPodList(Long orderId, Long userId) {
        // 1. 查询自己订单的批次、回单
        TmsOrderDO order = shipperPortalOrderService.getOrder(orderId, userId);
        List<TmsTripOrderDO> tripOrders = tripService.getActiveTripOrderListByOrderIds(
                Collections.singleton(order.getId()));
        List<TmsReceiptDO> receipts = receiptService.getReceiptListByOrderIds(Collections.singleton(order.getId()));
        Map<Long, TmsReceiptDO> receiptMap = convertMap(receipts, TmsReceiptDO::getTripId);
        // 2. 逐个批次拼接附件
        List<ShipperPortalPodRespVO> list = new ArrayList<>();
        for (int i = 0; i < tripOrders.size(); i++) {
            TmsReceiptDO receipt = receiptMap.get(tripOrders.get(i).getTripId());
            if (receipt != null) {
                appendPodList(list, receipt, i + 1);
            }
        }
        return list;
    }

    /**
     * 追加单个批次的回单附件
     *
     * @param list 回单附件列表
     * @param receipt 回单
     * @param batchIndex 批次序号
     */
    private void appendPodList(List<ShipperPortalPodRespVO> list, TmsReceiptDO receipt, int batchIndex) {
        // 1. 未核收、没有附件时，只返回状态
        boolean passed = TmsReceiptService.isPassed(receipt);
        if (!passed || CollUtil.isEmpty(receipt.getFileUrls())) {
            list.add(buildPod(receipt, batchIndex).setFileName("第 " + batchIndex + " 批签收回单").setDownloadable(false)
                    .setStatusName(passed ? "无电子回单" : "回单审核中"));
            return;
        }
        // 2. 已核收时，返回签收回单附件
        for (int i = 0; i < receipt.getFileUrls().size(); i++) {
            String fileType = FileUtil.extName(StrUtil.subBefore(receipt.getFileUrls().get(i), "?", false));
            list.add(buildPod(receipt, batchIndex).setPodId(receipt.getId() + "-" + i).setFileType(fileType)
                    .setFileName(StrUtil.format("第 {} 批签收回单{}.{}", batchIndex, i + 1, fileType))
                    .setDownloadable(true).setStatusName("可下载"));
        }
    }

    private ShipperPortalPodRespVO buildPod(TmsReceiptDO receipt, int batchIndex) {
        return new ShipperPortalPodRespVO().setBatchIndex(batchIndex).setSignTime(receipt.getSignTime())
                .setSignerName(receipt.getSignerName());
    }

    @Override
    public byte[] getPodContent(Long orderId, String podId, Long userId) {
        // 1. 校验订单属于当前货主
        shipperPortalOrderService.getOrder(orderId, userId);
        // 2. 校验附件属于该订单已核收的签收回单
        List<TmsReceiptDO> receipts = receiptService.getReceiptListByOrderIds(Collections.singleton(orderId));
        for (TmsReceiptDO receipt : receipts) {
            if (!TmsReceiptService.isPassed(receipt) || CollUtil.isEmpty(receipt.getFileUrls())) {
                continue;
            }
            for (int i = 0; i < receipt.getFileUrls().size(); i++) {
                if (ObjUtil.notEqual(receipt.getId() + "-" + i, podId)) {
                    continue;
                }
                // 3. 只读取文件服务登记过的附件，不访问任意地址
                String url = StrUtil.subBefore(receipt.getFileUrls().get(i), "?", false);
                byte[] content = fileApi.getFileContentByUrl(url, READ_MAX_BYTES);
                if (content == null) {
                    throw exception(PORTAL_FILE_NOT_EXISTS);
                }
                return content;
            }
        }
        throw exception(PORTAL_FILE_NOT_EXISTS);
    }

    // ==================== 异常进度 ====================

    @Override
    public List<ShipperPortalExceptionRespVO> getExceptionList(Long orderId, Long userId) {
        // 1. 查询自己订单的异常
        shipperPortalOrderService.getOrder(orderId, userId);
        List<TmsExceptionDO> exceptions = exceptionService.getExceptionListByOrderId(orderId);
        // 2. 只返回进度
        return convertList(exceptions, item -> {
            boolean pending = TmsExceptionStatusEnum.PENDING.getStatus().equals(item.getStatus());
            return new ShipperPortalExceptionRespVO().setExceptionNo(item.getNo()).setExceptionType(item.getType())
                    .setOccurTime(item.getOccurTime()).setPortalProgress(pending ? "处理中" : "已处理")
                    .setClosedTime(pending ? null : item.getAuditTime());
        });
    }

}
