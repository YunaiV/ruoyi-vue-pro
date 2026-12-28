package cn.iocoder.yudao.module.tms.service.md.partyuser;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsPartyTypeEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsSettlementMethodEnum;
import cn.iocoder.yudao.module.tms.service.BaseTmsServiceTest;
import org.junit.jupiter.api.Test;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.tms.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * {@link TmsPartyUserServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
public class TmsPartyUserServiceImplTest extends BaseTmsServiceTest {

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

}
