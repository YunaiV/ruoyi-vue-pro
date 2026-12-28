package cn.iocoder.yudao.module.tms.service.md.customer;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.tms.controller.admin.md.customer.vo.TmsCustomerAddressSaveReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.customer.vo.TmsCustomerSaveReqVO;
import cn.iocoder.yudao.module.tms.dal.dataobject.md.customer.TmsCustomerDO;
import cn.iocoder.yudao.module.tms.enums.md.TmsSettlementMethodEnum;
import cn.iocoder.yudao.module.tms.enums.order.TmsTransportModeEnum;
import cn.iocoder.yudao.module.tms.service.BaseTmsServiceTest;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.tms.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link TmsCustomerServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
public class TmsCustomerServiceImplTest extends BaseTmsServiceTest {

    @Resource
    private TmsCustomerAddressServiceImpl customerAddressService;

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
                .setSettlementMethod(TmsSettlementMethodEnum.MONTHLY.getMethod()).setAccountPeriodDays(0)
                .setStatus(CommonStatusEnum.ENABLE.getStatus());

        // 调用，并断言异常
        assertServiceException(() -> customerService.createCustomer(reqVO), ACCOUNT_PERIOD_DAYS_REQUIRED);
    }

    @Test
    public void testDeleteCustomer_used() {
        // 准备参数
        Long customerId = createCustomer("华东特钢", TmsSettlementMethodEnum.CASH);
        createOrder(customerId, TmsTransportModeEnum.FTL, "10", "20", 5, 100000L);

        // 调用，并断言异常
        ServiceException ex = assertThrows(ServiceException.class, () -> customerService.deleteCustomer(customerId));
        // 断言
        assertEquals(CUSTOMER_DELETE_FAIL_USED.getCode(), ex.getCode());
        assertNotNull(customerService.getCustomer(customerId));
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

}
