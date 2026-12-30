package cn.iocoder.yudao.module.tms.service.md.cert;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbAndRedisUnitTest;
import cn.iocoder.yudao.module.tms.controller.admin.md.cert.vo.TmsCertExpirePageReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.cert.vo.TmsCertExpireRespVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.cert.vo.TmsCertSaveReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.vehicle.vo.TmsVehicleSaveReqVO;
import cn.iocoder.yudao.module.tms.dal.dataobject.md.cert.TmsCertDO;
import cn.iocoder.yudao.module.tms.dal.redis.no.TmsNoRedisDAO;
import cn.iocoder.yudao.module.tms.enums.md.TmsCertOwnerTypeEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsCertStateEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsCertTypeEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsOwnershipTypeEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsVehicleCategoryEnum;
import cn.iocoder.yudao.module.tms.service.dispatch.trip.TmsTripService;
import cn.iocoder.yudao.module.tms.service.finance.fee.TmsFeeService;
import cn.iocoder.yudao.module.tms.service.md.carrier.TmsCarrierServiceImpl;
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
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.tms.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * {@link TmsCertServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import({TmsCertServiceImpl.class, TmsCarrierServiceImpl.class, TmsVehicleServiceImpl.class,
        TmsDriverServiceImpl.class, TmsNoRedisDAO.class})
public class TmsCertServiceImplTest extends BaseDbAndRedisUnitTest {

    /**
     * 手机号、车牌的递增序号，保证唯一
     */
    private static final AtomicInteger SEQUENCE = new AtomicInteger(1000);

    @Resource
    private TmsCertServiceImpl certService;
    @Resource
    private TmsVehicleServiceImpl vehicleService;

    @MockitoBean
    private TmsFeeService feeService;
    @MockitoBean
    private TmsPartyUserService partyUserService;
    @MockitoBean
    private TmsPriceAgreementService priceAgreementService;
    @MockitoBean
    private TmsTripService tripService;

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

        // 调用，并断言异常：类型与归属不匹配、生效日期晚于到期日期
        assertServiceException(() -> createCert(TmsCertOwnerTypeEnum.VEHICLE, vehicleId,
                TmsCertTypeEnum.DRIVER_LICENSE, LocalDate.now()), CERT_TYPE_NOT_MATCH);
        assertServiceException(() -> createCert(TmsCertOwnerTypeEnum.VEHICLE, vehicleId,
                TmsCertTypeEnum.VEHICLE_LICENSE, LocalDate.now().minusYears(3)), CERT_DATE_INVALID);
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
