package cn.iocoder.yudao.module.tms.service.order.agreement;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.biz.system.dict.DictDataCommonApi;
import cn.iocoder.yudao.framework.common.biz.system.dict.dto.DictDataRespDTO;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.dict.core.DictFrameworkUtils;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbAndRedisUnitTest;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.tms.controller.admin.dispatch.trip.vo.TmsTripCreateReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.dispatch.trip.vo.TmsTripDepartReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.dispatch.trip.vo.TmsTripStopArriveReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.dispatch.trip.vo.TmsTripStopFinishReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.dispatch.trip.vo.TmsTripUpdateLoadedReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.finance.fee.vo.TmsFeeCreateReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.finance.fee.vo.TmsFeeUpdateReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.carrier.vo.TmsCarrierSaveReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.cert.vo.TmsCertSaveReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.customer.vo.TmsCustomerSaveReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.driver.vo.TmsDriverSaveReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.vehicle.vo.TmsVehicleSaveReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.order.agreement.vo.TmsPriceAgreementSaveReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.order.agreement.vo.TmsPriceCalculateReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.order.agreement.vo.TmsPriceCalculateRespVO;
import cn.iocoder.yudao.module.tms.controller.admin.order.vo.TmsOrderSaveReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.transit.receipt.vo.TmsReceiptCancelConfirmReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.transit.receipt.vo.TmsReceiptConfirmReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.transit.receipt.vo.TmsReceiptUploadReqVO;
import cn.iocoder.yudao.module.tms.dal.dataobject.dispatch.trip.TmsTripDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.dispatch.trip.TmsTripStopDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.finance.fee.TmsFeeDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.transit.receipt.TmsReceiptDO;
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
import cn.iocoder.yudao.module.tms.enums.order.TmsOrderStatusEnum;
import cn.iocoder.yudao.module.tms.enums.order.TmsPriceTypeEnum;
import cn.iocoder.yudao.module.tms.enums.order.TmsTransportModeEnum;
import cn.iocoder.yudao.module.tms.service.dispatch.trip.TmsTripServiceImpl;
import cn.iocoder.yudao.module.tms.service.finance.fee.TmsFeeServiceImpl;
import cn.iocoder.yudao.module.tms.service.finance.statement.TmsStatementServiceImpl;
import cn.iocoder.yudao.module.tms.service.finance.statement.TmsStatementSettleServiceImpl;
import cn.iocoder.yudao.module.tms.service.md.carrier.TmsCarrierServiceImpl;
import cn.iocoder.yudao.module.tms.service.md.cert.TmsCertServiceImpl;
import cn.iocoder.yudao.module.tms.service.md.customer.TmsCustomerAddressService;
import cn.iocoder.yudao.module.tms.service.md.customer.TmsCustomerServiceImpl;
import cn.iocoder.yudao.module.tms.service.md.driver.TmsDriverServiceImpl;
import cn.iocoder.yudao.module.tms.service.md.partyuser.TmsPartyUserServiceImpl;
import cn.iocoder.yudao.module.tms.service.md.vehicle.TmsVehicleServiceImpl;
import cn.iocoder.yudao.module.tms.service.order.TmsOrderServiceImpl;
import cn.iocoder.yudao.module.tms.service.transit.exception.TmsExceptionService;
import cn.iocoder.yudao.module.tms.service.transit.execution.TmsTransitExecutionServiceImpl;
import cn.iocoder.yudao.module.tms.service.transit.receipt.TmsReceiptAuditServiceImpl;
import cn.iocoder.yudao.module.tms.service.transit.receipt.TmsReceiptServiceImpl;
import cn.iocoder.yudao.module.tms.service.transit.track.TmsTrackEventServiceImpl;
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
import java.util.concurrent.atomic.AtomicInteger;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.tms.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * {@link TmsPriceAgreementServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import({TmsPriceAgreementServiceImpl.class, TmsCustomerServiceImpl.class, TmsPartyUserServiceImpl.class,
        TmsCarrierServiceImpl.class, TmsCertServiceImpl.class, TmsVehicleServiceImpl.class, TmsDriverServiceImpl.class,
        TmsOrderServiceImpl.class, TmsTripServiceImpl.class,
        TmsTransitExecutionServiceImpl.class, TmsTrackEventServiceImpl.class,
        TmsReceiptServiceImpl.class, TmsReceiptAuditServiceImpl.class, TmsFeeServiceImpl.class,
        TmsStatementServiceImpl.class, TmsStatementSettleServiceImpl.class, TmsNoRedisDAO.class,
        ValidationAutoConfiguration.class})
public class TmsPriceAgreementServiceImplTest extends BaseDbAndRedisUnitTest {

    /**
     * 操作人用户编号
     */
    private static final Long USER_ID = 1L;
    /**
     * 上海市宝山区
     */
    private static final Integer AREA_LOAD = 310113;
    /**
     * 江苏省昆山市
     */
    private static final Integer AREA_UNLOAD = 320583;
    /**
     * 不存在的地区编号
     */
    private static final Integer AREA_NOT_EXISTS_ID = 999999;
    /**
     * 手机号、车牌的递增序号，保证唯一
     */
    private static final AtomicInteger SEQUENCE = new AtomicInteger(1000);

    @Resource
    private TmsPriceAgreementServiceImpl priceAgreementService;
    @Resource
    private TmsCustomerServiceImpl customerService;
    @Resource
    private TmsCarrierServiceImpl carrierService;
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
    private TmsTransitExecutionServiceImpl transitExecutionService;
    @Resource
    private TmsReceiptServiceImpl receiptService;
    @Resource
    private TmsReceiptAuditServiceImpl receiptAuditService;
    @Resource
    private TmsFeeServiceImpl feeService;

    @Resource
    private TmsFeeMapper feeMapper;

    @MockitoBean
    private TmsCustomerAddressService customerAddressService;
    @MockitoBean
    private TmsExceptionService exceptionService;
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
    public void testCalculatePrice_tier() {
        // 准备参数：0~10 吨 100 元/吨，10 吨以上 80 元/吨
        Long customerId = createCustomer("华东特钢", TmsSettlementMethodEnum.CASH);
        priceAgreementService.createPriceAgreement(buildAgreement(customerId,
                buildItem(TmsPriceTypeEnum.WEIGHT, "0", "10", 10000L),
                buildItem(TmsPriceTypeEnum.WEIGHT, "10", null, 8000L)));

        // 调用，并断言：左闭右开
        assertEquals(30000L, calculatePrice(customerId, "3").getPrice());
        assertEquals(99999L, calculatePrice(customerId, "9.9999").getPrice());
        assertEquals(80000L, calculatePrice(customerId, "10").getPrice());
        assertEquals(800000L, calculatePrice(customerId, "100").getPrice());
    }

    @Test
    public void testCalculatePrice_notMatch() {
        // 准备参数
        Long customerId = createCustomer("华东特钢", TmsSettlementMethodEnum.CASH);

        // 调用，并断言异常
        assertServiceException(() -> calculatePrice(customerId, "3"), PRICE_AGREEMENT_NOT_MATCH);
    }

    @Test
    public void testCalculatePrice_tierGap() {
        // 准备参数：0~10 与 12 以上，中间断档
        Long customerId = createCustomer("华东特钢", TmsSettlementMethodEnum.CASH);
        Long agreementId = priceAgreementService.createPriceAgreement(buildAgreement(customerId,
                buildItem(TmsPriceTypeEnum.WEIGHT, "0", "10", 10000L),
                buildItem(TmsPriceTypeEnum.WEIGHT, "12", null, 8000L)));

        // 调用，并断言：断档外正常计价
        assertEquals(96000L, calculatePrice(customerId, "12").getPrice());

        // 调用，并断言异常：断档内没有价格
        assertServiceException(() -> calculatePrice(customerId, "11"), PRICE_AGREEMENT_ITEM_NOT_MATCH,
                priceAgreementService.getPriceAgreement(agreementId).getNo());
    }

    @Test
    public void testCreatePriceAgreement_tierInvalid() {
        // 准备参数
        Long customerId = createCustomer("华东特钢", TmsSettlementMethodEnum.CASH);

        // 调用，并断言异常：阶梯重叠
        assertServiceException(() -> priceAgreementService.createPriceAgreement(buildAgreement(customerId,
                buildItem(TmsPriceTypeEnum.WEIGHT, "0", "10", 10000L),
                buildItem(TmsPriceTypeEnum.WEIGHT, "8", null, 8000L))), PRICE_AGREEMENT_TIER_INVALID, 1);

        // 调用，并断言异常：上限不大于下限
        assertServiceException(() -> priceAgreementService.createPriceAgreement(buildAgreement(customerId,
                buildItem(TmsPriceTypeEnum.WEIGHT, "10", "10", 10000L))), PRICE_AGREEMENT_TIER_INVALID, 1);

        // 调用，并断言异常：不封顶的阶梯不是最后一档
        assertServiceException(() -> priceAgreementService.createPriceAgreement(buildAgreement(customerId,
                buildItem(TmsPriceTypeEnum.WEIGHT, "0", null, 10000L),
                buildItem(TmsPriceTypeEnum.WEIGHT, "10", "20", 8000L))), PRICE_AGREEMENT_TIER_INVALID, 1);
    }

    @Test
    public void testCreatePriceAgreement_areaInvalid() {
        // 准备参数
        Long customerId = createCustomer("华东特钢", TmsSettlementMethodEnum.CASH);
        TmsPriceAgreementSaveReqVO reqVO = buildAgreement(customerId,
                buildItem(TmsPriceTypeEnum.WEIGHT, "0", null, 10000L)
                        .setStartAreaId(AREA_NOT_EXISTS_ID).setEndAreaId(AREA_NOT_EXISTS_ID));

        // 调用，并断言异常
        ConstraintViolationException ex = assertThrows(ConstraintViolationException.class,
                () -> priceAgreementService.createPriceAgreement(reqVO));
        // 断言
        assertTrue(ex.getMessage().contains("始发地区不存在"));
        assertTrue(ex.getMessage().contains("目的地区不存在"));
    }

    @Test
    public void testCreatePriceAgreement_dateInvalid() {
        // 准备参数：生效结束日期早于开始日期
        Long customerId = createCustomer("华东特钢", TmsSettlementMethodEnum.CASH);
        TmsPriceAgreementSaveReqVO reqVO = buildAgreement(customerId,
                buildItem(TmsPriceTypeEnum.WEIGHT, "0", null, 10000L))
                .setEffectiveStartDate(LocalDate.now()).setEffectiveEndDate(LocalDate.now().minusDays(1));

        // 调用，并断言异常
        ConstraintViolationException ex = assertThrows(ConstraintViolationException.class,
                () -> priceAgreementService.createPriceAgreement(reqVO));
        // 断言
        assertTrue(ex.getMessage().contains("生效结束日期不能早于开始日期"));
    }

    @Test
    public void testValidatePriceAgreementNoUnique() {
        // 准备参数
        Long customerId = createCustomer("华东特钢", TmsSettlementMethodEnum.CASH);
        Long agreementId = priceAgreementService.createPriceAgreement(buildAgreement(customerId,
                buildItem(TmsPriceTypeEnum.WEIGHT, "0", null, 10000L)));
        String no = priceAgreementService.getPriceAgreement(agreementId).getNo();

        // 调用：排除自己时不重复
        priceAgreementService.validatePriceAgreementNoUnique(agreementId, no);
        // 调用，并断言异常：新增时重复
        assertServiceException(() -> priceAgreementService.validatePriceAgreementNoUnique(null, no),
                PRICE_AGREEMENT_NO_DUPLICATE, no);
    }

    @Test
    public void testUpdatePriceAgreement_success() {
        // 准备参数：已停用的协议，原有两档
        Long customerId = createCustomer("华东特钢", TmsSettlementMethodEnum.CASH);
        Long agreementId = priceAgreementService.createPriceAgreement(buildAgreement(customerId,
                buildItem(TmsPriceTypeEnum.WEIGHT, "0", "10", 10000L),
                buildItem(TmsPriceTypeEnum.WEIGHT, "10", null, 8000L)).setEnable(false));
        String no = priceAgreementService.getPriceAgreement(agreementId).getNo();

        // 调用：改为一档，并启用
        priceAgreementService.updatePriceAgreement(buildAgreement(customerId,
                buildItem(TmsPriceTypeEnum.WEIGHT, "0", null, 9000L)).setId(agreementId));
        // 断言：编号不变，明细全量替换，按新价格计价
        assertEquals(no, priceAgreementService.getPriceAgreement(agreementId).getNo());
        assertEquals(1, priceAgreementService.getPriceAgreementItemList(agreementId).size());
        assertEquals(90000L, calculatePrice(customerId, "10").getPrice());
        assertEquals("90.00 元/吨 × 10 吨 = 900.00 元", calculatePrice(customerId, "10").getFormula());
    }

    @Test
    public void testCreatePriceAgreement_overlap() {
        // 准备参数
        Long customerId = createCustomer("华东特钢", TmsSettlementMethodEnum.CASH);
        priceAgreementService.createPriceAgreement(buildAgreement(customerId,
                buildItem(TmsPriceTypeEnum.WEIGHT, "0", null, 10000L)));

        // 调用，并断言异常：同一货主的生效日期不能重叠
        ServiceException ex = assertThrows(ServiceException.class, () -> priceAgreementService.createPriceAgreement(
                buildAgreement(customerId, buildItem(TmsPriceTypeEnum.WEIGHT, "0", null, 9000L)).setName("新协议")));
        // 断言
        assertEquals(PRICE_AGREEMENT_OVERLAP.getCode(), ex.getCode());
    }

    @Test
    public void testUpdatePriceAgreementStatus_adjustPrice() {
        // 准备参数：启用中的协议
        Long customerId = createCustomer("华东特钢", TmsSettlementMethodEnum.CASH);
        Long agreementId = priceAgreementService.createPriceAgreement(buildAgreement(customerId,
                buildItem(TmsPriceTypeEnum.WEIGHT, "0", null, 10000L)));

        // 调用，并断言异常：启用中的协议不能修改、删除
        TmsPriceAgreementSaveReqVO updateReqVO = buildAgreement(customerId,
                buildItem(TmsPriceTypeEnum.WEIGHT, "0", null, 1L)).setId(agreementId);
        assertServiceException(() -> priceAgreementService.updatePriceAgreement(updateReqVO),
                PRICE_AGREEMENT_ENABLED_FORBIDDEN);
        assertServiceException(() -> priceAgreementService.deletePriceAgreement(agreementId),
                PRICE_AGREEMENT_ENABLED_FORBIDDEN);

        // 调用：停用旧协议，并新建协议
        priceAgreementService.updatePriceAgreementStatus(agreementId, CommonStatusEnum.DISABLE.getStatus());
        Long newAgreementId = priceAgreementService.createPriceAgreement(buildAgreement(customerId,
                buildItem(TmsPriceTypeEnum.WEIGHT, "0", null, 20000L)));
        // 断言：按新协议计价；旧协议的有效期不变，也不能重新启用
        assertEquals(newAgreementId, calculatePrice(customerId, "10").getAgreementId());
        assertEquals(200000L, calculatePrice(customerId, "10").getPrice());
        assertEquals(LocalDate.now().plusYears(1),
                priceAgreementService.getPriceAgreement(agreementId).getEffectiveEndDate());
        assertServiceException(() -> priceAgreementService.updatePriceAgreementStatus(agreementId,
                CommonStatusEnum.ENABLE.getStatus()), PRICE_AGREEMENT_OVERLAP,
                priceAgreementService.getPriceAgreement(newAgreementId).getNo());
    }

    @Test
    public void testDeletePriceAgreement_used() {
        // 准备参数：两份停用的协议，其中一份已被派车单使用
        Long carrierId = createCarrier("华运物流", TmsSettlementMethodEnum.MONTHLY);
        Long usedId = createPayableAgreement(carrierId, null);
        createAgreementTrip(carrierId, createBulkOrder("30"), 300000L, usedId);
        priceAgreementService.updatePriceAgreementStatus(usedId, CommonStatusEnum.DISABLE.getStatus());
        Long unusedId = createPayableAgreement(carrierId, null);
        priceAgreementService.updatePriceAgreementStatus(unusedId, CommonStatusEnum.DISABLE.getStatus());

        // 调用，并断言异常：已被使用的不能删除
        assertServiceException(() -> priceAgreementService.deletePriceAgreement(usedId),
                PRICE_AGREEMENT_ENABLED_FORBIDDEN);

        // 调用
        priceAgreementService.deletePriceAgreement(unusedId);
        // 断言
        assertNull(priceAgreementService.getPriceAgreement(unusedId));
    }

    private TmsPriceAgreementSaveReqVO buildAgreement(Long customerId, TmsPriceAgreementSaveReqVO.Item... items) {
        return new TmsPriceAgreementSaveReqVO().setName("年度协议").setPartnerId(customerId).setEnable(true)
                .setDirection(TmsFeeDirectionEnum.RECEIVABLE.getDirection())
                .setEffectiveStartDate(LocalDate.now().minusDays(1)).setEffectiveEndDate(LocalDate.now().plusYears(1))
                .setItems(Arrays.asList(items));
    }

    private TmsPriceAgreementSaveReqVO.Item buildItem(TmsPriceTypeEnum priceType, String min, String max,
                                                      Long unitPrice) {
        return new TmsPriceAgreementSaveReqVO.Item().setPriceType(priceType.getType())
                .setMeasureMin(new BigDecimal(min)).setMeasureMax(max != null ? new BigDecimal(max) : null)
                .setUnitPrice(unitPrice);
    }

    private TmsPriceCalculateRespVO calculatePrice(Long customerId, String weight) {
        return priceAgreementService.calculatePrice(new TmsPriceCalculateReqVO().setPartnerId(customerId)
                .setDirection(TmsFeeDirectionEnum.RECEIVABLE.getDirection()).setBizDate(LocalDate.now())
                .setStartAreaId(AREA_LOAD).setEndAreaId(AREA_UNLOAD).setWeight(new BigDecimal(weight)));
    }

    @Test
    public void testCreateTrip_wrongAgreement() {
        // 准备参数：应收协议不能作为派车应付协议
        Long customerId = createCustomer("华东特钢", TmsSettlementMethodEnum.CASH);
        Long id = priceAgreementService.createPriceAgreement(buildAgreement(customerId,
                buildItem(TmsPriceTypeEnum.WEIGHT, "0", null, 10000L)));
        Long orderId = createOrder(customerId, TmsTransportModeEnum.BULK, "30", "0", 0, 600000L);

        // 调用，并断言异常
        assertServiceException(() -> tripService.createTrip(buildTrip(null, createVehicle(null, "30"),
                createDriver(null, "王师傅"), 300000L, orderId).setPriceAgreementId(id)), TRIP_CHECK_FAIL,
                "应付价格协议无效或不属于该承运商");
    }

    @Test
    public void testCreateTrip_agreementPrice() {
        // 准备参数
        Long carrierId = createCarrier("华运物流", TmsSettlementMethodEnum.MONTHLY);
        Long agreementId = createPayableAgreement(carrierId, null);
        Long orderId = createBulkOrder("30");

        // 调用
        Long tripId = createAgreementTrip(carrierId, orderId, 300000L, agreementId);
        // 断言：记录协议和明细快照
        assertEquals(agreementId, getTrip(tripId).getPriceAgreementId());
        TmsFeeDO fee = feeService.getPayableFeeListByTripId(tripId).get(0);
        assertEquals(300000L, fee.getAmount());
        assertEquals(10000L, fee.getUnitPrice());
        assertNotNull(fee.getPriceAgreementItemId());
    }

    @Test
    public void testCreateTrip_agreementPriceInvalid() {
        // 准备参数：一份协议可命中，另一份协议的线路不匹配
        Long carrierId = createCarrier("华运物流", TmsSettlementMethodEnum.MONTHLY);
        Long agreementId = createPayableAgreement(carrierId, null);
        Long otherCarrierId = createCarrier("申通干线", TmsSettlementMethodEnum.MONTHLY);
        Long otherAgreementId = createPayableAgreement(otherCarrierId, AREA_LOAD);
        Long orderId = createBulkOrder("30");

        // 调用，并断言异常：金额与协议价不一致
        assertServiceException(() -> createAgreementTrip(carrierId, orderId, 298000L, agreementId),
                TRIP_CHECK_FAIL, "协议价已变化，请重新试算");

        // 调用，并断言异常：没有命中协议明细
        assertServiceException(() -> createAgreementTrip(otherCarrierId, orderId, 300000L, otherAgreementId),
                TRIP_CHECK_FAIL, "协议价已变化，请重新试算");

        // 调用，并断言异常：没有应付金额
        assertServiceException(() -> createAgreementTrip(carrierId, orderId, null, agreementId),
                TRIP_CHECK_FAIL, "采用协议价时，干线应付不能为空");
        // 断言：全部回滚
        assertNotDispatched(orderId);
    }

    @Test
    public void testCreateTrip_manualPrice() {
        // 准备参数：承运商有协议，本次人工议价
        Long carrierId = createCarrier("华运物流", TmsSettlementMethodEnum.MONTHLY);
        createPayableAgreement(carrierId, null);

        // 调用
        Long tripId = createAgreementTrip(carrierId, createBulkOrder("30"), 298000L, null);
        // 断言：保留议价，不关联协议
        TmsFeeDO fee = feeService.getPayableFeeListByTripId(tripId).get(0);
        assertEquals(298000L, fee.getAmount());
        assertNull(fee.getPriceAgreementItemId());
        assertNull(getTrip(tripId).getPriceAgreementId());
    }

    private Long createPayableAgreement(Long carrierId, Integer endAreaId) {
        return priceAgreementService.createPriceAgreement(buildAgreement(carrierId,
                buildItem(TmsPriceTypeEnum.WEIGHT, "0", null, 10000L).setEndAreaId(endAreaId))
                .setDirection(TmsFeeDirectionEnum.PAYABLE.getDirection()));
    }

    private Long createBulkOrder(String weight) {
        return createOrder(createCustomer("华东特钢", TmsSettlementMethodEnum.CASH), TmsTransportModeEnum.BULK,
                weight, "0", 0, 600000L);
    }

    private Long createAgreementTrip(Long carrierId, Long orderId, Long payableAmount, Long agreementId) {
        return tripService.createTrip(buildTrip(carrierId, createVehicle(carrierId, "30"),
                createDriver(carrierId, "王师傅"), payableAmount, orderId).setPriceAgreementId(agreementId));
    }

    private void assertNotDispatched(Long orderId) {
        assertEquals(TmsOrderStatusEnum.PENDING_DISPATCH.getStatus(), orderService.getOrder(orderId).getStatus());
        assertEquals(0, BigDecimal.ZERO.compareTo(orderService.getOrder(orderId).getDispatchedMeasure()));
        assertTrue(tripService.getTripOrderListByOrderIds(Collections.singleton(orderId)).isEmpty());
        assertTrue(getFees(null, null).stream()
                .noneMatch(fee -> TmsFeeDirectionEnum.PAYABLE.getDirection().equals(fee.getDirection())));
    }

    @Test
    public void testConfirmReceipt_repriceAfterLoadChange() {
        assertTripFreight(300000L, 297000L);
    }

    @Test
    public void testConfirmReceipt_keepNegotiatedPrice() {
        assertTripFreight(298000L, 298000L);
    }

    @Test
    public void testCreateFee_agreementFreightAfterAudit() {
        assertTripFreight(null, 297000L);
    }

    @Test
    public void testUpdateFee_agreementFreightRemarkOnly() {
        assertTripFreight(300000L, 297000L, true);
    }

    private void assertTripFreight(Long freight, Long expected) {
        assertTripFreight(freight, expected, false);
    }

    /** 原计划 30 吨，实装 29.8 吨，实收 29.7 吨 */
    private void assertTripFreight(Long freight, Long expected, boolean editRemark) {
        // 准备参数：每吨 100 元，派车后修正实装量
        Long carrierId = createCarrier("华运物流", TmsSettlementMethodEnum.MONTHLY);
        Long id = priceAgreementService.createPriceAgreement(buildAgreement(carrierId,
                buildItem(TmsPriceTypeEnum.WEIGHT, "0", null, 10000L))
                .setDirection(TmsFeeDirectionEnum.PAYABLE.getDirection()));
        Long orderId = createOrder(createCustomer("华东特钢", TmsSettlementMethodEnum.CASH),
                TmsTransportModeEnum.BULK, "30", "0", 0, 600000L);
        // 与协议价 300000 分一致时才采用协议，否则为人工议价
        Long tripId = createAgreementTrip(carrierId, orderId, freight,
                Long.valueOf(300000L).equals(freight) ? id : null);
        runTrip(tripId);
        tripService.updateTripLoaded(new TmsTripUpdateLoadedReqVO().setId(tripId).setReason("实装修正")
                .setOrders(Collections.singletonList(new TmsTripUpdateLoadedReqVO.Order().setOrderId(orderId)
                        .setLoadedMeasure(new BigDecimal("29.8")))));

        if (editRemark) {
            updateCostRemark(tripId);
        }

        // 调用
        confirmReceipt(uploadReceipt(tripId, orderId, "29.8", "29.7"));
        if (freight == null) {
            TmsPriceCalculateRespVO price = priceAgreementService.calculatePriceByTripId(tripId);
            TmsFeeCreateReqVO createReqVO = new TmsFeeCreateReqVO().setTripId(tripId)
                    .setDirection(TmsFeeDirectionEnum.PAYABLE.getDirection())
                    .setFeeType(TmsFeeTypeEnum.FREIGHT.getType()).setAmount(price.getPrice())
                    .setPriceAgreementId(price.getAgreementId()).setOccurTime(LocalDateTime.now())
                    .setRemark("核收后补录");
            feeService.createFee(createReqVO);
            assertServiceException(() -> feeService.createFee(createReqVO), FEE_TRIP_FREIGHT_EXISTS);
        }
        // 断言：协议运费按实收计价，人工议价保留
        assertEquals(expected, feeService.getPayableFeeListByTripId(tripId).get(0).getAmount());
        if (editRemark || freight == null) {
            updateCostRemark(tripId);
            receiptAuditService.cancelConfirmReceipt(new TmsReceiptCancelConfirmReqVO()
                    .setId(receiptService.getReceipt(orderId, tripId).getId()).setReason("磅单复查"));
            assertEquals(298000L, feeService.getPayableFeeListByTripId(tripId).get(0).getAmount());
        }
    }

    private void updateCostRemark(Long tripId) {
        TmsFeeDO fee = feeService.getPayableFeeListByTripId(tripId).get(0);
        feeService.updateFee(new TmsFeeUpdateReqVO().setId(fee.getId()).setFeeType(fee.getFeeType())
                .setAmount(fee.getAmount()).setOccurTime(fee.getOccurTime()).setRemark("复核备注"));
    }

    private Long createCustomer(String name, TmsSettlementMethodEnum settlementMethod) {
        return customerService.createCustomer(new TmsCustomerSaveReqVO().setName(name)
                .setSettlementMethod(settlementMethod.getMethod())
                .setAccountPeriodDays(settlementMethod == TmsSettlementMethodEnum.MONTHLY ? 30 : 0));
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

    private TmsTripDO getTrip(Long tripId) {
        return tripService.getTrip(tripId);
    }

    private List<TmsTripStopDO> getTripStops(Long tripId) {
        return tripService.getTripStopListByTripIds(Collections.singleton(tripId));
    }

    private void departTrip(Long tripId) {
        transitExecutionService.departTrip(new TmsTripDepartReqVO().setId(tripId).setRemark("电话确认"), USER_ID);
    }

    private void arriveStop(Long stopId) {
        transitExecutionService.arriveTripStop(new TmsTripStopArriveReqVO().setStopId(stopId)
                .setConfirmSkip(false).setRemark("电话确认"), USER_ID);
    }

    private void finishStop(Long stopId) {
        transitExecutionService.finishTripStop(new TmsTripStopFinishReqVO().setStopId(stopId)
                .setRemark("电话确认"), USER_ID);
    }

    /**
     * 发车，并按顺序完成全部站点
     *
     * @param tripId 派车单编号
     */
    private void runTrip(Long tripId) {
        departTrip(tripId);
        getTripStops(tripId).forEach(stop -> {
            arriveStop(stop.getId());
            finishStop(stop.getId());
        });
    }

    private Long uploadReceipt(Long tripId, Long orderId, String loadWeight, String receiveWeight) {
        Long receiptId = receiptService.getReceipt(orderId, tripId).getId();
        TmsReceiptUploadReqVO reqVO = new TmsReceiptUploadReqVO().setId(receiptId)
                .setFileUrls(Collections.singletonList("https://static.iocoder.cn/receipt.jpg"));
        if (loadWeight != null) {
            reqVO.setPoundFileUrls(Collections.singletonList("https://static.iocoder.cn/pound.jpg"))
                    .setLoadWeight(new BigDecimal(loadWeight)).setReceiveWeight(new BigDecimal(receiveWeight));
        }
        receiptService.uploadReceipt(reqVO);
        return receiptId;
    }

    private void confirmReceipt(Long receiptId) {
        TmsReceiptDO receipt = receiptService.getReceipt(receiptId);
        receiptAuditService.confirmReceipt(new TmsReceiptConfirmReqVO().setId(receiptId)
                .setLoadWeight(receipt.getLoadWeight()).setReceiveWeight(receipt.getReceiveWeight()), USER_ID);
    }

    private List<TmsFeeDO> getFees(Long orderId, Long tripId) {
        return feeMapper.selectList(new LambdaQueryWrapperX<TmsFeeDO>()
                .eqIfPresent(TmsFeeDO::getOrderId, orderId).eqIfPresent(TmsFeeDO::getTripId, tripId)
                .orderByAsc(TmsFeeDO::getId));
    }

}
