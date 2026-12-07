package cn.iocoder.yudao.module.bpm.framework.web.core;

import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import org.flowable.common.engine.impl.identity.Authentication;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mockStatic;

/**
 * {@link FlowableWebFilter} 的单元测试类
 *
 * @author 芋道源码
 */
public class FlowableWebFilterTest extends BaseMockitoUnitTest {

    private final FlowableWebFilter filter = new FlowableWebFilter();

    @AfterEach
    public void tearDown() {
        Authentication.setAuthenticatedUserId(null);
    }

    @Test
    public void testDoFilter_login() throws Exception {
        // 准备参数：记录过滤链执行时的 Flowable 用户
        AtomicReference<String> userIdInChain = new AtomicReference<>();
        FilterChain chain = (request, response) -> userIdInChain.set(Authentication.getAuthenticatedUserId());

        try (MockedStatic<SecurityFrameworkUtils> securityMock = mockStatic(SecurityFrameworkUtils.class)) {
            securityMock.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(1L);
            // 调用
            filter.doFilter(new MockHttpServletRequest(), new MockHttpServletResponse(), chain);
        }
        // 断言：请求处理期间是登录用户，结束后清理
        assertEquals("1", userIdInChain.get());
        assertNull(Authentication.getAuthenticatedUserId());
    }

    @Test
    public void testDoFilter_notLogin() throws Exception {
        // 准备参数：线程上残留了上一个请求的用户
        Authentication.setAuthenticatedUserId("9");
        AtomicReference<Boolean> chainExecuted = new AtomicReference<>(false);
        FilterChain chain = (request, response) -> chainExecuted.set(true);

        try (MockedStatic<SecurityFrameworkUtils> securityMock = mockStatic(SecurityFrameworkUtils.class)) {
            securityMock.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(null);
            // 调用
            filter.doFilter(new MockHttpServletRequest(), new MockHttpServletResponse(), chain);
        }
        // 断言：继续执行过滤链，结束后清理
        assertEquals(true, chainExecuted.get());
        assertNull(Authentication.getAuthenticatedUserId());
    }

    @Test
    public void testDoFilter_chainException() {
        // 准备参数：过滤链抛出异常
        FilterChain chain = (request, response) -> {
            throw new ServletException("error");
        };

        try (MockedStatic<SecurityFrameworkUtils> securityMock = mockStatic(SecurityFrameworkUtils.class)) {
            securityMock.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(1L);
            // 调用，并断言异常
            assertThrows(ServletException.class,
                    () -> filter.doFilter(new MockHttpServletRequest(), new MockHttpServletResponse(), chain));
        }
        // 断言：异常时也清理
        assertNull(Authentication.getAuthenticatedUserId());
    }

}
