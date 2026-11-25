package cn.iocoder.yudao.module.report.framework.ajreport.core.web;

import cn.iocoder.yudao.framework.web.core.util.WebFrameworkUtils;
import cn.iocoder.yudao.module.report.framework.ajreport.AjTestSupport;
import cn.iocoder.yudao.module.report.framework.ajreport.config.AjReportProperties;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.AJ_TENANT_NOT_ALLOWED;
import static cn.iocoder.yudao.module.report.framework.ajreport.AjTestSupport.assertCode;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link AjTenantScopeInterceptor} 的单元测试类
 *
 * @author 芋道源码
 */
public class AjTenantScopeInterceptorTest {

    @AfterEach
    public void tearDown() {
        AjTestSupport.logout();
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
        AjTestSupport.login(1L, "u", 5L);

        assertTrue(preHandle(new AjTenantScopeInterceptor(properties(5L), true)));
    }

    @Test
    public void testOtherTenant_rejected() {
        AjTestSupport.login(1L, "u", 6L);

        assertCode(() -> preHandle(new AjTenantScopeInterceptor(properties(5L), true)), AJ_TENANT_NOT_ALLOWED);
    }

    @Test
    public void testLoginUserWithoutTenant_rejected() {
        AjTestSupport.login(1L, "u", null);

        assertCode(() -> preHandle(new AjTenantScopeInterceptor(properties(5L), true)), AJ_TENANT_NOT_ALLOWED);
    }

    @Test
    public void testAllowedTenantNotConfigured_rejectedForLoginUser() {
        // 没有配置允许租户时，登录用户一律被拒绝，不会默认放开
        AjTestSupport.login(1L, "u", 5L);

        assertCode(() -> preHandle(new AjTenantScopeInterceptor(properties(null), true)), AJ_TENANT_NOT_ALLOWED);
    }

    @Test
    public void testVisitOtherTenant_rejected() {
        // 允许租户的管理员切换到其他租户访问时也拒绝
        AjTestSupport.login(1L, "u", 5L);
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader(WebFrameworkUtils.HEADER_VISIT_TENANT_ID, "6");

        assertCode(() -> new AjTenantScopeInterceptor(properties(5L), true)
                .preHandle(request, new MockHttpServletResponse(), new Object()), AJ_TENANT_NOT_ALLOWED);
    }

    @Test
    public void testVisitAllowedTenant_pass() {
        // 带的切换租户就是允许租户本身（或请求头不是数字被宿主忽略）时照常放行
        AjTestSupport.login(1L, "u", 5L);
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader(WebFrameworkUtils.HEADER_VISIT_TENANT_ID, "5");
        MockHttpServletRequest invalid = new MockHttpServletRequest();
        invalid.addHeader(WebFrameworkUtils.HEADER_VISIT_TENANT_ID, "abc");

        AjTenantScopeInterceptor interceptor = new AjTenantScopeInterceptor(properties(5L), true);
        assertTrue(interceptor.preHandle(request, new MockHttpServletResponse(), new Object()));
        assertTrue(interceptor.preHandle(invalid, new MockHttpServletResponse(), new Object()));
    }

    @Test
    public void testAnonymous_pass() {
        assertTrue(preHandle(new AjTenantScopeInterceptor(properties(5L), true)));
    }

    @Test
    public void testTenantDisabled_notChecked() {
        AjTestSupport.login(1L, "u", 6L);

        assertTrue(preHandle(new AjTenantScopeInterceptor(properties(5L), false)));
        assertTrue(preHandle(new AjTenantScopeInterceptor(properties(null), false)));
    }

}
