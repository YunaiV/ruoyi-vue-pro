package cn.iocoder.yudao.module.tms.service.md.carrier;

import cn.iocoder.yudao.framework.common.biz.system.dict.DictDataCommonApi;
import cn.iocoder.yudao.framework.common.biz.system.dict.dto.DictDataRespDTO;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.dict.core.DictFrameworkUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbAndRedisUnitTest;
import cn.iocoder.yudao.module.tms.controller.admin.md.carrier.vo.TmsCarrierSaveReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.cert.vo.TmsCertSaveReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.vehicle.vo.TmsVehicleSaveReqVO;
import cn.iocoder.yudao.module.tms.dal.dataobject.md.carrier.TmsCarrierDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.md.driver.TmsDriverDO;
import cn.iocoder.yudao.module.tms.dal.redis.no.TmsNoRedisDAO;
import cn.iocoder.yudao.module.tms.enums.finance.TmsFeeDirectionEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsCertOwnerTypeEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsCertTypeEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsOwnershipTypeEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsPartyTypeEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsSettlementMethodEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsVehicleCategoryEnum;
import cn.iocoder.yudao.module.tms.service.dispatch.trip.TmsTripService;
import cn.iocoder.yudao.module.tms.service.finance.fee.TmsFeeService;
import cn.iocoder.yudao.module.tms.service.md.cert.TmsCertServiceImpl;
import cn.iocoder.yudao.module.tms.service.md.driver.TmsDriverService;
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
import java.util.Collections;
import java.util.concurrent.atomic.AtomicInteger;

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
 * {@link TmsCarrierServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import({TmsCarrierServiceImpl.class, TmsCertServiceImpl.class, TmsVehicleServiceImpl.class, TmsNoRedisDAO.class,
        ValidationAutoConfiguration.class})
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
    public void testCreateCarrier_bankIncomplete() {
        // 准备参数：只填写收款户名
        TmsCarrierSaveReqVO reqVO = buildCarrier("申通干线", TmsSettlementMethodEnum.CASH).setBankAccountName("申通干线");

        // 调用，并断言异常
        ConstraintViolationException ex = assertThrows(ConstraintViolationException.class,
                () -> carrierService.createCarrier(reqVO));
        // 断言
        assertTrue(ex.getMessage().contains("收款户名、开户行、收款账号需要同时填写或同时为空"));
    }

    @Test
    public void testCreateCarrier_monthlyWithoutPeriod() {
        // 准备参数
        TmsCarrierSaveReqVO reqVO = buildCarrier("申通干线", TmsSettlementMethodEnum.MONTHLY).setAccountPeriodDays(0);

        // 调用，并断言异常
        ConstraintViolationException ex = assertThrows(ConstraintViolationException.class,
                () -> carrierService.createCarrier(reqVO));
        // 断言
        assertTrue(ex.getMessage().contains("月结时，账期天数需要在 1~365 之间"));
    }

    @Test
    public void testCreateCarrier_duplicate() {
        // 准备参数
        carrierService.createCarrier(buildCarrier("申通干线", TmsSettlementMethodEnum.CASH).setTaxNo("91310000A"));

        // 调用，并断言异常：名称、统一社会信用代码重复
        assertServiceException(() -> carrierService.createCarrier(
                buildCarrier("申通干线", TmsSettlementMethodEnum.CASH)), CARRIER_NAME_DUPLICATE, "申通干线");
        assertServiceException(() -> carrierService.createCarrier(
                buildCarrier("其它承运商", TmsSettlementMethodEnum.CASH).setTaxNo("91310000A")),
                CARRIER_TAX_NO_DUPLICATE, "91310000A");
    }

    @Test
    public void testUpdateCarrier_clearAccountPeriodDays() {
        // 准备参数：月结的承运商
        Long carrierId = createCarrier("申通干线", TmsSettlementMethodEnum.MONTHLY);
        String code = carrierService.getCarrier(carrierId).getCode();

        // 调用：改为现结，仍传入账期，不传编码
        carrierService.updateCarrier(buildCarrier("申通干线", TmsSettlementMethodEnum.CASH).setId(carrierId)
                .setAccountPeriodDays(30));
        // 断言：非月结时账期清零，编码沿用
        TmsCarrierDO carrier = carrierService.getCarrier(carrierId);
        assertEquals(0, carrier.getAccountPeriodDays());
        assertEquals(code, carrier.getCode());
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
    public void testDeleteCarrier_vehicleExists() {
        // 准备参数
        Long carrierId = createCarrier("申通干线", TmsSettlementMethodEnum.CASH);
        createVehicle(carrierId, "30");

        // 调用，并断言异常
        assertServiceException(() -> carrierService.deleteCarrier(carrierId), CARRIER_DELETE_FAIL_VEHICLE_EXISTS);
    }

    @Test
    public void testDeleteCarrier_driverExists() {
        // 准备参数
        Long carrierId = createCarrier("申通干线", TmsSettlementMethodEnum.CASH);
        // mock 方法
        when(driverService.getDriverListByCarrierIds(Collections.singleton(carrierId)))
                .thenReturn(Collections.singletonList(new TmsDriverDO()));

        // 调用，并断言异常
        assertServiceException(() -> carrierService.deleteCarrier(carrierId), CARRIER_DELETE_FAIL_DRIVER_EXISTS);
    }

    @Test
    public void testDeleteCarrier_tripExists() {
        // 准备参数
        Long carrierId = createCarrier("申通干线", TmsSettlementMethodEnum.CASH);
        // mock 方法
        when(tripService.getTripCountByCarrierId(carrierId)).thenReturn(1L);

        // 调用，并断言异常
        assertServiceException(() -> carrierService.deleteCarrier(carrierId), CARRIER_DELETE_FAIL_TRIP_EXISTS);
    }

    @Test
    public void testDeleteCarrier_agreementExists() {
        // 准备参数
        Long carrierId = createCarrier("申通干线", TmsSettlementMethodEnum.CASH);
        // mock 方法
        when(priceAgreementService.getPriceAgreementCount(TmsFeeDirectionEnum.PAYABLE.getDirection(), carrierId))
                .thenReturn(1L);

        // 调用，并断言异常
        assertServiceException(() -> carrierService.deleteCarrier(carrierId), CARRIER_DELETE_FAIL_AGREEMENT_EXISTS);
    }

    @Test
    public void testDeleteCarrier_feeExists() {
        // 准备参数
        Long carrierId = createCarrier("申通干线", TmsSettlementMethodEnum.CASH);
        // mock 方法
        when(feeService.getFeeCountByParty(TmsPartyTypeEnum.CARRIER.getType(), carrierId)).thenReturn(1L);

        // 调用，并断言异常
        assertServiceException(() -> carrierService.deleteCarrier(carrierId), CARRIER_DELETE_FAIL_FEE_EXISTS);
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
