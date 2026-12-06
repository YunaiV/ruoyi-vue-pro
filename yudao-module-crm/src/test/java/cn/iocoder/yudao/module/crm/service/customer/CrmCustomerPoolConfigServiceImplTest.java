package cn.iocoder.yudao.module.crm.service.customer;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.crm.controller.admin.customer.vo.poolconfig.CrmCustomerPoolConfigSaveReqVO;
import cn.iocoder.yudao.module.crm.dal.dataobject.customer.CrmCustomerPoolConfigDO;
import cn.iocoder.yudao.module.crm.dal.mysql.customer.CrmCustomerPoolConfigMapper;
import com.mzt.logapi.context.LogRecordContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link CrmCustomerPoolConfigServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
public class CrmCustomerPoolConfigServiceImplTest extends BaseMockitoUnitTest {

    @InjectMocks
    private CrmCustomerPoolConfigServiceImpl customerPoolConfigService;

    @Mock
    private CrmCustomerPoolConfigMapper customerPoolConfigMapper;

    @BeforeEach
    public void setUp() {
        LogRecordContext.putEmptySpan();
    }

    @AfterEach
    public void tearDown() {
        LogRecordContext.clear();
    }

    @Test
    public void testSaveCustomerPoolConfig_insert() {
        // 准备参数
        CrmCustomerPoolConfigSaveReqVO reqVO = new CrmCustomerPoolConfigSaveReqVO().setEnabled(true)
                .setContactExpireDays(7).setDealExpireDays(30);

        // 调用：还没有配置
        customerPoolConfigService.saveCustomerPoolConfig(reqVO);
        // 断言：新增
        verify(customerPoolConfigMapper).insert(argThat((CrmCustomerPoolConfigDO config) ->
                Boolean.TRUE.equals(config.getEnabled()) && Objects.equals(config.getDealExpireDays(), 30)));
        verify(customerPoolConfigMapper, never()).updateById(any(CrmCustomerPoolConfigDO.class));
        assertEquals(Boolean.FALSE, LogRecordContext.getVariable("isPoolConfigUpdate"));
    }

    @Test
    public void testSaveCustomerPoolConfig_update() {
        // 准备参数
        CrmCustomerPoolConfigSaveReqVO reqVO = new CrmCustomerPoolConfigSaveReqVO().setEnabled(false);
        // mock 方法（已有配置）
        when(customerPoolConfigMapper.selectOne()).thenReturn(new CrmCustomerPoolConfigDO().setId(1L).setEnabled(true));

        // 调用
        customerPoolConfigService.saveCustomerPoolConfig(reqVO);
        // 断言：覆盖已有的那一条
        verify(customerPoolConfigMapper).updateById(argThat((CrmCustomerPoolConfigDO config) ->
                Objects.equals(config.getId(), 1L) && Boolean.FALSE.equals(config.getEnabled())));
        verify(customerPoolConfigMapper, never()).insert(any(CrmCustomerPoolConfigDO.class));
        assertEquals(Boolean.TRUE, LogRecordContext.getVariable("isPoolConfigUpdate"));
    }

}
