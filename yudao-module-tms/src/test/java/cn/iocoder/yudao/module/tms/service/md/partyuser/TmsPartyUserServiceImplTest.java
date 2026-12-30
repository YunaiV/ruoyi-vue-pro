package cn.iocoder.yudao.module.tms.service.md.partyuser;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbAndRedisUnitTest;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.tms.controller.admin.md.carrier.vo.TmsCarrierSaveReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.cert.vo.TmsCertSaveReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.customer.vo.TmsCustomerSaveReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.driver.vo.TmsDriverPageReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.driver.vo.TmsDriverSaveReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.partyuser.vo.TmsPartyUserBindReqVO;
import cn.iocoder.yudao.module.tms.dal.dataobject.md.driver.TmsDriverDO;
import cn.iocoder.yudao.module.tms.dal.redis.no.TmsNoRedisDAO;
import cn.iocoder.yudao.module.tms.enums.md.TmsCertOwnerTypeEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsCertTypeEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsDriverAccountStateEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsOwnershipTypeEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsPartyTypeEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsSettlementMethodEnum;
import cn.iocoder.yudao.module.tms.service.dispatch.trip.TmsTripService;
import cn.iocoder.yudao.module.tms.service.finance.fee.TmsFeeService;
import cn.iocoder.yudao.module.tms.service.md.carrier.TmsCarrierServiceImpl;
import cn.iocoder.yudao.module.tms.service.md.cert.TmsCertServiceImpl;
import cn.iocoder.yudao.module.tms.service.md.customer.TmsCustomerAddressService;
import cn.iocoder.yudao.module.tms.service.md.customer.TmsCustomerServiceImpl;
import cn.iocoder.yudao.module.tms.service.md.driver.TmsDriverServiceImpl;
import cn.iocoder.yudao.module.tms.service.md.vehicle.TmsVehicleService;
import cn.iocoder.yudao.module.tms.service.order.TmsOrderService;
import cn.iocoder.yudao.module.tms.service.order.agreement.TmsPriceAgreementService;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.LocalDate;
import java.util.concurrent.atomic.AtomicInteger;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.tms.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

/**
 * {@link TmsPartyUserServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import({TmsPartyUserServiceImpl.class, TmsCustomerServiceImpl.class, TmsCarrierServiceImpl.class,
        TmsCertServiceImpl.class, TmsDriverServiceImpl.class, TmsNoRedisDAO.class})
public class TmsPartyUserServiceImplTest extends BaseDbAndRedisUnitTest {

    /**
     * 手机号、车牌的递增序号，保证唯一
     */
    private static final AtomicInteger SEQUENCE = new AtomicInteger(1000);

    @Resource
    private TmsPartyUserServiceImpl partyUserService;
    @Resource
    private TmsCustomerServiceImpl customerService;
    @Resource
    private TmsCarrierServiceImpl carrierService;
    @Resource
    private TmsCertServiceImpl certService;
    @Resource
    private TmsDriverServiceImpl driverService;

    @MockitoBean
    private TmsCustomerAddressService customerAddressService;
    @MockitoBean
    private TmsFeeService feeService;
    @MockitoBean
    private TmsOrderService orderService;
    @MockitoBean
    private TmsPriceAgreementService priceAgreementService;
    @MockitoBean
    private TmsTripService tripService;
    @MockitoBean
    private TmsVehicleService vehicleService;
    @MockitoBean
    private AdminUserApi adminUserApi;

    @Test
    public void testBindPartyUser_oneAccountOneParty() {
        // 准备参数
        Long customerId = createCustomer("华东特钢", TmsSettlementMethodEnum.CASH);
        Long otherCustomerId = createCustomer("其它货主", TmsSettlementMethodEnum.CASH);
        Long id = bindPartyUser(TmsPartyTypeEnum.CUSTOMER, customerId, 100L);

        // 调用，并断言异常：同一账号不能再绑定其它货主
        assertServiceException(() -> bindPartyUser(TmsPartyTypeEnum.CUSTOMER, otherCustomerId, 100L),
                PARTY_USER_USER_BOUND);
        // 断言：解绑后可以重新绑定
        partyUserService.unbindPartyUser(id);
        bindPartyUser(TmsPartyTypeEnum.CUSTOMER, otherCustomerId, 100L);
        assertEquals(otherCustomerId, partyUserService.getPartyUserByUserId(100L).getPartyId());
    }

    @Test
    public void testBindPartyUser_rebindSameParty() {
        // 准备参数：绑定后解绑
        Long customerId = createCustomer("华东特钢", TmsSettlementMethodEnum.CASH);
        Long id = bindPartyUser(TmsPartyTypeEnum.CUSTOMER, customerId, 100L);
        partyUserService.unbindPartyUser(id);

        // 调用：重新绑定同一货主
        Long newId = bindPartyUser(TmsPartyTypeEnum.CUSTOMER, customerId, 100L);
        // 断言：新增一条绑定，不恢复已解绑的记录
        assertNotEquals(id, newId);
        assertEquals(newId, partyUserService.getPartyUserByUserId(100L).getId());
        assertEquals(CommonStatusEnum.ENABLE.getStatus(), partyUserService.getPartyUserByUserId(100L).getStatus());
    }

    @Test
    public void testBindPartyUser_driverSingleAccount() {
        // 准备参数
        Long driverId = createDriver(null, "王师傅");
        bindPartyUser(TmsPartyTypeEnum.DRIVER, driverId, 100L);

        // 调用，并断言异常：一个司机最多绑定一个账号
        assertServiceException(() -> bindPartyUser(TmsPartyTypeEnum.DRIVER, driverId, 101L),
                PARTY_USER_DRIVER_BOUND);
    }

    @Test
    public void testBindPartyUser_carrierNotSupport() {
        // 准备参数
        Long carrierId = createCarrier("申通干线", TmsSettlementMethodEnum.CASH);

        // 调用，并断言异常
        assertServiceException(() -> bindPartyUser(TmsPartyTypeEnum.CARRIER, carrierId, 100L),
                PARTY_USER_TYPE_NOT_SUPPORT);
    }

    @Test
    public void testValidateEnabledPartyUser_disabledAndUnbound() {
        // 准备参数
        Long customerId = createCustomer("华东特钢", TmsSettlementMethodEnum.CASH);
        Long id = bindPartyUser(TmsPartyTypeEnum.CUSTOMER, customerId, 100L);

        // 调用：停用
        partyUserService.updatePartyUserStatus(id, CommonStatusEnum.DISABLE.getStatus());
        // 断言：停用、类型不符、未绑定，都不能访问
        assertServiceException(() -> partyUserService.validateEnabledPartyUser(100L,
                TmsPartyTypeEnum.CUSTOMER.getType()), PARTY_USER_NO_BINDING);
        assertServiceException(() -> partyUserService.validateEnabledPartyUser(100L,
                TmsPartyTypeEnum.DRIVER.getType()), PARTY_USER_NO_BINDING);
        assertServiceException(() -> partyUserService.validateEnabledPartyUser(200L,
                TmsPartyTypeEnum.CUSTOMER.getType()), PARTY_USER_NO_BINDING);

        // 调用：解绑
        partyUserService.unbindPartyUser(id);
        // 断言：解绑后无法访问门户
        assertServiceException(() -> partyUserService.validateEnabledPartyUser(100L,
                TmsPartyTypeEnum.CUSTOMER.getType()), PARTY_USER_NO_BINDING);
    }

    @Test
    public void testGetDriverPage_accountState() {
        // 准备参数：未开通、已开通、已停用的司机；货主账号不影响司机
        Long unboundDriverId = createDriver(null, "未开通");
        Long enabledDriverId = createDriver(null, "已开通");
        bindPartyUser(TmsPartyTypeEnum.DRIVER, enabledDriverId, 100L);
        Long disabledDriverId = createDriver(null, "已停用");
        Long disabledId = bindPartyUser(TmsPartyTypeEnum.DRIVER, disabledDriverId, 101L);
        partyUserService.updatePartyUserStatus(disabledId, CommonStatusEnum.DISABLE.getStatus());
        bindPartyUser(TmsPartyTypeEnum.CUSTOMER, createCustomer("华东特钢", TmsSettlementMethodEnum.CASH), 102L);

        // 调用，并断言
        assertDriverPage(TmsDriverAccountStateEnum.UNBOUND, unboundDriverId);
        assertDriverPage(TmsDriverAccountStateEnum.ENABLED, enabledDriverId);
        assertDriverPage(TmsDriverAccountStateEnum.DISABLED, disabledDriverId);
        assertEquals(3L, driverService.getDriverPage(new TmsDriverPageReqVO()).getTotal());
    }

    @Test
    public void testGetDriverPage_unbound() {
        // 准备参数：绑定后解绑的司机
        Long driverId = createDriver(null, "已解绑");
        Long id = bindPartyUser(TmsPartyTypeEnum.DRIVER, driverId, 100L);
        partyUserService.unbindPartyUser(id);

        // 调用，并断言：已删除的绑定不参与连接，司机视为未开通
        assertDriverPage(TmsDriverAccountStateEnum.UNBOUND, driverId);
        assertEquals(0L, driverService.getDriverPage(new TmsDriverPageReqVO()
                .setAccountState(TmsDriverAccountStateEnum.ENABLED.getState())).getTotal());
    }

    private void assertDriverPage(TmsDriverAccountStateEnum accountState, Long driverId) {
        PageResult<TmsDriverDO> pageResult = driverService.getDriverPage(new TmsDriverPageReqVO()
                .setAccountState(accountState.getState()));
        assertEquals(1L, pageResult.getTotal());
        assertEquals(driverId, pageResult.getList().get(0).getId());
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

}
