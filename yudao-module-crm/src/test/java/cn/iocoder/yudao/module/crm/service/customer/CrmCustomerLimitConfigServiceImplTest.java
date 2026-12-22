package cn.iocoder.yudao.module.crm.service.customer;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.crm.controller.admin.customer.vo.limitconfig.CrmCustomerLimitConfigSaveReqVO;
import cn.iocoder.yudao.module.crm.dal.dataobject.customer.CrmCustomerLimitConfigDO;
import cn.iocoder.yudao.module.crm.dal.mysql.customer.CrmCustomerLimitConfigMapper;
import cn.iocoder.yudao.module.crm.enums.customer.CrmCustomerLimitConfigTypeEnum;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import com.mzt.logapi.context.LogRecordContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.util.Collections;
import java.util.List;
import java.util.Objects;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.crm.enums.ErrorCodeConstants.CUSTOMER_LIMIT_CONFIG_NOT_EXISTS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * {@link CrmCustomerLimitConfigServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
public class CrmCustomerLimitConfigServiceImplTest extends BaseMockitoUnitTest {

    private static final Integer TYPE = CrmCustomerLimitConfigTypeEnum.CUSTOMER_OWNER_LIMIT.getType();

    @InjectMocks
    private CrmCustomerLimitConfigServiceImpl customerLimitConfigService;

    @Mock
    private CrmCustomerLimitConfigMapper customerLimitConfigMapper;
    @Mock
    private DeptApi deptApi;
    @Mock
    private AdminUserApi adminUserApi;

    @BeforeEach
    public void setUp() {
        LogRecordContext.putEmptySpan();
    }

    @AfterEach
    public void tearDown() {
        LogRecordContext.clear();
    }

    @Test
    public void testCreateCustomerLimitConfig() {
        // 准备参数
        CrmCustomerLimitConfigSaveReqVO reqVO = new CrmCustomerLimitConfigSaveReqVO().setType(TYPE)
                .setUserIds(Collections.singletonList(100L)).setDeptIds(Collections.singletonList(10L)).setMaxCount(5);

        // 调用
        customerLimitConfigService.createCustomerLimitConfig(reqVO);
        // 断言：校验适用的部门、用户，再新增
        verify(deptApi).validateDeptList(Collections.singletonList(10L));
        verify(adminUserApi).validateUserList(Collections.singletonList(100L));
        verify(customerLimitConfigMapper).insert(argThat((CrmCustomerLimitConfigDO config) ->
                Objects.equals(config.getType(), TYPE) && Objects.equals(config.getMaxCount(), 5)));
        assertEquals(CrmCustomerLimitConfigTypeEnum.CUSTOMER_OWNER_LIMIT.getName(), LogRecordContext.getVariable("limitType"));
    }

    @Test
    public void testUpdateCustomerLimitConfig_notExists() {
        // 准备参数
        CrmCustomerLimitConfigSaveReqVO reqVO = new CrmCustomerLimitConfigSaveReqVO().setId(1L).setType(TYPE).setMaxCount(5);

        // 调用，并断言异常
        assertServiceException(() -> customerLimitConfigService.updateCustomerLimitConfig(reqVO), CUSTOMER_LIMIT_CONFIG_NOT_EXISTS);
        // 断言：未更新
        verify(customerLimitConfigMapper, never()).updateById(any(CrmCustomerLimitConfigDO.class));
        verifyNoInteractions(deptApi, adminUserApi);
    }

    @Test
    public void testGetCustomerLimitConfig_success() {
        // mock 方法（客户限制配置）
        CrmCustomerLimitConfigDO limitConfig = new CrmCustomerLimitConfigDO().setId(1L);
        when(customerLimitConfigMapper.selectById(1L)).thenReturn(limitConfig);

        // 调用
        CrmCustomerLimitConfigDO result = customerLimitConfigService.getCustomerLimitConfig(1L);
        // 断言
        assertSame(limitConfig, result);
    }

    @Test
    public void testGetCustomerLimitConfig_notExists() {
        // 调用
        CrmCustomerLimitConfigDO result = customerLimitConfigService.getCustomerLimitConfig(1L);
        // 断言
        assertNull(result);
    }

    @Test
    public void testGetCustomerLimitConfigListByTypeAndUserId() {
        // mock 方法（用户所在的部门；按用户和部门命中的配置）
        when(adminUserApi.getUser(100L)).thenReturn(new AdminUserRespDTO().setId(100L).setDeptId(10L));
        List<CrmCustomerLimitConfigDO> configs = Collections.singletonList(new CrmCustomerLimitConfigDO().setId(1L));
        when(customerLimitConfigMapper.selectListByTypeAndUserIdAndDeptId(TYPE, 100L, 10L)).thenReturn(configs);

        // 调用
        List<CrmCustomerLimitConfigDO> result = customerLimitConfigService.getCustomerLimitConfigListByTypeAndUserId(TYPE, 100L);
        // 断言：用用户所在的部门去匹配
        assertSame(configs, result);
    }

    @Test
    public void testGetCustomerLimitConfigListByTypeAndUserId_userNotExists() {
        // 调用，并断言异常：用户不存在时失败。具体的异常类型是当前实现，不作为契约
        assertThrows(RuntimeException.class,
                () -> customerLimitConfigService.getCustomerLimitConfigListByTypeAndUserId(TYPE, 100L));
        // 断言：未查询配置
        verifyNoInteractions(customerLimitConfigMapper);
    }

}
