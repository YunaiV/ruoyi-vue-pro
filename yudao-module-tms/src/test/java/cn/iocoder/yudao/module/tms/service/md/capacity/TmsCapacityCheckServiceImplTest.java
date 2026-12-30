package cn.iocoder.yudao.module.tms.service.md.capacity;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbAndRedisUnitTest;
import cn.iocoder.yudao.module.tms.controller.admin.md.carrier.vo.TmsCarrierSaveReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.cert.vo.TmsCertDispatchCheckRespVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.cert.vo.TmsCertSaveReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.driver.vo.TmsDriverSaveReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.vehicle.vo.TmsVehicleSaveReqVO;
import cn.iocoder.yudao.module.tms.dal.redis.no.TmsNoRedisDAO;
import cn.iocoder.yudao.module.tms.enums.md.TmsCertOwnerTypeEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsCertTypeEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsOwnershipTypeEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsSettlementMethodEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsVehicleCategoryEnum;
import cn.iocoder.yudao.module.tms.service.dispatch.trip.TmsTripService;
import cn.iocoder.yudao.module.tms.service.finance.fee.TmsFeeService;
import cn.iocoder.yudao.module.tms.service.md.carrier.TmsCarrierServiceImpl;
import cn.iocoder.yudao.module.tms.service.md.cert.TmsCertServiceImpl;
import cn.iocoder.yudao.module.tms.service.md.driver.TmsDriverServiceImpl;
import cn.iocoder.yudao.module.tms.service.md.partyuser.TmsPartyUserService;
import cn.iocoder.yudao.module.tms.service.md.vehicle.TmsVehicleServiceImpl;
import cn.iocoder.yudao.module.tms.service.order.agreement.TmsPriceAgreementService;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link TmsCapacityCheckServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import({TmsCapacityCheckServiceImpl.class, TmsCarrierServiceImpl.class, TmsCertServiceImpl.class,
        TmsVehicleServiceImpl.class, TmsDriverServiceImpl.class, TmsNoRedisDAO.class})
public class TmsCapacityCheckServiceImplTest extends BaseDbAndRedisUnitTest {

    /**
     * 手机号、车牌的递增序号，保证唯一
     */
    private static final AtomicInteger SEQUENCE = new AtomicInteger(1000);

    @Resource
    private TmsCapacityCheckServiceImpl capacityCheckService;
    @Resource
    private TmsCarrierServiceImpl carrierService;
    @Resource
    private TmsCertServiceImpl certService;
    @Resource
    private TmsVehicleServiceImpl vehicleService;
    @Resource
    private TmsDriverServiceImpl driverService;

    @MockitoBean
    private TmsFeeService feeService;
    @MockitoBean
    private TmsPartyUserService partyUserService;
    @MockitoBean
    private TmsPriceAgreementService priceAgreementService;
    @MockitoBean
    private TmsTripService tripService;

    @Test
    public void testCheckCapacity_success() {
        // 准备参数
        Long carrierId = createCarrier("申通干线", TmsSettlementMethodEnum.CASH);
        Long vehicleId = createVehicle(carrierId, "30");
        Long driverId = createDriver(carrierId, "王师傅");

        // 调用
        TmsCertDispatchCheckRespVO check = capacityCheckService.checkCapacity(carrierId, vehicleId, null, driverId,
                LocalDate.now());
        // 断言
        assertTrue(check.getPass());
        assertTrue(check.getBlocks().isEmpty());
        assertTrue(check.getWarns().isEmpty());
    }

    @Test
    public void testCheckCapacity_expiredBlocked() {
        // 准备参数：交强险昨日到期
        Long vehicleId = createVehicleWithoutCert(null, "30");
        createCert(TmsCertOwnerTypeEnum.VEHICLE, vehicleId, TmsCertTypeEnum.VEHICLE_LICENSE,
                LocalDate.now().plusYears(1));
        createCert(TmsCertOwnerTypeEnum.VEHICLE, vehicleId, TmsCertTypeEnum.VEHICLE_COMPULSORY,
                LocalDate.now().minusDays(1));
        Long driverId = createDriver(null, "王师傅");

        // 调用
        TmsCertDispatchCheckRespVO check = capacityCheckService.checkCapacity(null, vehicleId, null, driverId,
                LocalDate.now());
        // 断言：任一证照过期都禁派；未录入的道路运输证只提醒
        assertFalse(check.getPass());
        assertEquals(1, check.getBlocks().size());
        assertTrue(check.getBlocks().get(0).contains(TmsCertTypeEnum.VEHICLE_COMPULSORY.getName()));
        assertFalse(check.getWarns().isEmpty());
    }

    @Test
    public void testCheckCapacity_missingWarned() {
        // 准备参数：没有录入任何证照的车辆
        Long vehicleId = createVehicleWithoutCert(null, "30");
        Long driverId = createDriver(null, "王师傅");

        // 调用
        TmsCertDispatchCheckRespVO check = capacityCheckService.checkCapacity(null, vehicleId, null, driverId,
                LocalDate.now());
        // 断言：未录入只提醒，不禁派；商业险为选填，不提醒
        assertTrue(check.getPass());
        assertTrue(check.getWarns().stream().anyMatch(
                item -> item.contains(TmsCertTypeEnum.VEHICLE_LICENSE.getName())));
        assertTrue(check.getWarns().stream().noneMatch(
                item -> item.contains(TmsCertTypeEnum.VEHICLE_COMMERCIAL.getName())));
    }

    @Test
    public void testCheckCapacity_disabledBlocked() {
        // 准备参数：证照齐全，但车辆已停用
        Long vehicleId = createVehicle(null, "30");
        vehicleService.updateVehicleStatus(vehicleId, CommonStatusEnum.DISABLE.getStatus());

        // 调用
        TmsCertDispatchCheckRespVO check = capacityCheckService.checkCapacity(null, vehicleId, null,
                createDriver(null, "王师傅"), LocalDate.now());
        // 断言
        assertFalse(check.getPass());
        assertEquals(1, check.getBlocks().size());
        assertTrue(check.getBlocks().get(0).contains("已停用"));
    }

    @Test
    public void testCheckCapacity_ownershipMismatch() {
        // 准备参数：使用其它承运商的车辆
        Long carrierId = createCarrier("申通干线", TmsSettlementMethodEnum.CASH);
        Long otherCarrierId = createCarrier("其它承运商", TmsSettlementMethodEnum.CASH);
        Long vehicleId = createVehicle(otherCarrierId, "30");
        Long driverId = createDriver(carrierId, "王师傅");

        // 调用，并断言
        assertFalse(capacityCheckService.checkCapacity(carrierId, vehicleId, null, driverId, LocalDate.now())
                .getPass());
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

}
