package cn.iocoder.yudao.module.tms.service.transit.execution;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.biz.system.dict.DictDataCommonApi;
import cn.iocoder.yudao.framework.common.biz.system.dict.dto.DictDataRespDTO;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.dict.core.DictFrameworkUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbAndRedisUnitTest;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.tms.controller.admin.dispatch.trip.vo.TmsTripCreateReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.dispatch.trip.vo.TmsTripDepartReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.dispatch.trip.vo.TmsTripStopArriveReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.dispatch.trip.vo.TmsTripStopFinishReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.cert.vo.TmsCertSaveReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.customer.vo.TmsCustomerSaveReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.driver.vo.TmsDriverSaveReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.vehicle.vo.TmsVehicleSaveReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.order.vo.TmsOrderSaveReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.transit.track.vo.TmsTrackEventCreateReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.transit.track.vo.TmsTrackEventSignReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.transit.track.vo.TmsTrackTripPageReqVO;
import cn.iocoder.yudao.module.tms.dal.dataobject.dispatch.trip.TmsTripDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.dispatch.trip.TmsTripOrderDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.dispatch.trip.TmsTripStopDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.transit.track.TmsTrackEventDO;
import cn.iocoder.yudao.module.tms.dal.mysql.transit.track.TmsTrackEventMapper;
import cn.iocoder.yudao.module.tms.dal.redis.no.TmsNoRedisDAO;
import cn.iocoder.yudao.module.tms.enums.dispatch.TmsTripStatusEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsCertOwnerTypeEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsCertTypeEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsOwnershipTypeEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsSettlementMethodEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsVehicleCategoryEnum;
import cn.iocoder.yudao.module.tms.enums.order.TmsMeasureTypeEnum;
import cn.iocoder.yudao.module.tms.enums.order.TmsOrderSourceTypeEnum;
import cn.iocoder.yudao.module.tms.enums.order.TmsOrderStatusEnum;
import cn.iocoder.yudao.module.tms.enums.order.TmsTransportModeEnum;
import cn.iocoder.yudao.module.tms.enums.transit.TmsExceptionReportSourceEnum;
import cn.iocoder.yudao.module.tms.enums.transit.TmsReceiptStatusEnum;
import cn.iocoder.yudao.module.tms.enums.transit.TmsTrackEventTypeEnum;
import cn.iocoder.yudao.module.tms.service.dispatch.trip.TmsTripServiceImpl;
import cn.iocoder.yudao.module.tms.service.finance.fee.TmsFeeServiceImpl;
import cn.iocoder.yudao.module.tms.service.finance.statement.TmsStatementServiceImpl;
import cn.iocoder.yudao.module.tms.service.md.carrier.TmsCarrierServiceImpl;
import cn.iocoder.yudao.module.tms.service.md.cert.TmsCertServiceImpl;
import cn.iocoder.yudao.module.tms.service.md.customer.TmsCustomerAddressService;
import cn.iocoder.yudao.module.tms.service.md.customer.TmsCustomerServiceImpl;
import cn.iocoder.yudao.module.tms.service.md.driver.TmsDriverServiceImpl;
import cn.iocoder.yudao.module.tms.service.md.partyuser.TmsPartyUserServiceImpl;
import cn.iocoder.yudao.module.tms.service.md.vehicle.TmsVehicleServiceImpl;
import cn.iocoder.yudao.module.tms.service.order.TmsOrderServiceImpl;
import cn.iocoder.yudao.module.tms.service.order.agreement.TmsPriceAgreementService;
import cn.iocoder.yudao.module.tms.service.transit.exception.TmsExceptionService;
import cn.iocoder.yudao.module.tms.service.transit.receipt.TmsReceiptServiceImpl;
import cn.iocoder.yudao.module.tms.service.transit.track.TmsTrackEventServiceImpl;
import jakarta.annotation.Resource;
import jakarta.validation.ConstraintViolationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.validation.ValidationAutoConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.tms.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * {@link TmsTransitExecutionServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import({TmsTransitExecutionServiceImpl.class, TmsCustomerServiceImpl.class, TmsPartyUserServiceImpl.class,
        TmsCarrierServiceImpl.class, TmsCertServiceImpl.class, TmsVehicleServiceImpl.class, TmsDriverServiceImpl.class,
        TmsOrderServiceImpl.class, TmsTripServiceImpl.class, TmsTrackEventServiceImpl.class, TmsReceiptServiceImpl.class,
        TmsFeeServiceImpl.class, TmsStatementServiceImpl.class, TmsNoRedisDAO.class,
        ValidationAutoConfiguration.class})
public class TmsTransitExecutionServiceImplTest extends BaseDbAndRedisUnitTest {

    /**
     * 操作人用户编号
     */
    private static final Long USER_ID = 1L;
    /**
     * 上海市宝山区
     */
    private static final Integer AREA_LOAD = 310113;
    /**
     * 江苏省昆山市
     */
    private static final Integer AREA_UNLOAD = 320583;
    /**
     * 手机号、车牌的递增序号，保证唯一
     */
    private static final AtomicInteger SEQUENCE = new AtomicInteger(1000);

    @Resource
    private TmsTransitExecutionServiceImpl transitExecutionService;
    @Resource
    private TmsCustomerServiceImpl customerService;
    @Resource
    private TmsCertServiceImpl certService;
    @Resource
    private TmsVehicleServiceImpl vehicleService;
    @Resource
    private TmsDriverServiceImpl driverService;
    @Resource
    private TmsOrderServiceImpl orderService;
    @Resource
    private TmsTripServiceImpl tripService;
    @Resource
    private TmsReceiptServiceImpl receiptService;
    @Resource
    private TmsTrackEventServiceImpl trackEventService;

    @Resource
    private TmsTrackEventMapper trackEventMapper;

    @MockitoBean
    private TmsCustomerAddressService customerAddressService;
    @MockitoBean
    private TmsExceptionService exceptionService;
    @MockitoBean
    private TmsPriceAgreementService priceAgreementService;
    @MockitoBean
    private AdminUserApi adminUserApi;

    @BeforeEach
    public void setUp() {
        // 校验字典值时不访问 system 模块；业务字典的取值都在 1~9 内
        DictDataCommonApi dictDataApi = mock(DictDataCommonApi.class);
        when(dictDataApi.getDictDataList(anyString())).thenAnswer(invocation -> convertList(
                Arrays.asList("1", "2", "3", "4", "5", "6", "7", "8", "9"), value -> new DictDataRespDTO()
                        .setDictType(invocation.getArgument(0)).setValue(value).setLabel(value)));
        DictFrameworkUtils.init(dictDataApi);
        DictFrameworkUtils.clearCache();
    }

    @Test
    public void testRunTrip_success() {
        // 准备参数
        Long orderId = createOrder("6.5");
        Long tripId = createTrip(null, createVehicle(null, "30"), createDriver(null, "王师傅"), 300000L, orderId);

        // 调用
        departTrip(tripId);
        assertEquals(TmsOrderStatusEnum.IN_TRANSIT.getStatus(), orderService.getOrder(orderId).getStatus());
        List<TmsTripStopDO> stops = getTripStops(tripId);
        arriveStop(stops.get(0).getId());
        finishStop(stops.get(0).getId());
        arriveStop(stops.get(1).getId());
        finishStop(stops.get(1).getId());
        // 断言：派车单完成、订单签收、建立待上传回单
        assertEquals(TmsTripStatusEnum.FINISHED.getStatus(), getTrip(tripId).getStatus());
        assertEquals(TmsOrderStatusEnum.SIGNED.getStatus(), orderService.getOrder(orderId).getStatus());
        assertEquals(TmsReceiptStatusEnum.PENDING_UPLOAD.getStatus(),
                receiptService.getReceipt(orderId, tripId).getStatus());
        // 断言：发车、到达、装货、到达、卸货、签收，共 6 个节点，操作来源均为调度
        List<TmsTrackEventDO> events = trackEventService.getTrackEventListByTripIds(Collections.singleton(tripId));
        assertEquals(6, events.size());
        assertTrue(events.stream().allMatch(event ->
                TmsExceptionReportSourceEnum.DISPATCHER.getSource().equals(event.getOperatorSource())));
    }

    @Test
    public void testDepartTrip_repeat() {
        // 准备参数
        Long tripId = createTrip(null, createVehicle(null, "30"), createDriver(null, "王师傅"), null, createOrder("6.5"));
        TmsTripDepartReqVO reqVO = new TmsTripDepartReqVO().setId(tripId).setRemark("电话确认");

        // 调用
        transitExecutionService.departTrip(reqVO, USER_ID);
        // 断言：重复发车时校验状态，只登记一个节点
        ServiceException ex = assertThrows(ServiceException.class,
                () -> transitExecutionService.departTrip(reqVO, USER_ID));
        assertEquals(TRIP_STATUS_NOT_ALLOW.getCode(), ex.getCode());
        assertEquals(1, trackEventService.getTrackEventListByTripIds(Collections.singleton(tripId)).size());
    }

    @Test
    public void testDepartTrip_runningConflict() {
        // 准备参数：同一车辆两张派车单
        Long vehicleId = createVehicle(null, "30");
        Long driverId = createDriver(null, "王师傅");
        Long tripId1 = createTrip(null, vehicleId, driverId, null, createOrder("6.5"));
        Long tripId2 = createTrip(null, vehicleId, createDriver(null, "李师傅"), null, createOrder("7"));
        departTrip(tripId1);

        // 调用，并断言异常
        assertServiceException(() -> departTrip(tripId2), TRIP_RUNNING_CONFLICT, "车辆", getTrip(tripId1).getNo());
        // 断言
        assertEquals(TmsTripStatusEnum.PENDING_DEPART.getStatus(), getTrip(tripId2).getStatus());
    }

    @Test
    public void testDepartTrip_certExpired() {
        // 准备参数：派车后，将交强险更正为已过期
        Long vehicleId = createVehicle(null, "30");
        Long tripId = createTrip(null, vehicleId, createDriver(null, "王师傅"), null, createOrder("6.5"));
        certService.getCertList(TmsCertOwnerTypeEnum.VEHICLE.getType(), vehicleId).stream()
                .filter(cert -> TmsCertTypeEnum.VEHICLE_COMPULSORY.getType().equals(cert.getCertificateType()))
                .forEach(cert -> certService.updateCert(BeanUtils.toBean(cert, TmsCertSaveReqVO.class)
                        .setExpireDate(LocalDate.now().minusDays(1))));

        // 调用，并断言异常
        ServiceException ex = assertThrows(ServiceException.class, () -> departTrip(tripId));
        // 断言
        assertEquals(TRIP_CHECK_FAIL.getCode(), ex.getCode());
    }

    @Test
    public void testArriveTripStop_skip() {
        // 准备参数
        Long tripId = createTrip(null, createVehicle(null, "30"), createDriver(null, "王师傅"), null, createOrder("6.5"));
        departTrip(tripId);
        Long unloadStopId = getTripStops(tripId).get(1).getId();

        // 调用，并断言异常：未确认跳站；确认跳站后，未装货也不能卸货
        assertServiceException(() -> arriveStop(unloadStopId), TRIP_STOP_SKIP_NOT_CONFIRMED);
        transitExecutionService.arriveTripStop(new TmsTripStopArriveReqVO().setStopId(unloadStopId)
                .setConfirmSkip(true).setRemark("确认跳站"), USER_ID);
        assertServiceException(() -> finishStop(unloadStopId), TRIP_STOP_LOAD_NOT_FINISHED);
    }

    @Test
    public void testFinishTripStop_loadedChanged() {
        // 准备参数：计划各 5 吨，实装 9 吨超过计划
        Long customerId = createCustomer("华东特钢", TmsSettlementMethodEnum.CASH);
        Long orderId1 = createOrder(customerId, TmsTransportModeEnum.LTL, "5", "3", 10, 100000L);
        Long orderId2 = createOrder(customerId, TmsTransportModeEnum.LTL, "5", "3", 10, 100000L);
        Long tripId = createTrip(null, createVehicle(null, "30"), createDriver(null, "王师傅"), 10000L,
                orderId1, orderId2);
        departTrip(tripId);
        Long loadStopId = getTripStops(tripId).get(0).getId();
        arriveStop(loadStopId);

        // 调用：订单 1 实装 3 吨
        transitExecutionService.finishTripStop(new TmsTripStopFinishReqVO().setStopId(loadStopId)
                .setRemark("现场复磅").setOrders(Collections.singletonList(new TmsTripStopFinishReqVO.Order()
                        .setOrderId(orderId1).setMeasure(new BigDecimal("3")))), USER_ID);
        // 断言：配载、已派量联动更新
        assertEquals(0, new BigDecimal("3").compareTo(getTripOrder(tripId, orderId1).getLoadedMeasure()));
        assertEquals(TmsOrderStatusEnum.PART_DISPATCHED.getStatus(), orderService.getOrder(orderId1).getStatus());
    }

    @Test
    public void testArriveTripStop_concurrent() throws Exception {
        // 准备参数
        Long tripId = createTrip(null, createVehicle(null, "30"), createDriver(null, "王师傅"), null, createOrder("6.5"));
        departTrip(tripId);
        Long loadStopId = getTripStops(tripId).get(0).getId();

        // 调用
        int successCount = runConcurrently(Collections.nCopies(3, () -> arriveStop(loadStopId)));
        // 断言：只到达一次，只有发车、到达两个节点
        assertEquals(1, successCount);
        assertEquals(2, trackEventService.getTrackEventListByTripIds(Collections.singleton(tripId)).size());
    }

    @Test
    public void testCreateTrackEvent_success() {
        // 准备参数
        Long orderId = createOrder("6.5");
        Long tripId = createTrip(null, createVehicle(null, "30"), createDriver(null, "王师傅"), null, orderId);
        departTrip(tripId);

        // 调用
        Long eventId = transitExecutionService.createTrackEvent(
                buildTrackEvent(tripId, orderId, TmsTrackEventTypeEnum.PASS), USER_ID);
        // 断言：登记途经节点，不改变派车单、站点的状态
        TmsTrackEventDO event = CollUtil.findOne(trackEventService.getTrackEventListByTripIds(
                Collections.singleton(tripId)), item -> item.getId().equals(eventId));
        assertEquals(TmsTrackEventTypeEnum.PASS.getType(), event.getEventType());
        assertEquals(TmsTripStatusEnum.RUNNING.getStatus(), getTrip(tripId).getStatus());
        assertTrue(getTripStops(tripId).stream().allMatch(stop -> stop.getArriveTime() == null));
    }

    @Test
    public void testCreateTrackEvent_typeNotSupport() {
        // 准备参数
        Long orderId = createOrder("6.5");
        Long tripId = createTrip(null, createVehicle(null, "30"), createDriver(null, "王师傅"), null, orderId);
        departTrip(tripId);

        // 调用，并断言异常：发车、到达、装卸、签收，不能通过补登节点触发
        for (TmsTrackEventTypeEnum type : TmsTrackEventTypeEnum.values()) {
            if (type == TmsTrackEventTypeEnum.PASS) {
                continue;
            }
            ConstraintViolationException ex = assertThrows(ConstraintViolationException.class,
                    () -> transitExecutionService.createTrackEvent(buildTrackEvent(tripId, orderId, type), USER_ID));
            assertTrue(ex.getMessage().contains("只支持登记途经节点"));
        }
        // 断言：只有发车节点
        assertEquals(1, trackEventService.getTrackEventListByTripIds(Collections.singleton(tripId)).size());
    }

    private TmsTrackEventCreateReqVO buildTrackEvent(Long tripId, Long orderId, TmsTrackEventTypeEnum type) {
        return new TmsTrackEventCreateReqVO().setTripId(tripId).setOrderId(orderId).setEventType(type.getType())
                .setEventTime(LocalDateTime.now()).setRemark("电话确认");
    }

    @Test
    public void testGetTrackTripPage_latestEvent() {
        // 准备参数：一车已由调度发车，一车待发车
        Long customerId = createCustomer("华东特钢", TmsSettlementMethodEnum.CASH);
        Long orderId1 = createOrder(customerId, TmsTransportModeEnum.LTL, "5", "3", 10, 100000L);
        Long orderId2 = createOrder(customerId, TmsTransportModeEnum.LTL, "5", "3", 10, 100000L);
        Long tripId = createTrip(null, createVehicle(null, "30"), createDriver(null, "王师傅"), null, orderId1);
        createTrip(null, createVehicle(null, "30"), createDriver(null, "李师傅"), null, orderId2);
        departTrip(tripId);
        LocalDateTime now = LocalDateTime.now();

        // 调用，并断言：最新节点早于指定时间，才算停滞超时；可与货主同时过滤
        TmsTrackTripPageReqVO delayedReqVO = new TmsTrackTripPageReqVO().setDelayed(true).setCustomerId(customerId);
        assertEquals(Collections.singletonList(tripId), getTrackTripIds(delayedReqVO, now.plusHours(1)));
        assertTrue(getTrackTripIds(delayedReqVO, now.minusHours(1)).isEmpty());

        // 调用，并断言：按最新节点的操作来源过滤
        assertEquals(Collections.singletonList(tripId), getTrackTripIds(new TmsTrackTripPageReqVO()
                .setOperatorSource(TmsExceptionReportSourceEnum.DISPATCHER.getSource()), now));
        assertTrue(getTrackTripIds(new TmsTrackTripPageReqVO()
                .setOperatorSource(TmsExceptionReportSourceEnum.DRIVER.getSource()), now).isEmpty());
    }

    @Test
    public void testGetTrackTripPage_multipleEvents() {
        // 准备参数：同车两个同货主的订单，调度发车后，司机、调度在同一时间先后登记节点
        Long customerId = createCustomer("华东特钢", TmsSettlementMethodEnum.CASH);
        Long orderId1 = createOrder(customerId, TmsTransportModeEnum.LTL, "5", "3", 10, 100000L);
        Long orderId2 = createOrder(customerId, TmsTransportModeEnum.LTL, "5", "3", 10, 100000L);
        Long tripId = createTrip(null, createVehicle(null, "30"), createDriver(null, "王师傅"), null, orderId1, orderId2);
        departTrip(tripId);
        LocalDateTime eventTime = LocalDateTime.now().plusHours(2).withNano(0);
        createPassEvent(tripId, TmsExceptionReportSourceEnum.DRIVER, eventTime);
        TmsTrackTripPageReqVO driverReqVO = new TmsTrackTripPageReqVO()
                .setOperatorSource(TmsExceptionReportSourceEnum.DRIVER.getSource()).setCustomerId(customerId);
        TmsTrackTripPageReqVO dispatcherReqVO = new TmsTrackTripPageReqVO()
                .setOperatorSource(TmsExceptionReportSourceEnum.DISPATCHER.getSource()).setCustomerId(customerId);

        // 调用，并断言：只按最新节点的来源命中；同车多个订单，派车单不重复
        assertEquals(Collections.singletonList(tripId), getTrackTripIds(driverReqVO, eventTime));
        assertEquals(1L, tripService.getTrackTripPage(driverReqVO, eventTime).getTotal());
        assertTrue(getTrackTripIds(dispatcherReqVO, eventTime).isEmpty());

        // 调用，并断言：发生时间相同，编号大的为最新
        Long eventId = createPassEvent(tripId, TmsExceptionReportSourceEnum.DISPATCHER, eventTime);
        assertTrue(getTrackTripIds(driverReqVO, eventTime).isEmpty());
        assertEquals(Collections.singletonList(tripId), getTrackTripIds(dispatcherReqVO, eventTime));

        // 调用，并断言：已删除的节点，不参与判断
        trackEventMapper.deleteById(eventId);
        assertEquals(Collections.singletonList(tripId), getTrackTripIds(driverReqVO, eventTime));
        assertTrue(getTrackTripIds(dispatcherReqVO, eventTime).isEmpty());

        // 调用，并断言：最新节点早于指定时间，才算停滞超时；相等时不算
        TmsTrackTripPageReqVO delayedReqVO = new TmsTrackTripPageReqVO().setDelayed(true);
        assertTrue(getTrackTripIds(delayedReqVO, eventTime).isEmpty());
        assertEquals(Collections.singletonList(tripId), getTrackTripIds(delayedReqVO, eventTime.plusSeconds(1)));
    }

    private Long createPassEvent(Long tripId, TmsExceptionReportSourceEnum source, LocalDateTime eventTime) {
        return trackEventService.createTrackEvent(new TmsTrackEventDO().setTripId(tripId)
                .setEventType(TmsTrackEventTypeEnum.PASS.getType()).setEventTime(eventTime)
                .setOperatorSource(source.getSource()));
    }

    private List<Long> getTrackTripIds(TmsTrackTripPageReqVO reqVO, LocalDateTime delayedTime) {
        return convertList(tripService.getTrackTripPage(reqVO, delayedTime).getList(), TmsTripDO::getId);
    }

    @Test
    public void testSignOrder_concurrent() throws Exception {
        // 准备参数
        Long orderId = createOrder("6.5");
        Long tripId = createTrip(null, createVehicle(null, "30"), createDriver(null, "王师傅"), null, orderId);
        departTrip(tripId);
        Long loadStopId = getTripStops(tripId).get(0).getId();
        arriveStop(loadStopId);
        finishStop(loadStopId);

        // 调用：并发签收
        List<Runnable> tasks = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            tasks.add(() -> transitExecutionService.signOrder(new TmsTrackEventSignReqVO().setTripId(tripId)
                    .setOrderId(orderId).setSignTime(LocalDateTime.now()).setSignerName("李经理")
                    .setRemark("电话确认"), USER_ID));
        }
        int successCount = runConcurrently(tasks);
        // 断言：只建立一张回单
        assertEquals(1, successCount);
        assertEquals(1, receiptService.getReceiptListByTripId(tripId).size());
        assertEquals(TmsTripStatusEnum.FINISHED.getStatus(), getTrip(tripId).getStatus());
    }

    private Long createOrder(String weight) {
        return createOrder(createCustomer("货主" + weight, TmsSettlementMethodEnum.CASH), TmsTransportModeEnum.FTL,
                weight, "18", 320, 260000L);
    }

    private Long createCustomer(String name, TmsSettlementMethodEnum settlementMethod) {
        return customerService.createCustomer(new TmsCustomerSaveReqVO().setName(name)
                .setSettlementMethod(settlementMethod.getMethod())
                .setAccountPeriodDays(settlementMethod == TmsSettlementMethodEnum.MONTHLY ? 30 : 0));
    }

    private Long createVehicle(Long carrierId, String loadWeight) {
        Long vehicleId = createVehicleWithoutCert(carrierId, loadWeight);
        for (TmsCertTypeEnum type : Arrays.asList(TmsCertTypeEnum.VEHICLE_LICENSE, TmsCertTypeEnum.VEHICLE_TRANSPORT,
                TmsCertTypeEnum.VEHICLE_COMPULSORY, TmsCertTypeEnum.VEHICLE_COMMERCIAL)) {
            createCert(TmsCertOwnerTypeEnum.VEHICLE, vehicleId, type, LocalDate.now().plusYears(1));
        }
        return vehicleId;
    }

    private Long createVehicleWithoutCert(Long carrierId, String loadWeight) {
        return vehicleService.createVehicle(new TmsVehicleSaveReqVO().setPlateNo("沪B8" + SEQUENCE.incrementAndGet())
                .setPlateColor(2)
                .setVehicleCategory(TmsVehicleCategoryEnum.MAIN.getCategory())
                .setOwnershipType(getOwnershipType(carrierId)).setCarrierId(carrierId)
                .setVehicleType(4).setLoadWeight(new BigDecimal(loadWeight))
                .setLoadVolume(new BigDecimal("100")));
    }

    private Long createDriver(Long carrierId, String name) {
        Long driverId = driverService.createDriver(new TmsDriverSaveReqVO().setName(name)
                .setMobile("1380000" + SEQUENCE.incrementAndGet()).setOwnershipType(getOwnershipType(carrierId))
                .setCarrierId(carrierId).setLicenseType("A2"));
        createCert(TmsCertOwnerTypeEnum.DRIVER, driverId, TmsCertTypeEnum.DRIVER_LICENSE, LocalDate.now().plusYears(1));
        createCert(TmsCertOwnerTypeEnum.DRIVER, driverId, TmsCertTypeEnum.DRIVER_QUALIFICATION,
                LocalDate.now().plusYears(1));
        return driverId;
    }

    private Long createCert(TmsCertOwnerTypeEnum ownerType, Long ownerId, TmsCertTypeEnum type, LocalDate expireDate) {
        return certService.createCert(new TmsCertSaveReqVO().setOwnerType(ownerType.getType()).setOwnerId(ownerId)
                .setCertificateType(type.getType()).setStartDate(LocalDate.now().minusYears(2))
                .setExpireDate(expireDate));
    }

    private Integer getOwnershipType(Long carrierId) {
        return (carrierId == null ? TmsOwnershipTypeEnum.SELF : TmsOwnershipTypeEnum.OUTSOURCE).getType();
    }

    private TmsOrderSaveReqVO buildOrder(Long customerId, TmsTransportModeEnum mode, String weight, String volume,
                                         Integer count, Long receivableAmount) {
        return new TmsOrderSaveReqVO().setCustomerId(customerId).setTransportMode(mode.getMode())
                .setMeasureType(TmsMeasureTypeEnum.WEIGHT.getType()).setGoodsType(1)
                .setSenderName("宝钢一号库").setSenderContact("张工").setSenderMobile("13800001024")
                .setSenderAreaId(AREA_LOAD).setSenderAddress("富锦路 888 号")
                .setReceiverName("昆山总装厂").setReceiverContact("李经理").setReceiverMobile("13800002048")
                .setReceiverAreaId(AREA_UNLOAD).setReceiverAddress("花桥大道 1 号")
                .setReceivableAmount(receivableAmount)
                .setItems(CollUtil.newArrayList(new TmsOrderSaveReqVO.Item().setGoodsName("热轧卷板").setCount(count)
                        .setWeight(new BigDecimal(weight)).setVolume(new BigDecimal(volume))));
    }

    private Long createOrder(Long customerId, TmsTransportModeEnum mode, String weight, String volume, Integer count,
                             Long receivableAmount) {
        return orderService.createOrder(buildOrder(customerId, mode, weight, volume, count, receivableAmount),
                TmsOrderSourceTypeEnum.MANUAL);
    }

    private TmsTripCreateReqVO buildTrip(Long carrierId, Long vehicleId, Long driverId, Long payableAmount,
                                         Long... orderIds) {
        return new TmsTripCreateReqVO().setCarrierId(carrierId).setVehicleId(vehicleId).setDriverId(driverId)
                .setPlanDepartTime(LocalDateTime.now().plusHours(1)).setPayableAmount(payableAmount)
                .setConfirmWarnings(true)
                .setOrders(convertList(Arrays.asList(orderIds), orderId -> new TmsTripCreateReqVO.Order()
                        .setOrderId(orderId).setLoadedMeasure(orderService.getOrder(orderId).getPlannedMeasure())));
    }

    private Long createTrip(Long carrierId, Long vehicleId, Long driverId, Long payableAmount, Long... orderIds) {
        return tripService.createTrip(buildTrip(carrierId, vehicleId, driverId, payableAmount, orderIds));
    }

    private TmsTripDO getTrip(Long tripId) {
        return tripService.getTrip(tripId);
    }

    private TmsTripOrderDO getTripOrder(Long tripId, Long orderId) {
        return tripService.validateTripOrderExists(tripId, orderId);
    }

    private List<TmsTripStopDO> getTripStops(Long tripId) {
        return tripService.getTripStopListByTripIds(Collections.singleton(tripId));
    }

    private void departTrip(Long tripId) {
        transitExecutionService.departTrip(new TmsTripDepartReqVO().setId(tripId).setRemark("电话确认"), USER_ID);
    }

    private void arriveStop(Long stopId) {
        transitExecutionService.arriveTripStop(new TmsTripStopArriveReqVO().setStopId(stopId)
                .setConfirmSkip(false).setRemark("电话确认"), USER_ID);
    }

    private void finishStop(Long stopId) {
        transitExecutionService.finishTripStop(new TmsTripStopFinishReqVO().setStopId(stopId)
                .setRemark("电话确认"), USER_ID);
    }

    /**
     * 并发执行多个任务，返回成功的数量
     *
     * @param tasks 任务数组
     * @return 成功的数量
     */
    private int runConcurrently(List<Runnable> tasks) throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(tasks.size());
        CountDownLatch startLatch = new CountDownLatch(1);
        AtomicInteger successCount = new AtomicInteger();
        List<Future<?>> futures = new ArrayList<>();
        try {
            for (Runnable task : tasks) {
                futures.add(executor.submit(() -> {
                    startLatch.await();
                    task.run();
                    return successCount.incrementAndGet();
                }));
            }
            startLatch.countDown();
            for (Future<?> future : futures) {
                try {
                    future.get(60, TimeUnit.SECONDS);
                } catch (ExecutionException ex) {
                    // 只允许业务异常，其它异常需要暴露
                    assertTrue(ex.getCause() instanceof ServiceException,
                            () -> "并发执行出现非预期异常：" + ex.getCause());
                }
            }
        } finally {
            // 断言失败、等待超时也要中断剩余线程，避免影响后续用例
            executor.shutdownNow();
        }
        return successCount.get();
    }

}
