package cn.iocoder.yudao.module.tms.service.dispatch.trip;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbAndRedisUnitTest;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.tms.controller.admin.dispatch.trip.vo.TmsTripCancelReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.dispatch.trip.vo.TmsTripCreateReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.dispatch.trip.vo.TmsTripPageReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.dispatch.trip.vo.TmsTripReassignReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.dispatch.trip.vo.TmsTripUpdateReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.finance.statement.vo.TmsStatementCandidatePartyReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.carrier.vo.TmsCarrierSaveReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.cert.vo.TmsCertSaveReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.customer.vo.TmsCustomerSaveReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.driver.vo.TmsDriverSaveReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.vehicle.vo.TmsVehicleSaveReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.order.vo.TmsOrderSaveReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.transit.track.vo.TmsTrackTripPageReqVO;
import cn.iocoder.yudao.module.tms.dal.dataobject.dispatch.trip.TmsTripDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.dispatch.trip.TmsTripOrderDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.dispatch.trip.TmsTripStopDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.finance.fee.TmsFeeDO;
import cn.iocoder.yudao.module.tms.dal.mysql.finance.fee.TmsFeeMapper;
import cn.iocoder.yudao.module.tms.dal.redis.no.TmsNoRedisDAO;
import cn.iocoder.yudao.module.tms.enums.dispatch.TmsTripStatusEnum;
import cn.iocoder.yudao.module.tms.enums.finance.TmsFeeDirectionEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsCertOwnerTypeEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsCertTypeEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsOwnershipTypeEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsPartyTypeEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsSettlementMethodEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsVehicleCategoryEnum;
import cn.iocoder.yudao.module.tms.enums.order.TmsMeasureTypeEnum;
import cn.iocoder.yudao.module.tms.enums.order.TmsOrderSourceTypeEnum;
import cn.iocoder.yudao.module.tms.enums.order.TmsOrderStatusEnum;
import cn.iocoder.yudao.module.tms.enums.order.TmsTransportModeEnum;
import cn.iocoder.yudao.module.tms.service.finance.fee.TmsFeeServiceImpl;
import cn.iocoder.yudao.module.tms.service.finance.fee.TmsProfitServiceImpl;
import cn.iocoder.yudao.module.tms.service.finance.statement.TmsStatementServiceImpl;
import cn.iocoder.yudao.module.tms.service.md.carrier.TmsCarrierServiceImpl;
import cn.iocoder.yudao.module.tms.service.md.cert.TmsCertServiceImpl;
import cn.iocoder.yudao.module.tms.service.md.customer.TmsCustomerAddressService;
import cn.iocoder.yudao.module.tms.service.md.customer.TmsCustomerServiceImpl;
import cn.iocoder.yudao.module.tms.service.md.driver.TmsDriverServiceImpl;
import cn.iocoder.yudao.module.tms.service.md.partyuser.TmsPartyUserService;
import cn.iocoder.yudao.module.tms.service.md.vehicle.TmsVehicleServiceImpl;
import cn.iocoder.yudao.module.tms.service.order.TmsOrderServiceImpl;
import cn.iocoder.yudao.module.tms.service.order.agreement.TmsPriceAgreementService;
import cn.iocoder.yudao.module.tms.service.transit.exception.TmsExceptionServiceImpl;
import cn.iocoder.yudao.module.tms.service.transit.receipt.TmsReceiptServiceImpl;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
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
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link TmsTripServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import({TmsTripServiceImpl.class, TmsCustomerServiceImpl.class, TmsCarrierServiceImpl.class, TmsCertServiceImpl.class,
        TmsVehicleServiceImpl.class, TmsDriverServiceImpl.class, TmsOrderServiceImpl.class,
        TmsReceiptServiceImpl.class,
        TmsExceptionServiceImpl.class, TmsFeeServiceImpl.class, TmsProfitServiceImpl.class,
        TmsStatementServiceImpl.class, TmsNoRedisDAO.class})
public class TmsTripServiceImplTest extends BaseDbAndRedisUnitTest {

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
    private TmsTripServiceImpl tripService;
    @Resource
    private TmsCustomerServiceImpl customerService;
    @Resource
    private TmsCarrierServiceImpl carrierService;
    @Resource
    private TmsCertServiceImpl certService;
    @Resource
    private TmsVehicleServiceImpl vehicleService;
    @Resource
    private TmsDriverServiceImpl driverService;
    @Resource
    private TmsOrderServiceImpl orderService;
    @Resource
    private TmsFeeServiceImpl feeService;
    @Resource
    private TmsProfitServiceImpl profitService;
    @Resource
    private TmsStatementServiceImpl statementService;

    @Resource
    private TmsFeeMapper feeMapper;

    @MockitoBean
    private TmsCustomerAddressService customerAddressService;
    @MockitoBean
    private TmsPartyUserService partyUserService;
    @MockitoBean
    private TmsPriceAgreementService priceAgreementService;
    @MockitoBean
    private AdminUserApi adminUserApi;

    @Test
    public void testCreateTrip_success() {
        // 准备参数：两单同装不同卸
        Long customerId = createCustomer("华东特钢", TmsSettlementMethodEnum.CASH);
        Long orderId1 = createOrder(customerId, TmsTransportModeEnum.LTL, "6.5", "18", 320, 260000L);
        Long orderId2 = orderService.createOrder(buildOrder(customerId, TmsTransportModeEnum.LTL, "4.2", "12", 80,
                180000L).setReceiverAddress("另一地址"), TmsOrderSourceTypeEnum.MANUAL);
        Long carrierId = createCarrier("申通干线", TmsSettlementMethodEnum.MONTHLY);

        // 调用
        Long tripId = createTrip(carrierId, createVehicle(carrierId, "30"), createDriver(carrierId, "王师傅"),
                300000L, orderId1, orderId2);
        // 断言：同地址装货合并为一站
        TmsTripDO trip = getTrip(tripId);
        assertEquals(TmsTripStatusEnum.PENDING_DEPART.getStatus(), trip.getStatus());
        assertEquals(3, getTripStops(tripId).size());
        // 断言：干线应付按订单数均摊，订单进入已调度
        assertEquals(150000L, profitService.getOrderProfit(orderId1).getAllocatedCost());
        assertEquals(150000L, profitService.getOrderProfit(orderId2).getAllocatedCost());
        assertEquals(TmsOrderStatusEnum.DISPATCHED.getStatus(), orderService.getOrder(orderId1).getStatus());
    }

    @Test
    public void testCreateTrip_overload() {
        // 准备参数：核载 5 吨，实装 6.5 吨
        Long orderId = createOrder(createCustomer("华东特钢", TmsSettlementMethodEnum.CASH),
                TmsTransportModeEnum.FTL, "6.5", "18", 320, 260000L);
        TmsTripCreateReqVO reqVO = buildTrip(null, createVehicle(null, "5"), createDriver(null, "王师傅"), null, orderId);

        // 调用，并断言异常：超载不能通过确认提醒绕过，并且不落库
        ServiceException ex = assertThrows(ServiceException.class, () -> tripService.createTrip(reqVO));
        // 断言
        assertEquals(TRIP_CHECK_FAIL.getCode(), ex.getCode());
        assertTrue(ex.getMessage().contains("超载"));
        assertEquals(TmsOrderStatusEnum.PENDING_DISPATCH.getStatus(), orderService.getOrder(orderId).getStatus());
        assertTrue(tripService.getTripOrderListByOrderIds(Collections.singleton(orderId)).isEmpty());
    }

    @Test
    public void testCreateTrip_warningNotConfirmed() {
        // 准备参数：实装体积超过车辆容积 100 方
        Long orderId = createOrder(createCustomer("华东特钢", TmsSettlementMethodEnum.CASH),
                TmsTransportModeEnum.FTL, "6.5", "180", 320, 260000L);
        TmsTripCreateReqVO reqVO = buildTrip(null, createVehicle(null, "30"), createDriver(null, "王师傅"), null, orderId)
                .setConfirmWarnings(false);

        // 调用，并断言异常：未确认时报错，确认后成功
        ServiceException ex = assertThrows(ServiceException.class, () -> tripService.createTrip(reqVO));
        // 断言
        assertEquals(TRIP_WARNING_NOT_CONFIRMED.getCode(), ex.getCode());
        assertNotNull(tripService.createTrip(reqVO.setConfirmWarnings(true)));
    }

    @Test
    public void testCreateTrip_concurrentNotExceedPlanned() throws Exception {
        // 准备参数：100 吨大宗，3 个请求同时各派 60 吨
        Long orderId = createOrder(createCustomer("华东特钢", TmsSettlementMethodEnum.CASH),
                TmsTransportModeEnum.BULK, "100", "0", 0, 780000L);
        List<Runnable> tasks = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            TmsTripCreateReqVO reqVO = buildTrip(null, createVehicle(null, "80"), createDriver(null, "司机" + i),
                    null, orderId);
            reqVO.getOrders().get(0).setLoadedMeasure(new BigDecimal("60"));
            tasks.add(() -> tripService.createTrip(reqVO));
        }

        // 调用
        int successCount = runConcurrently(tasks);
        // 断言：只有一个成功，已派量不超过计划量
        assertEquals(1, successCount);
        assertEquals(0, new BigDecimal("60").compareTo(orderService.getOrder(orderId).getDispatchedMeasure()));
        assertEquals(1, tripService.getTripOrderListByOrderIds(Collections.singleton(orderId)).size());
    }

    @Test
    public void testCreateTrip_bulkPartial() {
        // 准备参数：100 吨大宗，第一车 60 吨
        Long orderId = createOrder(createCustomer("华东特钢", TmsSettlementMethodEnum.CASH),
                TmsTransportModeEnum.BULK, "100", "0", 0, 780000L);
        createBulkTrip(orderId, "60");
        assertEquals(TmsOrderStatusEnum.PART_DISPATCHED.getStatus(), orderService.getOrder(orderId).getStatus());

        // 调用，并断言异常：第二车超过剩余可派量
        ServiceException ex = assertThrows(ServiceException.class, () -> createBulkTrip(orderId, "60"));
        // 断言：已派量未改变
        assertEquals(TRIP_CHECK_FAIL.getCode(), ex.getCode());
        assertTrue(ex.getMessage().contains("超过剩余可派量"));
        assertEquals(0, new BigDecimal("60").compareTo(orderService.getOrder(orderId).getDispatchedMeasure()));

        // 调用：第二车按剩余量派车
        createBulkTrip(orderId, "40");
        // 断言
        assertEquals(0, new BigDecimal("100").compareTo(orderService.getOrder(orderId).getDispatchedMeasure()));
        assertEquals(TmsOrderStatusEnum.DISPATCHED.getStatus(), orderService.getOrder(orderId).getStatus());
    }

    private Long createBulkTrip(Long orderId, String loadedMeasure) {
        TmsTripCreateReqVO reqVO = buildTrip(null, createVehicle(null, "80"), createDriver(null, "王师傅"),
                null, orderId);
        reqVO.getOrders().get(0).setLoadedMeasure(new BigDecimal(loadedMeasure));
        return tripService.createTrip(reqVO);
    }

    @Test
    public void testUpdateTrip_removeOrder() {
        // 准备参数
        Long customerId = createCustomer("华东特钢", TmsSettlementMethodEnum.CASH);
        Long orderId1 = createOrder(customerId, TmsTransportModeEnum.LTL, "6", "18", 320, 260000L);
        Long orderId2 = createOrder(customerId, TmsTransportModeEnum.LTL, "4", "12", 80, 180000L);
        Long tripId = createTrip(null, createVehicle(null, "30"), createDriver(null, "王师傅"), 300001L,
                orderId1, orderId2);

        // 调用：移出订单 2
        tripService.updateTrip(new TmsTripUpdateReqVO().setId(tripId).setConfirmWarnings(true)
                .setPlanDepartTime(LocalDateTime.now().plusHours(2))
                .setOrders(Collections.singletonList(new TmsTripCreateReqVO.Order().setOrderId(orderId1)
                        .setLoadedMeasure(new BigDecimal("6")))));
        // 断言：订单 2 释放回待调度，成本全部归订单 1
        assertEquals(300001L, profitService.getOrderProfit(orderId1).getAllocatedCost());
        assertEquals(TmsOrderStatusEnum.PENDING_DISPATCH.getStatus(), orderService.getOrder(orderId2).getStatus());
        assertServiceException(() -> tripService.validateTripOrderExists(tripId, orderId2), TRIP_ORDER_NOT_EXISTS);
    }

    @Test
    public void testCancelTrip_success() {
        // 准备参数
        Long orderId = createOrder(createCustomer("华东特钢", TmsSettlementMethodEnum.CASH),
                TmsTransportModeEnum.FTL, "6.5", "18", 320, 260000L);
        Long tripId = createTrip(null, createVehicle(null, "30"), createDriver(null, "王师傅"), 300000L, orderId);

        // 调用
        tripService.cancelTrip(new TmsTripCancelReqVO().setId(tripId).setReason("车辆故障"));
        // 断言：应付作废、已派量释放、分摊清零；再次派车成功
        assertEquals(TmsTripStatusEnum.CANCELED.getStatus(), getTrip(tripId).getStatus());
        assertTrue(getFees(null, tripId).isEmpty());
        assertEquals(TmsOrderStatusEnum.PENDING_DISPATCH.getStatus(), orderService.getOrder(orderId).getStatus());
        assertEquals(0L, profitService.getOrderProfit(orderId).getAllocatedCost());
        assertNotNull(createTrip(null, createVehicle(null, "30"), createDriver(null, "李师傅"), null, orderId));
    }

    @Test
    public void testReassignTrip_carrierForbidden() {
        // 准备参数：已有应付的外协车次
        Long carrierId = createCarrier("申通干线", TmsSettlementMethodEnum.CASH);
        Long otherCarrierId = createCarrier("其它承运商", TmsSettlementMethodEnum.CASH);
        Long orderId = createOrder(createCustomer("华东特钢", TmsSettlementMethodEnum.CASH),
                TmsTransportModeEnum.FTL, "6.5", "18", 320, 260000L);
        Long tripId = createTrip(carrierId, createVehicle(carrierId, "30"), createDriver(carrierId, "王师傅"),
                300000L, orderId);

        // 调用，并断言异常
        assertServiceException(() -> tripService.reassignTrip(new TmsTripReassignReqVO().setId(tripId)
                .setCarrierId(otherCarrierId).setVehicleId(createVehicle(otherCarrierId, "30"))
                .setDriverId(createDriver(otherCarrierId, "李师傅")).setReason("更换").setConfirmWarnings(true)),
                TRIP_REASSIGN_CARRIER_FORBIDDEN);

        // 调用，并断言：同承运商换车成功，更新车牌快照
        Long newVehicleId = createVehicle(carrierId, "30");
        tripService.reassignTrip(new TmsTripReassignReqVO().setId(tripId).setCarrierId(carrierId)
                .setVehicleId(newVehicleId).setDriverId(getTrip(tripId).getDriverId()).setReason("车辆故障")
                .setConfirmWarnings(true));
        assertEquals(vehicleService.getVehicle(newVehicleId).getPlateNo(), getTrip(tripId).getVehicleNo());
    }

    @Test
    public void testCreateTrip_bulkWithoutPrice() {
        // 准备参数：大宗待报价
        Long orderId = createOrder(createCustomer("华东特钢", TmsSettlementMethodEnum.MONTHLY),
                TmsTransportModeEnum.BULK, "10", "0", 0, 0L);
        TmsTripCreateReqVO reqVO = buildTrip(null, createVehicle(null, "30"), createDriver(null, "王师傅"),
                null, orderId);

        // 调用，并断言异常：先报价，再派车
        assertServiceException(() -> tripService.createTrip(reqVO), TRIP_CHECK_FAIL,
                "大宗订单【" + orderService.getOrder(orderId).getNo() + "】请先填写应收报价，再派车");
        // 断言：已派量未改变
        assertEquals(0, orderService.getOrder(orderId).getDispatchedMeasure().signum());
    }

    @Test
    public void testReassignTrip_selfDriver() {
        // 准备参数：自营干线应付归原司机
        Long orderId = createOrder(createCustomer("华东特钢", TmsSettlementMethodEnum.CASH),
                TmsTransportModeEnum.FTL, "10", "0", 1, 200000L);
        Long vehicleId = createVehicle(null, "30");
        Long tripId = createTrip(null, vehicleId, createDriver(null, "王师傅"), 120000L, orderId);
        Long newDriverId = createDriver(null, "李师傅");

        // 调用
        tripService.reassignTrip(new TmsTripReassignReqVO().setId(tripId).setVehicleId(vehicleId)
                .setDriverId(newDriverId).setReason("更换司机").setConfirmWarnings(true));
        // 断言：干线应付的收款人同步更新
        assertEquals(newDriverId, feeService.getPayableFeeListByTripId(tripId).get(0).getPartyId());
        assertEquals("李师傅", feeService.getPayableFeeListByTripId(tripId).get(0).getPartyName());
        assertEquals("李师傅", statementService.getCandidatePartyList(new TmsStatementCandidatePartyReqVO()
                .setDirection(TmsFeeDirectionEnum.PAYABLE.getDirection()).setPartyType(TmsPartyTypeEnum.DRIVER.getType())
                .setPeriodEnd(LocalDate.now())).get(0).getPartyName());
    }

    @Test
    public void testValidateTripNoUnique() {
        // 准备参数
        Long orderId = createOrder(createCustomer("华东特钢", TmsSettlementMethodEnum.CASH),
                TmsTransportModeEnum.FTL, "6.5", "18", 320, 260000L);
        Long tripId = createTrip(null, createVehicle(null, "30"), createDriver(null, "王师傅"), null, orderId);
        String no = getTrip(tripId).getNo();

        // 调用：排除自身时，不报错
        tripService.validateTripNoUnique(tripId, no);
        // 调用，并断言异常：单号重复
        assertServiceException(() -> tripService.validateTripNoUnique(null, no), TRIP_NO_DUPLICATE, no);
    }

    @Test
    public void testGetTripPage_orderNo() {
        // 准备参数：第一车拼两单，第二车一单
        Long customerId = createCustomer("华东特钢", TmsSettlementMethodEnum.CASH);
        Long orderId1 = createOrder(customerId, TmsTransportModeEnum.LTL, "6", "18", 320, 260000L);
        Long orderId2 = createOrder(customerId, TmsTransportModeEnum.LTL, "4", "12", 80, 180000L);
        Long orderId3 = createOrder(customerId, TmsTransportModeEnum.LTL, "5", "12", 80, 180000L);
        Long tripId1 = createTrip(null, createVehicle(null, "30"), createDriver(null, "王师傅"), null,
                orderId1, orderId2);
        Long tripId2 = createTrip(null, createVehicle(null, "30"), createDriver(null, "李师傅"), null, orderId3);

        // 调用，并断言：按订单号过滤，只返回配载该订单的派车单
        assertTripPage(tripService.getTripPage(new TmsTripPageReqVO()
                .setOrderNo(orderService.getOrder(orderId1).getNo())), tripId1);

        // 调用，并断言：同车多个订单命中时，派车单、总数都不重复
        assertTripPage(tripService.getTripPage(new TmsTripPageReqVO().setOrderNo("TO")), tripId2, tripId1);

        // 调用，并断言：没有匹配的订单
        assertTripPage(tripService.getTripPage(new TmsTripPageReqVO().setOrderNo("NOT_EXISTS")));
    }

    @Test
    public void testGetTrackTripPage() {
        // 准备参数：第一车拼货主 1 的两单，第二车是货主 2 的一单
        Long customerId1 = createCustomer("华东特钢", TmsSettlementMethodEnum.CASH);
        Long customerId2 = createCustomer("其它货主", TmsSettlementMethodEnum.CASH);
        Long orderId1 = createOrder(customerId1, TmsTransportModeEnum.LTL, "6", "18", 320, 260000L);
        Long orderId2 = createOrder(customerId1, TmsTransportModeEnum.LTL, "4", "12", 80, 180000L);
        Long orderId3 = createOrder(customerId2, TmsTransportModeEnum.LTL, "5", "12", 80, 180000L);
        Long tripId1 = createTrip(null, createVehicle(null, "30"), createDriver(null, "王师傅"), null,
                orderId1, orderId2);
        Long tripId2 = createTrip(null, createVehicle(null, "30"), createDriver(null, "李师傅"), null, orderId3);
        LocalDateTime delayedTime = LocalDateTime.now();

        // 调用，并断言：没有条件时，返回全部
        assertTripPage(tripService.getTrackTripPage(new TmsTrackTripPageReqVO(), delayedTime), tripId2, tripId1);

        // 调用，并断言：按货主过滤，同车多个订单时，派车单、总数都不重复
        assertTripPage(tripService.getTrackTripPage(new TmsTrackTripPageReqVO().setCustomerId(customerId1),
                delayedTime), tripId1);

        // 调用，并断言：关键字匹配派车单号、订单号
        assertTripPage(tripService.getTrackTripPage(new TmsTrackTripPageReqVO()
                .setKeyword(getTrip(tripId2).getNo()), delayedTime), tripId2);
        assertTripPage(tripService.getTrackTripPage(new TmsTrackTripPageReqVO()
                .setKeyword(orderService.getOrder(orderId2).getNo()), delayedTime), tripId1);

        // 调用，并断言：关键字、货主同时过滤
        assertTripPage(tripService.getTrackTripPage(new TmsTrackTripPageReqVO().setCustomerId(customerId2)
                .setKeyword(orderService.getOrder(orderId2).getNo()), delayedTime));

        // 调用，并断言：没有匹配的关键字
        assertTripPage(tripService.getTrackTripPage(new TmsTrackTripPageReqVO().setKeyword("NOT_EXISTS"),
                delayedTime));
    }

    private void assertTripPage(PageResult<TmsTripDO> pageResult, Long... tripIds) {
        assertEquals(tripIds.length, pageResult.getTotal());
        assertEquals(Arrays.asList(tripIds), convertList(pageResult.getList(), TmsTripDO::getId));
    }

    private Long createCustomer(String name, TmsSettlementMethodEnum settlementMethod) {
        return customerService.createCustomer(new TmsCustomerSaveReqVO().setName(name)
                .setSettlementMethod(settlementMethod.getMethod())
                .setAccountPeriodDays(settlementMethod == TmsSettlementMethodEnum.MONTHLY ? 30 : 0));
    }

    private Long createCarrier(String name, TmsSettlementMethodEnum settlementMethod) {
        Long carrierId = carrierService.createCarrier(new TmsCarrierSaveReqVO().setName(name)
                .setCarrierType(1).setContactName("陈经理")
                .setContactMobile("13800000000").setSettlementMethod(settlementMethod.getMethod())
                .setAccountPeriodDays(settlementMethod == TmsSettlementMethodEnum.MONTHLY ? 30 : 0));
        createCert(TmsCertOwnerTypeEnum.CARRIER, carrierId, TmsCertTypeEnum.CARRIER_LICENSE,
                LocalDate.now().plusYears(1));
        return carrierId;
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

    private List<TmsFeeDO> getFees(Long orderId, Long tripId) {
        return feeMapper.selectList(new LambdaQueryWrapperX<TmsFeeDO>()
                .eqIfPresent(TmsFeeDO::getOrderId, orderId).eqIfPresent(TmsFeeDO::getTripId, tripId)
                .orderByAsc(TmsFeeDO::getId));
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
