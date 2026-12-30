package cn.iocoder.yudao.module.tms.service.md.carrier;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbAndRedisUnitTest;
import cn.iocoder.yudao.module.tms.controller.admin.md.carrier.vo.TmsCarrierSaveReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.cert.vo.TmsCertSaveReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.vehicle.vo.TmsVehicleSaveReqVO;
import cn.iocoder.yudao.module.tms.dal.dataobject.md.carrier.TmsCarrierDO;
import cn.iocoder.yudao.module.tms.dal.redis.no.TmsNoRedisDAO;
import cn.iocoder.yudao.module.tms.enums.md.TmsCertOwnerTypeEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsCertTypeEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsOwnershipTypeEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsSettlementMethodEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsVehicleCategoryEnum;
import cn.iocoder.yudao.module.tms.service.dispatch.trip.TmsTripService;
import cn.iocoder.yudao.module.tms.service.finance.fee.TmsFeeService;
import cn.iocoder.yudao.module.tms.service.md.cert.TmsCertServiceImpl;
import cn.iocoder.yudao.module.tms.service.md.driver.TmsDriverService;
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

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.tms.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * {@link TmsCarrierServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import({TmsCarrierServiceImpl.class, TmsCertServiceImpl.class, TmsVehicleServiceImpl.class, TmsNoRedisDAO.class})
public class TmsCarrierServiceImplTest extends BaseDbAndRedisUnitTest {

    /**
     * 手机号、车牌的递增序号，保证唯一
     */
    private static final AtomicInteger SEQUENCE = new AtomicInteger(1000);

    @Resource
    private TmsCarrierServiceImpl carrierService;
    @Resource
    private TmsCertServiceImpl certService;
    @Resource
    private TmsVehicleServiceImpl vehicleService;

    @MockitoBean
    private TmsDriverService driverService;
    @MockitoBean
    private TmsFeeService feeService;
    @MockitoBean
    private TmsPriceAgreementService priceAgreementService;
    @MockitoBean
    private TmsTripService tripService;

    @Test
    public void testCreateCarrier_bankIncomplete() {
        // 准备参数：只填写收款户名
        TmsCarrierSaveReqVO reqVO = buildCarrier("申通干线", TmsSettlementMethodEnum.CASH).setBankAccountName("申通干线");

        // 调用，并断言异常
        assertServiceException(() -> carrierService.createCarrier(reqVO), CARRIER_BANK_INCOMPLETE);
    }

    @Test
    public void testUpdateCarrier_bank() {
        // 准备参数：已停用的承运商
        Long carrierId = createCarrier("申通干线", TmsSettlementMethodEnum.CASH);
        carrierService.updateCarrierStatus(carrierId, CommonStatusEnum.DISABLE.getStatus());
        TmsCarrierSaveReqVO reqVO = buildCarrier("申通干线", TmsSettlementMethodEnum.CASH).setId(carrierId);

        // 调用：填写收款信息
        carrierService.updateCarrier(reqVO.setBankAccountName("申通干线").setBankName("工商银行")
                .setBankAccount("622200001111"));
        // 断言：收款信息随主表保存，启用状态不变
        TmsCarrierDO carrier = carrierService.getCarrier(carrierId);
        assertEquals("622200001111", carrier.getBankAccount());
        assertEquals(CommonStatusEnum.DISABLE.getStatus(), carrier.getStatus());

        // 调用：清空收款信息
        carrierService.updateCarrier(reqVO.setBankAccountName(null).setBankName(null).setBankAccount(null));
        // 断言
        assertNull(carrierService.getCarrier(carrierId).getBankAccount());
    }

    @Test
    public void testDeleteCarrier_used() {
        // 准备参数
        Long carrierId = createCarrier("申通干线", TmsSettlementMethodEnum.CASH);
        createVehicle(carrierId, "30");

        // 调用，并断言异常
        ServiceException ex = assertThrows(ServiceException.class, () -> carrierService.deleteCarrier(carrierId));
        // 断言
        assertEquals(CARRIER_DELETE_FAIL_USED.getCode(), ex.getCode());
    }

    private TmsCarrierSaveReqVO buildCarrier(String name, TmsSettlementMethodEnum settlementMethod) {
        return new TmsCarrierSaveReqVO().setName(name).setCarrierType(1).setContactName("陈经理")
                .setContactMobile("13800000000").setSettlementMethod(settlementMethod.getMethod())
                .setAccountPeriodDays(settlementMethod == TmsSettlementMethodEnum.MONTHLY ? 30 : 0);
    }

    private Long createCarrier(String name, TmsSettlementMethodEnum settlementMethod) {
        Long carrierId = carrierService.createCarrier(buildCarrier(name, settlementMethod));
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

    private Long createCert(TmsCertOwnerTypeEnum ownerType, Long ownerId, TmsCertTypeEnum type, LocalDate expireDate) {
        return certService.createCert(new TmsCertSaveReqVO().setOwnerType(ownerType.getType()).setOwnerId(ownerId)
                .setCertificateType(type.getType()).setStartDate(LocalDate.now().minusYears(2))
                .setExpireDate(expireDate));
    }

    private Integer getOwnershipType(Long carrierId) {
        return (carrierId == null ? TmsOwnershipTypeEnum.SELF : TmsOwnershipTypeEnum.OUTSOURCE).getType();
    }

}
