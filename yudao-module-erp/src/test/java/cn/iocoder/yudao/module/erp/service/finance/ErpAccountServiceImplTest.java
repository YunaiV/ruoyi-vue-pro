package cn.iocoder.yudao.module.erp.service.finance;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.erp.dal.dataobject.finance.ErpAccountDO;
import cn.iocoder.yudao.module.erp.dal.mysql.finance.ErpAccountMapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.util.Arrays;
import java.util.List;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.ACCOUNT_NOT_ENABLE;
import static cn.iocoder.yudao.module.erp.enums.ErrorCodeConstants.ACCOUNT_NOT_EXISTS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.*;

/**
 * {@link ErpAccountServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
public class ErpAccountServiceImplTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ErpAccountServiceImpl accountService;

    @Mock
    private ErpAccountMapper accountMapper;

    @Test
    public void testValidateAccount_success() {
        // mock 方法（启用的结算账户）
        ErpAccountDO account = new ErpAccountDO().setId(1L).setStatus(CommonStatusEnum.ENABLE.getStatus());
        when(accountMapper.selectById(1L)).thenReturn(account);

        // 调用
        ErpAccountDO result = accountService.validateAccount(1L);
        // 断言
        assertSame(account, result);
    }

    @Test
    public void testValidateAccount_notExists() {
        // 调用，并断言异常
        assertServiceException(() -> accountService.validateAccount(1L), ACCOUNT_NOT_EXISTS);
    }

    @Test
    public void testValidateAccount_notEnable() {
        // mock 方法（已禁用的结算账户）
        when(accountMapper.selectById(1L)).thenReturn(new ErpAccountDO().setId(1L).setName("现金")
                .setStatus(CommonStatusEnum.DISABLE.getStatus()));

        // 调用，并断言异常
        assertServiceException(() -> accountService.validateAccount(1L), ACCOUNT_NOT_ENABLE, "现金");
    }

    @Test
    public void testUpdateAccountDefaultStatus_enable() {
        // mock 方法（账户 1 存在，当前默认账户是 2）
        when(accountMapper.selectById(1L)).thenReturn(new ErpAccountDO().setId(1L));
        when(accountMapper.selectByDefaultStatus()).thenReturn(new ErpAccountDO().setId(2L).setDefaultStatus(true));

        // 调用
        accountService.updateAccountDefaultStatus(1L, true);
        // 断言：先取消原默认账户，再把账户 1 设为默认
        ArgumentCaptor<ErpAccountDO> updateCaptor = ArgumentCaptor.forClass(ErpAccountDO.class);
        verify(accountMapper, times(2)).updateById(updateCaptor.capture());
        List<ErpAccountDO> updates = updateCaptor.getAllValues();
        assertEquals(Arrays.asList(2L, 1L), convertList(updates, ErpAccountDO::getId));
        assertEquals(Arrays.asList(false, true), convertList(updates, ErpAccountDO::getDefaultStatus));
    }

    @Test
    public void testUpdateAccountDefaultStatus_disable() {
        // mock 方法（账户 1 存在）
        when(accountMapper.selectById(1L)).thenReturn(new ErpAccountDO().setId(1L));

        // 调用
        accountService.updateAccountDefaultStatus(1L, false);
        // 断言：只更新账户 1，不影响其它账户
        verify(accountMapper, never()).selectByDefaultStatus();
        ArgumentCaptor<ErpAccountDO> updateCaptor = ArgumentCaptor.forClass(ErpAccountDO.class);
        verify(accountMapper).updateById(updateCaptor.capture());
        assertEquals(1L, updateCaptor.getValue().getId());
        assertEquals(false, updateCaptor.getValue().getDefaultStatus());
    }

    @Test
    public void testUpdateAccountDefaultStatus_notExists() {
        // 调用，并断言异常
        assertServiceException(() -> accountService.updateAccountDefaultStatus(1L, true), ACCOUNT_NOT_EXISTS);
    }

}
