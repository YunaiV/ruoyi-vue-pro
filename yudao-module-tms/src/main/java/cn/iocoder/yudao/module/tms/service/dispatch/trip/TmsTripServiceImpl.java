package cn.iocoder.yudao.module.tms.service.dispatch.trip;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.map.MapUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.collection.CollectionUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.common.util.object.ObjectUtils;
import cn.iocoder.yudao.module.tms.controller.admin.dispatch.trip.vo.TmsTripCancelReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.dispatch.trip.vo.TmsTripCreateReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.dispatch.trip.vo.TmsTripPageReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.dispatch.trip.vo.TmsTripReassignReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.dispatch.trip.vo.TmsTripUpdateLoadedReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.dispatch.trip.vo.TmsTripUpdateReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.dispatch.workbench.vo.TmsDispatchCheckRespVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.cert.vo.TmsCertDispatchCheckRespVO;
import cn.iocoder.yudao.module.tms.controller.admin.order.agreement.vo.TmsPriceCalculateReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.order.agreement.vo.TmsPriceCalculateRespVO;
import cn.iocoder.yudao.module.tms.controller.admin.transit.track.vo.TmsTrackTripPageReqVO;
import cn.iocoder.yudao.module.tms.dal.dataobject.dispatch.trip.TmsTripDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.dispatch.trip.TmsTripOrderDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.dispatch.trip.TmsTripStopDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.finance.fee.TmsFeeDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.md.driver.TmsDriverDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.md.vehicle.TmsVehicleDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.order.TmsOrderDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.transit.exception.TmsExceptionDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.transit.receipt.TmsReceiptDO;
import cn.iocoder.yudao.module.tms.dal.mysql.dispatch.trip.TmsTripMapper;
import cn.iocoder.yudao.module.tms.dal.mysql.dispatch.trip.TmsTripOrderMapper;
import cn.iocoder.yudao.module.tms.dal.mysql.dispatch.trip.TmsTripStopMapper;
import cn.iocoder.yudao.module.tms.dal.redis.no.TmsNoRedisDAO;
import cn.iocoder.yudao.module.tms.enums.dispatch.TmsTripStatusEnum;
import cn.iocoder.yudao.module.tms.enums.dispatch.TmsTripStopStatusEnum;
import cn.iocoder.yudao.module.tms.enums.dispatch.TmsTripStopTypeEnum;
import cn.iocoder.yudao.module.tms.enums.finance.TmsFeeSourceTypeEnum;
import cn.iocoder.yudao.module.tms.enums.finance.TmsFeeTypeEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsPartyTypeEnum;
import cn.iocoder.yudao.module.tms.enums.order.TmsMeasureTypeEnum;
import cn.iocoder.yudao.module.tms.enums.order.TmsOrderStatusEnum;
import cn.iocoder.yudao.module.tms.enums.order.TmsTransportModeEnum;
import cn.iocoder.yudao.module.tms.enums.transit.TmsExceptionStatusEnum;
import cn.iocoder.yudao.module.tms.service.dispatch.trip.bo.TmsTripPlanRespBO;
import cn.iocoder.yudao.module.tms.service.finance.fee.TmsFeeService;
import cn.iocoder.yudao.module.tms.service.md.cert.TmsCertService;
import cn.iocoder.yudao.module.tms.service.md.driver.TmsDriverService;
import cn.iocoder.yudao.module.tms.service.md.vehicle.TmsVehicleService;
import cn.iocoder.yudao.module.tms.service.order.TmsOrderService;
import cn.iocoder.yudao.module.tms.service.order.agreement.TmsPriceAgreementService;
import cn.iocoder.yudao.module.tms.service.transit.exception.TmsExceptionService;
import cn.iocoder.yudao.module.tms.service.transit.receipt.TmsReceiptService;
import com.google.common.annotations.VisibleForTesting;
import com.mzt.logapi.context.LogRecordContext;
import com.mzt.logapi.starter.annotation.LogRecord;
import jakarta.annotation.Resource;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.anyMatch;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertLinkedSet;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.findFirst;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.sumBigDecimal;
import static cn.iocoder.yudao.module.tms.enums.ErrorCodeConstants.*;
import static cn.iocoder.yudao.module.tms.enums.LogRecordConstants.*;

/**
 * TMS 派车单 Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Validated
public class TmsTripServiceImpl implements TmsTripService {

    /**
     * 按单号模糊匹配派车单的最大条数，避免编号集合过大
     */
    private static final int NO_LIKE_MAX_COUNT = 1000;

    @Resource
    private TmsTripMapper tripMapper;
    @Resource
    private TmsTripStopMapper tripStopMapper;
    @Resource
    private TmsTripOrderMapper tripOrderMapper;

    @Resource
    private TmsNoRedisDAO noRedisDAO;

    @Resource
    private TmsOrderService orderService;
    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private TmsPriceAgreementService priceAgreementService;
    @Resource
    private TmsVehicleService vehicleService;
    @Resource
    private TmsDriverService driverService;
    @Resource
    private TmsCertService certService;
    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private TmsReceiptService receiptService;
    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private TmsExceptionService exceptionService;
    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private TmsFeeService feeService;

    // ==================== 经停站 ====================

    @Override
    public List<TmsTripCreateReqVO.Stop> generateTripStops(Collection<Long> orderIds) {
        List<TmsOrderDO> orders = orderService.getOrderList(orderIds);
        if (orders.size() != new HashSet<>(orderIds).size()) {
            throw exception(ORDER_NOT_EXISTS);
        }
        return buildTripStops(orders);
    }

    private List<TmsTripCreateReqVO.Stop> buildTripStops(Collection<TmsOrderDO> orders) {
        List<TmsTripCreateReqVO.Stop> stops = new ArrayList<>();
        // 1. 装货站，按要求提货时间升序
        Map<String, TmsTripCreateReqVO.Stop> loadStopMap = new LinkedHashMap<>();
        orders.stream().sorted(buildTimeComparator(TmsOrderDO::getRequirePickupTime)).forEach(order ->
                mergeStop(loadStopMap, new TmsTripCreateReqVO.Stop().setType(TmsTripStopTypeEnum.LOAD.getType())
                        .setAreaId(order.getSenderAreaId()).setAddress(order.getSenderAddress())
                        .setContactName(StrUtil.emptyToDefault(order.getSenderContact(), order.getSenderName()))
                        .setContactMobile(order.getSenderMobile()).setPlanArriveTime(order.getRequirePickupTime()),
                        order.getId()));
        stops.addAll(loadStopMap.values());
        // 2. 卸货站，按要求送达时间升序
        Map<String, TmsTripCreateReqVO.Stop> unloadStopMap = new LinkedHashMap<>();
        orders.stream().sorted(buildTimeComparator(TmsOrderDO::getRequireDeliveryTime)).forEach(order ->
                mergeStop(unloadStopMap, new TmsTripCreateReqVO.Stop().setType(TmsTripStopTypeEnum.UNLOAD.getType())
                        .setAreaId(order.getReceiverAreaId()).setAddress(order.getReceiverAddress())
                        .setContactName(StrUtil.emptyToDefault(order.getReceiverContact(), order.getReceiverName()))
                        .setContactMobile(order.getReceiverMobile())
                        .setPlanArriveTime(order.getRequireDeliveryTime()), order.getId()));
        stops.addAll(unloadStopMap.values());
        // 3. 联系人、电话按经停站的长度截断
        // TODO DONE @AI：最大值 64，,20，,255 这种应该在 DO 里噢。agents md 加下，其它也看看呢。；已改为引用 TmsTripStopDO 的长度常量，在途节点地址、费用往来方名称的截断长度也归口到对应 DO，AGENTS.md 方案 B 第 9 条已约束
        stops.forEach(stop -> stop
                .setContactName(StrUtil.sub(stop.getContactName(), 0, TmsTripStopDO.CONTACT_NAME_MAX_LENGTH))
                .setContactMobile(StrUtil.sub(stop.getContactMobile(), 0, TmsTripStopDO.CONTACT_MOBILE_MAX_LENGTH))
                .setAddress(StrUtil.sub(stop.getAddress(), 0, TmsTripStopDO.ADDRESS_MAX_LENGTH)));
        return stops;
    }

    private Comparator<TmsOrderDO> buildTimeComparator(Function<TmsOrderDO, LocalDateTime> timeFunc) {
        return Comparator.comparing(timeFunc, Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(TmsOrderDO::getId);
    }

    private void mergeStop(Map<String, TmsTripCreateReqVO.Stop> stopMap, TmsTripCreateReqVO.Stop stop, Long orderId) {
        String key = stop.getAreaId() + "_" + stop.getAddress();
        stopMap.computeIfAbsent(key, k -> stop.setOrderIds(new ArrayList<>())).getOrderIds().add(orderId);
    }

    // ==================== 创建 ====================

    @Override
    public TmsDispatchCheckRespVO checkTrip(TmsTripCreateReqVO reqVO) {
        // 1. 查询订单
        Map<Long, TmsOrderDO> orderMap = orderService.getOrderMap(
                convertSet(reqVO.getOrders(), TmsTripCreateReqVO.Order::getOrderId));
        // 2. 校验
        TmsTripPlanRespBO plan = buildTripPlan(reqVO, orderMap, null, Collections.emptyMap());
        return new TmsDispatchCheckRespVO().setErrors(plan.getErrors()).setWarnings(plan.getWarnings());
    }

    @Override
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public Long createTrip(TmsTripCreateReqVO createReqVO) {
        // 1.1 锁定订单
        List<TmsOrderDO> orders = orderService.lockOrderList(
                convertSet(createReqVO.getOrders(), TmsTripCreateReqVO.Order::getOrderId));
        Map<Long, TmsOrderDO> orderMap = convertMap(orders, TmsOrderDO::getId);
        // 1.2 校验派车方案
        TmsTripPlanRespBO plan = buildTripPlan(createReqVO, orderMap, null, Collections.emptyMap());
        validateTripPlan(plan, createReqVO.getConfirmWarnings());
        // 1.3 校验应付协议，按计划发车日期判断有效期；金额在生成干线应付时，按实际方案重算校验
        if (createReqVO.getPriceAgreementId() != null) {
            priceAgreementService.validateTripAgreement(createReqVO.getPriceAgreementId(), createReqVO.getCarrierId(),
                    createReqVO.getPlanDepartTime().toLocalDate());
        }
        // 1.4 校验主车、挂车、司机存在
        TmsVehicleDO vehicle = vehicleService.validateVehicleExists(createReqVO.getVehicleId());
        TmsVehicleDO trailer = createReqVO.getTrailerId() != null
                ? vehicleService.validateVehicleExists(createReqVO.getTrailerId()) : null;
        TmsDriverDO driver = driverService.validateDriverExists(createReqVO.getDriverId());
        // 1.5 生成单号，并校验唯一
        String no = noRedisDAO.generate(TmsNoRedisDAO.TRIP_NO_PREFIX);
        validateTripNoUnique(null, no);

        // 2.1 插入派车单
        TmsTripDO trip = BeanUtils.toBean(createReqVO, TmsTripDO.class).setNo(no)
                .setStatus(TmsTripStatusEnum.PENDING_DEPART.getStatus());
        fillTripCapacity(trip, vehicle, trailer, driver);
        tripMapper.insert(trip);
        // 2.2 插入经停站
        Map<String, Long> stopIdMap = insertTripStops(trip.getId(), plan.getStops());
        // 2.3 插入配载订单
        plan.getTripOrders().forEach(tripOrder -> fillTripOrderStop(tripOrder.setTripId(trip.getId()), stopIdMap));
        tripOrderMapper.insertBatch(plan.getTripOrders());

        // 3.1 增加订单的已派量
        plan.getTripOrders().forEach(tripOrder -> orderService.updateOrderDispatchedMeasure(
                tripOrder.getOrderId(), tripOrder.getLoadedMeasure()));
        // 3.2 生成干线应付
        if (createReqVO.getPayableAmount() != null) {
            feeService.createTripFreightFee(trip, createReqVO.getPayableAmount());
        }
        // 3.3 更新订单状态
        orderService.refreshOrderStatus(orderMap.keySet());
        return trip.getId();
    }

    @VisibleForTesting
    void validateTripNoUnique(Long id, String no) {
        TmsTripDO trip = tripMapper.selectByNo(no);
        if (trip != null && ObjUtil.notEqual(trip.getId(), id)) {
            throw exception(TRIP_NO_DUPLICATE, no);
        }
    }

    private void fillTripCapacity(TmsTripDO trip, TmsVehicleDO vehicle, TmsVehicleDO trailer, TmsDriverDO driver) {
        trip.setVehicleNo(vehicle.getPlateNo()).setTrailerNo(trailer != null ? trailer.getPlateNo() : null)
                .setDriverName(driver.getName()).setDriverMobile(driver.getMobile());
    }

    /**
     * 插入经停站
     *
     * @param tripId 派车单编号
     * @param stops 经停站列表
     * @return 经停站编号 Map，key 为“类型_订单编号”
     */
    private Map<String, Long> insertTripStops(Long tripId, List<TmsTripCreateReqVO.Stop> stops) {
        Map<String, Long> stopIdMap = new HashMap<>();
        for (int i = 0; i < stops.size(); i++) {
            TmsTripCreateReqVO.Stop stop = stops.get(i);
            TmsTripStopDO tripStop = BeanUtils.toBean(stop, TmsTripStopDO.class).setTripId(tripId).setSort(i + 1)
                    .setStatus(TmsTripStopStatusEnum.PENDING.getStatus());
            tripStopMapper.insert(tripStop);
            stop.getOrderIds().forEach(orderId -> stopIdMap.put(stop.getType() + "_" + orderId, tripStop.getId()));
        }
        return stopIdMap;
    }

    private void fillTripOrderStop(TmsTripOrderDO tripOrder, Map<String, Long> stopIdMap) {
        tripOrder.setLoadStopId(stopIdMap.get(TmsTripStopTypeEnum.LOAD.getType() + "_" + tripOrder.getOrderId()))
                .setUnloadStopId(stopIdMap.get(TmsTripStopTypeEnum.UNLOAD.getType() + "_" + tripOrder.getOrderId()));
    }

    // ==================== 校验 ====================

    /**
     * 构建派车方案，包含归一化的配载、经停站，以及校验结果
     *
     * @param reqVO 派车信息
     * @param orderMap 订单 Map
     * @param tripId 派车单编号，创建时为空
     * @param oldMeasureMap 编辑前本车的实装量，key 为订单编号
     * @return 派车方案
     */
    private TmsTripPlanRespBO buildTripPlan(TmsTripCreateReqVO reqVO, Map<Long, TmsOrderDO> orderMap, Long tripId,
                                        Map<Long, BigDecimal> oldMeasureMap) {
        TmsTripPlanRespBO plan = new TmsTripPlanRespBO().setTripOrders(new ArrayList<>())
                .setErrors(new ArrayList<>()).setWarnings(new ArrayList<>());
        // 1. 校验订单
        for (TmsTripCreateReqVO.Order item : reqVO.getOrders()) {
            TmsOrderDO order = orderMap.get(item.getOrderId());
            if (order == null) {
                throw exception(ORDER_NOT_EXISTS);
            }
            if (TmsTransportModeEnum.BULK.getMode().equals(order.getTransportMode())
                    && order.getReceivableAmount() <= 0) {
                plan.getErrors().add(StrUtil.format("大宗订单【{}】请先填写应收报价，再派车", order.getNo()));
            }
            BigDecimal oldMeasure = oldMeasureMap.get(order.getId());
            if (oldMeasure == null && ObjectUtils.notEqualsAny(order.getStatus(),
                    TmsOrderStatusEnum.PENDING_DISPATCH.getStatus(), TmsOrderStatusEnum.PART_DISPATCHED.getStatus())) {
                throw exception(TRIP_ORDER_NOT_DISPATCHABLE, order.getNo());
            }
            BigDecimal remaining = getRemainingMeasure(order)
                    .add(ObjUtil.defaultIfNull(oldMeasure, BigDecimal.ZERO));
            if (item.getLoadedMeasure().compareTo(remaining) > 0) {
                plan.getErrors().add(StrUtil.format("订单【{}】的实装量 {} 超过剩余可派量 {}", order.getNo(),
                        item.getLoadedMeasure().toPlainString(), remaining.toPlainString()));
            }
            plan.getTripOrders().add(buildTripOrder(order, BeanUtils.toBean(item, TmsTripOrderDO.class)));
        }
        // 2. 校验经停站
        plan.setStops(CollUtil.isEmpty(reqVO.getStops()) ? buildTripStops(orderMap.values()) : reqVO.getStops());
        validateTripStops(plan, orderMap);
        // 3. 校验运力
        checkTripCapacity(plan, reqVO, tripId);
        TmsVehicleDO loadVehicle = vehicleService.getVehicle(ObjUtil.defaultIfNull(reqVO.getTrailerId(),
                reqVO.getVehicleId()));
        checkTripLoad(plan, loadVehicle);
        return plan;
    }

    private BigDecimal getRemainingMeasure(TmsOrderDO order) {
        return order.getPlannedMeasure().subtract(order.getDispatchedMeasure());
    }

    /**
     * 归一化配载：主计量对应的维度以实装主计量为准，其余维度未填写时按计划量的比例带出
     *
     * @param order 订单
     * @param tripOrder 配载
     * @return 配载
     */
    // TODO DONE @AI：3 这个是不是有哪里枚举下？应该是个比较全局的？类似这种，agents md 看看怎么处理；可以让 ai 先把结论写这里；再具体怎么弄噢。；结论：小数位数由计量维度决定，已在 TmsMeasureTypeEnum 增加 scale（重量 3、体积 3、件数 0），这里统一引用，AGENTS.md 方案 B 第 9 条已约束
    private TmsTripOrderDO buildTripOrder(TmsOrderDO order, TmsTripOrderDO tripOrder) {
        BigDecimal measure = tripOrder.getLoadedMeasure();
        // 1. 按计划量的比例，带出未填写的维度
        BigDecimal plannedMeasure;
        if (TmsMeasureTypeEnum.WEIGHT.getType().equals(order.getMeasureType())) {
            plannedMeasure = order.getPlannedWeight();
        } else if (TmsMeasureTypeEnum.VOLUME.getType().equals(order.getMeasureType())) {
            plannedMeasure = order.getPlannedVolume();
        } else {
            plannedMeasure = BigDecimal.valueOf(order.getPlannedCount());
        }
        if (tripOrder.getLoadedWeight() == null && order.getPlannedWeight().signum() > 0) {
            tripOrder.setLoadedWeight(order.getPlannedWeight().multiply(measure)
                    .divide(plannedMeasure, TmsMeasureTypeEnum.WEIGHT.getScale(), RoundingMode.HALF_UP));
        }
        if (tripOrder.getLoadedVolume() == null && order.getPlannedVolume().signum() > 0) {
            tripOrder.setLoadedVolume(order.getPlannedVolume().multiply(measure)
                    .divide(plannedMeasure, TmsMeasureTypeEnum.VOLUME.getScale(), RoundingMode.HALF_UP));
        }
        if (tripOrder.getLoadedCount() == null && order.getPlannedCount() > 0) {
            tripOrder.setLoadedCount(BigDecimal.valueOf(order.getPlannedCount()).multiply(measure)
                    .divide(plannedMeasure, TmsMeasureTypeEnum.COUNT.getScale(), RoundingMode.HALF_UP).intValue());
        }
        // 2. 主计量对应的维度，以实装主计量为准
        if (TmsMeasureTypeEnum.WEIGHT.getType().equals(order.getMeasureType())) {
            tripOrder.setLoadedWeight(measure);
        } else if (TmsMeasureTypeEnum.VOLUME.getType().equals(order.getMeasureType())) {
            tripOrder.setLoadedVolume(measure);
        } else {
            if (measure.stripTrailingZeros().scale() > TmsMeasureTypeEnum.COUNT.getScale()) {
                throw exception(ORDER_COUNT_MEASURE_INVALID);
            }
            tripOrder.setLoadedCount(measure.intValue());
        }
        return tripOrder;
    }

    @VisibleForTesting
    void validateTripStops(TmsTripPlanRespBO plan, Map<Long, TmsOrderDO> orderMap) {
        // 1. 汇总每个订单的装货站、卸货站位置
        Map<Long, List<Integer>> loadIndexMap = new HashMap<>();
        Map<Long, List<Integer>> unloadIndexMap = new HashMap<>();
        for (int i = 0; i < plan.getStops().size(); i++) {
            TmsTripCreateReqVO.Stop stop = plan.getStops().get(i);
            Map<Long, List<Integer>> indexMap = TmsTripStopTypeEnum.LOAD.getType().equals(stop.getType())
                    ? loadIndexMap : unloadIndexMap;
            for (Long orderId : stop.getOrderIds()) {
                if (plan.getTripOrders().stream().noneMatch(item -> item.getOrderId().equals(orderId))) {
                    throw exception(TRIP_ORDER_NOT_EXISTS);
                }
                indexMap.computeIfAbsent(orderId, key -> new ArrayList<>()).add(i);
            }
        }
        // 2. 每个订单恰好一个装货站、一个卸货站，并且先装后卸
        for (TmsTripOrderDO tripOrder : plan.getTripOrders()) {
            List<Integer> loadIndexes = loadIndexMap.get(tripOrder.getOrderId());
            List<Integer> unloadIndexes = unloadIndexMap.get(tripOrder.getOrderId());
            if (CollUtil.size(loadIndexes) != 1 || CollUtil.size(unloadIndexes) != 1
                    || loadIndexes.get(0) > unloadIndexes.get(0)) {
                throw exception(TRIP_STOP_INVALID, orderMap.get(tripOrder.getOrderId()).getNo());
            }
        }
    }

    /**
     * 检查运力能否派车：证照不合规时禁派，存在其它未完成的派车单时只提醒
     *
     * @param plan 派车方案，检查结果追加到禁派原因、提醒
     * @param reqVO 派车信息
     * @param tripId 派车单编号，创建时为空
     */
    // TODO DONE @AI：应该让 ai 定个规范，agents md；private 什么情况下不写注释，以及方法内注释应该怎么写（什么时候需要写）；规范见 AGENTS.md 方案 B 第 9 条：名称和参数已自解释的省略，封装非直观规则、边界或副作用的写简短 Javadoc，多步流程写步骤编号；本方法属于后者，已补 Javadoc
    private void checkTripCapacity(TmsTripPlanRespBO plan, TmsTripCreateReqVO reqVO, Long tripId) {
        // 1. 校验归属、启用状态、证照
        TmsCertDispatchCheckRespVO check = certService.checkCapacity(reqVO.getCarrierId(),
                reqVO.getVehicleId(), reqVO.getTrailerId(), reqVO.getDriverId(),
                reqVO.getPlanDepartTime().toLocalDate());
        plan.getErrors().addAll(check.getBlocks());
        plan.getWarnings().addAll(check.getWarns());
        // 2. 提醒车辆、司机存在其它未完成的派车单
        List<TmsTripDO> trips = new ArrayList<>();
        Set<Long> vehicleIds = CollUtil.newHashSet(reqVO.getVehicleId());
        CollectionUtils.addIfNotNull(vehicleIds, reqVO.getTrailerId());
        for (TmsTripStatusEnum status : Arrays.asList(TmsTripStatusEnum.PENDING_DEPART, TmsTripStatusEnum.RUNNING)) {
            List<TmsTripDO> vehicleTrips = tripMapper.selectListByVehicleIdsAndStatus(vehicleIds, status.getStatus());
            trips.addAll(vehicleTrips);
            List<TmsTripDO> driverTrips = tripMapper.selectListByDriverIdAndStatus(reqVO.getDriverId(),
                    status.getStatus());
            trips.addAll(driverTrips);
        }
        Set<String> tripNos = convertLinkedSet(trips, TmsTripDO::getNo,
                trip -> ObjUtil.notEqual(trip.getId(), tripId));
        if (CollUtil.isNotEmpty(tripNos)) {
            plan.getWarnings().add("车辆或司机存在其它未完成的派车单：" + String.join("、", tripNos));
        }
    }

    /**
     * 校验超载、超方；牵引车的装载能力取挂车
     *
     * @param plan 派车方案
     * @param vehicle 承载货物的车辆
     */
    private void checkTripLoad(TmsTripPlanRespBO plan, TmsVehicleDO vehicle) {
        if (vehicle == null) {
            return;
        }
        // 1. 校验载重，超载禁派；缺少数据时只提醒
        BigDecimal weight = sumBigDecimal(plan.getTripOrders(), TmsTripOrderDO::getLoadedWeight);
        if (anyMatch(plan.getTripOrders(), item -> item.getLoadedWeight() == null)
                || vehicle.getLoadWeight() == null) {
            plan.getWarnings().add("订单重量或车辆核载未录入，无法校验超载");
        }
        if (vehicle.getLoadWeight() != null && weight.compareTo(vehicle.getLoadWeight()) > 0) {
            plan.getErrors().add(StrUtil.format("车辆【{}】超载：实装 {} 吨，核载 {} 吨", vehicle.getPlateNo(),
                    weight.toPlainString(), vehicle.getLoadWeight().toPlainString()));
        }
        // 2. 校验容积，超方只提醒
        BigDecimal volume = sumBigDecimal(plan.getTripOrders(), TmsTripOrderDO::getLoadedVolume);
        if (vehicle.getLoadVolume() != null && volume.compareTo(vehicle.getLoadVolume()) > 0) {
            plan.getWarnings().add(StrUtil.format("车辆【{}】超过容积：实装 {} 方，核载 {} 方", vehicle.getPlateNo(),
                    volume.toPlainString(), vehicle.getLoadVolume().toPlainString()));
        }
    }

    @VisibleForTesting
    void validateTripPlan(TmsTripPlanRespBO plan, Boolean confirmWarnings) {
        if (CollUtil.isNotEmpty(plan.getErrors())) {
            throw exception(TRIP_CHECK_FAIL, String.join("；", plan.getErrors()));
        }
        if (CollUtil.isNotEmpty(plan.getWarnings()) && !Boolean.TRUE.equals(confirmWarnings)) {
            throw exception(TRIP_WARNING_NOT_CONFIRMED, String.join("；", plan.getWarnings()));
        }
    }

    // ==================== 编辑、改派、作废 ====================

    @Override
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    @LogRecord(type = TMS_TRIP_TYPE, subType = TMS_TRIP_UPDATE_SUB_TYPE, bizNo = "{{#updateReqVO.id}}",
            success = TMS_TRIP_UPDATE_SUCCESS)
    public void updateTrip(TmsTripUpdateReqVO updateReqVO) {
        // 1.1 锁定派车单
        TmsTripDO trip = lockTrip(updateReqVO.getId());
        // 1.2 校验派车单待发车
        validateTripStatus(trip, "编辑配载", TmsTripStatusEnum.PENDING_DEPART);
        // 1.3 锁定编辑前后的全部订单
        List<TmsTripOrderDO> oldTripOrders = tripOrderMapper.selectListByTripIds(Collections.singleton(trip.getId()));
        Map<Long, TmsTripOrderDO> oldTripOrderMap = convertMap(oldTripOrders, TmsTripOrderDO::getOrderId);
        Set<Long> orderIds = convertSet(updateReqVO.getOrders(), TmsTripCreateReqVO.Order::getOrderId);
        List<TmsOrderDO> orders = orderService.lockOrderList(
                CollUtil.unionDistinct(oldTripOrderMap.keySet(), orderIds));
        Map<Long, TmsOrderDO> orderMap = convertMap(orders, TmsOrderDO::getId);
        // 1.4 校验派车方案
        TmsTripCreateReqVO reqVO = BeanUtils.toBean(trip, TmsTripCreateReqVO.class)
                .setPlanDepartTime(updateReqVO.getPlanDepartTime()).setOrders(updateReqVO.getOrders())
                .setStops(updateReqVO.getStops());
        TmsTripPlanRespBO plan = buildTripPlan(reqVO, MapUtil.filter(orderMap, entry -> orderIds.contains(entry.getKey())),
                trip.getId(), convertMap(oldTripOrderMap.values(), TmsTripOrderDO::getOrderId,
                        TmsTripOrderDO::getLoadedMeasure));
        validateTripPlan(plan, updateReqVO.getConfirmWarnings());

        // 2.1 更新派车单
        TmsTripDO updateObj = new TmsTripDO().setPlanDepartTime(updateReqVO.getPlanDepartTime())
                .setRemark(StrUtil.nullToEmpty(updateReqVO.getRemark()));
        updateTripByIdAndStatus(trip.getId(), trip.getStatus(), updateObj, "编辑配载");
        // 2.2 更新经停站
        tripStopMapper.deleteListByTripId(trip.getId());
        Map<String, Long> stopIdMap = insertTripStops(trip.getId(), plan.getStops());
        // 2.3 更新配载
        updateTripOrders(trip.getId(), plan.getTripOrders(), oldTripOrderMap, stopIdMap);

        // 3. 更新订单状态
        orderService.refreshOrderStatus(orderMap.keySet());

        // 4. 记录操作日志上下文
        LogRecordContext.putVariable("trip", trip);
    }

    /**
     * 更新配载：保留的订单更新原记录，避免编号变化
     *
     * @param tripId 派车单编号
     * @param tripOrders 新配载
     * @param oldTripOrderMap 旧配载 Map
     * @param stopIdMap 经停站编号 Map
     */
    private void updateTripOrders(Long tripId, List<TmsTripOrderDO> tripOrders,
                                  Map<Long, TmsTripOrderDO> oldTripOrderMap, Map<String, Long> stopIdMap) {
        // 1. 新增、更新
        Set<Long> orderIds = convertSet(tripOrders, TmsTripOrderDO::getOrderId);
        for (TmsTripOrderDO tripOrder : tripOrders) {
            TmsTripOrderDO oldTripOrder = oldTripOrderMap.get(tripOrder.getOrderId());
            fillTripOrderStop(tripOrder.setTripId(tripId), stopIdMap);
            if (oldTripOrder == null) {
                orderService.updateOrderDispatchedMeasure(tripOrder.getOrderId(), tripOrder.getLoadedMeasure());
                tripOrderMapper.insert(tripOrder);
            } else {
                updateDispatchedMeasureByDelta(tripOrder.getOrderId(), oldTripOrder.getLoadedMeasure(),
                        tripOrder.getLoadedMeasure());
                tripOrder.setId(oldTripOrder.getId());
                tripOrderMapper.updateById(tripOrder);
            }
        }
        // 2. 删除移出的订单
        oldTripOrderMap.values().stream().filter(item -> !orderIds.contains(item.getOrderId())).forEach(item -> {
            orderService.updateOrderDispatchedMeasure(item.getOrderId(), item.getLoadedMeasure().negate());
            tripOrderMapper.deleteById(item.getId());
        });
    }

    private void updateDispatchedMeasureByDelta(Long orderId, BigDecimal oldMeasure, BigDecimal newMeasure) {
        BigDecimal delta = newMeasure.subtract(oldMeasure);
        if (delta.signum() != 0) {
            orderService.updateOrderDispatchedMeasure(orderId, delta);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    @LogRecord(type = TMS_TRIP_TYPE, subType = TMS_TRIP_REASSIGN_SUB_TYPE, bizNo = "{{#reqVO.id}}",
            success = TMS_TRIP_REASSIGN_SUCCESS)
    public void reassignTrip(TmsTripReassignReqVO reqVO) {
        // 1.1 锁定派车单
        TmsTripDO trip = lockTrip(reqVO.getId());
        // 1.2 校验派车单待发车、运输中
        validateTripStatus(trip, "改派", TmsTripStatusEnum.PENDING_DEPART, TmsTripStatusEnum.RUNNING);
        // 1.3 存在应付费用时，不能更换承运商
        boolean carrierChanged = ObjUtil.notEqual(trip.getCarrierId(), reqVO.getCarrierId());
        if (carrierChanged && CollUtil.isNotEmpty(feeService.getPayableFeeListByTripId(trip.getId()))) {
            throw exception(TRIP_REASSIGN_CARRIER_FORBIDDEN);
        }
        // 1.4 校验新运力；运输中改派时，按当天校验证照
        TmsTripDO updateObj = new TmsTripDO().setId(trip.getId()).setCarrierId(reqVO.getCarrierId())
                .setVehicleId(reqVO.getVehicleId()).setTrailerId(reqVO.getTrailerId())
                .setDriverId(reqVO.getDriverId())
                .setPriceAgreementId(carrierChanged ? null : trip.getPriceAgreementId());
        validateReassignCapacity(trip, updateObj, reqVO.getConfirmWarnings());
        // 1.5 校验主车、挂车、司机存在
        TmsVehicleDO vehicle = vehicleService.validateVehicleExists(reqVO.getVehicleId());
        TmsVehicleDO trailer = reqVO.getTrailerId() != null
                ? vehicleService.validateVehicleExists(reqVO.getTrailerId()) : null;
        TmsDriverDO driver = driverService.validateDriverExists(reqVO.getDriverId());

        // 2.1 更新派车单
        fillTripCapacity(updateObj, vehicle, trailer, driver);
        int updateCount = tripMapper.updateCapacityByIdAndStatus(trip.getId(), trip.getStatus(), updateObj);
        if (updateCount == 0) {
            throw exception(TRIP_STATUS_NOT_ALLOW, TmsTripStatusEnum.getName(trip.getStatus()), "改派");
        }
        // 2.2 自营车次的干线运费随司机改派，已入账时整笔回滚；异常扣款仍归原责任方
        if (trip.getCarrierId() == null && !carrierChanged && ObjUtil.notEqual(trip.getDriverId(), reqVO.getDriverId())) {
            List<TmsFeeDO> payableFees = feeService.getPayableFeeListByTripId(trip.getId());
            for (TmsFeeDO fee : payableFees) {
                if (TmsFeeSourceTypeEnum.TRIP.getType().equals(fee.getSourceType())
                        && TmsFeeTypeEnum.FREIGHT.getType().equals(fee.getFeeType())
                        && TmsPartyTypeEnum.DRIVER.getType().equals(fee.getPartyType())
                        && trip.getDriverId().equals(fee.getPartyId())) {
                    TmsFeeDO feeUpdateObj = new TmsFeeDO().setId(fee.getId()).setPartyId(reqVO.getDriverId())
                            .setPartyName(updateObj.getDriverName());
                    feeService.updateUnbilledFee(feeUpdateObj);
                }
            }
        }

        // 3. 记录操作日志上下文
        LogRecordContext.putVariable("trip", trip);
        LogRecordContext.putVariable("newVehicleNo", updateObj.getVehicleNo());
        LogRecordContext.putVariable("newDriverName", updateObj.getDriverName());
    }

    @VisibleForTesting
    void validateReassignCapacity(TmsTripDO trip, TmsTripDO newTrip, Boolean confirmWarnings) {
        boolean running = TmsTripStatusEnum.RUNNING.getStatus().equals(trip.getStatus());
        // 1. 校验证照、超载
        List<TmsTripOrderDO> tripOrders = tripOrderMapper.selectListByTripIds(Collections.singleton(trip.getId()));
        TmsTripPlanRespBO plan = new TmsTripPlanRespBO().setTripOrders(tripOrders)
                .setErrors(new ArrayList<>()).setWarnings(new ArrayList<>());
        TmsTripCreateReqVO checkReqVO = new TmsTripCreateReqVO().setCarrierId(newTrip.getCarrierId())
                .setVehicleId(newTrip.getVehicleId()).setTrailerId(newTrip.getTrailerId())
                .setDriverId(newTrip.getDriverId())
                .setPlanDepartTime(running ? LocalDateTime.now() : trip.getPlanDepartTime());
        checkTripCapacity(plan, checkReqVO, trip.getId());
        TmsVehicleDO loadVehicle = vehicleService.getVehicle(ObjUtil.defaultIfNull(newTrip.getTrailerId(),
                newTrip.getVehicleId()));
        checkTripLoad(plan, loadVehicle);
        validateTripPlan(plan, confirmWarnings);
        // 2. 运输中改派时，新运力不能有其它运输中的派车单
        if (running) {
            validateTripCapacityNotRunning(newTrip);
        }
    }

    @Override
    public void validateTripCapacityNotRunning(TmsTripDO trip) {
        // 1. 校验车辆、挂车没有其它运输中的派车单
        Set<Long> vehicleIds = CollUtil.newHashSet(trip.getVehicleId());
        CollectionUtils.addIfNotNull(vehicleIds, trip.getTrailerId());
        List<TmsTripDO> vehicleTrips = getRunningTripListByVehicleIds(vehicleIds);
        TmsTripDO vehicleTrip = findFirst(vehicleTrips, item -> ObjUtil.notEqual(item.getId(), trip.getId()));
        if (vehicleTrip != null) {
            throw exception(TRIP_RUNNING_CONFLICT, "车辆", vehicleTrip.getNo());
        }
        // 2. 校验司机没有其它运输中的派车单
        List<TmsTripDO> driverTrips = getRunningTripListByDriverId(trip.getDriverId());
        TmsTripDO driverTrip = findFirst(driverTrips, item -> ObjUtil.notEqual(item.getId(), trip.getId()));
        if (driverTrip != null) {
            throw exception(TRIP_RUNNING_CONFLICT, "司机", driverTrip.getNo());
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    @LogRecord(type = TMS_TRIP_TYPE, subType = TMS_TRIP_UPDATE_LOADED_SUB_TYPE, bizNo = "{{#reqVO.id}}",
            success = TMS_TRIP_UPDATE_LOADED_SUCCESS)
    public void updateTripLoaded(TmsTripUpdateLoadedReqVO reqVO) {
        // 1.1 锁定派车单
        TmsTripDO trip = lockTrip(reqVO.getId());
        // 1.2 校验派车单运输中、已完成
        validateTripStatus(trip, "修正实装量", TmsTripStatusEnum.RUNNING, TmsTripStatusEnum.FINISHED);
        // 1.3 锁定订单
        Set<Long> orderIds = convertSet(reqVO.getOrders(), TmsTripUpdateLoadedReqVO.Order::getOrderId);
        List<TmsOrderDO> orders = orderService.lockOrderList(orderIds);
        Map<Long, TmsOrderDO> orderMap = convertMap(orders, TmsOrderDO::getId);
        // 1.4 校验回单未核收
        List<TmsReceiptDO> receipts = receiptService.getReceiptListByTripId(trip.getId());
        TmsReceiptDO auditedReceipt = findFirst(receipts,
                receipt -> orderIds.contains(receipt.getOrderId()) && TmsReceiptService.isPassed(receipt));
        if (auditedReceipt != null) {
            throw exception(TRIP_UPDATE_LOADED_AUDITED, orderMap.get(auditedReceipt.getOrderId()).getNo());
        }

        // 2. 更新实装量，并同步订单的已派量
        List<String> diffs = new ArrayList<>();
        for (TmsTripUpdateLoadedReqVO.Order item : reqVO.getOrders()) {
            TmsTripOrderDO oldTripOrder = validateTripOrderExists(trip.getId(), item.getOrderId());
            TmsOrderDO order = orderMap.get(item.getOrderId());
            updateTripOrderLoaded(order, oldTripOrder, BeanUtils.toBean(item, TmsTripOrderDO.class));
            diffs.add(StrUtil.format("订单【{}】{} → {}", order.getNo(),
                    oldTripOrder.getLoadedMeasure().toPlainString(), item.getLoadedMeasure().toPlainString()));
        }

        // 3. 更新订单状态
        orderService.refreshOrderStatus(orderIds);

        // 4. 记录操作日志上下文
        LogRecordContext.putVariable("trip", trip);
        LogRecordContext.putVariable("loadedDiff", String.join("，", diffs));
    }

    @Override
    public void updateTripOrderLoaded(TmsOrderDO order, TmsTripOrderDO oldTripOrder, TmsTripOrderDO loadedTripOrder) {
        TmsTripOrderDO tripOrder = buildTripOrder(order, loadedTripOrder);
        updateDispatchedMeasureByDelta(order.getId(), oldTripOrder.getLoadedMeasure(), tripOrder.getLoadedMeasure());
        TmsTripOrderDO updateObj = new TmsTripOrderDO().setId(oldTripOrder.getId())
                .setLoadedMeasure(tripOrder.getLoadedMeasure()).setLoadedWeight(tripOrder.getLoadedWeight())
                .setLoadedVolume(tripOrder.getLoadedVolume()).setLoadedCount(tripOrder.getLoadedCount());
        tripOrderMapper.updateById(updateObj);
    }

    @Override
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    @LogRecord(type = TMS_TRIP_TYPE, subType = TMS_TRIP_CANCEL_SUB_TYPE, bizNo = "{{#reqVO.id}}",
            success = TMS_TRIP_CANCEL_SUCCESS)
    public void cancelTrip(TmsTripCancelReqVO reqVO) {
        // 1.1 锁定派车单
        TmsTripDO trip = lockTrip(reqVO.getId());
        // 1.2 校验派车单待发车、运输中
        validateTripStatus(trip, "作废", TmsTripStatusEnum.PENDING_DEPART, TmsTripStatusEnum.RUNNING);
        // 1.3 校验没有装货完成的站点
        List<TmsTripStopDO> stops = getTripStopListByTripIds(Collections.singleton(trip.getId()));
        if (anyMatch(stops,
                stop -> TmsTripStopTypeEnum.LOAD.getType().equals(stop.getType())
                        && TmsTripStopStatusEnum.FINISHED.getStatus().equals(stop.getStatus()))) {
            throw exception(TRIP_CANCEL_FAIL_LOADED);
        }
        // 1.4 校验没有待处理的异常
        List<TmsExceptionDO> exceptions = exceptionService.getExceptionListByTripId(trip.getId());
        if (anyMatch(exceptions,
                item -> TmsExceptionStatusEnum.PENDING.getStatus().equals(item.getStatus()))) {
            throw exception(TRIP_CANCEL_FAIL_EXCEPTION);
        }
        // 1.5 锁定订单
        List<TmsTripOrderDO> tripOrders = tripOrderMapper.selectListByTripIds(Collections.singleton(trip.getId()));
        Set<Long> orderIds = convertSet(tripOrders, TmsTripOrderDO::getOrderId);
        orderService.lockOrderList(orderIds);

        // 2.1 删除未入账的应付，已入账时报错
        feeService.deleteFeeListByTripId(trip.getId());
        // 2.2 更新派车单
        TmsTripDO updateObj = new TmsTripDO().setStatus(TmsTripStatusEnum.CANCELED.getStatus())
                .setCancelTime(LocalDateTime.now()).setCancelReason(reqVO.getReason());
        updateTripByIdAndStatus(trip.getId(), trip.getStatus(), updateObj, "作废");
        // 2.3 释放订单的已派量
        tripOrders.forEach(tripOrder -> orderService.updateOrderDispatchedMeasure(tripOrder.getOrderId(),
                tripOrder.getLoadedMeasure().negate()));

        // 3. 更新订单状态
        orderService.refreshOrderStatus(orderIds);

        // 4. 记录操作日志上下文
        LogRecordContext.putVariable("trip", trip);
    }

    @VisibleForTesting
    void validateTripStatus(TmsTripDO trip, String action, TmsTripStatusEnum... statuses) {
        if (Arrays.stream(statuses).noneMatch(status -> status.getStatus().equals(trip.getStatus()))) {
            throw exception(TRIP_STATUS_NOT_ALLOW, TmsTripStatusEnum.getName(trip.getStatus()), action);
        }
    }

    /**
     * 按原状态更新派车单，防止并发流转
     *
     * @param id 编号
     * @param status 原状态
     * @param updateObj 更新内容
     * @param action 操作名称，用于提示
     */
    private void updateTripByIdAndStatus(Long id, Integer status, TmsTripDO updateObj, String action) {
        int updateCount = tripMapper.updateByIdAndStatus(id, status, updateObj);
        if (updateCount == 0) {
            TmsTripDO trip = validateTripExists(id);
            throw exception(TRIP_STATUS_NOT_ALLOW, TmsTripStatusEnum.getName(trip.getStatus()), action);
        }
    }

    // ==================== 执行 ====================

    @Override
    public void updateTripDeparted(Long id, LocalDateTime departTime) {
        TmsTripDO updateObj = new TmsTripDO().setStatus(TmsTripStatusEnum.RUNNING.getStatus())
                .setDepartTime(departTime);
        updateTripByIdAndStatus(id, TmsTripStatusEnum.PENDING_DEPART.getStatus(), updateObj, "发车");
    }

    @Override
    public void updateTripFinished(Long id, LocalDateTime finishTime) {
        TmsTripDO updateObj = new TmsTripDO().setStatus(TmsTripStatusEnum.FINISHED.getStatus())
                .setFinishTime(finishTime);
        updateTripByIdAndStatus(id, TmsTripStatusEnum.RUNNING.getStatus(), updateObj, "完成");
    }

    @Override
    public void updateTripPriceAgreementId(Long id, Long priceAgreementId) {
        TmsTripDO updateObj = new TmsTripDO().setId(id).setPriceAgreementId(priceAgreementId);
        tripMapper.updateById(updateObj);
    }

    @Override
    public int updateTripStopByIdAndStatus(Long id, Integer status, TmsTripStopDO updateObj) {
        return tripStopMapper.updateByIdAndStatus(id, status, updateObj);
    }

    @Override
    public void updateTripOrderUnloadedMeasure(Long id, BigDecimal unloadedMeasure) {
        TmsTripOrderDO updateObj = new TmsTripOrderDO().setId(id).setUnloadedMeasure(unloadedMeasure);
        tripOrderMapper.updateById(updateObj);
    }

    // ==================== 查询 ====================

    @Override
    public TmsTripDO lockTrip(Long id) {
        TmsTripDO trip = tripMapper.selectByIdForUpdate(id);
        if (trip == null) {
            throw exception(TRIP_NOT_EXISTS);
        }
        return trip;
    }

    @Override
    public TmsTripDO validateTripExists(Long id) {
        TmsTripDO trip = tripMapper.selectById(id);
        if (trip == null) {
            throw exception(TRIP_NOT_EXISTS);
        }
        return trip;
    }

    @Override
    public TmsTripDO getTrip(Long id) {
        return tripMapper.selectById(id);
    }

    @Override
    public PageResult<TmsTripDO> getTripPage(TmsTripPageReqVO pageReqVO) {
        return tripMapper.selectPage(pageReqVO);
    }

    @Override
    public PageResult<TmsTripDO> getTripPageByDriverId(PageParam pageParam, Long driverId,
                                                       Collection<Integer> statuses) {
        return tripMapper.selectPageByDriver(pageParam, driverId, statuses);
    }

    @Override
    public PageResult<TmsTripDO> getTrackTripPage(TmsTrackTripPageReqVO pageReqVO, LocalDateTime delayedTime) {
        // 关键字支持派车单号、订单号；按订单号匹配时，先查询配载的派车单
        Set<Long> keywordOrderIds = orderService.getOrderIdsByNo(pageReqVO.getKeyword());
        List<TmsTripOrderDO> keywordTripOrders = getTripOrderListByOrderIds(keywordOrderIds);
        Set<Long> keywordTripIds = convertSet(keywordTripOrders, TmsTripOrderDO::getTripId);
        return tripMapper.selectTrackPage(pageReqVO, keywordTripIds, delayedTime);
    }

    @Override
    public PageResult<TmsTripDO> getProfitTripPage(PageParam pageParam, String no, LocalDateTime startTime,
                                                   LocalDateTime endTime) {
        return tripMapper.selectProfitPage(pageParam, no, startTime, endTime);
    }

    @Override
    public List<TmsTripDO> getTripList(Collection<Long> ids) {
        if (CollUtil.isEmpty(ids)) {
            return Collections.emptyList();
        }
        return tripMapper.selectByIds(ids);
    }

    @Override
    public Set<Long> getTripIdsByNo(String no) {
        if (StrUtil.isEmpty(no)) {
            return null;
        }
        List<TmsTripDO> trips = tripMapper.selectListByNoLike(no, NO_LIKE_MAX_COUNT);
        return convertSet(trips, TmsTripDO::getId);
    }

    @Override
    public TmsTripStopDO validateTripStopExists(Long id) {
        TmsTripStopDO stop = tripStopMapper.selectById(id);
        if (stop == null) {
            throw exception(TRIP_STOP_NOT_EXISTS);
        }
        return stop;
    }

    @Override
    public List<TmsTripStopDO> getTripStopListByTripIds(Collection<Long> tripIds) {
        if (CollUtil.isEmpty(tripIds)) {
            return Collections.emptyList();
        }
        return tripStopMapper.selectListByTripIds(tripIds);
    }

    @Override
    public List<TmsTripOrderDO> getTripOrderListByTripIds(Collection<Long> tripIds) {
        if (CollUtil.isEmpty(tripIds)) {
            return Collections.emptyList();
        }
        return tripOrderMapper.selectListByTripIds(tripIds);
    }

    @Override
    public List<TmsTripOrderDO> getTripOrderListByOrderIds(Collection<Long> orderIds) {
        if (CollUtil.isEmpty(orderIds)) {
            return Collections.emptyList();
        }
        return tripOrderMapper.selectListByOrderIds(orderIds);
    }

    @Override
    public List<TmsTripOrderDO> getActiveTripOrderListByOrderIds(Collection<Long> orderIds) {
        if (CollUtil.isEmpty(orderIds)) {
            return Collections.emptyList();
        }
        return tripOrderMapper.selectActiveListByOrderIds(orderIds);
    }

    @Override
    public TmsTripOrderDO validateTripOrderExists(Long tripId, Long orderId) {
        TmsTripOrderDO tripOrder = tripOrderMapper.selectOne(TmsTripOrderDO::getTripId, tripId,
                TmsTripOrderDO::getOrderId, orderId);
        if (tripOrder == null) {
            throw exception(TRIP_ORDER_NOT_EXISTS);
        }
        return tripOrder;
    }

    @Override
    public Long getTripCountByPriceAgreementId(Long priceAgreementId) {
        return tripMapper.selectCount(TmsTripDO::getPriceAgreementId, priceAgreementId);
    }

    @Override
    public Long getTripCountByStatus(Integer status) {
        return tripMapper.selectCount(TmsTripDO::getStatus, status);
    }

    @Override
    public Long getTripCountByCarrierId(Long carrierId) {
        return tripMapper.selectCount(TmsTripDO::getCarrierId, carrierId);
    }

    @Override
    public Long getTripCountByVehicleId(Long vehicleId) {
        return tripMapper.selectCountByVehicleId(vehicleId);
    }

    @Override
    public Long getTripCountByDriverId(Long driverId) {
        return tripMapper.selectCount(TmsTripDO::getDriverId, driverId);
    }

    @Override
    public List<TmsTripDO> getRunningTripListByVehicleIds(Collection<Long> vehicleIds) {
        return tripMapper.selectListByVehicleIdsAndStatus(vehicleIds, TmsTripStatusEnum.RUNNING.getStatus());
    }

    @Override
    public List<TmsTripDO> getRunningTripListByDriverId(Long driverId) {
        return tripMapper.selectListByDriverIdAndStatus(driverId, TmsTripStatusEnum.RUNNING.getStatus());
    }

    @Override
    public List<TmsTripDO> getRecentTripListByDriverId(Long driverId, LocalDateTime finishTime) {
        return tripMapper.selectRecentListByDriverId(driverId, finishTime);
    }

    @Override
    public TmsPriceCalculateRespVO calculateTripPrice(TmsTripCreateReqVO reqVO) {
        if (reqVO.getCarrierId() == null) {
            throw exception(PRICE_AGREEMENT_SELF_OPERATED);
        }
        Map<Long, TmsOrderDO> orderMap = orderService.getOrderMap(
                convertSet(reqVO.getOrders(), TmsTripCreateReqVO.Order::getOrderId));
        TmsTripPlanRespBO plan = buildTripPlan(reqVO, orderMap, null, Collections.emptyMap());
        validateTripPlan(plan, true);
        TmsPriceCalculateReqVO calculateReqVO = priceAgreementService.buildTripCalculateReqVO(
                BeanUtils.toBean(reqVO, TmsTripDO.class), BeanUtils.toBean(plan.getStops(), TmsTripStopDO.class),
                plan.getTripOrders());
        return priceAgreementService.calculatePrice(calculateReqVO);
    }

}
