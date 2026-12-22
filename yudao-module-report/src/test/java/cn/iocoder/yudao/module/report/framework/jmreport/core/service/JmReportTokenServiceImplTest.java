package cn.iocoder.yudao.module.report.framework.jmreport.core.service;

import cn.hutool.core.util.ArrayUtil;
import cn.iocoder.yudao.framework.common.biz.system.oauth2.OAuth2TokenCommonApi;
import cn.iocoder.yudao.framework.common.biz.system.oauth2.dto.OAuth2AccessTokenCheckRespDTO;
import cn.iocoder.yudao.framework.common.biz.system.permission.PermissionCommonApi;
import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.security.config.SecurityProperties;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.system.enums.permission.RoleCodeEnum;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.Collections;
import java.util.concurrent.atomic.AtomicBoolean;

import static cn.iocoder.yudao.framework.common.exception.enums.GlobalErrorCodeConstants.UNAUTHORIZED;
import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.randomLongId;
import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.randomString;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * {@link JmReportTokenServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
public class JmReportTokenServiceImplTest extends BaseMockitoUnitTest {

    @InjectMocks
    private JmReportTokenServiceImpl jmReportTokenService;

    @Mock
    private OAuth2TokenCommonApi oauth2TokenApi;
    @Mock
    private PermissionCommonApi permissionApi;
    @Mock
    private SecurityProperties securityProperties;

    @AfterEach
    public void tearDown() {
        SecurityContextHolder.clearContext();
        TenantContextHolder.clear();
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    public void testGetPermissions_superAdmin() {
        // 准备参数
        Long userId = randomLongId();
        Long tenantId = randomLongId();
        SecurityFrameworkUtils.setLoginUser(new LoginUser().setId(userId).setTenantId(tenantId),
                new MockHttpServletRequest());
        // mock 方法
        when(permissionApi.hasAnyRoles(userId, RoleCodeEnum.SUPER_ADMIN.getCode())).thenReturn(true);

        // 调用
        String[] permissions = jmReportTokenService.getPermissions("token");
        // 断言：原有的大屏权限仍保留
        assertTrue(ArrayUtil.containsAll(permissions, "drag:datasource:testConnection", "drag:analysis:sql",
                "onl:drag:page:delete"));
        // 断言：大屏只校验权限、未配置时超级管理员会被拒绝的三处
        assertTrue(ArrayUtil.containsAll(permissions, "drag:datasource:queryById", "drag:datasource:deleteBatch",
                "onl:drag:getRawTableData"));
        // 断言：报表设计器的扩展权限
        assertTrue(ArrayUtil.containsAll(permissions, "jmreport:datasource:query", "jmreport:exportJob:export",
                "jmreport:ai:tableMeta"));
        assertEquals(permissions.length, ArrayUtil.distinct(permissions).length);
        assertEquals(tenantId, TenantContextHolder.getTenantId());
    }

    @Test
    public void testGetPermissions_notSuperAdmin() {
        // 准备参数
        Long userId = randomLongId();
        Long tenantId = randomLongId();
        SecurityFrameworkUtils.setLoginUser(new LoginUser().setId(userId).setTenantId(tenantId),
                new MockHttpServletRequest());
        // mock 方法
        when(permissionApi.hasAnyRoles(userId, RoleCodeEnum.SUPER_ADMIN.getCode())).thenReturn(false);

        // 调用
        String[] permissions = jmReportTokenService.getPermissions("token");
        // 断言
        assertNull(permissions);
        assertEquals(tenantId, TenantContextHolder.getTenantId());
    }

    @Test
    public void testGetPermissions_returnCopy() {
        // 准备参数
        Long userId = randomLongId();
        SecurityFrameworkUtils.setLoginUser(new LoginUser().setId(userId).setTenantId(randomLongId()),
                new MockHttpServletRequest());
        // mock 方法
        when(permissionApi.hasAnyRoles(userId, RoleCodeEnum.SUPER_ADMIN.getCode())).thenReturn(true);

        // 调用：修改第一次返回的数组
        String[] permissions = jmReportTokenService.getPermissions("token");
        String first = permissions[0];
        permissions[0] = randomString();
        // 断言：不影响下一次返回的权限
        String[] permissions2 = jmReportTokenService.getPermissions("token");
        assertNotSame(permissions, permissions2);
        assertEquals(first, permissions2[0]);
    }

    @Test
    public void testGetPermissions_notLogin() {
        // 调用
        String[] permissions = jmReportTokenService.getPermissions("token");
        // 断言
        assertNull(permissions);
        assertNull(TenantContextHolder.getTenantId());
        verifyNoInteractions(permissionApi);
    }

    @Test
    public void testGetRoles_superAdmin() {
        // 准备参数
        Long userId = randomLongId();
        Long tenantId = randomLongId();
        SecurityFrameworkUtils.setLoginUser(new LoginUser().setId(userId).setTenantId(tenantId),
                new MockHttpServletRequest());
        // mock 方法
        when(permissionApi.hasAnyRoles(userId, RoleCodeEnum.SUPER_ADMIN.getCode())).thenReturn(true);

        // 调用
        String[] roles = jmReportTokenService.getRoles("token");
        // 断言
        assertArrayEquals(new String[]{"admin"}, roles);
        assertEquals(tenantId, TenantContextHolder.getTenantId());
    }

    @Test
    public void testGetRoles_notSuperAdmin() {
        // 准备参数
        Long userId = randomLongId();
        SecurityFrameworkUtils.setLoginUser(new LoginUser().setId(userId).setTenantId(randomLongId()),
                new MockHttpServletRequest());
        // mock 方法
        when(permissionApi.hasAnyRoles(userId, RoleCodeEnum.SUPER_ADMIN.getCode())).thenReturn(false);

        // 调用
        String[] roles = jmReportTokenService.getRoles("token");
        // 断言
        assertNull(roles);
    }

    @Test
    public void testGetRoles_notLogin() {
        // 调用
        String[] roles = jmReportTokenService.getRoles("token");
        // 断言
        assertNull(roles);
        verifyNoInteractions(permissionApi);
    }

    @ParameterizedTest
    @ValueSource(strings = {"Authorization", "X-Custom-Authorization"})
    public void testCustomApiHeader_success(String tokenHeader) {
        // 准备参数
        String token = randomString();
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("X-Access-Token", token);
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
        // mock 方法
        when(securityProperties.getTokenHeader()).thenReturn(tokenHeader);

        // 调用
        HttpHeaders headers = jmReportTokenService.customApiHeader();
        // 断言：按配置的 Header 名，以 Bearer 格式转发 X-Access-Token
        assertEquals(1, headers.size());
        assertEquals(Collections.singletonList("Bearer " + token), headers.get(tokenHeader));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "\t"})
    public void testCustomApiHeader_tokenBlank(String token) {
        // 准备参数：token 为 null 时，不传递 X-Access-Token
        MockHttpServletRequest request = new MockHttpServletRequest();
        if (token != null) {
            request.addHeader("X-Access-Token", token);
        }
        // 其它位置的 token 不读取
        request.addHeader("Authorization", "Bearer " + randomString());
        request.setParameter("token", randomString());
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
        // mock 方法：提供默认的有效配置，用于确认不会因为配置读取而输出 Header
        lenient().when(securityProperties.getTokenHeader()).thenReturn(new SecurityProperties().getTokenHeader());

        // 调用
        HttpHeaders headers = jmReportTokenService.customApiHeader();
        // 断言
        assertTrue(headers.isEmpty());
        verifyNoInteractions(securityProperties);
    }

    @Test
    public void testCustomApiHeader_noRequest() {
        // 调用：无请求上下文，例如说非 Web 线程
        HttpHeaders headers = jmReportTokenService.customApiHeader();
        // 断言
        assertTrue(headers.isEmpty());
        verifyNoInteractions(securityProperties);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    public void testVerifyToken_success(boolean oldIgnore) {
        // 准备参数
        String token = randomString();
        TenantContextHolder.setIgnore(oldIgnore);
        // 设置登录用户时，会从请求中读取认证细节
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(new MockHttpServletRequest()));
        OAuth2AccessTokenCheckRespDTO accessToken = new OAuth2AccessTokenCheckRespDTO().setUserId(randomLongId())
                .setUserType(UserTypeEnum.ADMIN.getValue()).setTenantId(randomLongId())
                .setScopes(Collections.singletonList("user.read"));
        // mock 方法：记录查询 token 时，是否忽略租户
        AtomicBoolean ignoreOnCheck = new AtomicBoolean();
        when(oauth2TokenApi.checkAccessToken(token)).thenAnswer(invocation -> {
            ignoreOnCheck.set(TenantContextHolder.isIgnore());
            return accessToken;
        });

        // 调用
        Boolean result = jmReportTokenService.verifyToken(token);
        // 断言：认证通过，查询 token 时忽略租户
        assertTrue(result);
        assertTrue(ignoreOnCheck.get());
        // 断言：设置登录用户
        LoginUser loginUser = SecurityFrameworkUtils.getLoginUser();
        assertNotNull(loginUser);
        assertEquals(accessToken.getUserId(), loginUser.getId());
        assertEquals(accessToken.getUserType(), loginUser.getUserType());
        assertEquals(accessToken.getTenantId(), loginUser.getTenantId());
        assertEquals(accessToken.getScopes(), loginUser.getScopes());
        // 断言：不再忽略租户，并使用登录用户的租户
        assertFalse(TenantContextHolder.isIgnore());
        assertEquals(accessToken.getTenantId(), TenantContextHolder.getTenantId());
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    public void testVerifyToken_tokenNotExists(boolean oldIgnore) {
        // 准备参数
        String token = randomString();
        TenantContextHolder.setIgnore(oldIgnore);
        // mock 方法：token 不存在时，返回 null
        AtomicBoolean ignoreOnCheck = new AtomicBoolean();
        when(oauth2TokenApi.checkAccessToken(token)).thenAnswer(invocation -> {
            ignoreOnCheck.set(TenantContextHolder.isIgnore());
            return null;
        });

        // 调用
        Boolean result = jmReportTokenService.verifyToken(token);
        // 断言：认证失败，恢复进入前的忽略租户状态
        assertFalse(result);
        assertTrue(ignoreOnCheck.get());
        assertEquals(oldIgnore, TenantContextHolder.isIgnore());
        assertNull(TenantContextHolder.getTenantId());
        assertNull(SecurityFrameworkUtils.getLoginUser());
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    public void testVerifyToken_tokenInvalid(boolean oldIgnore) {
        // 准备参数
        String token = randomString();
        TenantContextHolder.setIgnore(oldIgnore);
        // mock 方法：token 无效、过期时，抛出 ServiceException
        AtomicBoolean ignoreOnCheck = new AtomicBoolean();
        when(oauth2TokenApi.checkAccessToken(token)).thenAnswer(invocation -> {
            ignoreOnCheck.set(TenantContextHolder.isIgnore());
            throw new ServiceException(UNAUTHORIZED);
        });

        // 调用
        Boolean result = jmReportTokenService.verifyToken(token);
        // 断言：认证失败，恢复进入前的忽略租户状态
        assertFalse(result);
        assertTrue(ignoreOnCheck.get());
        assertEquals(oldIgnore, TenantContextHolder.isIgnore());
        assertNull(TenantContextHolder.getTenantId());
        assertNull(SecurityFrameworkUtils.getLoginUser());
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    public void testVerifyToken_unexpectedException(boolean oldIgnore) {
        // 准备参数
        String token = randomString();
        TenantContextHolder.setIgnore(oldIgnore);
        // mock 方法：查询 token 时，抛出非认证失败的异常
        IllegalStateException exception = new IllegalStateException(randomString());
        AtomicBoolean ignoreOnCheck = new AtomicBoolean();
        when(oauth2TokenApi.checkAccessToken(token)).thenAnswer(invocation -> {
            ignoreOnCheck.set(TenantContextHolder.isIgnore());
            throw exception;
        });

        // 调用，并断言异常：原异常照常抛出，不被包装
        IllegalStateException actual = assertThrows(IllegalStateException.class,
                () -> jmReportTokenService.verifyToken(token));
        // 断言
        assertSame(exception, actual);
        // 断言：恢复进入前的忽略租户状态
        assertTrue(ignoreOnCheck.get());
        assertEquals(oldIgnore, TenantContextHolder.isIgnore());
        assertNull(TenantContextHolder.getTenantId());
        assertNull(SecurityFrameworkUtils.getLoginUser());
    }

    @Test
    public void testVerifyToken_loggedIn() {
        // 准备参数：已登录，例如说请求已经过 TokenAuthenticationFilter 认证
        SecurityFrameworkUtils.setLoginUser(new LoginUser().setId(randomLongId()).setTenantId(randomLongId()),
                new MockHttpServletRequest());

        // 调用
        Boolean result = jmReportTokenService.verifyToken(randomString());
        // 断言：直接通过，不再查询 token
        assertTrue(result);
        verifyNoInteractions(oauth2TokenApi);
    }

    @ParameterizedTest
    @NullAndEmptySource
    public void testVerifyToken_tokenEmpty(String token) {
        // 调用
        Boolean result = jmReportTokenService.verifyToken(token);
        // 断言：认证失败，不查询 token，也不修改租户上下文
        assertFalse(result);
        verifyNoInteractions(oauth2TokenApi);
        assertFalse(TenantContextHolder.isIgnore());
        assertNull(SecurityFrameworkUtils.getLoginUser());
    }

    @Test
    public void testGetUsername_loggedIn() {
        // 准备参数：已登录
        Long userId = randomLongId();
        SecurityFrameworkUtils.setLoginUser(new LoginUser().setId(userId).setTenantId(randomLongId()),
                new MockHttpServletRequest());

        // 调用
        String username = jmReportTokenService.getUsername(randomString());
        // 断言：返回登录用户的编号，不再查询 token
        assertEquals(String.valueOf(userId), username);
        verifyNoInteractions(oauth2TokenApi);
    }

    @Test
    public void testGetUsername_byToken() {
        // 准备参数：未登录
        String token = randomString();
        // 设置登录用户时，会从请求中读取认证细节
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(new MockHttpServletRequest()));
        OAuth2AccessTokenCheckRespDTO accessToken = new OAuth2AccessTokenCheckRespDTO().setUserId(randomLongId())
                .setUserType(UserTypeEnum.ADMIN.getValue()).setTenantId(randomLongId());
        // mock 方法
        when(oauth2TokenApi.checkAccessToken(token)).thenReturn(accessToken);

        // 调用
        String username = jmReportTokenService.getUsername(token);
        // 断言：返回 token 对应的用户编号，并设置登录用户
        assertEquals(String.valueOf(accessToken.getUserId()), username);
        assertEquals(accessToken.getUserId(), SecurityFrameworkUtils.getLoginUserId());
    }

    @Test
    public void testGetUsername_tokenInvalid() {
        // 准备参数：未登录
        String token = randomString();
        // mock 方法：token 无效
        when(oauth2TokenApi.checkAccessToken(token)).thenThrow(new ServiceException(UNAUTHORIZED));

        // 调用
        String username = jmReportTokenService.getUsername(token);
        // 断言
        assertNull(username);
        assertNull(SecurityFrameworkUtils.getLoginUser());
    }

    @Test
    public void testGetTenantId_loggedIn() {
        // 准备参数：已登录
        Long tenantId = randomLongId();
        SecurityFrameworkUtils.setLoginUser(new LoginUser().setId(randomLongId()).setTenantId(tenantId),
                new MockHttpServletRequest());

        // 调用
        String result = jmReportTokenService.getTenantId();
        // 断言：返回登录用户的租户编号
        assertEquals(String.valueOf(tenantId), result);
    }

    @Test
    public void testGetTenantId_notLogin() {
        // 准备参数：未登录，租户上下文有值，也不使用
        TenantContextHolder.setTenantId(randomLongId());

        // 调用
        String result = jmReportTokenService.getTenantId();
        // 断言
        assertNull(result);
    }

}
