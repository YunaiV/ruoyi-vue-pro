package cn.iocoder.yudao.module.tms.service;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbAndRedisUnitTest;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.tms.controller.admin.dispatch.trip.vo.TmsTripCreateReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.dispatch.trip.vo.TmsTripDepartReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.dispatch.trip.vo.TmsTripStopArriveReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.dispatch.trip.vo.TmsTripStopFinishReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.finance.fee.vo.TmsProfitRespVO;
import cn.iocoder.yudao.module.tms.controller.admin.finance.payment.vo.TmsPaymentCreateReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.finance.payment.vo.TmsPaymentVoidReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.finance.statement.vo.TmsStatementConfirmReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.finance.statement.vo.TmsStatementCreateReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.home.vo.TmsHomeFinanceRespVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.carrier.vo.TmsCarrierSaveReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.cert.vo.TmsCertSaveReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.customer.vo.TmsCustomerSaveReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.driver.vo.TmsDriverSaveReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.vehicle.vo.TmsVehicleSaveReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.order.vo.TmsOrderCancelReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.order.vo.TmsOrderSaveReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.transit.exception.vo.TmsExceptionAdjudicateReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.transit.exception.vo.TmsExceptionCreateReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.transit.exception.vo.TmsExceptionRevokeReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.transit.receipt.vo.TmsReceiptConfirmReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.transit.receipt.vo.TmsReceiptUploadReqVO;
import cn.iocoder.yudao.module.tms.dal.dataobject.dispatch.trip.TmsTripStopDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.finance.fee.TmsFeeDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.transit.receipt.TmsReceiptDO;
import cn.iocoder.yudao.module.tms.dal.mysql.finance.fee.TmsFeeMapper;
import cn.iocoder.yudao.module.tms.dal.redis.no.TmsNoRedisDAO;
import cn.iocoder.yudao.module.tms.enums.finance.TmsFeeDirectionEnum;
import cn.iocoder.yudao.module.tms.enums.finance.TmsSettlementStatusEnum;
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
import cn.iocoder.yudao.module.tms.enums.transit.TmsExceptionTypeEnum;
import cn.iocoder.yudao.module.tms.service.dispatch.trip.TmsTripServiceImpl;
import cn.iocoder.yudao.module.tms.service.finance.fee.TmsFeeServiceImpl;
import cn.iocoder.yudao.module.tms.service.finance.fee.TmsProfitServiceImpl;
import cn.iocoder.yudao.module.tms.service.finance.payment.TmsPaymentServiceImpl;
import cn.iocoder.yudao.module.tms.service.finance.statement.TmsStatementServiceImpl;
import cn.iocoder.yudao.module.tms.service.home.TmsHomeServiceImpl;
import cn.iocoder.yudao.module.tms.service.md.carrier.TmsCarrierServiceImpl;
import cn.iocoder.yudao.module.tms.service.md.cert.TmsCertServiceImpl;
import cn.iocoder.yudao.module.tms.service.md.customer.TmsCustomerAddressService;
import cn.iocoder.yudao.module.tms.service.md.customer.TmsCustomerServiceImpl;
import cn.iocoder.yudao.module.tms.service.md.driver.TmsDriverServiceImpl;
import cn.iocoder.yudao.module.tms.service.md.partyuser.TmsPartyUserServiceImpl;
import cn.iocoder.yudao.module.tms.service.md.vehicle.TmsVehicleServiceImpl;
import cn.iocoder.yudao.module.tms.service.order.TmsOrderServiceImpl;
import cn.iocoder.yudao.module.tms.service.order.agreement.TmsPriceAgreementService;
import cn.iocoder.yudao.module.tms.service.transit.exception.TmsExceptionServiceImpl;
import cn.iocoder.yudao.module.tms.service.transit.execution.TmsTransitExecutionServiceImpl;
import cn.iocoder.yudao.module.tms.service.transit.receipt.TmsReceiptServiceImpl;
import cn.iocoder.yudao.module.tms.service.transit.track.TmsTrackEventServiceImpl;
import jakarta.annotation.Resource;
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
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.filterList;
import static org.junit.jupiter.api.Assertions.assertEquals;

// TODO @AI：一般我们不搞这样 base 的基础测试类噢，统一处理下噢；
/**
 * TMS 业务动线集成测试：从录单到结清，验证跨单据的状态、金额一致
 *
 * @author 芋道源码
 */
@Import({TmsCustomerServiceImpl.class, TmsPartyUserServiceImpl.class, TmsCarrierServiceImpl.class,
        TmsCertServiceImpl.class, TmsVehicleServiceImpl.class, TmsDriverServiceImpl.class,
        TmsOrderServiceImpl.class, TmsTripServiceImpl.class, TmsTransitExecutionServiceImpl.class, TmsTrackEventServiceImpl.class,
        TmsReceiptServiceImpl.class, TmsExceptionServiceImpl.class, TmsFeeServiceImpl.class,
        TmsProfitServiceImpl.class, TmsStatementServiceImpl.class, TmsPaymentServiceImpl.class,
        TmsHomeServiceImpl.class, TmsNoRedisDAO.class})
public class TmsBusinessFlowTest extends BaseDbAndRedisUnitTest {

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
    private TmsExceptionServiceImpl exceptionService;
    @Resource
    private TmsProfitServiceImpl profitService;
    @Resource
    private TmsStatementServiceImpl statementService;
    @Resource
    private TmsPaymentServiceImpl paymentService;
    @Resource
    private TmsHomeServiceImpl homeService;

    @Resource
    private TmsFeeMapper feeMapper;

    @MockitoBean
    private TmsCustomerAddressService customerAddressService;
    @MockitoBean
    private TmsPriceAgreementService priceAgreementService;
    @MockitoBean
    private AdminUserApi adminUserApi;

    @Test
    public void testFlowA_ltlConsolidation() {
        // 1. 两个月结货主的零担，拼一车
        Long customerId1 = createCustomer("华东特钢", TmsSettlementMethodEnum.MONTHLY);
        Long customerId2 = createCustomer("昆山精工", TmsSettlementMethodEnum.MONTHLY);
        Long orderId1 = createOrder(customerId1, TmsTransportModeEnum.LTL, "6.5", "18", 320, 260000L);
        Long orderId2 = createOrder(customerId2, TmsTransportModeEnum.LTL, "4.2", "12", 80, 180000L);
        Long carrierId = createCarrier("申通干线", TmsSettlementMethodEnum.MONTHLY);
        Long tripId = createTrip(carrierId, createVehicle(carrierId, "30"), createDriver(carrierId, "王师傅"),
                300000L, orderId1, orderId2);
        // 2. 运输、签收、核收
        runTrip(tripId);
        for (Long orderId : Arrays.asList(orderId1, orderId2)) {
            confirmReceipt(uploadReceipt(tripId, orderId));
        }
        // 3. 毛利：分摊合计等于车次应付
        TmsProfitRespVO profit1 = profitService.getOrderProfit(orderId1);
        TmsProfitRespVO profit2 = profitService.getOrderProfit(orderId2);
        assertEquals(300000L, profit1.getAllocatedCost() + profit2.getAllocatedCost());
        assertEquals(140000L, profit1.getProfit() + profit2.getProfit());
        // 4. 应收、应付分别对账并结清
        for (Long orderId : Arrays.asList(orderId1, orderId2)) {
            Long customerId = orderService.getOrder(orderId).getCustomerId();
            settle(TmsFeeDirectionEnum.RECEIVABLE, TmsPartyTypeEnum.CUSTOMER, customerId, getFees(orderId, null));
            assertEquals(TmsSettlementStatusEnum.ALL.getStatus(),
                    orderService.getOrder(orderId).getSettlementStatus());
        }
        settle(TmsFeeDirectionEnum.PAYABLE, TmsPartyTypeEnum.CARRIER, carrierId, getFees(null, tripId));
        // 5. 首页经营数据与毛利一致
        TmsHomeFinanceRespVO finance = homeService.getFinanceTrend(1).get(0);
        assertEquals(440000L, finance.getReceivableAmount());
        assertEquals(300000L, finance.getPayableAmount());
        assertEquals(70000L, finance.getAvgProfitPerTicket());
    }

    @Test
    public void testFlowB_bulkSplit() {
        // 1. 100 吨大宗，先派两车 30 + 30
        Long customerId = createCustomer("华东特钢", TmsSettlementMethodEnum.MONTHLY);
        Long orderId = createOrder(customerId, TmsTransportModeEnum.BULK, "100", "0", 0, 780000L);
        List<Long> tripIds = Arrays.asList(createBulkTrip(orderId, "30"), createBulkTrip(orderId, "30"));
        assertEquals(TmsOrderStatusEnum.PART_DISPATCHED.getStatus(), orderService.getOrder(orderId).getStatus());
        // 2. 第一车正常，第二车亏吨，由调度登记短少异常
        tripIds.forEach(this::runTrip);
        confirmReceipt(uploadReceipt(tripIds.get(0), orderId, "30", "30"));
        confirmReceipt(uploadReceipt(tripIds.get(1), orderId, "30", "29"));
        Long exceptionId = createException(tripIds.get(1), TmsExceptionTypeEnum.SHORTAGE);
        // 3. 每车一笔应收：30 吨 2340 元、29 吨 2262 元
        assertEquals(Arrays.asList(234000L, 226200L), convertList(getFees(orderId, null), TmsFeeDO::getAmount));
        // 4. 短少定责，向司机扣款
        exceptionService.adjudicateException(new TmsExceptionAdjudicateReqVO().setId(exceptionId)
                .setLiableType(TmsExceptionLiableTypeEnum.DRIVER.getType()).setReceivableAmount(-36400L)
                .setPayableAmount(-36400L).setAuditRemark("超耗 0.91 吨"), USER_ID);
        // 5. 结清余量后，订单签收
        orderService.cancelOrder(new TmsOrderCancelReqVO().setId(orderId).setCancelReason("货源不足"));
        assertEquals(TmsOrderStatusEnum.SIGNED.getStatus(), orderService.getOrder(orderId).getStatus());
        // 6. 应收含理赔合并对账，结清
        List<TmsFeeDO> fees = filterList(getFees(orderId, null),
                fee -> TmsFeeDirectionEnum.RECEIVABLE.getDirection().equals(fee.getDirection()));
        Long statementId = settle(TmsFeeDirectionEnum.RECEIVABLE, TmsPartyTypeEnum.CUSTOMER, customerId, fees);
        assertEquals(423800L, statementService.getStatement(statementId).getNetAmount());
        assertEquals(TmsSettlementStatusEnum.ALL.getStatus(), orderService.getOrder(orderId).getSettlementStatus());
    }

    private Long createBulkTrip(Long orderId, String loadedMeasure) {
        TmsTripCreateReqVO reqVO = buildTrip(null, createVehicle(null, "35"), createDriver(null, "王师傅"),
                null, orderId);
        reqVO.getOrders().get(0).setLoadedMeasure(new BigDecimal(loadedMeasure));
        return tripService.createTrip(reqVO);
    }

    @Test
    public void testFlowC_cashWithException() {
        // 1. 现结整车，发车后压车、货损
        Long customerId = createCustomer("华东特钢", TmsSettlementMethodEnum.CASH);
        Long orderId = createOrder(customerId, TmsTransportModeEnum.FTL, "28", "60", 100, 500000L);
        Long carrierId = createCarrier("申通干线", TmsSettlementMethodEnum.CASH);
        Long tripId = createTrip(carrierId, createVehicle(carrierId, "30"), createDriver(carrierId, "王师傅"),
                400000L, orderId);
        departTrip(tripId);
        Long detentionId = createException(tripId, TmsExceptionTypeEnum.DETENTION);
        exceptionService.adjudicateException(new TmsExceptionAdjudicateReqVO().setId(detentionId)
                .setLiableType(TmsExceptionLiableTypeEnum.CUSTOMER.getType()).setReceivableAmount(30000L)
                .setAuditRemark("货主厂区排队"), USER_ID);
        Long damageId = createException(tripId, TmsExceptionTypeEnum.DAMAGE);
        exceptionService.adjudicateException(new TmsExceptionAdjudicateReqVO().setId(damageId)
                .setLiableType(TmsExceptionLiableTypeEnum.CARRIER.getType()).setPayableAmount(-20000L)
                .setAuditRemark("承运商装卸不当"), USER_ID);
        // 2. 现结不受回单限制，只选本单费用对账；应收 5300 元
        Long statementId = createConfirmedStatement(TmsFeeDirectionEnum.RECEIVABLE, TmsPartyTypeEnum.CUSTOMER,
                customerId, convertSet(filterList(getFees(orderId, null),
                        fee -> TmsFeeDirectionEnum.RECEIVABLE.getDirection().equals(fee.getDirection())),
                        TmsFeeDO::getId));
        assertEquals(530000L, statementService.getStatement(statementId).getNetAmount());
        // 3. 应付扣款未入账时撤销定责，毛利恢复
        assertEquals(150000L, profitService.getOrderProfit(orderId).getProfit());
        exceptionService.revokeException(new TmsExceptionRevokeReqVO().setId(damageId).setReason("认定有误"));
        assertEquals(130000L, profitService.getOrderProfit(orderId).getProfit());
        // 4. 收款后作废，结算状态恢复，再次收款结清
        Long paymentId = paymentService.createPayment(buildPayment(TmsFeeDirectionEnum.RECEIVABLE,
                TmsPartyTypeEnum.CUSTOMER, customerId, Collections.singletonMap(statementId, 530000L)));
        assertEquals(TmsSettlementStatusEnum.ALL.getStatus(), orderService.getOrder(orderId).getSettlementStatus());
        paymentService.voidPayment(new TmsPaymentVoidReqVO().setId(paymentId).setVoidReason("银行退票"), USER_ID);
        assertEquals(TmsSettlementStatusEnum.NONE.getStatus(), orderService.getOrder(orderId).getSettlementStatus());
        paymentService.createPayment(buildPayment(TmsFeeDirectionEnum.RECEIVABLE, TmsPartyTypeEnum.CUSTOMER,
                customerId, Collections.singletonMap(statementId, 530000L)));
        assertEquals(TmsSettlementStatusEnum.ALL.getStatus(), orderService.getOrder(orderId).getSettlementStatus());
    }

    private Long createException(Long tripId, TmsExceptionTypeEnum type) {
        return exceptionService.createException(new TmsExceptionCreateReqVO().setTripId(tripId).setType(type.getType())
                .setOccurTime(LocalDateTime.now()).setDescription("现场核实")
                .setFileUrls(Collections.singletonList("https://static.iocoder.cn/1.jpg")),
                TmsExceptionReportSourceEnum.DISPATCHER);
    }

    private Long settle(TmsFeeDirectionEnum direction, TmsPartyTypeEnum partyType, Long partyId,
                        List<TmsFeeDO> fees) {
        Long statementId = createConfirmedStatement(direction, partyType, partyId, convertSet(fees, TmsFeeDO::getId));
        paymentService.createPayment(buildPayment(direction, partyType, partyId, Collections.singletonMap(statementId,
                statementService.getStatement(statementId).getNetAmount())));
        assertEquals(TmsSettlementStatusEnum.ALL.getStatus(),
                statementService.getStatement(statementId).getSettlementStatus());
        return statementId;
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

    private Long uploadReceipt(Long tripId, Long orderId) {
        return uploadReceipt(tripId, orderId, null, null);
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
