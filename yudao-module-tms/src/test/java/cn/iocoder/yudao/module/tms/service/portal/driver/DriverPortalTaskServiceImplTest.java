package cn.iocoder.yudao.module.tms.service.portal.driver;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbAndRedisUnitTest;
import cn.iocoder.yudao.module.infra.api.file.FileApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.tms.controller.admin.dispatch.trip.vo.TmsTripCreateReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.cert.vo.TmsCertSaveReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.customer.vo.TmsCustomerSaveReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.driver.vo.TmsDriverSaveReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.partyuser.vo.TmsPartyUserBindReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.vehicle.vo.TmsVehicleSaveReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.order.vo.TmsOrderSaveReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.portal.driver.vo.DriverPortalExceptionCreateReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.portal.driver.vo.DriverPortalExceptionPageReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.portal.driver.vo.DriverPortalPodSubmitReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.portal.driver.vo.DriverPortalStopArriveReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.portal.driver.vo.DriverPortalStopCompleteReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.portal.driver.vo.DriverPortalTaskDepartReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.portal.driver.vo.DriverPortalTaskPageReqVO;
import cn.iocoder.yudao.module.tms.dal.dataobject.dispatch.trip.TmsTripDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.dispatch.trip.TmsTripStopDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.transit.receipt.TmsReceiptDO;
import cn.iocoder.yudao.module.tms.dal.redis.no.TmsNoRedisDAO;
import cn.iocoder.yudao.module.tms.enums.dispatch.TmsTripStatusEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsCertOwnerTypeEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsCertTypeEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsOwnershipTypeEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsPartyTypeEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsSettlementMethodEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsVehicleCategoryEnum;
import cn.iocoder.yudao.module.tms.enums.order.TmsMeasureTypeEnum;
import cn.iocoder.yudao.module.tms.enums.order.TmsOrderSourceTypeEnum;
import cn.iocoder.yudao.module.tms.enums.order.TmsTransportModeEnum;
import cn.iocoder.yudao.module.tms.enums.transit.TmsExceptionReportSourceEnum;
import cn.iocoder.yudao.module.tms.enums.transit.TmsExceptionTypeEnum;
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
import cn.iocoder.yudao.module.tms.service.transit.receipt.TmsReceiptServiceImpl;
import cn.iocoder.yudao.module.tms.service.transit.track.TmsTrackEventServiceImpl;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.tms.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

/**
 * {@link DriverPortalTaskServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import({DriverPortalTaskServiceImpl.class, TmsCustomerServiceImpl.class, TmsPartyUserServiceImpl.class,
        TmsCarrierServiceImpl.class, TmsCertServiceImpl.class, TmsVehicleServiceImpl.class, TmsDriverServiceImpl.class,
        TmsOrderServiceImpl.class, TmsTripServiceImpl.class,
        TmsTransitExecutionServiceImpl.class, TmsTrackEventServiceImpl.class,
        TmsReceiptServiceImpl.class, TmsExceptionServiceImpl.class, TmsFeeServiceImpl.class,
        TmsStatementServiceImpl.class, DriverPortalExceptionServiceImpl.class, TmsNoRedisDAO.class})
public class DriverPortalTaskServiceImplTest extends BaseDbAndRedisUnitTest {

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
    /**
     * 司机账号
     */
    private static final Long DRIVER_USER_ID = 200L;
    /**
     * 照片地址
     */
    private static final String FILE_URL = "https://static.iocoder.cn/1.jpg";

    @Resource
    private DriverPortalTaskServiceImpl driverPortalTaskService;
    @Resource
    private TmsCustomerServiceImpl customerService;
    @Resource
    private TmsPartyUserServiceImpl partyUserService;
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
    private DriverPortalExceptionServiceImpl driverPortalExceptionService;
    @Resource
    private TmsTrackEventServiceImpl trackEventService;

    @MockitoBean
    private TmsCustomerAddressService customerAddressService;
    @MockitoBean
    private TmsPriceAgreementService priceAgreementService;
    @MockitoBean
    private AdminUserApi adminUserApi;
    @MockitoBean
    private FileApi fileApi;

    private Long orderId;
    private Long tripId;

    @BeforeEach
    public void setUpTrip() {
        orderId = createOrder(createCustomer("华东特钢", TmsSettlementMethodEnum.COLLECT),
                TmsTransportModeEnum.BULK, "30", "0", 0, 780000L);
        Long driverId = createDriver(null, "王师傅");
        tripId = createTrip(null, createVehicle(null, "30"), driverId, 200000L, orderId);
        bindPartyUser(TmsPartyTypeEnum.DRIVER, driverId, DRIVER_USER_ID);
    }

    @AfterEach
    public void clearLoginUser() {
        SecurityContextHolder.clearContext();
    }

    @Test
    public void testDriverTask_success() {
        // 调用：发车、逐站到达并完成
        loginUser(DRIVER_USER_ID);
        driverPortalTaskService.departTask(new DriverPortalTaskDepartReqVO().setTripId(tripId), DRIVER_USER_ID);
        for (TmsTripStopDO stop : getTripStops(tripId)) {
            driverPortalTaskService.arriveStop(new DriverPortalStopArriveReqVO().setTripId(tripId)
                    .setStopId(stop.getId()), DRIVER_USER_ID);
            driverPortalTaskService.completeStop(new DriverPortalStopCompleteReqVO().setTripId(tripId)
                    .setStopId(stop.getId()), DRIVER_USER_ID);
        }
        // 断言：节点的操作来源均为司机，不是调度代操作
        assertEquals(TmsTripStatusEnum.FINISHED.getStatus(), getTrip(tripId).getStatus());
        assertTrue(trackEventService.getTrackEventListByTripIds(Collections.singleton(tripId)).stream()
                .allMatch(event -> TmsExceptionReportSourceEnum.DRIVER.getSource().equals(event.getOperatorSource())));

        // 调用，并断言异常：大宗订单必须同时提交磅单和装卸净重
        DriverPortalPodSubmitReqVO reqVO = new DriverPortalPodSubmitReqVO().setTripId(tripId)
                .setStopId(getTripStops(tripId).get(1).getId()).setOrderId(orderId)
                .setFileUrls(Collections.singletonList(FILE_URL));
        assertServiceException(() -> driverPortalTaskService.submitPod(reqVO, DRIVER_USER_ID),
                RECEIPT_BULK_WEIGHT_REQUIRED);

        // 调用：回单、磅单一次提交
        reqVO.setLoadWeight(new BigDecimal("30")).setReceiveWeight(new BigDecimal("29.9"))
                .setPoundFileUrls(Collections.singletonList(FILE_URL));
        driverPortalTaskService.submitPod(reqVO, DRIVER_USER_ID);
        // 断言：资料齐全，进入待核收
        TmsReceiptDO receipt = receiptService.getReceipt(orderId, tripId);
        assertEquals(TmsReceiptStatusEnum.PENDING_AUDIT.getStatus(), receipt.getStatus());
        assertEquals(0, new BigDecimal("29.9").compareTo(receipt.getReceiveWeight()));
    }

    @Test
    public void testDriverTask_otherDriverForbidden() {
        // 准备参数：其它司机
        bindPartyUser(TmsPartyTypeEnum.DRIVER, createDriver(null, "李师傅"), 201L);

        // 调用，并断言异常：与不存在返回一致，不泄露任务是否存在
        assertServiceException(() -> driverPortalTaskService.getTask(tripId, 201L), TRIP_NOT_EXISTS);
        assertServiceException(() -> driverPortalTaskService.departTask(new DriverPortalTaskDepartReqVO()
                .setTripId(tripId), 201L), TRIP_NOT_EXISTS);
        assertServiceException(() -> driverPortalTaskService.getTask(tripId, 999L), PARTY_USER_NO_BINDING);
        // 断言
        assertEquals(0L, driverPortalTaskService.getTaskPage(new DriverPortalTaskPageReqVO(), 201L).getTotal());
    }

    @Test
    public void testArriveStop_repeat() {
        // 准备参数
        driverPortalTaskService.departTask(new DriverPortalTaskDepartReqVO().setTripId(tripId), DRIVER_USER_ID);
        DriverPortalStopArriveReqVO reqVO = new DriverPortalStopArriveReqVO().setTripId(tripId)
                .setStopId(getTripStops(tripId).get(0).getId());
        driverPortalTaskService.arriveStop(reqVO, DRIVER_USER_ID);

        // 调用，并断言异常：站点已到达，不能重复打卡
        assertServiceException(() -> driverPortalTaskService.arriveStop(reqVO, DRIVER_USER_ID),
                TRIP_STOP_STATUS_NOT_ALLOW, "登记到达");
        // 断言：只有发车、到达两个节点
        assertEquals(2, trackEventService.getTrackEventListByTripIds(Collections.singleton(tripId)).size());
    }

    @Test
    public void testArriveStop_skipForbidden() {
        // 准备参数
        driverPortalTaskService.departTask(new DriverPortalTaskDepartReqVO().setTripId(tripId), DRIVER_USER_ID);

        // 调用，并断言异常：司机不能跳站
        DriverPortalStopArriveReqVO reqVO = new DriverPortalStopArriveReqVO().setTripId(tripId)
                .setStopId(getTripStops(tripId).get(1).getId());
        assertServiceException(() -> driverPortalTaskService.arriveStop(reqVO, DRIVER_USER_ID),
                PORTAL_STOP_SKIP_FORBIDDEN);
    }

    @Test
    public void testDriverException_detention() {
        // 准备参数
        loginUser(DRIVER_USER_ID);
        driverPortalTaskService.departTask(new DriverPortalTaskDepartReqVO().setTripId(tripId), DRIVER_USER_ID);
        DriverPortalExceptionCreateReqVO reqVO = new DriverPortalExceptionCreateReqVO().setTripId(tripId)
                .setDescription("厂区排队").setFileUrls(Collections.singletonList(FILE_URL));

        // 调用，并断言异常：全损只能由调度登记
        reqVO.setType(TmsExceptionTypeEnum.TOTAL_LOSS.getType());
        assertServiceException(() -> driverPortalExceptionService.createException(reqVO, DRIVER_USER_ID),
                EXCEPTION_TYPE_NOT_SUPPORT);

        // 调用
        reqVO.setType(TmsExceptionTypeEnum.DETENTION.getType());
        Long id = driverPortalExceptionService.createException(reqVO, DRIVER_USER_ID);
        // 断言：只能查看自己上报的
        bindPartyUser(TmsPartyTypeEnum.DRIVER, createDriver(null, "李师傅"), 201L);
        DriverPortalExceptionPageReqVO pageReqVO = new DriverPortalExceptionPageReqVO();
        assertEquals(id, driverPortalExceptionService.getExceptionPage(pageReqVO, DRIVER_USER_ID)
                .getList().get(0).getId());
        assertEquals(0L, driverPortalExceptionService.getExceptionPage(pageReqVO, 201L).getTotal());
        assertEquals(1L, driverPortalExceptionService.getExceptionPage(
                pageReqVO.setProgress(0), DRIVER_USER_ID).getTotal());
        assertEquals(0L, driverPortalExceptionService.getExceptionPage(
                pageReqVO.setProgress(1), DRIVER_USER_ID).getTotal());
        assertServiceException(() -> driverPortalExceptionService.getException(id, 201L), EXCEPTION_NOT_EXISTS);

        // 调用：读取照片，去掉签名参数后由文件服务校验地址
        byte[] content = new byte[]{1, 2, 3};
        when(fileApi.getFileContentByUrl(eq(FILE_URL), anyLong())).thenReturn(content);
        // 断言：只能读取自己上报的照片
        assertArrayEquals(content, driverPortalExceptionService.getPhotoContent(id, 0, DRIVER_USER_ID));
        assertServiceException(() -> driverPortalExceptionService.getPhotoContent(id, 1, DRIVER_USER_ID),
                PORTAL_FILE_NOT_EXISTS);
        assertServiceException(() -> driverPortalExceptionService.getPhotoContent(id, 0, 201L),
                EXCEPTION_NOT_EXISTS);
    }

    @Test
    public void testPortalVO_noSensitiveField() throws Exception {
        // 调用，并断言：司机端 VO 不能出现任何金额；货主端 VO 不能出现承运商、车辆、司机、成本
        assertNoField("driver", "(?i).*(amount|price|cost|profit|freight|fee|settle|payable|receivable|bank).*");
        assertNoField("shipper", "(?i).*(carrier|vehicle|driver|plate|trailer|cost|profit|payable|liable|tripNo).*");
    }

    private void assertNoField(String portal, String regex) throws Exception {
        String packagePath = "cn/iocoder/yudao/module/tms/controller/admin/portal/" + portal + "/vo/";
        org.springframework.core.io.Resource[] resources = new PathMatchingResourcePatternResolver()
                .getResources("classpath*:" + packagePath + "*.class");
        assertTrue(resources.length > 5);
        for (org.springframework.core.io.Resource resource : resources) {
            Class<?> clazz = Class.forName(packagePath.replace('/', '.')
                    + StrUtil.removeSuffix(resource.getFilename(), ".class"));
            for (Field field : clazz.getDeclaredFields()) {
                assertFalse(field.getName().matches(regex) && !field.getName().equals("freightTotal")
                        && !field.getName().equals("freightAmount"), () -> clazz.getName() + "#" + field.getName());
            }
        }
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

    private Long bindPartyUser(TmsPartyTypeEnum partyType, Long partyId, Long userId) {
        return partyUserService.bindPartyUser(new TmsPartyUserBindReqVO().setPartyType(partyType.getType())
                .setPartyId(partyId).setUserId(userId));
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

    private List<TmsTripStopDO> getTripStops(Long tripId) {
        return tripService.getTripStopListByTripIds(Collections.singleton(tripId));
    }

    private void loginUser(Long userId) {
        // 司机上报的异常按创建人过滤，需要登录用户填充 creator
        LoginUser loginUser = new LoginUser().setId(userId).setUserType(UserTypeEnum.ADMIN.getValue());
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(loginUser, null, Collections.emptyList()));
    }

}
