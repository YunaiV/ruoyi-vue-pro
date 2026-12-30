package cn.iocoder.yudao.module.tms.service.md.vehicle;

import cn.iocoder.yudao.framework.common.biz.system.dict.DictDataCommonApi;
import cn.iocoder.yudao.framework.common.biz.system.dict.dto.DictDataRespDTO;
import cn.iocoder.yudao.framework.dict.core.DictFrameworkUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.tms.controller.admin.md.vehicle.vo.TmsVehicleSaveReqVO;
import cn.iocoder.yudao.module.tms.dal.dataobject.dispatch.trip.TmsTripDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.md.vehicle.TmsVehicleDO;
import cn.iocoder.yudao.module.tms.enums.md.TmsOwnershipTypeEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsVehicleCategoryEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsVehicleTypeEnum;
import cn.iocoder.yudao.module.tms.service.dispatch.trip.TmsTripService;
import cn.iocoder.yudao.module.tms.service.md.carrier.TmsCarrierService;
import cn.iocoder.yudao.module.tms.service.md.cert.TmsCertService;
import cn.iocoder.yudao.module.tms.service.md.driver.TmsDriverService;
import jakarta.annotation.Resource;
import jakarta.validation.ConstraintViolationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.validation.ValidationAutoConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.tms.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * {@link TmsVehicleServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import({TmsVehicleServiceImpl.class, ValidationAutoConfiguration.class})
public class TmsVehicleServiceImplTest extends BaseDbUnitTest {

    @Resource
    private TmsVehicleServiceImpl vehicleService;

    @MockitoBean
    private TmsCarrierService carrierService;
    @MockitoBean
    private TmsCertService certService;
    @MockitoBean
    private TmsDriverService driverService;
    @MockitoBean
    private TmsTripService tripService;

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
    public void testCreateVehicle_success() {
        // 准备参数：自有车辆，误传承运商
        TmsVehicleSaveReqVO reqVO = buildMainVehicle("沪b81001").setVin("lsva1234").setCarrierId(100L);

        // 调用
        Long vehicleId = vehicleService.createVehicle(reqVO);
        // 断言：车牌、车辆识别代号转大写，自有车辆不关联承运商
        TmsVehicleDO vehicle = vehicleService.getVehicle(vehicleId);
        assertEquals("沪B81001", vehicle.getPlateNo());
        assertEquals("LSVA1234", vehicle.getVin());
        assertNull(vehicle.getCarrierId());
    }

    @Test
    public void testCreateVehicle_plateNoDuplicate() {
        // 准备参数
        vehicleService.createVehicle(buildMainVehicle("沪B81001"));

        // 调用，并断言异常：不区分大小写
        assertServiceException(() -> vehicleService.createVehicle(buildMainVehicle("沪b81001")),
                VEHICLE_PLATE_NO_DUPLICATE, "沪B81001");
    }

    @Test
    public void testCreateVehicle_invalid() {
        // 调用，并断言异常：外协没有承运商
        ConstraintViolationException ex = assertThrows(ConstraintViolationException.class,
                () -> vehicleService.createVehicle(buildMainVehicle("沪B81001")
                        .setOwnershipType(TmsOwnershipTypeEnum.OUTSOURCE.getType())));
        // 断言
        assertTrue(ex.getMessage().contains("外协时，需要选择承运商"));

        // 调用，并断言异常：非牵引车没有核载吨位
        ex = assertThrows(ConstraintViolationException.class,
                () -> vehicleService.createVehicle(buildMainVehicle("沪B81001").setLoadWeight(null)));
        // 断言
        assertTrue(ex.getMessage().contains("核载吨位需要大于 0"));
    }

    @Test
    public void testCreateVehicle_defaultTrailer() {
        // 准备参数
        Long trailerId = createTrailer("沪B1001挂");
        Long mainVehicleId = vehicleService.createVehicle(buildMainVehicle("沪B81001"));

        // 调用：牵引车设置默认挂车，核载吨位可为空
        Long tractorId = vehicleService.createVehicle(buildTractor("沪B81002").setDefaultTrailerId(trailerId));
        // 断言
        assertEquals(trailerId, vehicleService.getVehicle(tractorId).getDefaultTrailerId());

        // 调用，并断言异常：非牵引车不能设置，目标需要是挂车
        assertServiceException(() -> vehicleService.createVehicle(buildMainVehicle("沪B81003")
                .setDefaultTrailerId(trailerId)), VEHICLE_DEFAULT_TRAILER_INVALID);
        assertServiceException(() -> vehicleService.createVehicle(buildTractor("沪B81003")
                .setDefaultTrailerId(mainVehicleId)), VEHICLE_DEFAULT_TRAILER_INVALID);
    }

    @Test
    public void testUpdateVehicle_running() {
        // 准备参数：运输中的自有车辆
        Long vehicleId = vehicleService.createVehicle(buildMainVehicle("沪B81001"));
        // mock 方法
        when(tripService.getRunningTripListByVehicleIds(Collections.singleton(vehicleId)))
                .thenReturn(Collections.singletonList(new TmsTripDO()));

        // 调用：归属不变时可以修改；自有车辆误传的承运商不算归属变化
        vehicleService.updateVehicle(buildMainVehicle("沪B81009").setId(vehicleId).setCarrierId(100L));
        // 断言
        assertEquals("沪B81009", vehicleService.getVehicle(vehicleId).getPlateNo());
        assertNull(vehicleService.getVehicle(vehicleId).getCarrierId());

        // 调用，并断言异常：运输中不能修改归属
        assertServiceException(() -> vehicleService.updateVehicle(buildMainVehicle("沪B81009").setId(vehicleId)
                .setOwnershipType(TmsOwnershipTypeEnum.OUTSOURCE.getType()).setCarrierId(100L)),
                VEHICLE_RUNNING_FORBIDDEN);
    }

    @Test
    public void testDeleteVehicle_used() {
        // 准备参数：分别被派车单、牵引车、司机使用的车辆
        Long tripVehicleId = vehicleService.createVehicle(buildMainVehicle("沪B81001"));
        Long trailerId = createTrailer("沪B1001挂");
        vehicleService.createVehicle(buildTractor("沪B81002").setDefaultTrailerId(trailerId));
        Long driverVehicleId = vehicleService.createVehicle(buildMainVehicle("沪B81003"));
        // mock 方法
        when(tripService.getTripCountByVehicleId(tripVehicleId)).thenReturn(1L);
        when(driverService.getDriverCountByDefaultVehicleId(driverVehicleId)).thenReturn(1L);

        // 调用，并断言异常
        assertServiceException(() -> vehicleService.deleteVehicle(tripVehicleId), VEHICLE_DELETE_FAIL_TRIP_EXISTS);
        assertServiceException(() -> vehicleService.deleteVehicle(trailerId), VEHICLE_DELETE_FAIL_TRAILER_EXISTS);
        assertServiceException(() -> vehicleService.deleteVehicle(driverVehicleId),
                VEHICLE_DELETE_FAIL_DRIVER_EXISTS);
    }

    @Test
    public void testGetVehicleMapByCarrierIds() {
        // 准备参数
        Long vehicleId = vehicleService.createVehicle(buildMainVehicle("沪B81001")
                .setOwnershipType(TmsOwnershipTypeEnum.OUTSOURCE.getType()).setCarrierId(100L));

        // 调用，并断言：没有承运商时返回空
        assertTrue(vehicleService.getVehicleMapByCarrierIds(Collections.emptySet()).isEmpty());

        // 调用
        Map<Long, List<TmsVehicleDO>> vehicleMap = vehicleService.getVehicleMapByCarrierIds(Arrays.asList(100L, 200L));
        // 断言
        assertEquals(1, vehicleMap.size());
        assertEquals(vehicleId, vehicleMap.get(100L).get(0).getId());
    }

    private TmsVehicleSaveReqVO buildMainVehicle(String plateNo) {
        return new TmsVehicleSaveReqVO().setPlateNo(plateNo).setPlateColor(2)
                .setVehicleCategory(TmsVehicleCategoryEnum.MAIN.getCategory())
                .setOwnershipType(TmsOwnershipTypeEnum.SELF.getType())
                .setVehicleType(TmsVehicleTypeEnum.FLATBED.getType()).setLoadWeight(new BigDecimal("30"));
    }

    private TmsVehicleSaveReqVO buildTractor(String plateNo) {
        return buildMainVehicle(plateNo).setVehicleType(TmsVehicleTypeEnum.TRACTOR.getType()).setLoadWeight(null);
    }

    private Long createTrailer(String plateNo) {
        return vehicleService.createVehicle(buildMainVehicle(plateNo)
                .setVehicleCategory(TmsVehicleCategoryEnum.TRAILER.getCategory()));
    }

}
