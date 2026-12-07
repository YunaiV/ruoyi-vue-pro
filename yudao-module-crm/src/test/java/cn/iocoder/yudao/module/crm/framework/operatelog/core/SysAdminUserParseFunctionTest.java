package cn.iocoder.yudao.module.crm.framework.operatelog.core;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * {@link SysAdminUserParseFunction} 的单元测试类
 *
 * @author 芋道源码
 */
public class SysAdminUserParseFunctionTest extends BaseMockitoUnitTest {

    @InjectMocks
    private SysAdminUserParseFunction function;

    @Mock
    private AdminUserApi adminUserApi;

    @Test
    public void testApply() {
        // mock 方法（有手机号的用户、没有手机号的用户）
        when(adminUserApi.getUser(1L)).thenReturn(new AdminUserRespDTO().setId(1L).setNickname("芋道").setMobile("15601691300"));
        when(adminUserApi.getUser(2L)).thenReturn(new AdminUserRespDTO().setId(2L).setNickname("源码"));

        // 调用，并断言：有手机号时带上手机号；没有时只返回昵称；查不到时为空串
        assertEquals("芋道(15601691300)", function.apply(1L));
        assertEquals("源码", function.apply("2"));
        assertEquals("", function.apply(3L));
    }

    @Test
    public void testApply_empty() {
        // 调用，并断言：空值不查询
        assertEquals("", function.apply(null));
        assertEquals("", function.apply(""));
        verifyNoInteractions(adminUserApi);
    }

}
