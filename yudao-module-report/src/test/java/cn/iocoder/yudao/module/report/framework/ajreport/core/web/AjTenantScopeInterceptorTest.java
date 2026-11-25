package cn.iocoder.yudao.module.report.framework.ajreport.core.web;

import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.web.core.util.WebFrameworkUtils;
import cn.iocoder.yudao.module.report.framework.ajreport.config.AjReportProperties;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.AJ_TENANT_NOT_ALLOWED;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link AjTenantScopeInterceptor} 的单元测试类
 *
 * @author 芋道源码
 */
public class AjTenantScopeInterceptorTest {

    @AfterEach
    public void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private static AjReportProperties properties(Long allowedTenantId) {
        AjReportProperties properties = new AjReportProperties();
        properties.setAllowedTenantId(allowedTenantId);
        return properties;
    }

    private static boolean preHandle(AjTenantScopeInterceptor interceptor) {
        return interceptor.preHandle(new MockHttpServletRequest(), new MockHttpServletResponse(), new Object());
    }

    @Test
    public void testAllowedTenant_pass() {
        // 准备参数：登录用户租户 5，与允许租户一致
        SecurityFrameworkUtils.setLoginUser(new LoginUser().setId(1L).setTenantId(5L), new MockHttpServletRequest());

        // 调用，并断言：放行
        assertTrue(preHandle(new AjTenantScopeInterceptor(properties(5L), true)));
    }

    @Test
    public void testOtherTenant_rejected() {
        // 准备参数：登录用户租户 6，不是允许租户 5
        SecurityFrameworkUtils.setLoginUser(new LoginUser().setId(1L).setTenantId(6L), new MockHttpServletRequest());

        // 调用，并断言异常：拒绝
        assertServiceException(() -> preHandle(new AjTenantScopeInterceptor(properties(5L), true)), AJ_TENANT_NOT_ALLOWED);
    }

    @Test
    public void testLoginUserWithoutTenant_rejected() {
        // 准备参数：登录用户没有租户
        SecurityFrameworkUtils.setLoginUser(new LoginUser().setId(1L).setTenantId(null), new MockHttpServletRequest());

        // 调用，并断言异常：拒绝
        assertServiceException(() -> preHandle(new AjTenantScopeInterceptor(properties(5L), true)), AJ_TENANT_NOT_ALLOWED);
    }

    @Test
    public void testAllowedTenantNotConfigured_rejectedForLoginUser() {
        // 没有配置允许租户时，登录用户一律被拒绝，不会默认放开
        // 准备参数
        SecurityFrameworkUtils.setLoginUser(new LoginUser().setId(1L).setTenantId(5L), new MockHttpServletRequest());

        // 调用，并断言异常
        assertServiceException(() -> preHandle(new AjTenantScopeInterceptor(properties(null), true)), AJ_TENANT_NOT_ALLOWED);
    }

    @Test
    public void testVisitOtherTenant_rejected() {
        // 允许租户的管理员切换到其他租户访问时也拒绝
        // 准备参数：登录用户租户 5，请求头切换访问租户 6
        SecurityFrameworkUtils.setLoginUser(new LoginUser().setId(1L).setTenantId(5L), new MockHttpServletRequest());
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader(WebFrameworkUtils.HEADER_VISIT_TENANT_ID, "6");

        // 调用，并断言异常
        assertServiceException(() -> new AjTenantScopeInterceptor(properties(5L), true)
                .preHandle(request, new MockHttpServletResponse(), new Object()), AJ_TENANT_NOT_ALLOWED);
    }

    @Test
    public void testVisitAllowedTenant_pass() {
        // 带的切换租户就是允许租户本身（或请求头不是数字被宿主忽略）时照常放行
        // 准备参数：登录用户租户 5，一个请求头切换到租户 5，一个请求头为非数字
        SecurityFrameworkUtils.setLoginUser(new LoginUser().setId(1L).setTenantId(5L), new MockHttpServletRequest());
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader(WebFrameworkUtils.HEADER_VISIT_TENANT_ID, "5");
        MockHttpServletRequest invalid = new MockHttpServletRequest();
        invalid.addHeader(WebFrameworkUtils.HEADER_VISIT_TENANT_ID, "abc");

        // 调用
        AjTenantScopeInterceptor interceptor = new AjTenantScopeInterceptor(properties(5L), true);
        // 断言：切换到允许租户本身时放行
        assertTrue(interceptor.preHandle(request, new MockHttpServletResponse(), new Object()));
        // 断言：请求头非数字时放行
        assertTrue(interceptor.preHandle(invalid, new MockHttpServletResponse(), new Object()));
    }

    @Test
    public void testAnonymous_pass() {
        // 调用，并断言：匿名访问（未登录）放行
        assertTrue(preHandle(new AjTenantScopeInterceptor(properties(5L), true)));
    }

    @Test
    public void testTenantDisabled_notChecked() {
        // 准备参数：登录用户租户 6，不在允许租户内
        SecurityFrameworkUtils.setLoginUser(new LoginUser().setId(1L).setTenantId(6L), new MockHttpServletRequest());

        // 调用，并断言：租户未启用时不校验，无论是否配置允许租户都放行
        assertTrue(preHandle(new AjTenantScopeInterceptor(properties(5L), false)));
        assertTrue(preHandle(new AjTenantScopeInterceptor(properties(null), false)));
    }

}
