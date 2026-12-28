package cn.iocoder.yudao.module.tms.service;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.biz.system.dict.DictDataCommonApi;
import cn.iocoder.yudao.framework.common.biz.system.dict.dto.DictDataRespDTO;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.dict.core.DictFrameworkUtils;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbAndRedisUnitTest;
import cn.iocoder.yudao.module.infra.api.file.FileApi;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import cn.iocoder.yudao.module.tms.controller.admin.dispatch.trip.vo.TmsTripCreateReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.dispatch.trip.vo.TmsTripDepartReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.dispatch.trip.vo.TmsTripStopArriveReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.dispatch.trip.vo.TmsTripStopFinishReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.finance.payment.vo.TmsPaymentCreateReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.finance.statement.vo.TmsStatementConfirmReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.finance.statement.vo.TmsStatementCreateReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.carrier.vo.TmsCarrierSaveReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.cert.vo.TmsCertSaveReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.customer.vo.TmsCustomerSaveReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.driver.vo.TmsDriverSaveReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.partyuser.vo.TmsPartyUserBindReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.vehicle.vo.TmsVehicleSaveReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.order.vo.TmsOrderSaveReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.transit.receipt.vo.TmsReceiptConfirmReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.transit.receipt.vo.TmsReceiptUploadReqVO;
import cn.iocoder.yudao.module.tms.dal.dataobject.dispatch.trip.TmsTripDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.dispatch.trip.TmsTripOrderDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.dispatch.trip.TmsTripStopDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.finance.fee.TmsFeeDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.transit.receipt.TmsReceiptDO;
import cn.iocoder.yudao.module.tms.dal.mysql.finance.fee.TmsFeeMapper;
import cn.iocoder.yudao.module.tms.dal.redis.no.TmsNoRedisDAO;
import cn.iocoder.yudao.module.tms.enums.dispatch.TmsCostAllocateRuleEnum;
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
import cn.iocoder.yudao.module.tms.service.dispatch.cost.TmsCostAllocateServiceImpl;
import cn.iocoder.yudao.module.tms.service.dispatch.trip.TmsTripServiceImpl;
import cn.iocoder.yudao.module.tms.service.finance.fee.TmsFeeServiceImpl;
import cn.iocoder.yudao.module.tms.service.finance.fee.TmsProfitServiceImpl;
import cn.iocoder.yudao.module.tms.service.finance.payment.TmsPaymentServiceImpl;
import cn.iocoder.yudao.module.tms.service.finance.statement.TmsStatementServiceImpl;
import cn.iocoder.yudao.module.tms.service.finance.statement.TmsStatementSettleServiceImpl;
import cn.iocoder.yudao.module.tms.service.home.TmsHomeServiceImpl;
import cn.iocoder.yudao.module.tms.service.md.capacity.TmsCapacityCheckServiceImpl;
import cn.iocoder.yudao.module.tms.service.md.carrier.TmsCarrierServiceImpl;
import cn.iocoder.yudao.module.tms.service.md.cert.TmsCertServiceImpl;
import cn.iocoder.yudao.module.tms.service.md.customer.TmsCustomerAddressServiceImpl;
import cn.iocoder.yudao.module.tms.service.md.customer.TmsCustomerServiceImpl;
import cn.iocoder.yudao.module.tms.service.md.driver.TmsDriverServiceImpl;
import cn.iocoder.yudao.module.tms.service.md.partyuser.TmsPartyUserServiceImpl;
import cn.iocoder.yudao.module.tms.service.md.vehicle.TmsVehicleServiceImpl;
import cn.iocoder.yudao.module.tms.service.order.TmsOrderServiceImpl;
import cn.iocoder.yudao.module.tms.service.order.agreement.TmsPriceAgreementServiceImpl;
import cn.iocoder.yudao.module.tms.service.portal.driver.DriverPortalExceptionServiceImpl;
import cn.iocoder.yudao.module.tms.service.portal.driver.DriverPortalTaskServiceImpl;
import cn.iocoder.yudao.module.tms.service.portal.shipper.ShipperPortalOrderServiceImpl;
import cn.iocoder.yudao.module.tms.service.portal.shipper.ShipperPortalStatementServiceImpl;
import cn.iocoder.yudao.module.tms.service.portal.shipper.ShipperPortalTransitServiceImpl;
import cn.iocoder.yudao.module.tms.service.transit.exception.TmsExceptionServiceImpl;
import cn.iocoder.yudao.module.tms.service.transit.execution.TmsTransitExecutionServiceImpl;
import cn.iocoder.yudao.module.tms.service.transit.receipt.TmsReceiptAuditServiceImpl;
import cn.iocoder.yudao.module.tms.service.transit.receipt.TmsReceiptServiceImpl;
import cn.iocoder.yudao.module.tms.service.transit.track.TmsTrackEventServiceImpl;
import com.github.fppt.jedismock.RedisServer;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.redisson.Redisson;
import org.redisson.api.RedissonClient;
import org.redisson.config.Config;
import org.redisson.spring.data.connection.RedissonConnectionFactory;
import org.springframework.boot.autoconfigure.jackson.JacksonAutoConfiguration;
import org.springframework.boot.autoconfigure.validation.ValidationAutoConfiguration;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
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
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * TMS Service 单元测试的基类：导入模块内的全部 Service，只 Mock 模块外的 Api
 *
 * 单据之间有真实的状态、金额联动，因此使用真实的 Service + 内存 DB 验证，避免 Mock 掩盖联动错误
 *
 * @author 芋道源码
 */
@Import({BaseTmsServiceTest.TmsRedisTestConfiguration.class,
        TmsCustomerServiceImpl.class, TmsCustomerAddressServiceImpl.class, TmsPartyUserServiceImpl.class,
        TmsCarrierServiceImpl.class, TmsCertServiceImpl.class, TmsVehicleServiceImpl.class, TmsDriverServiceImpl.class,
        TmsCapacityCheckServiceImpl.class, TmsOrderServiceImpl.class, TmsPriceAgreementServiceImpl.class,
        TmsTripServiceImpl.class, TmsCostAllocateServiceImpl.class, TmsTransitExecutionServiceImpl.class,
        TmsTrackEventServiceImpl.class, TmsReceiptServiceImpl.class, TmsReceiptAuditServiceImpl.class,
        TmsExceptionServiceImpl.class, TmsFeeServiceImpl.class, TmsProfitServiceImpl.class,
        TmsStatementServiceImpl.class, TmsStatementSettleServiceImpl.class, TmsPaymentServiceImpl.class,
        TmsHomeServiceImpl.class, ShipperPortalOrderServiceImpl.class,
        ShipperPortalTransitServiceImpl.class, ShipperPortalStatementServiceImpl.class,
        DriverPortalTaskServiceImpl.class, DriverPortalExceptionServiceImpl.class,
        TmsNoRedisDAO.class, ValidationAutoConfiguration.class, JacksonAutoConfiguration.class})
public abstract class BaseTmsServiceTest extends BaseDbAndRedisUnitTest {

    /**
     * 操作人用户编号
     */
    protected static final Long USER_ID = 1L;
    /**
     * 租户编号
     */
    protected static final Long TENANT_ID = 1L;
    /**
     * 上海市宝山区
     */
    protected static final Integer AREA_LOAD = 310113;
    /**
     * 江苏省昆山市
     */
    protected static final Integer AREA_UNLOAD = 320583;

    @Resource
    protected TmsCustomerServiceImpl customerService;
    @Resource
    protected TmsPartyUserServiceImpl partyUserService;
    @Resource
    protected TmsCarrierServiceImpl carrierService;
    @Resource
    protected TmsCertServiceImpl certService;
    @Resource
    protected TmsVehicleServiceImpl vehicleService;
    @Resource
    protected TmsDriverServiceImpl driverService;
    @Resource
    protected TmsOrderServiceImpl orderService;
    @Resource
    protected TmsPriceAgreementServiceImpl priceAgreementService;
    @Resource
    protected TmsTripServiceImpl tripService;
    @Resource
    protected TmsCostAllocateServiceImpl costAllocateService;
    @Resource
    protected TmsTransitExecutionServiceImpl transitExecutionService;
    @Resource
    protected TmsReceiptServiceImpl receiptService;
    @Resource
    protected TmsReceiptAuditServiceImpl receiptAuditService;
    @Resource
    protected TmsExceptionServiceImpl exceptionService;
    @Resource
    protected TmsFeeServiceImpl feeService;
    @Resource
    protected TmsProfitServiceImpl profitService;
    @Resource
    protected TmsStatementServiceImpl statementService;
    @Resource
    protected TmsStatementSettleServiceImpl statementSettleService;
    @Resource
    protected TmsPaymentServiceImpl paymentService;

    @Resource
    protected TmsFeeMapper feeMapper;
    @Resource
    private RedisServer redisServer;
    @Resource
    private StringRedisTemplate stringRedisTemplate;

    @MockitoBean
    protected AdminUserApi adminUserApi;
    @MockitoBean
    protected PermissionApi permissionApi;
    @MockitoBean
    protected FileApi fileApi;

    /**
     * 手机号、车牌的递增序号，保证唯一
     */
    private static final AtomicInteger SEQUENCE = new AtomicInteger(1000);

    @DynamicPropertySource
    static void configureRedis(DynamicPropertyRegistry registry) {
        // 由操作系统在启动内嵌 Redis 时分配端口，避免先探测再绑定的竞争。
        registry.add("spring.data.redis.port", () -> 0);
    }

    /**
     * 仅使用本测试上下文启动的 Redis，禁止从外部配置选择连接目标。
     *
     * @author 芋道源码
     */
    @TestConfiguration(proxyBeanMethods = false)
    static class TmsRedisTestConfiguration {

        @Bean(destroyMethod = "shutdown")
        public RedissonClient tmsRedissonClient(RedisServer redisServer) {
            assertTrue(redisServer.isRunning(), "内嵌 Redis 未启动，停止测试");
            Config config = new Config();
            config.useSingleServer().setAddress("redis://127.0.0.1:" + redisServer.getBindPort());
            return Redisson.create(config);
        }

        @Bean
        public RedissonConnectionFactory tmsRedisConnectionFactory(RedissonClient redissonClient) {
            return new RedissonConnectionFactory(redissonClient);
        }

    }

    @BeforeEach
    public void setUpDict() {
        // 校验字典值时不访问 system 模块；业务字典的取值都在 1~9 内
        DictDataCommonApi dictDataApi = mock(DictDataCommonApi.class);
        when(dictDataApi.getDictDataList(anyString())).thenAnswer(invocation -> convertList(
                Arrays.asList("1", "2", "3", "4", "5", "6", "7", "8", "9"), value -> new DictDataRespDTO()
                        .setDictType(invocation.getArgument(0)).setValue(value).setLabel(value)));
        DictFrameworkUtils.init(dictDataApi);
        DictFrameworkUtils.clearCache();
    }

    @BeforeEach
    public void setUpUser() {
        assertTrue(redisServer.isRunning(), "内嵌 Redis 未启动，停止测试");
        loginUser(USER_ID);
        when(adminUserApi.getUser(anyLong())).thenAnswer(invocation -> new AdminUserRespDTO()
                .setId(invocation.getArgument(0)).setNickname("用户" + invocation.getArgument(0))
                .setStatus(CommonStatusEnum.ENABLE.getStatus()));
    }

    @AfterEach
    public void clearUserAndRedis() {
        SecurityContextHolder.clearContext();
        TenantContextHolder.clear();
        if (redisServer.isRunning()) {
            stringRedisTemplate.delete(stringRedisTemplate.keys("tms:*"));
        }
    }

    protected void loginUser(Long userId) {
        TenantContextHolder.setTenantId(TENANT_ID);
        LoginUser loginUser = new LoginUser().setId(userId).setUserType(UserTypeEnum.ADMIN.getValue());
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(loginUser, null, Collections.emptyList()));
    }

    protected Long createCustomer(String name, TmsSettlementMethodEnum settlementMethod) {
        return customerService.createCustomer(new TmsCustomerSaveReqVO().setName(name)
                .setSettlementMethod(settlementMethod.getMethod())
                .setAccountPeriodDays(settlementMethod == TmsSettlementMethodEnum.MONTHLY ? 30 : 0)
                .setStatus(CommonStatusEnum.ENABLE.getStatus()));
    }

    protected Long createCarrier(String name, TmsSettlementMethodEnum settlementMethod) {
        Long carrierId = carrierService.createCarrier(new TmsCarrierSaveReqVO().setName(name)
                .setCarrierType(1).setContactName("陈经理")
                .setContactMobile("13800000000").setSettlementMethod(settlementMethod.getMethod())
                .setAccountPeriodDays(settlementMethod == TmsSettlementMethodEnum.MONTHLY ? 30 : 0)
                .setStatus(CommonStatusEnum.ENABLE.getStatus()));
        createCert(TmsCertOwnerTypeEnum.CARRIER, carrierId, TmsCertTypeEnum.CARRIER_LICENSE,
                LocalDate.now().plusYears(1));
        return carrierId;
    }

    protected Long createVehicle(Long carrierId, String loadWeight) {
        Long vehicleId = createVehicleWithoutCert(carrierId, loadWeight);
        for (TmsCertTypeEnum type : Arrays.asList(TmsCertTypeEnum.VEHICLE_LICENSE, TmsCertTypeEnum.VEHICLE_TRANSPORT,
                TmsCertTypeEnum.VEHICLE_COMPULSORY, TmsCertTypeEnum.VEHICLE_COMMERCIAL)) {
            createCert(TmsCertOwnerTypeEnum.VEHICLE, vehicleId, type, LocalDate.now().plusYears(1));
        }
        return vehicleId;
    }

    protected Long createVehicleWithoutCert(Long carrierId, String loadWeight) {
        return vehicleService.createVehicle(new TmsVehicleSaveReqVO().setPlateNo("沪B8" + SEQUENCE.incrementAndGet())
                .setPlateColor(2)
                .setVehicleCategory(TmsVehicleCategoryEnum.MAIN.getCategory())
                .setOwnershipType(getOwnershipType(carrierId)).setCarrierId(carrierId)
                .setVehicleType(4).setLoadWeight(new BigDecimal(loadWeight))
                .setLoadVolume(new BigDecimal("100")).setStatus(CommonStatusEnum.ENABLE.getStatus()));
    }

    protected Long createDriver(Long carrierId, String name) {
        Long driverId = driverService.createDriver(new TmsDriverSaveReqVO().setName(name)
                .setMobile("1380000" + SEQUENCE.incrementAndGet()).setOwnershipType(getOwnershipType(carrierId))
                .setCarrierId(carrierId).setLicenseType("A2").setStatus(CommonStatusEnum.ENABLE.getStatus()));
        createCert(TmsCertOwnerTypeEnum.DRIVER, driverId, TmsCertTypeEnum.DRIVER_LICENSE, LocalDate.now().plusYears(1));
        createCert(TmsCertOwnerTypeEnum.DRIVER, driverId, TmsCertTypeEnum.DRIVER_QUALIFICATION,
                LocalDate.now().plusYears(1));
        return driverId;
    }

    protected Long createCert(TmsCertOwnerTypeEnum ownerType, Long ownerId, TmsCertTypeEnum type,
                              LocalDate expireDate) {
        return certService.createCert(new TmsCertSaveReqVO().setOwnerType(ownerType.getType()).setOwnerId(ownerId)
                .setCertificateType(type.getType()).setStartDate(LocalDate.now().minusYears(2))
                .setExpireDate(expireDate));
    }

    private Integer getOwnershipType(Long carrierId) {
        return (carrierId == null ? TmsOwnershipTypeEnum.SELF : TmsOwnershipTypeEnum.OUTSOURCE).getType();
    }

    protected Long bindPartyUser(TmsPartyTypeEnum partyType, Long partyId, Long userId) {
        return partyUserService.bindPartyUser(new TmsPartyUserBindReqVO().setPartyType(partyType.getType())
                .setPartyId(partyId).setUserId(userId));
    }

    protected TmsOrderSaveReqVO buildOrder(Long customerId, TmsTransportModeEnum mode, String weight, String volume,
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

    protected Long createOrder(Long customerId, TmsTransportModeEnum mode, String weight, String volume,
                               Integer count, Long receivableAmount) {
        return orderService.createOrder(buildOrder(customerId, mode, weight, volume, count, receivableAmount),
                TmsOrderSourceTypeEnum.MANUAL);
    }

    protected TmsTripCreateReqVO buildTrip(Long carrierId, Long vehicleId, Long driverId, Long payableAmount,
                                           Long... orderIds) {
        return new TmsTripCreateReqVO().setCarrierId(carrierId).setVehicleId(vehicleId).setDriverId(driverId)
                .setPlanDepartTime(LocalDateTime.now().plusHours(1)).setPayableAmount(payableAmount)
                .setCostAllocateRule(TmsCostAllocateRuleEnum.WEIGHT.getRule()).setConfirmWarnings(true)
                .setOrders(convertList(Arrays.asList(orderIds), orderId -> new TmsTripCreateReqVO.Order()
                        .setOrderId(orderId).setLoadedMeasure(orderService.getOrder(orderId).getPlannedMeasure())));
    }

    protected Long createTrip(Long carrierId, Long vehicleId, Long driverId, Long payableAmount, Long... orderIds) {
        return tripService.createTrip(buildTrip(carrierId, vehicleId, driverId, payableAmount, orderIds));
    }

    protected TmsTripDO getTrip(Long tripId) {
        return tripService.getTrip(tripId);
    }

    protected TmsTripOrderDO getTripOrder(Long tripId, Long orderId) {
        return tripService.validateTripOrderExists(tripId, orderId);
    }

    protected List<TmsTripStopDO> getTripStops(Long tripId) {
        return tripService.getTripStopListByTripIds(Collections.singleton(tripId));
    }

    protected void departTrip(Long tripId) {
        transitExecutionService.departTrip(USER_ID, new TmsTripDepartReqVO().setId(tripId).setRemark("电话确认"));
    }

    protected void arriveStop(Long stopId) {
        transitExecutionService.arriveTripStop(USER_ID, new TmsTripStopArriveReqVO().setStopId(stopId)
                .setConfirmSkip(false).setRemark("电话确认"));
    }

    protected void finishStop(Long stopId) {
        transitExecutionService.finishTripStop(USER_ID, new TmsTripStopFinishReqVO().setStopId(stopId)
                .setRemark("电话确认"));
    }

    /**
     * 发车，并按顺序完成全部站点
     *
     * @param tripId 派车单编号
     */
    protected void runTrip(Long tripId) {
        departTrip(tripId);
        getTripStops(tripId).forEach(stop -> {
            arriveStop(stop.getId());
            finishStop(stop.getId());
        });
    }

    protected Long uploadReceipt(Long tripId, Long orderId) {
        return uploadReceipt(tripId, orderId, null, null, null);
    }

    protected Long uploadReceipt(Long tripId, Long orderId, String loadWeight, String receiveWeight,
                                 String lossTolerance) {
        Long receiptId = receiptService.getReceipt(orderId, tripId).getId();
        TmsReceiptUploadReqVO reqVO = new TmsReceiptUploadReqVO().setId(receiptId)
                .setFileUrls(Collections.singletonList("https://static.iocoder.cn/receipt.jpg"));
        if (loadWeight != null) {
            reqVO.setPoundFileUrls(Collections.singletonList("https://static.iocoder.cn/pound.jpg"))
                    .setLoadWeight(new BigDecimal(loadWeight)).setReceiveWeight(new BigDecimal(receiveWeight))
                    .setLossTolerance(new BigDecimal(lossTolerance));
        }
        receiptService.uploadReceipt(reqVO);
        return receiptId;
    }

    protected Long confirmReceipt(Long receiptId) {
        TmsReceiptDO receipt = receiptService.getReceipt(receiptId);
        return receiptAuditService.confirmReceipt(USER_ID, new TmsReceiptConfirmReqVO().setId(receiptId)
                .setLoadWeight(receipt.getLoadWeight()).setReceiveWeight(receipt.getReceiveWeight()));
    }

    protected List<TmsFeeDO> getFees(Long orderId, Long tripId) {
        return feeMapper.selectList(new LambdaQueryWrapperX<TmsFeeDO>()
                .eqIfPresent(TmsFeeDO::getOrderId, orderId).eqIfPresent(TmsFeeDO::getTripId, tripId)
                .orderByAsc(TmsFeeDO::getId));
    }

    protected Long createStatement(TmsFeeDirectionEnum direction, TmsPartyTypeEnum partyType, Long partyId,
                                   Collection<Long> feeIds) {
        return statementService.createStatement(new TmsStatementCreateReqVO().setDirection(direction.getDirection())
                .setPartyType(partyType.getType()).setPartyId(partyId).setPeriodStart(LocalDate.now().minusMonths(1))
                .setPeriodEnd(LocalDate.now().plusDays(1)).setFeeIds(new ArrayList<>(feeIds)));
    }

    protected void confirmStatement(Long statementId) {
        statementSettleService.confirmStatement(USER_ID, new TmsStatementConfirmReqVO().setId(statementId)
                .setExpectedNetAmount(statementService.getStatement(statementId).getNetAmount()));
    }

    protected Long createConfirmedStatement(TmsFeeDirectionEnum direction, TmsPartyTypeEnum partyType, Long partyId,
                                            Collection<Long> feeIds) {
        Long statementId = createStatement(direction, partyType, partyId, feeIds);
        confirmStatement(statementId);
        return statementId;
    }

    protected TmsPaymentCreateReqVO buildPayment(TmsFeeDirectionEnum direction, TmsPartyTypeEnum partyType,
                                                 Long partyId, Map<Long, Long> statementAmountMap) {
        return new TmsPaymentCreateReqVO().setDirection(direction.getDirection()).setPartyType(partyType.getType())
                .setPartyId(partyId).setPaymentMethod(1)
                .setPaymentTime(LocalDateTime.now().minusMinutes(1))
                .setAmount(statementAmountMap.values().stream().mapToLong(Long::longValue).sum())
                .setItems(convertList(statementAmountMap.entrySet(), entry -> new TmsPaymentCreateReqVO.Item()
                        .setStatementId(entry.getKey()).setAmount(entry.getValue())));
    }

    /**
     * 并发执行多个任务，返回成功的数量
     *
     * @param tasks 任务数组
     * @return 成功的数量
     */
    protected int runConcurrently(List<Runnable> tasks) throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(tasks.size());
        CountDownLatch startLatch = new CountDownLatch(1);
        AtomicInteger successCount = new AtomicInteger();
        List<Future<?>> futures = new ArrayList<>();
        try {
            for (Runnable task : tasks) {
                futures.add(executor.submit(() -> {
                    loginUser(USER_ID);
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
                    // 只允许业务异常、唯一键冲突，其它异常需要暴露
                    assertTrue(ex.getCause() instanceof ServiceException || ex.getCause() instanceof DuplicateKeyException,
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
