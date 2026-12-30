package cn.iocoder.yudao.module.tms.service.md.cert;

import cn.iocoder.yudao.framework.common.biz.system.dict.DictDataCommonApi;
import cn.iocoder.yudao.framework.common.biz.system.dict.dto.DictDataRespDTO;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.dict.core.DictFrameworkUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbAndRedisUnitTest;
import cn.iocoder.yudao.module.tms.controller.admin.md.carrier.vo.TmsCarrierSaveReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.cert.vo.TmsCertDispatchCheckRespVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.cert.vo.TmsCertExpirePageReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.cert.vo.TmsCertExpireRespVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.cert.vo.TmsCertSaveReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.driver.vo.TmsDriverSaveReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.vehicle.vo.TmsVehicleSaveReqVO;
import cn.iocoder.yudao.module.tms.dal.dataobject.md.cert.TmsCertDO;
import cn.iocoder.yudao.module.tms.dal.redis.no.TmsNoRedisDAO;
import cn.iocoder.yudao.module.tms.enums.md.TmsCertOwnerTypeEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsCertStateEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsCertTypeEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsOwnershipTypeEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsSettlementMethodEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsVehicleCategoryEnum;
import cn.iocoder.yudao.module.tms.service.dispatch.trip.TmsTripService;
import cn.iocoder.yudao.module.tms.service.finance.fee.TmsFeeService;
import cn.iocoder.yudao.module.tms.service.md.carrier.TmsCarrierServiceImpl;
import cn.iocoder.yudao.module.tms.service.md.driver.TmsDriverServiceImpl;
import cn.iocoder.yudao.module.tms.service.md.partyuser.TmsPartyUserService;
import cn.iocoder.yudao.module.tms.service.md.vehicle.TmsVehicleServiceImpl;
import cn.iocoder.yudao.module.tms.service.order.agreement.TmsPriceAgreementService;
import jakarta.annotation.Resource;
import jakarta.validation.ConstraintViolationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.validation.ValidationAutoConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.tms.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * {@link TmsCertServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import({TmsCertServiceImpl.class, TmsCarrierServiceImpl.class, TmsVehicleServiceImpl.class,
        TmsDriverServiceImpl.class, TmsNoRedisDAO.class, ValidationAutoConfiguration.class})
public class TmsCertServiceImplTest extends BaseDbAndRedisUnitTest {

    /**
     * 手机号、车牌的递增序号，保证唯一
     */
    private static final AtomicInteger SEQUENCE = new AtomicInteger(1000);

    @Resource
    private TmsCertServiceImpl certService;
    @Resource
    private TmsCarrierServiceImpl carrierService;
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
    public void testGetCertState() {
        // 准备参数
        LocalDate today = LocalDate.now();

        // 调用，并断言：到期当天仍有效，30 天内临期，次日过期
        assertEquals(TmsCertStateEnum.EXPIRED.getState(), getCertState(today.minusDays(1)));
        assertEquals(TmsCertStateEnum.EXPIRING.getState(), getCertState(today));
        assertEquals(TmsCertStateEnum.EXPIRING.getState(), getCertState(today.plusDays(TmsCertService.EXPIRING_DAYS)));
        assertEquals(TmsCertStateEnum.NORMAL.getState(),
                getCertState(today.plusDays(TmsCertService.EXPIRING_DAYS + 1)));
        assertEquals(TmsCertStateEnum.NORMAL.getState(),
                certService.getCertState(new TmsCertDO(), today)); // 到期日期为空，表示长期有效
    }

    private Integer getCertState(LocalDate expireDate) {
        return certService.getCertState(new TmsCertDO().setExpireDate(expireDate), LocalDate.now());
    }

    @Test
    public void testCreateCert_invalid() {
        // 准备参数
        Long vehicleId = createVehicleWithoutCert(null, "30");

        // 调用，并断言异常：类型与归属不匹配
        ConstraintViolationException ex = assertThrows(ConstraintViolationException.class,
                () -> createCert(TmsCertOwnerTypeEnum.VEHICLE, vehicleId, TmsCertTypeEnum.DRIVER_LICENSE,
                        LocalDate.now()));
        // 断言
        assertTrue(ex.getMessage().contains("证照类型与归属对象不匹配"));

        // 调用，并断言异常：生效日期晚于到期日期
        ex = assertThrows(ConstraintViolationException.class,
                () -> createCert(TmsCertOwnerTypeEnum.VEHICLE, vehicleId, TmsCertTypeEnum.VEHICLE_LICENSE,
                        LocalDate.now().minusYears(3)));
        // 断言
        assertTrue(ex.getMessage().contains("生效日期不能晚于到期日期"));
    }

    @Test
    public void testCreateCert_ownerInvalid() {
        // 准备参数：挂车
        Long trailerId = vehicleService.createVehicle(new TmsVehicleSaveReqVO()
                .setPlateNo("沪B8" + SEQUENCE.incrementAndGet() + "挂").setPlateColor(2)
                .setVehicleCategory(TmsVehicleCategoryEnum.TRAILER.getCategory())
                .setOwnershipType(getOwnershipType(null)).setVehicleType(4).setLoadWeight(new BigDecimal("30")));

        // 调用，并断言异常：归属对象不存在
        assertServiceException(() -> createCert(TmsCertOwnerTypeEnum.CARRIER, -1L,
                TmsCertTypeEnum.CARRIER_LICENSE, LocalDate.now()), CARRIER_NOT_EXISTS);
        assertServiceException(() -> createCert(TmsCertOwnerTypeEnum.VEHICLE, -1L,
                TmsCertTypeEnum.VEHICLE_LICENSE, LocalDate.now()), VEHICLE_NOT_EXISTS);
        assertServiceException(() -> createCert(TmsCertOwnerTypeEnum.DRIVER, -1L,
                TmsCertTypeEnum.DRIVER_LICENSE, LocalDate.now()), DRIVER_NOT_EXISTS);

        // 调用，并断言异常：挂车不能录入交强险、商业险
        assertServiceException(() -> createCert(TmsCertOwnerTypeEnum.VEHICLE, trailerId,
                TmsCertTypeEnum.VEHICLE_COMPULSORY, LocalDate.now()), CERT_TRAILER_INSURANCE_FORBIDDEN);
        assertServiceException(() -> createCert(TmsCertOwnerTypeEnum.VEHICLE, trailerId,
                TmsCertTypeEnum.VEHICLE_COMMERCIAL, LocalDate.now()), CERT_TRAILER_INSURANCE_FORBIDDEN);
    }

    @Test
    public void testCreateCert_duplicate() {
        // 准备参数
        Long vehicleId = createVehicleWithoutCert(null, "30");
        createCert(TmsCertOwnerTypeEnum.VEHICLE, vehicleId, TmsCertTypeEnum.VEHICLE_LICENSE,
                LocalDate.now().minusDays(1));

        // 调用，并断言异常：同类型的证照只保留一条，换证时编辑原证照
        assertServiceException(() -> createCert(TmsCertOwnerTypeEnum.VEHICLE, vehicleId,
                TmsCertTypeEnum.VEHICLE_LICENSE, LocalDate.now().plusYears(1)), CERT_TYPE_DUPLICATE);
    }

    @Test
    public void testUpdateCert_longTerm() {
        // 准备参数：行驶证、营运证已过期
        Long vehicleId = createVehicleWithoutCert(null, "30");
        Long certId = createCert(TmsCertOwnerTypeEnum.VEHICLE, vehicleId, TmsCertTypeEnum.VEHICLE_LICENSE,
                LocalDate.now().minusDays(1));
        createCert(TmsCertOwnerTypeEnum.VEHICLE, vehicleId, TmsCertTypeEnum.VEHICLE_TRANSPORT,
                LocalDate.now().minusDays(1));

        // 调用：行驶证换证，改为长期有效
        certService.updateCert(new TmsCertSaveReqVO().setId(certId)
                .setOwnerType(TmsCertOwnerTypeEnum.VEHICLE.getType()).setOwnerId(vehicleId)
                .setCertificateType(TmsCertTypeEnum.VEHICLE_LICENSE.getType()).setStartDate(LocalDate.now()));
        // 断言：覆盖原证照，不再预警
        assertEquals(2, certService.getCertList(TmsCertOwnerTypeEnum.VEHICLE.getType(), vehicleId).size());
        List<TmsCertExpireRespVO> list = certService.getCertExpireList(new TmsCertExpirePageReqVO()
                .setState(TmsCertStateEnum.EXPIRED.getState()));
        assertEquals(1, list.size());
        assertEquals(TmsCertTypeEnum.VEHICLE_TRANSPORT.getType(), list.get(0).getCertificateType());
    }

    @Test
    public void testUpdateCert_ownerIgnored() {
        // 准备参数
        Long vehicleId = createVehicleWithoutCert(null, "30");
        Long otherVehicleId = createVehicleWithoutCert(null, "30");
        Long certId = createCert(TmsCertOwnerTypeEnum.VEHICLE, vehicleId, TmsCertTypeEnum.VEHICLE_LICENSE,
                LocalDate.now().plusYears(1));

        // 调用：传入其它车辆、其它类型
        certService.updateCert(new TmsCertSaveReqVO().setId(certId)
                .setOwnerType(TmsCertOwnerTypeEnum.VEHICLE.getType()).setOwnerId(otherVehicleId)
                .setCertificateType(TmsCertTypeEnum.VEHICLE_TRANSPORT.getType()).setCertificateNo("NO-1"));
        // 断言：归属对象、类型不变，只更新证照信息
        TmsCertDO cert = certService.validateCertExists(certId);
        assertEquals(TmsCertOwnerTypeEnum.VEHICLE.getType(), cert.getOwnerType());
        assertEquals(vehicleId, cert.getOwnerId());
        assertEquals(TmsCertTypeEnum.VEHICLE_LICENSE.getType(), cert.getCertificateType());
        assertEquals("NO-1", cert.getCertificateNo());
    }

    @Test
    public void testGetCertExpirePage_disabled() {
        // 准备参数：两辆车的交强险均已过期，其中一辆已停用
        Long vehicleId = createVehicleWithoutCert(null, "30");
        Long disabledVehicleId = createVehicleWithoutCert(null, "30");
        createCert(TmsCertOwnerTypeEnum.VEHICLE, vehicleId, TmsCertTypeEnum.VEHICLE_COMPULSORY,
                LocalDate.now().minusDays(1));
        createCert(TmsCertOwnerTypeEnum.VEHICLE, disabledVehicleId, TmsCertTypeEnum.VEHICLE_COMPULSORY,
                LocalDate.now().minusDays(2));
        vehicleService.updateVehicleStatus(disabledVehicleId, CommonStatusEnum.DISABLE.getStatus());
        TmsCertExpirePageReqVO reqVO = new TmsCertExpirePageReqVO().setState(TmsCertStateEnum.EXPIRED.getState());
        reqVO.setPageSize(1);

        // 调用，并断言：默认只预警启用中的车辆
        PageResult<TmsCertExpireRespVO> pageResult = certService.getCertExpirePage(reqVO);
        assertEquals(1L, pageResult.getTotal());
        assertEquals(vehicleId, pageResult.getList().get(0).getOwnerId());

        // 调用，并断言：包含已停用的车辆时，按剩余天数升序分页
        pageResult = certService.getCertExpirePage(reqVO.setIncludeDisabled(true));
        assertEquals(2L, pageResult.getTotal());
        assertEquals(1, pageResult.getList().size());
        assertEquals(disabledVehicleId, pageResult.getList().get(0).getOwnerId());
    }

    @Test
    public void testGetCertExpireList_expired() {
        // 准备参数：同一车辆有过期证照和未录入证照
        Long vehicleId = createVehicleWithoutCert(null, "30");
        createCert(TmsCertOwnerTypeEnum.VEHICLE, vehicleId, TmsCertTypeEnum.VEHICLE_COMPULSORY,
                LocalDate.now().minusDays(1));

        // 调用：查询首页预警，实际执行过期、未录入和临期三个分支
        List<TmsCertExpireRespVO> list = certService.getCertExpireList(new TmsCertExpirePageReqVO()
                .setState(TmsCertStateEnum.EXPIRED.getState()));
        // 断言
        assertEquals(1, list.size());
        assertEquals(vehicleId, list.get(0).getOwnerId());
        assertEquals(-1, list.get(0).getRemainDays());
    }

    @Test
    public void testDeleteCert_expired() {
        // 准备参数
        Long vehicleId = createVehicleWithoutCert(null, "30");
        Long certId = createCert(TmsCertOwnerTypeEnum.VEHICLE, vehicleId, TmsCertTypeEnum.VEHICLE_COMPULSORY,
                LocalDate.now().minusDays(1));

        // 调用，并断言异常：过期证照不能删除，避免绕过禁派
        assertServiceException(() -> certService.deleteCert(certId), CERT_DELETE_FAIL_EXPIRED);
    }

    @Test
    public void testCheckCapacity_success() {
        // 准备参数
        Long carrierId = createCarrier("申通干线", TmsSettlementMethodEnum.CASH);
        Long vehicleId = createVehicle(carrierId, "30");
        Long driverId = createDriver(carrierId, "王师傅");

        // 调用
        TmsCertDispatchCheckRespVO check = certService.checkCapacity(carrierId, vehicleId, null, driverId,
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
        TmsCertDispatchCheckRespVO check = certService.checkCapacity(null, vehicleId, null, driverId,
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
        TmsCertDispatchCheckRespVO check = certService.checkCapacity(null, vehicleId, null, driverId,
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
        TmsCertDispatchCheckRespVO check = certService.checkCapacity(null, vehicleId, null,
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
        assertFalse(certService.checkCapacity(carrierId, vehicleId, null, driverId, LocalDate.now()).getPass());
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

    private Long createDriver(Long carrierId, String name) {
        Long driverId = driverService.createDriver(new TmsDriverSaveReqVO().setName(name)
                .setMobile("1380000" + SEQUENCE.incrementAndGet()).setOwnershipType(getOwnershipType(carrierId))
                .setCarrierId(carrierId).setLicenseType("A2"));
        createCert(TmsCertOwnerTypeEnum.DRIVER, driverId, TmsCertTypeEnum.DRIVER_LICENSE, LocalDate.now().plusYears(1));
        createCert(TmsCertOwnerTypeEnum.DRIVER, driverId, TmsCertTypeEnum.DRIVER_QUALIFICATION,
                LocalDate.now().plusYears(1));
        return driverId;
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

    private Long createCert(TmsCertOwnerTypeEnum ownerType, Long ownerId, TmsCertTypeEnum type, LocalDate expireDate) {
        return certService.createCert(new TmsCertSaveReqVO().setOwnerType(ownerType.getType()).setOwnerId(ownerId)
                .setCertificateType(type.getType()).setStartDate(LocalDate.now().minusYears(2))
                .setExpireDate(expireDate));
    }

    private Integer getOwnershipType(Long carrierId) {
        return (carrierId == null ? TmsOwnershipTypeEnum.SELF : TmsOwnershipTypeEnum.OUTSOURCE).getType();
    }

}
