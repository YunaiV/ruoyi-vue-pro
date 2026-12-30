package cn.iocoder.yudao.module.tms.service.md.driver;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.tms.controller.admin.md.driver.vo.TmsDriverSaveReqVO;
import cn.iocoder.yudao.module.tms.dal.dataobject.dispatch.trip.TmsTripDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.md.driver.TmsDriverDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.md.vehicle.TmsVehicleDO;
import cn.iocoder.yudao.module.tms.enums.md.TmsOwnershipTypeEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsPartyTypeEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsVehicleCategoryEnum;
import cn.iocoder.yudao.module.tms.service.dispatch.trip.TmsTripService;
import cn.iocoder.yudao.module.tms.service.finance.fee.TmsFeeService;
import cn.iocoder.yudao.module.tms.service.md.carrier.TmsCarrierService;
import cn.iocoder.yudao.module.tms.service.md.cert.TmsCertService;
import cn.iocoder.yudao.module.tms.service.md.partyuser.TmsPartyUserService;
import cn.iocoder.yudao.module.tms.service.md.vehicle.TmsVehicleService;
import jakarta.annotation.Resource;
import jakarta.validation.ConstraintViolationException;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.validation.ValidationAutoConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.tms.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

/**
 * {@link TmsDriverServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import({TmsDriverServiceImpl.class, ValidationAutoConfiguration.class})
public class TmsDriverServiceImplTest extends BaseDbUnitTest {

    @Resource
    private TmsDriverServiceImpl driverService;

    @MockitoBean
    private TmsCarrierService carrierService;
    @MockitoBean
    private TmsCertService certService;
    @MockitoBean
    private TmsFeeService feeService;
    @MockitoBean
    private TmsPartyUserService partyUserService;
    @MockitoBean
    private TmsTripService tripService;
    @MockitoBean
    private TmsVehicleService vehicleService;

    @Test
    public void testCreateDriver_success() {
        // 准备参数：自有司机，误传承运商
        TmsDriverSaveReqVO reqVO = buildDriver("13800001001").setIdCardNo("31010119900101001x").setCarrierId(100L);

        // 调用
        Long driverId = driverService.createDriver(reqVO);
        // 断言：身份证号转大写，自有司机不关联承运商
        TmsDriverDO driver = driverService.getDriver(driverId);
        assertEquals("31010119900101001X", driver.getIdCardNo());
        assertNull(driver.getCarrierId());
    }

    @Test
    public void testCreateDriver_duplicate() {
        // 准备参数
        driverService.createDriver(buildDriver("13800001001").setIdCardNo("31010119900101001X"));

        // 调用，并断言异常：手机号重复、身份证号重复（不区分大小写）
        assertServiceException(() -> driverService.createDriver(buildDriver("13800001001")),
                DRIVER_MOBILE_DUPLICATE, "13800001001");
        assertServiceException(() -> driverService.createDriver(buildDriver("13800001002")
                .setIdCardNo("31010119900101001x")), DRIVER_ID_CARD_NO_DUPLICATE);

        // 调用，并断言：身份证号为空时不校验唯一，空串保存为空
        driverService.createDriver(buildDriver("13800001003").setIdCardNo(""));
        Long driverId = driverService.createDriver(buildDriver("13800001004").setIdCardNo(""));
        assertNull(driverService.getDriver(driverId).getIdCardNo());
    }

    @Test
    public void testCreateDriver_carrierRequired() {
        // 准备参数：外协没有承运商
        TmsDriverSaveReqVO reqVO = buildDriver("13800001001")
                .setOwnershipType(TmsOwnershipTypeEnum.OUTSOURCE.getType());

        // 调用，并断言异常
        ConstraintViolationException ex = assertThrows(ConstraintViolationException.class,
                () -> driverService.createDriver(reqVO));
        // 断言
        assertTrue(ex.getMessage().contains("外协时，需要选择承运商"));
    }

    @Test
    public void testCreateDriver_defaultVehicle() {
        // mock 方法：1 号为自有主车，2 号为承运商主车
        TmsVehicleDO vehicle = new TmsVehicleDO().setId(1L).setStatus(CommonStatusEnum.ENABLE.getStatus())
                .setVehicleCategory(TmsVehicleCategoryEnum.MAIN.getCategory());
        when(vehicleService.validateVehicleExists(1L)).thenReturn(vehicle);
        TmsVehicleDO carrierVehicle = new TmsVehicleDO().setId(2L).setStatus(CommonStatusEnum.ENABLE.getStatus())
                .setVehicleCategory(TmsVehicleCategoryEnum.MAIN.getCategory()).setCarrierId(100L);
        when(vehicleService.validateVehicleExists(2L)).thenReturn(carrierVehicle);

        // 调用
        Long driverId = driverService.createDriver(buildDriver("13800001001").setDefaultVehicleId(1L));
        // 断言
        assertEquals(1L, driverService.getDriver(driverId).getDefaultVehicleId());

        // 调用，并断言异常：归属不一致
        assertServiceException(() -> driverService.createDriver(buildDriver("13800001002").setDefaultVehicleId(2L)),
                DRIVER_DEFAULT_VEHICLE_INVALID);
    }

    @Test
    public void testUpdateDriver_running() {
        // 准备参数：运输中的自有司机
        Long driverId = driverService.createDriver(buildDriver("13800001001"));
        // mock 方法
        when(tripService.getRunningTripListByDriverId(driverId))
                .thenReturn(Collections.singletonList(new TmsTripDO()));

        // 调用：归属不变时可以修改；自有司机误传的承运商不算归属变化
        driverService.updateDriver(buildDriver("13800001009").setId(driverId).setCarrierId(100L));
        // 断言
        assertEquals("13800001009", driverService.getDriver(driverId).getMobile());
        assertNull(driverService.getDriver(driverId).getCarrierId());

        // 调用，并断言异常：运输中不能修改归属
        assertServiceException(() -> driverService.updateDriver(buildDriver("13800001009").setId(driverId)
                .setOwnershipType(TmsOwnershipTypeEnum.OUTSOURCE.getType()).setCarrierId(100L)),
                DRIVER_RUNNING_FORBIDDEN);
    }

    @Test
    public void testDeleteDriver_used() {
        // 准备参数：分别被派车单、App 账号、费用使用的司机
        Long tripDriverId = driverService.createDriver(buildDriver("13800001001"));
        Long accountDriverId = driverService.createDriver(buildDriver("13800001002"));
        Long feeDriverId = driverService.createDriver(buildDriver("13800001003"));
        // mock 方法
        Integer partyType = TmsPartyTypeEnum.DRIVER.getType();
        when(tripService.getTripCountByDriverId(tripDriverId)).thenReturn(1L);
        when(partyUserService.getPartyUserCount(partyType, accountDriverId)).thenReturn(1L);
        when(feeService.getFeeCountByParty(partyType, feeDriverId)).thenReturn(1L);

        // 调用，并断言异常
        assertServiceException(() -> driverService.deleteDriver(tripDriverId), DRIVER_DELETE_FAIL_TRIP_EXISTS);
        assertServiceException(() -> driverService.deleteDriver(accountDriverId),
                DRIVER_DELETE_FAIL_PARTY_USER_EXISTS);
        assertServiceException(() -> driverService.deleteDriver(feeDriverId), DRIVER_DELETE_FAIL_FEE_EXISTS);
    }

    @Test
    public void testGetDriverMapByCarrierIds() {
        // 准备参数
        Long driverId = driverService.createDriver(buildDriver("13800001001")
                .setOwnershipType(TmsOwnershipTypeEnum.OUTSOURCE.getType()).setCarrierId(100L));

        // 调用，并断言：没有承运商时返回空
        assertTrue(driverService.getDriverMapByCarrierIds(Collections.emptySet()).isEmpty());

        // 调用
        Map<Long, List<TmsDriverDO>> driverMap = driverService.getDriverMapByCarrierIds(Arrays.asList(100L, 200L));
        // 断言
        assertEquals(1, driverMap.size());
        assertEquals(driverId, driverMap.get(100L).get(0).getId());
    }

    private TmsDriverSaveReqVO buildDriver(String mobile) {
        return new TmsDriverSaveReqVO().setName("王师傅").setMobile(mobile)
                .setOwnershipType(TmsOwnershipTypeEnum.SELF.getType()).setLicenseType("A2");
    }

}
