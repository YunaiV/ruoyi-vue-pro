package cn.iocoder.yudao.module.tms.service.finance.fee;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.biz.system.dict.DictDataCommonApi;
import cn.iocoder.yudao.framework.common.biz.system.dict.dto.DictDataRespDTO;
import cn.iocoder.yudao.framework.dict.core.DictFrameworkUtils;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbAndRedisUnitTest;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.tms.controller.admin.dispatch.trip.vo.TmsTripCreateReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.finance.fee.vo.TmsFeeCreateReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.finance.fee.vo.TmsFeePageReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.finance.fee.vo.TmsFeeSummaryRespVO;
import cn.iocoder.yudao.module.tms.controller.admin.finance.fee.vo.TmsFeeUpdateReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.finance.fee.vo.TmsProfitPageReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.finance.fee.vo.TmsProfitRespVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.cert.vo.TmsCertSaveReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.customer.vo.TmsCustomerSaveReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.driver.vo.TmsDriverSaveReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.vehicle.vo.TmsVehicleSaveReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.order.vo.TmsOrderSaveReqVO;
import cn.iocoder.yudao.module.tms.dal.dataobject.finance.fee.TmsFeeDO;
import cn.iocoder.yudao.module.tms.dal.mysql.finance.fee.TmsFeeMapper;
import cn.iocoder.yudao.module.tms.dal.redis.no.TmsNoRedisDAO;
import cn.iocoder.yudao.module.tms.enums.finance.TmsFeeDirectionEnum;
import cn.iocoder.yudao.module.tms.enums.finance.TmsFeeTypeEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsCertOwnerTypeEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsCertTypeEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsOwnershipTypeEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsSettlementMethodEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsVehicleCategoryEnum;
import cn.iocoder.yudao.module.tms.enums.order.TmsMeasureTypeEnum;
import cn.iocoder.yudao.module.tms.enums.order.TmsOrderSourceTypeEnum;
import cn.iocoder.yudao.module.tms.enums.order.TmsTransportModeEnum;
import cn.iocoder.yudao.module.tms.service.dispatch.trip.TmsTripServiceImpl;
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
import cn.iocoder.yudao.module.tms.service.transit.exception.TmsExceptionService;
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
import java.util.Collections;
import java.util.List;
import java.util.Set;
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
 * {@link TmsFeeServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import({TmsFeeServiceImpl.class, TmsCustomerServiceImpl.class, TmsCarrierServiceImpl.class, TmsCertServiceImpl.class,
        TmsVehicleServiceImpl.class, TmsDriverServiceImpl.class, TmsOrderServiceImpl.class,
        TmsTripServiceImpl.class,
        TmsReceiptServiceImpl.class, TmsStatementServiceImpl.class, TmsProfitServiceImpl.class,
        TmsNoRedisDAO.class, ValidationAutoConfiguration.class})
public class TmsFeeServiceImplTest extends BaseDbAndRedisUnitTest {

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
    private TmsFeeServiceImpl feeService;
    @Resource
    private TmsProfitServiceImpl profitService;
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
    private TmsFeeMapper feeMapper;

    @MockitoBean
    private TmsCustomerAddressService customerAddressService;
    @MockitoBean
    private TmsExceptionService exceptionService;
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
    public void testCreateFee_targetInvalid() {
        // 准备参数
        Long orderId = createOrder();
        Long tripId = createTrip(null, createVehicle(null, "30"), createDriver(null, "王师傅"), null, orderId);

        // 调用，并断言异常：应收必须归属订单；应付在订单、派车单中二选一；金额不能为 0
        assertCreateFeeInvalid(buildFee(TmsFeeDirectionEnum.RECEIVABLE, null, tripId, 1L), "应收费用只能归属到订单");
        assertCreateFeeInvalid(buildFee(TmsFeeDirectionEnum.PAYABLE, orderId, tripId, 1L),
                "应付费用需要在订单、派车单中选择其一");
        assertCreateFeeInvalid(buildFee(TmsFeeDirectionEnum.PAYABLE, null, null, 1L),
                "应付费用需要在订单、派车单中选择其一");
        assertCreateFeeInvalid(buildFee(TmsFeeDirectionEnum.PAYABLE, orderId, null, 0L), "费用金额不能为 0");
    }

    private void assertCreateFeeInvalid(TmsFeeCreateReqVO reqVO, String message) {
        ConstraintViolationException ex = assertThrows(ConstraintViolationException.class,
                () -> feeService.createFee(reqVO));
        assertTrue(ex.getMessage().contains(message));
    }

    @Test
    public void testCreateFee_sharedAllocate() {
        // 准备参数：三单拼车，干线应付 2000 元
        Long customerId = createCustomer("华东特钢", TmsSettlementMethodEnum.CASH);
        Long orderId1 = createOrder(customerId, TmsTransportModeEnum.LTL, "6.5", "18", 320, 260000L);
        Long orderId2 = createOrder(customerId, TmsTransportModeEnum.LTL, "4.2", "12", 80, 180000L);
        Long orderId3 = createOrder(customerId, TmsTransportModeEnum.LTL, "1", "3", 10, 60000L);
        Long tripId = createTrip(null, createVehicle(null, "30"), createDriver(null, "王师傅"), 200000L,
                orderId1, orderId2, orderId3);

        // 调用，并断言：按订单数均摊，尾差 2 分由前两单承担
        assertAllocatedCosts(customerId, Arrays.asList(orderId1, orderId2, orderId3), 66667L, 66667L, 66666L);

        // 调用：新增共享应付
        Long feeId = feeService.createFee(buildFee(TmsFeeDirectionEnum.PAYABLE, null, tripId, 5000L));
        // 断言：实时重新均摊
        assertAllocatedCosts(customerId, Arrays.asList(orderId1, orderId2, orderId3), 68334L, 68333L, 68333L);

        // 调用：改为扣款，共享应付合计为 -100 分
        feeService.updateFee(new TmsFeeUpdateReqVO().setId(feeId).setFeeType(TmsFeeTypeEnum.OTHER.getType())
                .setAmount(-200100L).setOccurTime(LocalDateTime.now()).setRemark("违约扣款"));
        // 断言：合计为负数时，均摊合计仍等于共享应付
        assertAllocatedCosts(customerId, Arrays.asList(orderId1, orderId2, orderId3), -33L, -33L, -34L);

        // 调用
        feeService.deleteFee(feeId);
        // 断言：删除后恢复
        assertAllocatedCosts(customerId, Arrays.asList(orderId1, orderId2, orderId3), 66667L, 66667L, 66666L);
    }

    /**
     * 断言订单的均摊成本，并校验货主维度、汇总的 SQL 口径与逐单计算一致
     *
     * @param customerId 货主编号
     * @param orderIds 订单编号数组
     * @param costs 预期的均摊成本数组
     */
    private void assertAllocatedCosts(Long customerId, List<Long> orderIds, Long... costs) {
        assertEquals(Arrays.asList(costs), convertList(orderIds,
                orderId -> profitService.getOrderProfit(orderId).getAllocatedCost()));
        long total = Arrays.stream(costs).mapToLong(Long::longValue).sum();
        TmsProfitRespVO customerProfit = CollUtil.findOne(profitService.getProfitPage(new TmsProfitPageReqVO()
                .setDimension("customer")).getList(), item -> item.getId().equals(customerId));
        assertEquals(total, customerProfit.getAllocatedCost());
        assertEquals(total, profitService.getProfitStat(null, null).getAllocatedCost());
    }

    @Test
    public void testUpdateFee_tripFreight() {
        // 准备参数：派车生成的干线应付
        Long orderId = createOrder();
        Long tripId = createTrip(null, createVehicle(null, "30"), createDriver(null, "王师傅"), 200000L, orderId);
        Long feeId = getFees(null, tripId).get(0).getId();

        // 调用：重新议价
        feeService.updateFee(new TmsFeeUpdateReqVO().setId(feeId).setFeeType(TmsFeeTypeEnum.FREIGHT.getType())
                .setAmount(180000L).setOccurTime(LocalDateTime.now()).setRemark("重新议价"));
        // 断言：均摊成本同步更新
        assertEquals(180000L, profitService.getOrderProfit(orderId).getAllocatedCost());

        // 调用：删除干线应付
        feeService.deleteFee(feeId);
        // 断言：均摊成本清零
        assertEquals(0L, profitService.getOrderProfit(orderId).getAllocatedCost());
    }

    @Test
    public void testUpdateFee_sourceForbidden() {
        // 准备参数：订单计价生成的应收
        Long feeId = getFees(createOrder(), null).get(0).getId();

        // 调用，并断言异常
        assertServiceException(() -> feeService.updateFee(new TmsFeeUpdateReqVO().setId(feeId)
                .setFeeType(TmsFeeTypeEnum.FREIGHT.getType()).setAmount(1L).setOccurTime(LocalDateTime.now())
                .setRemark("改价")), FEE_UPDATE_FAIL_SOURCE);
        assertServiceException(() -> feeService.deleteFee(feeId), FEE_UPDATE_FAIL_SOURCE);
    }

    @Test
    public void testGetFeeListByOrderIdsOrTripIds() {
        // 准备参数：订单应收、派车单应付各一笔；其它订单的应收，不应该被查到
        Long customerId = createCustomer("华东特钢", TmsSettlementMethodEnum.CASH);
        Long orderId = createOrder(customerId, TmsTransportModeEnum.FTL, "6.5", "18", 320, 260000L);
        createOrder(customerId, TmsTransportModeEnum.FTL, "6.5", "18", 320, 260000L);
        Long tripId = createTrip(null, createVehicle(null, "30"), createDriver(null, "王师傅"), 200000L, orderId);
        Set<Long> orderIds = Collections.singleton(orderId);
        Set<Long> tripIds = Collections.singleton(tripId);

        // 调用，并断言：都为空时，返回空
        assertEquals(0, feeService.getFeeListByOrderIdsOrTripIds(Collections.emptySet(),
                Collections.emptySet()).size());

        // 调用：只有订单编号
        List<TmsFeeDO> orderFees = feeService.getFeeListByOrderIdsOrTripIds(orderIds, Collections.emptySet());
        // 断言：只按订单查询
        assertEquals(1, orderFees.size());
        assertEquals(orderId, orderFees.get(0).getOrderId());

        // 调用：只有派车单编号
        List<TmsFeeDO> tripFees = feeService.getFeeListByOrderIdsOrTripIds(Collections.emptySet(), tripIds);
        // 断言：只按派车单查询
        assertEquals(1, tripFees.size());
        assertEquals(tripId, tripFees.get(0).getTripId());

        // 调用，并断言：都非空时，取并集
        assertEquals(2, feeService.getFeeListByOrderIdsOrTripIds(orderIds, tripIds).size());
    }

    @Test
    public void testGetFeePageAndSummary() {
        // 准备参数：同一订单的补收、扣减各一笔，其中扣减已入账；范围外的补收一笔，不应该被查到
        Long orderId = createOrder();
        LocalDateTime now = LocalDateTime.now();
        Long feeId1 = feeService.createFee(buildFee(TmsFeeDirectionEnum.RECEIVABLE, orderId, null, 5000L));
        Long feeId2 = feeService.createFee(buildFee(TmsFeeDirectionEnum.RECEIVABLE, orderId, null, -2000L));
        feeService.createFee(buildFee(TmsFeeDirectionEnum.RECEIVABLE, orderId, null, 900L)
                .setOccurTime(now.minusDays(2)));
        feeMapper.updateStatementIdByIdsIfAbsent(Collections.singleton(feeId2), 1L);
        TmsFeePageReqVO reqVO = new TmsFeePageReqVO().setOrderNo(orderService.getOrder(orderId).getNo())
                .setDirection(TmsFeeDirectionEnum.RECEIVABLE.getDirection())
                .setFeeType(TmsFeeTypeEnum.OTHER.getType())
                .setOccurTime(new LocalDateTime[]{now.minusHours(1), now.plusHours(1)});

        // 调用，并断言：按订单号、发生时间过滤，编号倒序；汇总正负金额
        assertFeePageAndSummary(reqVO, Arrays.asList(feeId2, feeId1), 5000L, -2000L);

        // 调用，并断言：按是否入账过滤
        assertFeePageAndSummary(reqVO.setBilled(true), Collections.singletonList(feeId2), 0L, -2000L);
        assertFeePageAndSummary(reqVO.setBilled(false), Collections.singletonList(feeId1), 5000L, 0L);

        // 调用，并断言：没有匹配时，汇总为 0
        reqVO.setOccurTime(new LocalDateTime[]{now.plusHours(1), now.plusHours(2)});
        assertFeePageAndSummary(reqVO, Collections.emptyList(), 0L, 0L);
    }

    private void assertFeePageAndSummary(TmsFeePageReqVO reqVO, List<Long> feeIds, Long positiveAmount,
                                         Long deductAmount) {
        assertEquals(feeIds, convertList(feeService.getFeePage(reqVO).getList(), TmsFeeDO::getId));
        TmsFeeSummaryRespVO summary = feeService.getFeeSummary(reqVO);
        assertEquals(feeIds.size(), summary.getCount());
        assertEquals(positiveAmount, summary.getPositiveAmount());
        assertEquals(deductAmount, summary.getDeductAmount());
        assertEquals(positiveAmount + deductAmount, summary.getNetAmount());
    }

    private Long createOrder() {
        return createOrder(createCustomer("华东特钢", TmsSettlementMethodEnum.CASH), TmsTransportModeEnum.FTL,
                "6.5", "18", 320, 260000L);
    }

    private TmsFeeCreateReqVO buildFee(TmsFeeDirectionEnum direction, Long orderId, Long tripId, Long amount) {
        return new TmsFeeCreateReqVO().setDirection(direction.getDirection()).setOrderId(orderId).setTripId(tripId)
                .setFeeType(TmsFeeTypeEnum.OTHER.getType()).setAmount(amount).setOccurTime(LocalDateTime.now())
                .setRemark("过路费");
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

    private List<TmsFeeDO> getFees(Long orderId, Long tripId) {
        return feeMapper.selectList(new LambdaQueryWrapperX<TmsFeeDO>()
                .eqIfPresent(TmsFeeDO::getOrderId, orderId).eqIfPresent(TmsFeeDO::getTripId, tripId)
                .orderByAsc(TmsFeeDO::getId));
    }

}
