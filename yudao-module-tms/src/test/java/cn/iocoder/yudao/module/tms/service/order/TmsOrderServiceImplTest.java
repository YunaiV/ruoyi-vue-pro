package cn.iocoder.yudao.module.tms.service.order;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.biz.system.dict.DictDataCommonApi;
import cn.iocoder.yudao.framework.common.biz.system.dict.dto.DictDataRespDTO;
import cn.iocoder.yudao.framework.dict.core.DictFrameworkUtils;
import cn.iocoder.yudao.framework.ip.core.utils.AreaUtils;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbAndRedisUnitTest;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.tms.controller.admin.dispatch.trip.vo.TmsTripCancelReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.dispatch.trip.vo.TmsTripCreateReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.cert.vo.TmsCertSaveReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.customer.vo.TmsCustomerSaveReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.driver.vo.TmsDriverSaveReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.vehicle.vo.TmsVehicleSaveReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.order.vo.TmsOrderAcceptReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.order.vo.TmsOrderCancelReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.order.vo.TmsOrderImportExcelVO;
import cn.iocoder.yudao.module.tms.controller.admin.order.vo.TmsOrderImportRespVO;
import cn.iocoder.yudao.module.tms.controller.admin.order.vo.TmsOrderPageReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.order.vo.TmsOrderSaveReqVO;
import cn.iocoder.yudao.module.tms.dal.dataobject.dispatch.trip.TmsTripDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.finance.fee.TmsFeeDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.order.TmsOrderDO;
import cn.iocoder.yudao.module.tms.dal.mysql.finance.fee.TmsFeeMapper;
import cn.iocoder.yudao.module.tms.dal.redis.no.TmsNoRedisDAO;
import cn.iocoder.yudao.module.tms.enums.md.TmsCertOwnerTypeEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsCertTypeEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsOwnershipTypeEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsSettlementMethodEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsVehicleCategoryEnum;
import cn.iocoder.yudao.module.tms.enums.order.TmsMeasureTypeEnum;
import cn.iocoder.yudao.module.tms.enums.order.TmsOrderSourceTypeEnum;
import cn.iocoder.yudao.module.tms.enums.order.TmsOrderStatusEnum;
import cn.iocoder.yudao.module.tms.enums.order.TmsTransportModeEnum;
import cn.iocoder.yudao.module.tms.service.dispatch.trip.TmsTripServiceImpl;
import cn.iocoder.yudao.module.tms.service.finance.fee.TmsFeeServiceImpl;
import cn.iocoder.yudao.module.tms.service.finance.statement.TmsStatementServiceImpl;
import cn.iocoder.yudao.module.tms.service.md.carrier.TmsCarrierServiceImpl;
import cn.iocoder.yudao.module.tms.service.md.cert.TmsCertServiceImpl;
import cn.iocoder.yudao.module.tms.service.md.customer.TmsCustomerAddressService;
import cn.iocoder.yudao.module.tms.service.md.customer.TmsCustomerServiceImpl;
import cn.iocoder.yudao.module.tms.service.md.driver.TmsDriverServiceImpl;
import cn.iocoder.yudao.module.tms.service.md.partyuser.TmsPartyUserService;
import cn.iocoder.yudao.module.tms.service.md.vehicle.TmsVehicleServiceImpl;
import cn.iocoder.yudao.module.tms.service.order.agreement.TmsPriceAgreementService;
import cn.iocoder.yudao.module.tms.service.transit.exception.TmsExceptionServiceImpl;
import cn.iocoder.yudao.module.tms.service.transit.receipt.TmsReceiptServiceImpl;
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
import java.util.Arrays;
import java.util.List;
import java.util.Map;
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
 * {@link TmsOrderServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import({TmsOrderServiceImpl.class, TmsCustomerServiceImpl.class, TmsCarrierServiceImpl.class, TmsCertServiceImpl.class,
        TmsVehicleServiceImpl.class, TmsDriverServiceImpl.class, TmsTripServiceImpl.class,
        TmsReceiptServiceImpl.class,
        TmsExceptionServiceImpl.class, TmsFeeServiceImpl.class, TmsStatementServiceImpl.class,
        TmsNoRedisDAO.class, ValidationAutoConfiguration.class})
public class TmsOrderServiceImplTest extends BaseDbAndRedisUnitTest {

    /**
     * 上海市宝山区
     */
    private static final Integer AREA_LOAD = 310113;
    /**
     * 江苏省昆山市
     */
    private static final Integer AREA_UNLOAD = 320583;
    /**
     * 不存在的地区编号
     */
    private static final Integer AREA_NOT_EXISTS_ID = 999999;
    /**
     * 手机号、车牌的递增序号，保证唯一
     */
    private static final AtomicInteger SEQUENCE = new AtomicInteger(1000);

    @Resource
    private TmsOrderServiceImpl orderService;
    @Resource
    private TmsCustomerServiceImpl customerService;
    @Resource
    private TmsCertServiceImpl certService;
    @Resource
    private TmsVehicleServiceImpl vehicleService;
    @Resource
    private TmsDriverServiceImpl driverService;
    @Resource
    private TmsTripServiceImpl tripService;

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
    public void testCreateOrder_success() {
        // 准备参数
        Long customerId = createCustomer("华东特钢", TmsSettlementMethodEnum.MONTHLY);
        TmsOrderSaveReqVO reqVO = buildOrder(customerId, TmsTransportModeEnum.LTL, "4.2", "12", 80, 260000L);
        reqVO.getItems().add(new TmsOrderSaveReqVO.Item().setGoodsName("冷轧板").setCount(20)
                .setWeight(new BigDecimal("1.8")).setVolume(new BigDecimal("3")));

        // 调用
        Long orderId = orderService.createOrder(reqVO, TmsOrderSourceTypeEnum.MANUAL);
        // 断言：直接进入待调度，汇总计划量，生成一笔应收运费
        TmsOrderDO order = orderService.getOrder(orderId);
        assertEquals(TmsOrderStatusEnum.PENDING_DISPATCH.getStatus(), order.getStatus());
        assertEquals(100, order.getPlannedCount());
        assertEquals(0, new BigDecimal("6").compareTo(order.getPlannedMeasure()));
        assertEquals(TmsSettlementMethodEnum.MONTHLY.getMethod(), order.getSettlementMethod());
        List<TmsFeeDO> fees = getFees(orderId, null);
        assertEquals(1, fees.size());
        assertEquals(260000L, fees.get(0).getAmount());
        assertTrue(fees.get(0).getNeedReceiptStatus());
    }

    @Test
    public void testCreateOrder_bulkWithoutFee() {
        // 准备参数
        Long customerId = createCustomer("华东特钢", TmsSettlementMethodEnum.MONTHLY);

        // 调用
        Long orderId = createOrder(customerId, TmsTransportModeEnum.BULK, "100", "0", 0, 780000L);
        // 断言：大宗在回单核收时才生成应收
        assertTrue(getFees(orderId, null).isEmpty());
    }

    @Test
    public void testCreateOrder_bulkMeasureInvalid() {
        // 准备参数：大宗的主计量只能是重量
        Long customerId = createCustomer("华东特钢", TmsSettlementMethodEnum.MONTHLY);
        TmsOrderSaveReqVO reqVO = buildOrder(customerId, TmsTransportModeEnum.BULK, "100", "50", 10, 1L)
                .setMeasureType(TmsMeasureTypeEnum.VOLUME.getType());

        // 调用，并断言异常
        ConstraintViolationException ex = assertThrows(ConstraintViolationException.class,
                () -> orderService.createOrder(reqVO, TmsOrderSourceTypeEnum.MANUAL));
        // 断言
        assertTrue(ex.getMessage().contains("大宗订单的主计量需要是重量"));
    }

    @Test
    public void testCreateOrder_shipperPendingAccept() {
        // 准备参数
        Long customerId = createCustomer("华东特钢", TmsSettlementMethodEnum.CASH);

        // 调用
        Long orderId = orderService.createOrder(buildOrder(customerId, TmsTransportModeEnum.FTL, "10", "20", 5, null),
                TmsOrderSourceTypeEnum.SHIPPER);
        // 断言：货主自建先入待受理，不生成应收；受理后进入待调度，并生成应收
        assertEquals(TmsOrderStatusEnum.PENDING_ACCEPT.getStatus(), orderService.getOrder(orderId).getStatus());
        assertTrue(getFees(orderId, null).isEmpty());
        orderService.acceptOrder(new TmsOrderAcceptReqVO().setId(orderId).setReceivableAmount(300000L));
        assertEquals(TmsOrderStatusEnum.PENDING_DISPATCH.getStatus(), orderService.getOrder(orderId).getStatus());
        assertEquals(300000L, getFees(orderId, null).get(0).getAmount());
        assertServiceException(() -> orderService.acceptOrder(new TmsOrderAcceptReqVO().setId(orderId)),
                ORDER_ACCEPT_FAIL_STATUS);
    }

    @Test
    public void testCreateOrder_areaInvalid() {
        // 准备参数
        Long customerId = createCustomer("华东特钢", TmsSettlementMethodEnum.CASH);
        TmsOrderSaveReqVO reqVO = buildOrder(customerId, TmsTransportModeEnum.FTL, "10", "20", 5, 300000L)
                .setSenderAreaId(AREA_NOT_EXISTS_ID).setReceiverAreaId(AREA_NOT_EXISTS_ID);

        // 调用，并断言异常
        ConstraintViolationException ex = assertThrows(ConstraintViolationException.class,
                () -> orderService.createOrder(reqVO, TmsOrderSourceTypeEnum.MANUAL));
        // 断言
        assertTrue(ex.getMessage().contains("发货地区不存在"));
        assertTrue(ex.getMessage().contains("收货地区不存在"));
    }

    @Test
    public void testGetOrderPage() {
        // 准备参数：同货主两个订单，其中一个已取消；其它货主一个订单，不应该被查到
        Long customerId = createCustomer("华东特钢", TmsSettlementMethodEnum.CASH);
        Long orderId1 = createOrder(customerId, TmsTransportModeEnum.LTL, "5", "3", 10, 100000L);
        Long orderId2 = createOrder(customerId, TmsTransportModeEnum.LTL, "5", "3", 10, 100000L);
        orderService.cancelOrder(new TmsOrderCancelReqVO().setId(orderId2).setCancelReason("货主取消"));
        createOrder(createCustomer("江南电子", TmsSettlementMethodEnum.CASH), TmsTransportModeEnum.LTL, "5", "3", 10,
                100000L);
        Integer activeStatus = orderService.getOrder(orderId1).getStatus();
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime[] createTime = new LocalDateTime[]{now.minusHours(1), now.plusHours(1)};
        TmsOrderPageReqVO reqVO = new TmsOrderPageReqVO().setCustomerId(customerId).setCreateTime(createTime);

        // 调用，并断言：按货主、创建时间过滤，编号倒序
        assertEquals(Arrays.asList(orderId2, orderId1), getOrderPageIds(reqVO));

        // 调用，并断言：按状态统计
        Map<Integer, Long> statusCounts = orderService.getOrderStatusCount(reqVO);
        assertEquals(1L, statusCounts.get(activeStatus));
        assertEquals(1L, statusCounts.get(TmsOrderStatusEnum.CANCELED.getStatus()));
        assertEquals(2L, statusCounts.values().stream().mapToLong(Long::longValue).sum());

        // 调用，并断言：列表按状态过滤，状态统计不受影响
        reqVO.setStatus(activeStatus);
        assertEquals(Arrays.asList(orderId1), getOrderPageIds(reqVO));
        assertEquals(statusCounts, orderService.getOrderStatusCount(reqVO));

        // 调用，并断言：按订单号过滤，与其它条件取交集
        reqVO.setStatus(null).setOrderNo(orderService.getOrder(orderId2).getNo());
        assertEquals(Arrays.asList(orderId2), getOrderPageIds(reqVO));

        // 调用，并断言：创建时间不在范围内，查询不到
        reqVO.setOrderNo(null).setCreateTime(new LocalDateTime[]{now.plusHours(1), now.plusHours(2)});
        assertEquals(0, getOrderPageIds(reqVO).size());
        assertEquals(0L, orderService.getOrderStatusCount(reqVO).values().stream().mapToLong(Long::longValue).sum());
    }

    private List<Long> getOrderPageIds(TmsOrderPageReqVO reqVO) {
        return convertList(orderService.getOrderPage(reqVO).getList(), TmsOrderDO::getId);
    }

    @Test
    public void testValidateOrderNoUnique() {
        // 准备参数
        Long orderId = createOrder(createCustomer("华东特钢", TmsSettlementMethodEnum.CASH),
                TmsTransportModeEnum.FTL, "10", "20", 5, 300000L);
        String no = orderService.getOrder(orderId).getNo();

        // 调用：排除自身时，不报错
        orderService.validateOrderNoUnique(orderId, no);
        // 调用，并断言异常：单号重复
        assertServiceException(() -> orderService.validateOrderNoUnique(null, no), ORDER_NO_DUPLICATE, no);
    }

    @Test
    public void testUpdateOrder_dispatchedOnlyRemark() {
        // 准备参数：已派车的订单
        Long customerId = createCustomer("华东特钢", TmsSettlementMethodEnum.CASH);
        Long orderId = createOrder(customerId, TmsTransportModeEnum.FTL, "10", "20", 5, 300000L);
        createTrip(null, createVehicle(null, "30"), createDriver(null, "王师傅"), null, orderId);

        // 调用
        orderService.updateOrder(buildOrder(customerId, TmsTransportModeEnum.FTL, "99", "99", 99, 1L)
                .setId(orderId).setRemark("改备注"));
        // 断言：只更新备注，重量、金额不变
        TmsOrderDO order = orderService.getOrder(orderId);
        assertEquals("改备注", order.getRemark());
        assertEquals(0, BigDecimal.TEN.compareTo(order.getPlannedWeight()));
        assertEquals(300000L, order.getReceivableAmount());
    }

    @Test
    public void testCancelOrder_success() {
        // 准备参数
        Long orderId = createOrder(createCustomer("华东特钢", TmsSettlementMethodEnum.CASH),
                TmsTransportModeEnum.FTL, "10", "20", 5, 300000L);

        // 调用
        orderService.cancelOrder(new TmsOrderCancelReqVO().setId(orderId).setCancelReason("计划变更"));
        // 断言：应收运费同步作废，重复取消报错
        assertEquals(TmsOrderStatusEnum.CANCELED.getStatus(), orderService.getOrder(orderId).getStatus());
        assertTrue(getFees(orderId, null).isEmpty());
        assertServiceException(() -> orderService.cancelOrder(new TmsOrderCancelReqVO().setId(orderId)
                .setCancelReason("计划变更")), ORDER_CANCEL_FAIL_STATUS);
    }

    @Test
    public void testCancelOrder_activeTrip() {
        // 准备参数：已全部派车的订单
        Long orderId = createOrder(createCustomer("华东特钢", TmsSettlementMethodEnum.CASH),
                TmsTransportModeEnum.FTL, "10", "20", 5, 300000L);
        Long tripId = createTrip(null, createVehicle(null, "30"), createDriver(null, "王师傅"), null, orderId);

        // 调用，并断言异常：列出占用的派车单号
        assertServiceException(() -> orderService.cancelOrder(new TmsOrderCancelReqVO().setId(orderId)
                .setCancelReason("计划变更")), ORDER_CANCEL_FAIL_TRIP, getTrip(tripId).getNo());
        // 断言：订单和应收不变
        assertEquals(TmsOrderStatusEnum.DISPATCHED.getStatus(), orderService.getOrder(orderId).getStatus());
        assertEquals(1, getFees(orderId, null).size());
        // 断言：作废派车单后可以取消
        tripService.cancelTrip(new TmsTripCancelReqVO().setId(tripId).setReason("计划变更"));
        orderService.cancelOrder(new TmsOrderCancelReqVO().setId(orderId).setCancelReason("计划变更"));
        assertEquals(TmsOrderStatusEnum.CANCELED.getStatus(), orderService.getOrder(orderId).getStatus());
    }

    @Test
    public void testCancelOrder_settleRemaining() {
        // 准备参数：100 吨大宗，只派了 60 吨
        Long orderId = createOrder(createCustomer("华东特钢", TmsSettlementMethodEnum.CASH),
                TmsTransportModeEnum.BULK, "100", "0", 0, 780000L);
        TmsTripCreateReqVO tripReqVO = buildTrip(null, createVehicle(null, "80"), createDriver(null, "王师傅"),
                null, orderId);
        tripReqVO.getOrders().get(0).setLoadedMeasure(new BigDecimal("60"));
        tripService.createTrip(tripReqVO);
        assertEquals(TmsOrderStatusEnum.PART_DISPATCHED.getStatus(), orderService.getOrder(orderId).getStatus());

        // 调用
        orderService.cancelOrder(new TmsOrderCancelReqVO().setId(orderId).setCancelReason("货源不足"));
        // 断言：计划主计量回写为已派量，计划重量保留用于单价折算
        TmsOrderDO order = orderService.getOrder(orderId);
        assertEquals(TmsOrderStatusEnum.DISPATCHED.getStatus(), order.getStatus());
        assertEquals(0, new BigDecimal("60").compareTo(order.getPlannedMeasure()));
        assertEquals(0, new BigDecimal("100").compareTo(order.getPlannedWeight()));
    }

    @Test
    public void testImportOrderList() {
        // 准备参数：两行同一外部单号、一行货主不存在、一行缺少收货方
        String customerCode = customerService.getCustomer(
                createCustomer("华东特钢", TmsSettlementMethodEnum.CASH)).getCode();
        List<TmsOrderImportExcelVO> list = Arrays.asList(buildImportRow(customerCode, "CK001"),
                buildImportRow(customerCode, "CK001"), buildImportRow("NOT_EXISTS", "CK002"),
                buildImportRow(customerCode, "CK003").setReceiverName(null));

        // 调用
        TmsOrderImportRespVO result = orderService.importOrderList(list);
        // 断言：同一外部单号合并为一单，失败按行号返回
        assertEquals(1, result.getSuccessOrderCount());
        assertEquals(2, result.getSuccessRowCount());
        assertEquals(CollUtil.newHashSet(4, 5), result.getFailureReasons().keySet());
        // 断言：重复导入时跳过
        TmsOrderImportRespVO repeatResult = orderService.importOrderList(list.subList(0, 2));
        assertEquals(0, repeatResult.getSuccessOrderCount());
        assertEquals(1, repeatResult.getSkipOrderCount());
    }

    private TmsOrderImportExcelVO buildImportRow(String customerCode, String sourceNo) {
        return new TmsOrderImportExcelVO().setCustomerCode(customerCode).setSourceNo(sourceNo)
                .setTransportMode(TmsTransportModeEnum.LTL.getMode())
                .setMeasureType(TmsMeasureTypeEnum.WEIGHT.getType()).setSenderName("宝钢一号库")
                .setSenderMobile("13800001024").setSenderArea(AreaUtils.format(AREA_LOAD, "/"))
                .setSenderAddress("富锦路 888 号").setReceiverName("昆山总装厂").setReceiverMobile("13800002048")
                .setReceiverArea(AreaUtils.format(AREA_UNLOAD, "/")).setReceiverAddress("花桥大道 1 号")
                .setGoodsName("热轧卷板").setCount(10).setWeight(new BigDecimal("3")).setVolume(new BigDecimal("5"))
                .setFreight(new BigDecimal("1200.50"));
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

    private List<TmsFeeDO> getFees(Long orderId, Long tripId) {
        return feeMapper.selectList(new LambdaQueryWrapperX<TmsFeeDO>()
                .eqIfPresent(TmsFeeDO::getOrderId, orderId).eqIfPresent(TmsFeeDO::getTripId, tripId)
                .orderByAsc(TmsFeeDO::getId));
    }

}
