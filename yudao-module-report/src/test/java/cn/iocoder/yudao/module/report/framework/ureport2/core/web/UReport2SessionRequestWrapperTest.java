package cn.iocoder.yudao.module.report.framework.ureport2.core.web;

import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import jakarta.servlet.http.HttpSession;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link UReport2SessionRequestWrapper} 的单元测试类
 *
 * @author 芋道源码
 */
public class UReport2SessionRequestWrapperTest {

    @Test
    public void testGetSession_stableIdAfterChangeSessionId() {
        // 准备参数
        MockHttpServletRequest request = new MockHttpServletRequest();
        LoginUser loginUser = buildLoginUser(1L, 1L, UserTypeEnum.ADMIN);

        // 调用：首次访问，生成编号
        HttpSession session = new UReport2SessionRequestWrapper(request, loginUser).getSession();
        String id = session.getId();
        // 断言：编号保存在真实 Session 的属性中，与物理 Session 编号不同
        assertNotNull(id);
        assertNotEquals(request.getSession().getId(), id);
        assertEquals(id, request.getSession().getAttribute(UReport2SessionRequestWrapper.ID_ATTRIBUTE));
        assertEquals(UReport2SessionRequestWrapper.buildIdentity(loginUser),
                request.getSession().getAttribute(UReport2SessionRequestWrapper.IDENTITY_ATTRIBUTE));

        // 调用：物理 Session 编号轮换后，相同身份再次访问
        request.changeSessionId();
        String newId = new UReport2SessionRequestWrapper(request, loginUser).getSession().getId();
        // 断言：编号保持不变
        assertEquals(id, newId);
    }

    @Test
    public void testGetSession_identityChanged() {
        // 准备参数
        MockHttpServletRequest request = new MockHttpServletRequest();
        String id = getSessionId(request, buildLoginUser(1L, 1L, UserTypeEnum.ADMIN));

        // 调用，并断言：用户编号变化，重新生成编号
        String userChangedId = getSessionId(request, buildLoginUser(2L, 1L, UserTypeEnum.ADMIN));
        assertNotEquals(id, userChangedId);
        // 调用，并断言：租户编号变化，重新生成编号
        String tenantChangedId = getSessionId(request, buildLoginUser(2L, 2L, UserTypeEnum.ADMIN));
        assertNotEquals(userChangedId, tenantChangedId);
        // 调用，并断言：用户类型变化，重新生成编号
        String userTypeChangedId = getSessionId(request, buildLoginUser(2L, 2L, UserTypeEnum.MEMBER));
        assertNotEquals(tenantChangedId, userTypeChangedId);
        // 调用，并断言：切换回原身份，也重新生成编号，不会读取到其它身份的缓存
        assertNotEquals(id, getSessionId(request, buildLoginUser(1L, 1L, UserTypeEnum.ADMIN)));
    }

    @Test
    public void testGetSession_notCreate() {
        // 准备参数：没有 Session
        MockHttpServletRequest request = new MockHttpServletRequest();
        UReport2SessionRequestWrapper wrapper = new UReport2SessionRequestWrapper(request,
                buildLoginUser(1L, 1L, UserTypeEnum.ADMIN));

        // 调用，并断言：不创建 Session
        assertNull(wrapper.getSession(false));
        assertNull(request.getSession(false));
    }

    @Test
    public void testGetSession_delegate() {
        // 准备参数
        MockHttpServletRequest request = new MockHttpServletRequest();
        HttpSession session = new UReport2SessionRequestWrapper(request,
                buildLoginUser(1L, 1L, UserTypeEnum.ADMIN)).getSession();

        // 调用：通过包装后的 Session 读写属性
        session.setAttribute("key", "value");
        // 断言：委托给真实 Session
        assertEquals("value", request.getSession().getAttribute("key"));
        assertEquals("value", session.getAttribute("key"));
    }

    private static String getSessionId(MockHttpServletRequest request, LoginUser loginUser) {
        return new UReport2SessionRequestWrapper(request, loginUser).getSession().getId();
    }

    private static LoginUser buildLoginUser(Long id, Long tenantId, UserTypeEnum userType) {
        return new LoginUser().setId(id).setTenantId(tenantId).setUserType(userType.getValue());
    }

}
