package cn.iocoder.yudao.module.tms.service.md.customer;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.biz.system.dict.DictDataCommonApi;
import cn.iocoder.yudao.framework.common.biz.system.dict.dto.DictDataRespDTO;
import cn.iocoder.yudao.framework.dict.core.DictFrameworkUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbAndRedisUnitTest;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.tms.controller.admin.md.customer.vo.TmsCustomerAddressSaveReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.customer.vo.TmsCustomerSaveReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.partyuser.vo.TmsPartyUserBindReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.order.vo.TmsOrderSaveReqVO;
import cn.iocoder.yudao.module.tms.dal.dataobject.finance.fee.TmsFeeDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.md.customer.TmsCustomerDO;
import cn.iocoder.yudao.module.tms.dal.mysql.finance.fee.TmsFeeMapper;
import cn.iocoder.yudao.module.tms.dal.redis.no.TmsNoRedisDAO;
import cn.iocoder.yudao.module.tms.enums.finance.TmsFeeDirectionEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsPartyTypeEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsSettlementMethodEnum;
import cn.iocoder.yudao.module.tms.enums.order.TmsMeasureTypeEnum;
import cn.iocoder.yudao.module.tms.enums.order.TmsOrderSourceTypeEnum;
import cn.iocoder.yudao.module.tms.enums.order.TmsTransportModeEnum;
import cn.iocoder.yudao.module.tms.service.dispatch.trip.TmsTripService;
import cn.iocoder.yudao.module.tms.service.finance.fee.TmsFeeServiceImpl;
import cn.iocoder.yudao.module.tms.service.finance.statement.TmsStatementServiceImpl;
import cn.iocoder.yudao.module.tms.service.finance.statement.TmsStatementSettleServiceImpl;
import cn.iocoder.yudao.module.tms.service.md.carrier.TmsCarrierServiceImpl;
import cn.iocoder.yudao.module.tms.service.md.cert.TmsCertService;
import cn.iocoder.yudao.module.tms.service.md.driver.TmsDriverServiceImpl;
import cn.iocoder.yudao.module.tms.service.md.partyuser.TmsPartyUserServiceImpl;
import cn.iocoder.yudao.module.tms.service.md.vehicle.TmsVehicleService;
import cn.iocoder.yudao.module.tms.service.order.TmsOrderServiceImpl;
import cn.iocoder.yudao.module.tms.service.order.agreement.TmsPriceAgreementService;
import cn.iocoder.yudao.module.tms.service.transit.exception.TmsExceptionService;
import cn.iocoder.yudao.module.tms.service.transit.receipt.TmsReceiptAuditService;
import cn.iocoder.yudao.module.tms.service.transit.receipt.TmsReceiptService;
import jakarta.annotation.Resource;
import jakarta.validation.ConstraintViolationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.validation.ValidationAutoConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.math.BigDecimal;
import java.util.Arrays;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.randomPojo;
import static cn.iocoder.yudao.module.tms.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * {@link TmsCustomerServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import({TmsCustomerServiceImpl.class, TmsCustomerAddressServiceImpl.class, TmsPartyUserServiceImpl.class,
        TmsCarrierServiceImpl.class, TmsDriverServiceImpl.class, TmsOrderServiceImpl.class, TmsFeeServiceImpl.class,
        TmsStatementServiceImpl.class, TmsStatementSettleServiceImpl.class, TmsNoRedisDAO.class,
        ValidationAutoConfiguration.class})
public class TmsCustomerServiceImplTest extends BaseDbAndRedisUnitTest {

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

    @Resource
    private TmsCustomerServiceImpl customerService;
    @Resource
    private TmsOrderServiceImpl orderService;
    @Resource
    private TmsCustomerAddressServiceImpl customerAddressService;
    @Resource
    private TmsPartyUserServiceImpl partyUserService;

    @Resource
    private TmsFeeMapper feeMapper;

    @MockitoBean
    private TmsCertService certService;
    @MockitoBean
    private TmsExceptionService exceptionService;
    @MockitoBean
    private TmsPriceAgreementService priceAgreementService;
    @MockitoBean
    private TmsReceiptAuditService receiptAuditService;
    @MockitoBean
    private TmsReceiptService receiptService;
    @MockitoBean
    private TmsTripService tripService;
    @MockitoBean
    private TmsVehicleService vehicleService;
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
    public void testCreateCustomer_success() {
        // 调用
        Long customerId = createCustomer("华东特钢", TmsSettlementMethodEnum.MONTHLY);
        // 断言：编码自动生成，账期落库
        TmsCustomerDO customer = customerService.getCustomer(customerId);
        assertTrue(StrUtil.isNotEmpty(customer.getCode()));
        assertEquals(30, customer.getAccountPeriodDays());
    }

    @Test
    public void testCreateCustomer_nameDuplicate() {
        // 准备参数
        createCustomer("华东特钢", TmsSettlementMethodEnum.CASH);

        // 调用，并断言异常
        assertServiceException(() -> createCustomer("华东特钢", TmsSettlementMethodEnum.CASH),
                CUSTOMER_NAME_DUPLICATE, "华东特钢");
    }

    @Test
    public void testCreateCustomer_monthlyWithoutPeriod() {
        // 准备参数
        TmsCustomerSaveReqVO reqVO = new TmsCustomerSaveReqVO().setName("华东特钢")
                .setSettlementMethod(TmsSettlementMethodEnum.MONTHLY.getMethod()).setAccountPeriodDays(0);

        // 调用，并断言异常
        ConstraintViolationException ex = assertThrows(ConstraintViolationException.class,
                () -> customerService.createCustomer(reqVO));
        // 断言
        assertTrue(ex.getMessage().contains("月结时，账期天数需要在 1~365 之间"));
    }

    @Test
    public void testUpdateCustomer_success() {
        // 准备参数：月结的货主
        Long customerId = createCustomer("华东特钢", TmsSettlementMethodEnum.MONTHLY);
        String code = customerService.getCustomer(customerId).getCode();

        // 调用：改为现结，仍传入账期，不传编码
        customerService.updateCustomer(new TmsCustomerSaveReqVO().setId(customerId).setName("华东特钢")
                .setSettlementMethod(TmsSettlementMethodEnum.CASH.getMethod()).setAccountPeriodDays(30));
        // 断言：非月结时账期清零，编码沿用
        TmsCustomerDO customer = customerService.getCustomer(customerId);
        assertEquals(0, customer.getAccountPeriodDays());
        assertEquals(code, customer.getCode());
    }

    @Test
    public void testDeleteCustomer_orderExists() {
        // 准备参数
        Long customerId = createCustomer("华东特钢", TmsSettlementMethodEnum.CASH);
        createOrder(customerId, TmsTransportModeEnum.FTL, "10", "20", 5, 100000L);

        // 调用，并断言异常
        assertServiceException(() -> customerService.deleteCustomer(customerId), CUSTOMER_DELETE_FAIL_ORDER_EXISTS);
        // 断言
        assertNotNull(customerService.getCustomer(customerId));
    }

    @Test
    public void testDeleteCustomer_agreementExists() {
        // 准备参数
        Long customerId = createCustomer("华东特钢", TmsSettlementMethodEnum.CASH);
        // mock 方法
        when(priceAgreementService.getPriceAgreementCount(TmsFeeDirectionEnum.RECEIVABLE.getDirection(), customerId))
                .thenReturn(1L);

        // 调用，并断言异常
        assertServiceException(() -> customerService.deleteCustomer(customerId),
                CUSTOMER_DELETE_FAIL_AGREEMENT_EXISTS);
    }

    @Test
    public void testDeleteCustomer_feeExists() {
        // 准备参数：只有费用，没有订单
        Long customerId = createCustomer("华东特钢", TmsSettlementMethodEnum.CASH);
        feeMapper.insert(randomPojo(TmsFeeDO.class, fee -> fee.setDirection(TmsFeeDirectionEnum.RECEIVABLE.getDirection())
                .setPartyType(TmsPartyTypeEnum.CUSTOMER.getType()).setPartyId(customerId)));

        // 调用，并断言异常
        assertServiceException(() -> customerService.deleteCustomer(customerId), CUSTOMER_DELETE_FAIL_FEE_EXISTS);
    }

    @Test
    public void testDeleteCustomer_cascadePartyUsers() {
        // 准备参数：货主绑定协同账号
        Long customerId = createCustomer("华东特钢", TmsSettlementMethodEnum.CASH);
        partyUserService.bindPartyUser(new TmsPartyUserBindReqVO()
                .setPartyType(TmsPartyTypeEnum.CUSTOMER.getType()).setPartyId(customerId).setUserId(200L));

        // 调用
        customerService.deleteCustomer(customerId);
        // 断言：货主与协同账号绑定均被级联删除
        assertNull(customerService.getCustomer(customerId));
        assertNull(partyUserService.getPartyUserByUserId(200L));
    }

    @Test
    public void testCustomerAddress_defaultUniqueAndOwner() {
        // 准备参数
        Long customerId = createCustomer("华东特钢", TmsSettlementMethodEnum.CASH);
        Long otherCustomerId = createCustomer("其它货主", TmsSettlementMethodEnum.CASH);
        TmsCustomerAddressSaveReqVO reqVO = new TmsCustomerAddressSaveReqVO().setCustomerId(customerId)
                .setAddressType(1).setContactName("张工")
                .setContactMobile("13800001024").setAreaId(AREA_LOAD).setAddress("富锦路 888 号").setDefaultStatus(true);

        // 调用：先后新增两个默认地址
        Long firstId = customerAddressService.createCustomerAddress(reqVO);
        Long secondId = customerAddressService.createCustomerAddress(reqVO.setAddress("富锦路 999 号"));
        // 断言：同类型只有一个默认地址；不能使用其它货主的地址
        assertFalse(customerAddressService.validateCustomerAddress(firstId, customerId).getDefaultStatus());
        assertTrue(customerAddressService.validateCustomerAddress(secondId, customerId).getDefaultStatus());
        assertServiceException(() -> customerAddressService.validateCustomerAddress(firstId, otherCustomerId),
                CUSTOMER_ADDRESS_NOT_EXISTS);
    }

    @Test
    public void testCreateCustomerAddress_invalid() {
        // 准备参数
        Long customerId = createCustomer("华东特钢", TmsSettlementMethodEnum.CASH);
        TmsCustomerAddressSaveReqVO reqVO = new TmsCustomerAddressSaveReqVO().setCustomerId(customerId)
                .setAddressType(1).setContactName("张工").setContactMobile("13800001024")
                .setAreaId(AREA_NOT_EXISTS_ID).setAddress("富锦路 888 号").setDefaultStatus(true);

        // 调用，并断言异常：地区不存在
        ConstraintViolationException ex = assertThrows(ConstraintViolationException.class,
                () -> customerAddressService.createCustomerAddress(reqVO));
        // 断言
        assertTrue(ex.getMessage().contains("地区不存在"));
    }

    private Long createCustomer(String name, TmsSettlementMethodEnum settlementMethod) {
        return customerService.createCustomer(new TmsCustomerSaveReqVO().setName(name)
                .setSettlementMethod(settlementMethod.getMethod())
                .setAccountPeriodDays(settlementMethod == TmsSettlementMethodEnum.MONTHLY ? 30 : 0));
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

}
