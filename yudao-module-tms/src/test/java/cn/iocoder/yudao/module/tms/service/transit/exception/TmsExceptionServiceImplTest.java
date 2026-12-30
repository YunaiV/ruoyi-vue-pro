package cn.iocoder.yudao.module.tms.service.transit.exception;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.exception.ErrorCode;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbAndRedisUnitTest;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.tms.controller.admin.dispatch.trip.vo.TmsTripCreateReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.dispatch.trip.vo.TmsTripDepartReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.dispatch.trip.vo.TmsTripReassignReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.finance.statement.vo.TmsStatementCreateReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.carrier.vo.TmsCarrierSaveReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.cert.vo.TmsCertSaveReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.customer.vo.TmsCustomerSaveReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.driver.vo.TmsDriverSaveReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.vehicle.vo.TmsVehicleSaveReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.order.vo.TmsOrderSaveReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.transit.exception.vo.TmsExceptionAdjudicateReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.transit.exception.vo.TmsExceptionCreateReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.transit.exception.vo.TmsExceptionRevokeReqVO;
import cn.iocoder.yudao.module.tms.dal.dataobject.dispatch.trip.TmsTripDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.finance.fee.TmsFeeDO;
import cn.iocoder.yudao.module.tms.dal.redis.no.TmsNoRedisDAO;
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
import cn.iocoder.yudao.module.tms.enums.transit.TmsExceptionLiableTypeEnum;
import cn.iocoder.yudao.module.tms.enums.transit.TmsExceptionReportSourceEnum;
import cn.iocoder.yudao.module.tms.enums.transit.TmsExceptionStatusEnum;
import cn.iocoder.yudao.module.tms.enums.transit.TmsExceptionTypeEnum;
import cn.iocoder.yudao.module.tms.enums.transit.TmsReceiptStatusEnum;
import cn.iocoder.yudao.module.tms.service.dispatch.trip.TmsTripServiceImpl;
import cn.iocoder.yudao.module.tms.service.finance.fee.TmsFeeServiceImpl;
import cn.iocoder.yudao.module.tms.service.finance.fee.TmsProfitServiceImpl;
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
import cn.iocoder.yudao.module.tms.service.transit.execution.TmsTransitExecutionServiceImpl;
import cn.iocoder.yudao.module.tms.service.transit.receipt.TmsReceiptServiceImpl;
import cn.iocoder.yudao.module.tms.service.transit.track.TmsTrackEventServiceImpl;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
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

/**
 * {@link TmsExceptionServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import({TmsExceptionServiceImpl.class, TmsCustomerServiceImpl.class, TmsPartyUserServiceImpl.class,
        TmsCarrierServiceImpl.class, TmsCertServiceImpl.class, TmsVehicleServiceImpl.class, TmsDriverServiceImpl.class,
        TmsOrderServiceImpl.class, TmsTripServiceImpl.class, TmsTransitExecutionServiceImpl.class, TmsTrackEventServiceImpl.class,
        TmsReceiptServiceImpl.class, TmsFeeServiceImpl.class, TmsProfitServiceImpl.class,
        TmsStatementServiceImpl.class, TmsNoRedisDAO.class})
public class TmsExceptionServiceImplTest extends BaseDbAndRedisUnitTest {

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
    private TmsExceptionServiceImpl exceptionService;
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
    private TmsTripServiceImpl tripService;
    @Resource
    private TmsTransitExecutionServiceImpl transitExecutionService;
    @Resource
    private TmsReceiptServiceImpl receiptService;
    @Resource
    private TmsFeeServiceImpl feeService;
    @Resource
    private TmsProfitServiceImpl profitService;
    @Resource
    private TmsStatementServiceImpl statementService;

    @MockitoBean
    private TmsCustomerAddressService customerAddressService;
    @MockitoBean
    private TmsPriceAgreementService priceAgreementService;
    @MockitoBean
    private AdminUserApi adminUserApi;

    private Long carrierId;
    private Long orderId;
    private Long tripId;

    @BeforeEach
    public void setUpTrip() {
        carrierId = createCarrier("申通干线", TmsSettlementMethodEnum.CASH);
        orderId = createOrder(createCustomer("华东特钢", TmsSettlementMethodEnum.CASH),
                TmsTransportModeEnum.FTL, "6.5", "18", 320, 260000L);
        tripId = createTrip(carrierId, createVehicle(carrierId, "30"), createDriver(carrierId, "王师傅"),
                200000L, orderId);
        departTrip(tripId);
    }

    @Test
    public void testValidateExceptionNoUnique() {
        // 准备参数
        Long id = createException(TmsExceptionTypeEnum.DAMAGE);
        String no = exceptionService.getException(id).getNo();

        // 调用：排除自身时，不报错
        exceptionService.validateExceptionNoUnique(id, no);
        // 调用，并断言异常：单号重复
        assertServiceException(() -> exceptionService.validateExceptionNoUnique(null, no),
                EXCEPTION_NO_DUPLICATE, no);
    }

    @Test
    public void testAdjudicateException_damage() {
        // 准备参数
        Long id = createException(TmsExceptionTypeEnum.DAMAGE);

        // 调用
        exceptionService.adjudicateException(buildAdjudicate(id, TmsExceptionLiableTypeEnum.CARRIER,
                -50000L, -50000L), USER_ID);
        // 断言：生成应收、应付各一笔；扣款直属订单，不进入车次均摊
        List<TmsFeeDO> fees = feeService.getFeeListByExceptionIds(Collections.singleton(id));
        assertEquals(2, fees.size());
        assertTrue(fees.stream().allMatch(fee -> orderId.equals(fee.getOrderId())));
        assertEquals(200000L, profitService.getOrderProfit(orderId).getAllocatedCost());
        // 断言：毛利 = (260000 - 50000) - (-50000) - 200000
        assertEquals(60000L, profitService.getOrderProfit(orderId).getProfit());
    }

    @Test
    public void testAdjudicateException_concurrent() throws Exception {
        // 准备参数
        Long id = createException(TmsExceptionTypeEnum.DAMAGE);

        // 调用
        int successCount = runConcurrently(Collections.nCopies(4, () -> exceptionService.adjudicateException(
                buildAdjudicate(id, TmsExceptionLiableTypeEnum.CARRIER, -50000L, -50000L), USER_ID)));
        // 断言：只定责一次，不重复生成费用
        assertEquals(1, successCount);
        assertEquals(2, feeService.getFeeListByExceptionIds(Collections.singleton(id)).size());
    }

    @Test
    public void testAdjudicateException_amountInvalid() {
        // 准备参数
        Long damageId = createException(TmsExceptionTypeEnum.DAMAGE);
        Long detentionId = createException(TmsExceptionTypeEnum.DETENTION);

        // 调用，并断言异常：扣款方向、责任方不正确
        assertAdjudicateFail(damageId, TmsExceptionLiableTypeEnum.CARRIER, 50000L, null, EXCEPTION_AMOUNT_INVALID);
        assertAdjudicateFail(damageId, TmsExceptionLiableTypeEnum.SELF, null, -1L, EXCEPTION_AMOUNT_INVALID);
        assertAdjudicateFail(detentionId, TmsExceptionLiableTypeEnum.CARRIER, 30000L, null,
                EXCEPTION_LIABLE_NOT_ALLOW);
        assertAdjudicateFail(detentionId, TmsExceptionLiableTypeEnum.CUSTOMER, -30000L, null,
                EXCEPTION_AMOUNT_INVALID);
        // 断言：没有生成费用
        assertTrue(feeService.getFeeListByExceptionIds(Arrays.asList(damageId, detentionId)).isEmpty());
    }

    private void assertAdjudicateFail(Long id, TmsExceptionLiableTypeEnum liableType, Long receivableAmount,
                                      Long payableAmount, ErrorCode errorCode) {
        ServiceException ex = assertThrows(ServiceException.class, () -> exceptionService.adjudicateException(
                buildAdjudicate(id, liableType, receivableAmount, payableAmount), USER_ID));
        assertEquals(errorCode.getCode(), ex.getCode());
    }

    @Test
    public void testAdjudicateException_liableSnapshot() {
        // 准备参数：上报后改派到新司机
        Long id = createException(TmsExceptionTypeEnum.DAMAGE);
        TmsTripDO trip = getTrip(tripId);

        // 调用
        tripService.reassignTrip(new TmsTripReassignReqVO().setId(tripId).setCarrierId(carrierId)
                .setVehicleId(trip.getVehicleId()).setDriverId(createDriver(carrierId, "李师傅")).setReason("换司机")
                .setConfirmWarnings(true));
        // 断言：责任方保持上报时的承运商
        assertEquals(carrierId, exceptionService.getException(id).getLiableId());
        assertEquals(TmsExceptionLiableTypeEnum.CARRIER.getType(), exceptionService.getException(id).getLiableType());
    }

    @Test
    public void testAdjudicateException_totalLossExempt() {
        // 准备参数
        Long id = createException(TmsExceptionTypeEnum.TOTAL_LOSS);

        // 调用
        exceptionService.adjudicateException(buildAdjudicate(id, TmsExceptionLiableTypeEnum.CARRIER,
                -260000L, -200000L), USER_ID);
        // 断言：回单豁免放行，订单视为闭环
        assertEquals(TmsReceiptStatusEnum.EXEMPTED.getStatus(),
                receiptService.getReceipt(orderId, tripId).getStatus());
        assertEquals(TmsOrderStatusEnum.SIGNED.getStatus(), orderService.getOrder(orderId).getStatus());
    }

    @Test
    public void testRevokeException_success() {
        // 准备参数
        Long id = createException(TmsExceptionTypeEnum.DAMAGE);
        exceptionService.adjudicateException(buildAdjudicate(id, TmsExceptionLiableTypeEnum.CARRIER,
                -50000L, -50000L), USER_ID);

        // 调用
        exceptionService.revokeException(new TmsExceptionRevokeReqVO().setId(id).setReason("录错"));
        // 断言：费用删除，恢复待处理，可重新定责
        assertTrue(feeService.getFeeListByExceptionIds(Collections.singleton(id)).isEmpty());
        assertEquals(TmsExceptionStatusEnum.PENDING.getStatus(), exceptionService.getException(id).getStatus());
        exceptionService.adjudicateException(buildAdjudicate(id, TmsExceptionLiableTypeEnum.CARRIER,
                -30000L, null), USER_ID);
        assertEquals(TmsExceptionStatusEnum.ADJUDICATED.getStatus(), exceptionService.getException(id).getStatus());
    }

    @Test
    public void testRevokeException_billed() {
        // 准备参数：扣款已入账
        Long id = createException(TmsExceptionTypeEnum.DAMAGE);
        exceptionService.adjudicateException(buildAdjudicate(id, TmsExceptionLiableTypeEnum.CARRIER,
                null, -50000L), USER_ID);
        createStatement(TmsFeeDirectionEnum.PAYABLE, TmsPartyTypeEnum.CARRIER, carrierId, convertList(
                feeService.getFeeListByExceptionIds(Collections.singleton(id)), TmsFeeDO::getId));

        // 调用，并断言异常：已入账不能撤销
        assertServiceException(() -> exceptionService.revokeException(new TmsExceptionRevokeReqVO().setId(id)
                .setReason("录错")), EXCEPTION_FEE_BILLED);
        // 断言：仍为已定责，费用保留
        assertEquals(TmsExceptionStatusEnum.ADJUDICATED.getStatus(), exceptionService.getException(id).getStatus());
        assertEquals(1, feeService.getFeeListByExceptionIds(Collections.singleton(id)).size());
    }

    private Long createException(TmsExceptionTypeEnum type) {
        return exceptionService.createException(new TmsExceptionCreateReqVO().setTripId(tripId).setType(type.getType())
                .setOccurTime(LocalDateTime.now()).setDescription("现场核实")
                .setFileUrls(Collections.singletonList("https://static.iocoder.cn/1.jpg")),
                TmsExceptionReportSourceEnum.DISPATCHER);
    }

    private TmsExceptionAdjudicateReqVO buildAdjudicate(Long id, TmsExceptionLiableTypeEnum liableType,
                                                        Long receivableAmount, Long payableAmount) {
        return new TmsExceptionAdjudicateReqVO().setId(id).setLiableType(liableType.getType())
                .setReceivableAmount(receivableAmount).setPayableAmount(payableAmount).setAuditRemark("三方确认");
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

    private void departTrip(Long tripId) {
        transitExecutionService.departTrip(new TmsTripDepartReqVO().setId(tripId).setRemark("电话确认"), USER_ID);
    }

    private Long createStatement(TmsFeeDirectionEnum direction, TmsPartyTypeEnum partyType, Long partyId,
                                 Collection<Long> feeIds) {
        return statementService.createStatement(new TmsStatementCreateReqVO().setDirection(direction.getDirection())
                .setPartyType(partyType.getType()).setPartyId(partyId).setPeriodStart(LocalDate.now().minusMonths(1))
                .setPeriodEnd(LocalDate.now().plusDays(1)).setFeeIds(new ArrayList<>(feeIds)));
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
