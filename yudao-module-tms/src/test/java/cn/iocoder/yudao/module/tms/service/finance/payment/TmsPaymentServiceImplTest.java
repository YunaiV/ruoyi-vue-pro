package cn.iocoder.yudao.module.tms.service.finance.payment;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.map.MapUtil;
import cn.iocoder.yudao.framework.common.biz.system.dict.DictDataCommonApi;
import cn.iocoder.yudao.framework.common.biz.system.dict.dto.DictDataRespDTO;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.dict.core.DictFrameworkUtils;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbAndRedisUnitTest;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.tms.controller.admin.dispatch.trip.vo.TmsTripCreateReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.dispatch.trip.vo.TmsTripDepartReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.dispatch.trip.vo.TmsTripStopArriveReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.dispatch.trip.vo.TmsTripStopFinishReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.finance.fee.vo.TmsFeeCreateReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.finance.payment.vo.TmsPaymentCreateReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.finance.payment.vo.TmsPaymentPageReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.finance.payment.vo.TmsPaymentVoidReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.finance.statement.vo.TmsStatementConfirmReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.finance.statement.vo.TmsStatementCreateReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.cert.vo.TmsCertSaveReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.customer.vo.TmsCustomerSaveReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.driver.vo.TmsDriverSaveReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.vehicle.vo.TmsVehicleSaveReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.order.vo.TmsOrderCancelReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.order.vo.TmsOrderSaveReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.transit.receipt.vo.TmsReceiptConfirmReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.transit.receipt.vo.TmsReceiptUploadReqVO;
import cn.iocoder.yudao.module.tms.dal.dataobject.dispatch.trip.TmsTripStopDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.finance.fee.TmsFeeDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.finance.statement.TmsStatementDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.transit.receipt.TmsReceiptDO;
import cn.iocoder.yudao.module.tms.dal.mysql.finance.fee.TmsFeeMapper;
import cn.iocoder.yudao.module.tms.dal.redis.no.TmsNoRedisDAO;
import cn.iocoder.yudao.module.tms.enums.finance.TmsCustomerConfirmStatusEnum;
import cn.iocoder.yudao.module.tms.enums.finance.TmsFeeDirectionEnum;
import cn.iocoder.yudao.module.tms.enums.finance.TmsFeeTypeEnum;
import cn.iocoder.yudao.module.tms.enums.finance.TmsSettlementStatusEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsCertOwnerTypeEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsCertTypeEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsOwnershipTypeEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsPartyTypeEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsSettlementMethodEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsVehicleCategoryEnum;
import cn.iocoder.yudao.module.tms.enums.order.TmsMeasureTypeEnum;
import cn.iocoder.yudao.module.tms.enums.order.TmsOrderSourceTypeEnum;
import cn.iocoder.yudao.module.tms.enums.order.TmsTransportModeEnum;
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
import cn.iocoder.yudao.module.tms.service.transit.execution.TmsTransitExecutionServiceImpl;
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
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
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
 * {@link TmsPaymentServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import({TmsPaymentServiceImpl.class, TmsCustomerServiceImpl.class, TmsPartyUserServiceImpl.class,
        TmsCarrierServiceImpl.class, TmsCertServiceImpl.class, TmsVehicleServiceImpl.class, TmsDriverServiceImpl.class,
        TmsOrderServiceImpl.class, TmsTripServiceImpl.class,
        TmsTransitExecutionServiceImpl.class, TmsTrackEventServiceImpl.class, TmsReceiptServiceImpl.class,
        TmsFeeServiceImpl.class, TmsStatementServiceImpl.class, TmsNoRedisDAO.class,
        ValidationAutoConfiguration.class})
public class TmsPaymentServiceImplTest extends BaseDbAndRedisUnitTest {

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
    private TmsPaymentServiceImpl paymentService;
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
    private TmsTransitExecutionServiceImpl transitExecutionService;
    @Resource
    private TmsReceiptServiceImpl receiptService;
    @Resource
    private TmsFeeServiceImpl feeService;
    @Resource
    private TmsStatementServiceImpl statementService;

    @Resource
    private TmsFeeMapper feeMapper;

    @MockitoBean
    private TmsCustomerAddressService customerAddressService;
    @MockitoBean
    private TmsExceptionService exceptionService;
    @MockitoBean
    private TmsPriceAgreementService priceAgreementService;
    @MockitoBean
    private AdminUserApi adminUserApi;

    private Long customerId;

    @BeforeEach
    public void setUp() {
        // 校验字典值时不访问 system 模块；业务字典的取值都在 1~9 内
        DictDataCommonApi dictDataApi = mock(DictDataCommonApi.class);
        when(dictDataApi.getDictDataList(anyString())).thenAnswer(invocation -> convertList(
                Arrays.asList("1", "2", "3", "4", "5", "6", "7", "8", "9"), value -> new DictDataRespDTO()
                        .setDictType(invocation.getArgument(0)).setValue(value).setLabel(value)));
        DictFrameworkUtils.init(dictDataApi);
        DictFrameworkUtils.clearCache();
        // 准备货主
        customerId = createCustomer("华东特钢", TmsSettlementMethodEnum.CASH);
    }

    @Test
    public void testGetCustomerCredit_unsettledAmount() {
        // 准备参数：已入账 1000 元、未入账 500 元
        Long statementId = createConfirmedStatement(createOrder(100000L));
        createOrder(50000L);

        // 调用，并断言
        assertEquals(150000L, feeService.getCustomerCredit(customerId).getUsedAmount());

        // 调用：核销 300 元
        paymentService.createPayment(buildPayment(Collections.singletonMap(statementId, 30000L)));
        // 断言：扣除已核销的部分
        assertEquals(120000L, feeService.getCustomerCredit(customerId).getUsedAmount());
    }

    @Test
    public void testCreatePayment_multiStatement() {
        // 准备参数：两张对账单，1000 元、500 元
        Long orderId1 = createOrder(100000L);
        Long orderId2 = createOrder(50000L);
        Long statementId1 = createConfirmedStatement(orderId1);
        Long statementId2 = createConfirmedStatement(orderId2);

        // 调用：一笔收款 1200 元，核销两张
        Long paymentId = paymentService.createPayment(buildPayment(MapUtil.<Long, Long>builder()
                .put(statementId1, 100000L).put(statementId2, 20000L).build()));
        // 断言
        assertStatement(statementId1, 100000L, TmsSettlementStatusEnum.ALL);
        assertStatement(statementId2, 20000L, TmsSettlementStatusEnum.PART);
        assertEquals(TmsSettlementStatusEnum.ALL.getStatus(), orderService.getOrder(orderId1).getSettlementStatus());
        assertEquals(TmsSettlementStatusEnum.PART.getStatus(), orderService.getOrder(orderId2).getSettlementStatus());
        // 断言：作废后回滚，不能重复作废
        TmsPaymentVoidReqVO voidReqVO = new TmsPaymentVoidReqVO().setId(paymentId).setVoidReason("录错");
        paymentService.voidPayment(voidReqVO, USER_ID);
        assertStatement(statementId1, 0L, TmsSettlementStatusEnum.NONE);
        assertStatement(statementId2, 0L, TmsSettlementStatusEnum.NONE);
        assertEquals(TmsSettlementStatusEnum.NONE.getStatus(), orderService.getOrder(orderId1).getSettlementStatus());
        assertServiceException(() -> paymentService.voidPayment(voidReqVO, USER_ID), PAYMENT_VOIDED);
    }

    @Test
    public void testCreatePayment_amountNotMatch() {
        // 准备参数
        Long statementId = createConfirmedStatement(createOrder(100000L));

        // 调用，并断言异常
        ConstraintViolationException ex = assertThrows(ConstraintViolationException.class,
                () -> paymentService.createPayment(buildPayment(Collections.singletonMap(statementId, 50000L))
                        .setAmount(60000L)));
        // 断言
        assertTrue(ex.getMessage().contains("核销金额合计需要等于收付金额"));
        assertStatement(statementId, 0L, TmsSettlementStatusEnum.NONE);
    }

    @Test
    public void testValidatePaymentNoUnique() {
        // 准备参数
        Long statementId = createConfirmedStatement(createOrder(100000L));
        Long id = paymentService.createPayment(buildPayment(Collections.singletonMap(statementId, 30000L)));
        String no = paymentService.getPaymentPage(new TmsPaymentPageReqVO()).getList().get(0).getNo();

        // 调用：排除自身时，不报错
        paymentService.validatePaymentNoUnique(id, no);
        // 调用，并断言异常：单号重复
        assertServiceException(() -> paymentService.validatePaymentNoUnique(null, no), PAYMENT_NO_DUPLICATE, no);
    }

    @Test
    public void testCreatePayment_rollback() {
        // 准备参数：第二张对账单超额核销
        Long statementId1 = createConfirmedStatement(createOrder(100000L));
        Long statementId2 = createConfirmedStatement(createOrder(50000L));

        // 调用，并断言异常：第一张也回滚
        assertServiceException(() -> paymentService.createPayment(buildPayment(MapUtil.<Long, Long>builder()
                .put(statementId1, 100000L).put(statementId2, 50001L).build())),
                PAYMENT_STATEMENT_NOT_SETTLEABLE, statementService.getStatement(statementId2).getNo());
        // 断言
        assertStatement(statementId1, 0L, TmsSettlementStatusEnum.NONE);
        assertEquals(0L, paymentService.getPaymentPage(new TmsPaymentPageReqVO()).getTotal());
    }

    @Test
    public void testCreatePayment_concurrentNotExceed() throws Exception {
        // 准备参数：1000 元对账单，5 笔 300 元并发核销
        Long statementId = createConfirmedStatement(createOrder(100000L));

        // 调用
        int successCount = runConcurrently(Collections.nCopies(5, () -> paymentService.createPayment(
                buildPayment(Collections.singletonMap(statementId, 30000L)))));
        // 断言：最多成功 3 笔，不会超额
        assertEquals(3, successCount);
        assertStatement(statementId, 90000L, TmsSettlementStatusEnum.PART);
        assertEquals(3L, paymentService.getPaymentPage(new TmsPaymentPageReqVO()).getTotal());
    }

    @Test
    public void testVoidPayment_concurrent() throws Exception {
        // 准备参数
        Long statementId = createConfirmedStatement(createOrder(100000L));
        Long paymentId = paymentService.createPayment(buildPayment(Collections.singletonMap(statementId, 30000L)));
        paymentService.createPayment(buildPayment(Collections.singletonMap(statementId, 30000L)));

        // 调用
        int successCount = runConcurrently(Collections.nCopies(3, () -> paymentService.voidPayment(
                new TmsPaymentVoidReqVO().setId(paymentId).setVoidReason("录错"), USER_ID)));
        // 断言：只回滚一次核销
        assertEquals(1, successCount);
        assertStatement(statementId, 30000L, TmsSettlementStatusEnum.PART);
    }

    @Test
    public void testUnconfirmStatement_paid() {
        // 准备参数
        Long statementId = createConfirmedStatement(createOrder(100000L));
        paymentService.createPayment(buildPayment(Collections.singletonMap(statementId, 30000L)));

        // 调用，并断言异常
        assertServiceException(() -> statementService.unconfirmStatement(statementId),
                STATEMENT_UNCONFIRM_FAIL_PAID);
    }

    @Test
    public void testDisputedStatement() {
        // 准备参数：货主提出异议
        Long statementId = createConfirmedStatement(createOrder(100000L));
        statementService.disputeStatementByCustomer(statementId, 100000L, "单价与合同约定的价格不一致");

        // 调用，并断言异常：异议阻塞核销
        assertServiceException(() -> paymentService.createPayment(buildPayment(
                Collections.singletonMap(statementId, 30000L))), STATEMENT_CUSTOMER_DISPUTED);

        // 调用：反确认后重新确认，重新等待货主确认
        statementService.unconfirmStatement(statementId);
        confirmStatement(statementId);
        // 断言：页面所见净额与当前不一致时，不能确认、提出异议
        assertServiceException(() -> statementService.confirmStatementByCustomer(statementId, 99999L),
                STATEMENT_NET_AMOUNT_CHANGED);
        assertServiceException(() -> statementService.disputeStatementByCustomer(statementId, 99999L, "金额不符"),
                STATEMENT_NET_AMOUNT_CHANGED);

        // 调用：净额一致时确认
        statementService.confirmStatementByCustomer(statementId, 100000L);
        // 断言：不能重复确认
        assertServiceException(() -> statementService.confirmStatementByCustomer(statementId, 100000L),
                STATEMENT_PORTAL_STATUS_INVALID);
        assertEquals(TmsCustomerConfirmStatusEnum.CONFIRMED.getStatus(),
                statementService.getStatement(statementId).getCustomerConfirmStatus());
    }

    private Long createOrder(Long receivableAmount) {
        return createOrder(customerId, TmsTransportModeEnum.FTL, "6.5", "18", 320, receivableAmount);
    }

    private Long createConfirmedStatement(Long orderId) {
        return createConfirmedStatement(TmsFeeDirectionEnum.RECEIVABLE, TmsPartyTypeEnum.CUSTOMER, customerId,
                convertList(getFees(orderId, null), TmsFeeDO::getId));
    }

    private TmsPaymentCreateReqVO buildPayment(Map<Long, Long> statementAmountMap) {
        return buildPayment(TmsFeeDirectionEnum.RECEIVABLE, TmsPartyTypeEnum.CUSTOMER, customerId,
                statementAmountMap);
    }

    private void assertStatement(Long id, Long paidAmount, TmsSettlementStatusEnum settlementStatus) {
        TmsStatementDO statement = statementService.getStatement(id);
        assertEquals(paidAmount, statement.getPaidAmount());
        assertEquals(settlementStatus.getStatus(), statement.getSettlementStatus());
    }

    @Test
    public void testDeleteFee_restoreSettlement() {
        // 准备参数：已结清订单补录应收
        Long orderId = createOrder(100000L);
        Long statementId = createConfirmedStatement(orderId);
        paymentService.createPayment(buildPayment(Collections.singletonMap(statementId, 100000L)));
        Long feeId = feeService.createFee(new TmsFeeCreateReqVO().setOrderId(orderId)
                .setDirection(TmsFeeDirectionEnum.RECEIVABLE.getDirection()).setFeeType(TmsFeeTypeEnum.OTHER.getType())
                .setAmount(10000L).setOccurTime(LocalDateTime.now()).setRemark("补差"));
        assertEquals(TmsSettlementStatusEnum.PART.getStatus(), orderService.getOrder(orderId).getSettlementStatus());

        // 调用
        feeService.deleteFee(feeId);
        // 断言
        assertEquals(TmsSettlementStatusEnum.ALL.getStatus(), orderService.getOrder(orderId).getSettlementStatus());
    }

    @Test
    public void testCancelOrder_finishBulkSettlement() {
        // 准备参数：30 吨计划只运 20 吨，首车收款结清
        Long orderId = createOrder(customerId, TmsTransportModeEnum.BULK, "30", "0", 0, 300000L);
        TmsTripCreateReqVO trip = buildTrip(null, createVehicle(null, "30"), createDriver(null, "王师傅"),
                null, orderId);
        trip.getOrders().get(0).setLoadedMeasure(new BigDecimal("20"));
        Long tripId = tripService.createTrip(trip);
        runTrip(tripId);
        confirmReceipt(uploadReceipt(tripId, orderId, "20", "20"));
        Long statementId = createConfirmedStatement(orderId);
        paymentService.createPayment(buildPayment(Collections.singletonMap(statementId, 200000L)));
        assertEquals(TmsSettlementStatusEnum.PART.getStatus(), orderService.getOrder(orderId).getSettlementStatus());

        // 调用
        orderService.cancelOrder(new TmsOrderCancelReqVO().setId(orderId).setCancelReason("剩余货源取消"));
        // 断言：没有后续批次，已全部结清
        assertEquals(TmsSettlementStatusEnum.ALL.getStatus(), orderService.getOrder(orderId).getSettlementStatus());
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
     * 发车，并按顺序完成全部站点
     *
     * @param tripId 派车单编号
     */
    private void runTrip(Long tripId) {
        departTrip(tripId);
        getTripStops(tripId).forEach(stop -> {
            arriveStop(stop.getId());
            finishStop(stop.getId());
        });
    }

    private Long uploadReceipt(Long tripId, Long orderId, String loadWeight, String receiveWeight) {
        Long receiptId = receiptService.getReceipt(orderId, tripId).getId();
        TmsReceiptUploadReqVO reqVO = new TmsReceiptUploadReqVO().setId(receiptId)
                .setFileUrls(Collections.singletonList("https://static.iocoder.cn/receipt.jpg"));
        if (loadWeight != null) {
            reqVO.setPoundFileUrls(Collections.singletonList("https://static.iocoder.cn/pound.jpg"))
                    .setLoadWeight(new BigDecimal(loadWeight)).setReceiveWeight(new BigDecimal(receiveWeight));
        }
        receiptService.uploadReceipt(reqVO);
        return receiptId;
    }

    private void confirmReceipt(Long receiptId) {
        TmsReceiptDO receipt = receiptService.getReceipt(receiptId);
        receiptService.confirmReceipt(new TmsReceiptConfirmReqVO().setId(receiptId)
                .setLoadWeight(receipt.getLoadWeight()).setReceiveWeight(receipt.getReceiveWeight()), USER_ID);
    }

    private List<TmsFeeDO> getFees(Long orderId, Long tripId) {
        return feeMapper.selectList(new LambdaQueryWrapperX<TmsFeeDO>()
                .eqIfPresent(TmsFeeDO::getOrderId, orderId).eqIfPresent(TmsFeeDO::getTripId, tripId)
                .orderByAsc(TmsFeeDO::getId));
    }

    private Long createStatement(TmsFeeDirectionEnum direction, TmsPartyTypeEnum partyType, Long partyId,
                                 Collection<Long> feeIds) {
        return statementService.createStatement(new TmsStatementCreateReqVO().setDirection(direction.getDirection())
                .setPartyType(partyType.getType()).setPartyId(partyId).setPeriodStart(LocalDate.now().minusMonths(1))
                .setPeriodEnd(LocalDate.now().plusDays(1)).setFeeIds(new ArrayList<>(feeIds)));
    }

    private void confirmStatement(Long statementId) {
        statementService.confirmStatement(new TmsStatementConfirmReqVO().setId(statementId)
                .setExpectedNetAmount(statementService.getStatement(statementId).getNetAmount()), USER_ID);
    }

    private Long createConfirmedStatement(TmsFeeDirectionEnum direction, TmsPartyTypeEnum partyType, Long partyId,
                                          Collection<Long> feeIds) {
        Long statementId = createStatement(direction, partyType, partyId, feeIds);
        confirmStatement(statementId);
        return statementId;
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

    private TmsPaymentCreateReqVO buildPayment(TmsFeeDirectionEnum direction, TmsPartyTypeEnum partyType, Long partyId,
                                               Map<Long, Long> statementAmountMap) {
        return new TmsPaymentCreateReqVO().setDirection(direction.getDirection()).setPartyType(partyType.getType())
                .setPartyId(partyId).setPaymentMethod(1)
                .setPaymentTime(LocalDateTime.now().minusMinutes(1))
                .setAmount(statementAmountMap.values().stream().mapToLong(Long::longValue).sum())
                .setItems(convertList(statementAmountMap.entrySet(), entry -> new TmsPaymentCreateReqVO.Item()
                        .setStatementId(entry.getKey()).setAmount(entry.getValue())));
    }

}
