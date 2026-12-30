package cn.iocoder.yudao.module.tms.service.transit.receipt;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbAndRedisUnitTest;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.tms.controller.admin.dispatch.trip.vo.TmsTripCreateReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.dispatch.trip.vo.TmsTripDepartReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.dispatch.trip.vo.TmsTripStopArriveReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.dispatch.trip.vo.TmsTripStopFinishReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.finance.statement.vo.TmsStatementCreateReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.cert.vo.TmsCertSaveReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.customer.vo.TmsCustomerSaveReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.driver.vo.TmsDriverSaveReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.vehicle.vo.TmsVehicleSaveReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.order.vo.TmsOrderSaveReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.transit.receipt.vo.TmsReceiptCancelConfirmReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.transit.receipt.vo.TmsReceiptConfirmReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.transit.receipt.vo.TmsReceiptPageReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.transit.receipt.vo.TmsReceiptRejectReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.transit.receipt.vo.TmsReceiptUploadReqVO;
import cn.iocoder.yudao.module.tms.dal.dataobject.dispatch.trip.TmsTripStopDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.finance.fee.TmsFeeDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.transit.receipt.TmsReceiptDO;
import cn.iocoder.yudao.module.tms.dal.mysql.finance.fee.TmsFeeMapper;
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
import cn.iocoder.yudao.module.tms.enums.order.TmsTransportModeEnum;
import cn.iocoder.yudao.module.tms.enums.transit.TmsReceiptStatusEnum;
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
import cn.iocoder.yudao.module.tms.service.transit.exception.TmsExceptionServiceImpl;
import cn.iocoder.yudao.module.tms.service.transit.execution.TmsTransitExecutionServiceImpl;
import cn.iocoder.yudao.module.tms.service.transit.track.TmsTrackEventServiceImpl;
import com.github.yulichang.autoconfigure.MybatisPlusJoinAutoConfiguration;
import com.github.yulichang.config.MPJInterceptorConfig;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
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
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.tms.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link TmsReceiptServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import({TmsReceiptServiceImpl.class, TmsCustomerServiceImpl.class, TmsPartyUserServiceImpl.class,
        TmsCarrierServiceImpl.class, TmsCertServiceImpl.class, TmsVehicleServiceImpl.class, TmsDriverServiceImpl.class,
        TmsOrderServiceImpl.class, TmsTripServiceImpl.class,
        TmsTransitExecutionServiceImpl.class, TmsTrackEventServiceImpl.class, TmsExceptionServiceImpl.class,
        TmsFeeServiceImpl.class, TmsStatementServiceImpl.class, TmsNoRedisDAO.class})
@ImportAutoConfiguration(MybatisPlusJoinAutoConfiguration.class)
public class TmsReceiptServiceImplTest extends BaseDbAndRedisUnitTest {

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
    private TmsReceiptServiceImpl receiptService;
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
    private TmsExceptionServiceImpl exceptionService;
    @Resource
    private TmsStatementServiceImpl statementService;

    @Resource
    private TmsFeeMapper feeMapper;
    @Resource
    private MPJInterceptorConfig mpjInterceptorConfig; // 单测开启懒加载，注入后才会注册 MPJ 拦截器，解析 typeHandler 字段

    @MockitoBean
    private TmsCustomerAddressService customerAddressService;
    @MockitoBean
    private TmsPriceAgreementService priceAgreementService;
    @MockitoBean
    private AdminUserApi adminUserApi;

    @Test
    public void testConfirmReceipt_ordinary() {
        // 准备参数：月结零担
        Long orderId = createOrder(createCustomer("华东特钢", TmsSettlementMethodEnum.MONTHLY),
                TmsTransportModeEnum.LTL, "6.5", "18", 320, 260000L);
        Long tripId = createTrip(null, createVehicle(null, "30"), createDriver(null, "王师傅"), null, orderId);
        runTrip(tripId);
        TmsFeeDO fee = getFees(orderId, null).get(0);
        assertEquals(Collections.singleton(fee.getId()),
                receiptService.getBlockedFeeIds(Collections.singletonList(fee)));

        // 调用，并断言异常：未上传不能核收；核收后放行入账
        Long receiptId = receiptService.getReceipt(orderId, tripId).getId();
        assertServiceException(() -> confirmReceipt(receiptId), RECEIPT_AUDIT_FAIL_STATUS);
        uploadReceipt(tripId, orderId);
        // 断言
        confirmReceipt(receiptId);
        assertEquals(TmsReceiptStatusEnum.AUDITED.getStatus(), receiptService.getReceipt(receiptId).getStatus());
        assertTrue(receiptService.getBlockedFeeIds(Collections.singletonList(fee)).isEmpty());
    }

    @Test
    public void testConfirmReceipt_bulkLoss() {
        // 准备参数：装 30 吨，收 29.85 吨
        Long tripId = runBulkTrip();
        Long orderId = getOrderId(tripId);
        Long receiptId = uploadReceipt(tripId, orderId, "30", "29.85");

        // 调用
        confirmReceipt(receiptId);
        // 断言：按实收净重生成应收 780000 × 29.85 / 30，短少不自动转异常
        assertEquals(TmsReceiptStatusEnum.AUDITED.getStatus(), receiptService.getReceipt(receiptId).getStatus());
        assertEquals(776100L, getFees(orderId, tripId).get(0).getAmount());
        assertTrue(exceptionService.getExceptionListByOrderId(orderId).isEmpty());
    }

    @Test
    public void testCancelConfirmReceipt_bulk() {
        // 准备参数
        Long tripId = runBulkTrip();
        Long orderId = getOrderId(tripId);
        Long receiptId = uploadReceipt(tripId, orderId, "30", "30");
        confirmReceipt(receiptId);
        assertEquals(1, getFees(orderId, tripId).size());

        // 调用
        receiptService.cancelConfirmReceipt(new TmsReceiptCancelConfirmReqVO().setId(receiptId).setReason("录错"));
        // 断言：应收删除，回到待核收，可再次核收
        assertTrue(getFees(orderId, tripId).isEmpty());
        assertEquals(TmsReceiptStatusEnum.PENDING_AUDIT.getStatus(), receiptService.getReceipt(receiptId).getStatus());
        confirmReceipt(receiptId);
        // 断言：入账后不能反核收
        createStatement(TmsFeeDirectionEnum.RECEIVABLE, TmsPartyTypeEnum.CUSTOMER,
                orderService.getOrder(orderId).getCustomerId(), convertSet(getFees(orderId, tripId), TmsFeeDO::getId));
        assertServiceException(() -> receiptService.cancelConfirmReceipt(new TmsReceiptCancelConfirmReqVO()
                .setId(receiptId).setReason("录错")), RECEIPT_FEE_BILLED);
    }

    @Test
    public void testConfirmReceipt_concurrent() throws Exception {
        // 准备参数
        Long tripId = runBulkTrip();
        Long orderId = getOrderId(tripId);
        Long receiptId = uploadReceipt(tripId, orderId, "30", "30");

        // 调用
        int successCount = runConcurrently(Collections.nCopies(4, () -> confirmReceipt(receiptId)));
        // 断言：只生成一笔应收
        assertEquals(1, successCount);
        assertEquals(1, getFees(orderId, tripId).size());
    }

    @Test
    public void testUploadReceipt_audited() {
        // 准备参数：回单已核收
        Long tripId = runBulkTrip();
        Long orderId = getOrderId(tripId);
        Long receiptId = uploadReceipt(tripId, orderId, "30", "30");
        confirmReceipt(receiptId);

        // 调用，并断言异常：不能覆盖已核收的回单，也不能重复核收、驳回
        assertServiceException(() -> uploadReceipt(tripId, orderId, "30", "20"), RECEIPT_UPLOAD_FAIL_STATUS);
        assertServiceException(() -> confirmReceipt(receiptId), RECEIPT_AUDIT_FAIL_STATUS);
        assertServiceException(() -> receiptService.rejectReceipt(new TmsReceiptRejectReqVO()
                .setId(receiptId).setAuditRemark("照片不清晰"), USER_ID), RECEIPT_AUDIT_FAIL_STATUS);
        // 断言
        assertEquals(0, new BigDecimal("30").compareTo(receiptService.getReceipt(receiptId).getReceiveWeight()));
    }

    private Long runBulkTrip() {
        return runBulkTrip("华东特钢");
    }

    private Long runBulkTrip(String customerName) {
        Long orderId = createOrder(createCustomer(customerName, TmsSettlementMethodEnum.MONTHLY),
                TmsTransportModeEnum.BULK, "30", "0", 0, 780000L);
        Long tripId = createTrip(null, createVehicle(null, "30"), createDriver(null, "王师傅"), null, orderId);
        runTrip(tripId);
        return tripId;
    }

    private Long getOrderId(Long tripId) {
        return tripService.getTripOrderListByTripIds(Collections.singleton(tripId)).get(0).getOrderId();
    }

    @Test
    public void testUploadReceipt_missingWeight() {
        // 准备参数：大宗回单只上传照片，缺少磅单和装卸净重
        Long tripId = runBulkTrip();
        Long orderId = getOrderId(tripId);
        Long id = receiptService.getReceipt(orderId, tripId).getId();

        // 调用
        receiptService.uploadReceipt(new TmsReceiptUploadReqVO().setId(id)
                .setFileUrls(Collections.singletonList("https://static.iocoder.cn/receipt.jpg")));
        // 断言：补齐磅单和装卸净重前，不能进入待核收
        assertEquals(TmsReceiptStatusEnum.PENDING_UPLOAD.getStatus(), receiptService.getReceipt(id).getStatus());
        uploadReceipt(tripId, orderId, "10", "10");
        assertEquals(TmsReceiptStatusEnum.PENDING_AUDIT.getStatus(), receiptService.getReceipt(id).getStatus());
    }

    @Test
    public void testGetReceiptPage_customer() {
        // 准备参数：两个货主各一张回单，其中一张亏吨
        Long tripId1 = runBulkTrip();
        Long orderId1 = getOrderId(tripId1);
        Long receiptId1 = uploadReceipt(tripId1, orderId1, "30", "29.85");
        Long tripId2 = runBulkTrip("其它货主");
        Long orderId2 = getOrderId(tripId2);
        Long receiptId2 = uploadReceipt(tripId2, orderId2, "30", "30");

        // 调用：按货主过滤
        PageResult<TmsReceiptDO> pageResult = receiptService.getReceiptPage(new TmsReceiptPageReqVO()
                .setCustomerId(orderService.getOrder(orderId1).getCustomerId()));
        // 断言：只返回该货主的回单，照片正常解析
        assertEquals(1L, pageResult.getTotal());
        assertEquals(receiptId1, pageResult.getList().get(0).getId());
        assertEquals(Collections.singletonList("https://static.iocoder.cn/receipt.jpg"),
                pageResult.getList().get(0).getFileUrls());
        assertEquals(Collections.singletonList("https://static.iocoder.cn/pound.jpg"),
                pageResult.getList().get(0).getPoundFileUrls());

        // 调用，并断言：货主、亏吨同时过滤
        assertEquals(0L, receiptService.getReceiptPage(new TmsReceiptPageReqVO().setLossOnly(true)
                .setCustomerId(orderService.getOrder(orderId2).getCustomerId())).getTotal());

        // 调用，并断言：按订单号过滤
        assertEquals(Collections.singletonList(receiptId2), convertList(receiptService.getReceiptPage(
                new TmsReceiptPageReqVO().setOrderNo(orderService.getOrder(orderId2).getNo())).getList(),
                TmsReceiptDO::getId));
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
