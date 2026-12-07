package cn.iocoder.yudao.module.crm.framework.permission.core.aop;

import cn.hutool.extra.spring.SpringUtil;
import cn.iocoder.yudao.framework.common.biz.system.permission.PermissionCommonApi;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.crm.dal.dataobject.permission.CrmPermissionDO;
import cn.iocoder.yudao.module.crm.enums.common.CrmBizTypeEnum;
import cn.iocoder.yudao.module.crm.enums.permission.CrmPermissionLevelEnum;
import cn.iocoder.yudao.module.crm.framework.permission.core.annotations.CrmPermission;
import cn.iocoder.yudao.module.crm.service.permission.CrmPermissionService;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.enums.permission.RoleCodeEnum;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.springframework.aop.aspectj.annotation.AspectJProxyFactory;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.crm.enums.ErrorCodeConstants.CRM_PERMISSION_DENIED;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * {@link CrmPermissionAspect} 的单元测试类
 *
 * 通过 {@link AspectJProxyFactory} 把切面织入测试用的目标对象，覆盖读权限、负责人权限、多个数据编号、类型表达式和无登录用户的分支
 *
 * @author 芋道源码
 */
public class CrmPermissionAspectTest extends BaseMockitoUnitTest {

    private static final Integer BIZ_TYPE = CrmBizTypeEnum.CRM_CUSTOMER.getType();
    private static final String BIZ_TYPE_NAME = CrmBizTypeEnum.CRM_CUSTOMER.getName();

    private static final Long LOGIN_USER_ID = 100L;
    private static final Long OWNER_USER_ID = 200L;

    @InjectMocks
    private CrmPermissionAspect crmPermissionAspect;

    @Mock
    private CrmPermissionService crmPermissionService;
    @Mock
    private AdminUserApi adminUserApi;
    @Mock
    private PermissionCommonApi permissionCommonApi;

    /**
     * 织入 {@link CrmPermissionAspect} 后的目标对象代理
     */
    private TestTarget targetProxy;

    private MockedStatic<SpringUtil> springUtilMockedStatic;

    @BeforeEach
    public void setUp() {
        // 代理测试用的目标对象，织入真实的数据权限切面
        AspectJProxyFactory proxyFactory = new AspectJProxyFactory(new TestTarget());
        proxyFactory.setProxyTargetClass(true);
        proxyFactory.addAspect(crmPermissionAspect);
        targetProxy = proxyFactory.getProxy();
        // mock CrmPermissionUtils#isCrmAdmin() 使用的 PermissionCommonApi，在 mockCrmAdmin 方法中按需 mock 返回值
        springUtilMockedStatic = mockStatic(SpringUtil.class);
        // mock 登录用户
        MockHttpServletRequest request = new MockHttpServletRequest();
        SecurityFrameworkUtils.setLoginUser(new LoginUser().setId(LOGIN_USER_ID), request);
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
    }

    @AfterEach
    public void tearDown() {
        springUtilMockedStatic.close();
        RequestContextHolder.resetRequestAttributes();
        SecurityContextHolder.clearContext();
    }

    // ========== 读权限 ==========

    @Test
    public void testRead_noPermission() {
        // mock 方法：该数据没有任何数据权限（公海数据）
        mockCrmAdmin(false);
        mockPermissions(1L);

        // 调用
        String result = targetProxy.read(1L);
        // 断言：所有人可读
        assertEquals("read", result);
        verifyNoInteractions(adminUserApi);
    }

    @Test
    public void testRead_noOwner() {
        // mock 方法：该数据只有团队成员，没有负责人
        mockCrmAdmin(false);
        mockPermissions(1L, buildPermission(1L, OWNER_USER_ID, CrmPermissionLevelEnum.WRITE));

        // 调用
        String result = targetProxy.read(1L);
        // 断言：所有人可读
        assertEquals("read", result);
        verifyNoInteractions(adminUserApi);
    }

    @Test
    public void testRead_writeMember() {
        // mock 方法：当前用户是读写成员
        mockCrmAdmin(false);
        mockPermissions(1L, buildPermission(1L, OWNER_USER_ID, CrmPermissionLevelEnum.OWNER),
                buildPermission(1L, LOGIN_USER_ID, CrmPermissionLevelEnum.WRITE));

        // 调用
        String result = targetProxy.read(1L);
        // 断言：读写成员可读
        assertEquals("read", result);
        verifyNoInteractions(adminUserApi);
    }

    @Test
    public void testRead_otherOwner() {
        // mock 方法：负责人是其他人，当前用户不在团队内，也没有下级
        mockCrmAdmin(false);
        mockPermissions(1L, buildPermission(1L, OWNER_USER_ID, CrmPermissionLevelEnum.OWNER));
        when(adminUserApi.getUserListBySubordinate(LOGIN_USER_ID)).thenReturn(Collections.emptyList());

        // 调用，并断言异常
        assertServiceException(() -> targetProxy.read(1L), CRM_PERMISSION_DENIED, BIZ_TYPE_NAME);
    }

    // ========== 负责人权限 ==========

    @Test
    public void testOwner_noPermission() {
        // mock 方法：该数据没有任何数据权限
        mockCrmAdmin(false);
        mockPermissions(1L);

        // 调用，并断言异常：没有数据权限时，只放行读操作
        assertServiceException(() -> targetProxy.own(1L), CRM_PERMISSION_DENIED, BIZ_TYPE_NAME);
        verifyNoInteractions(adminUserApi);
    }

    @Test
    public void testOwner_writeMember() {
        // mock 方法：当前用户是读写成员，没有下级
        mockCrmAdmin(false);
        mockPermissions(1L, buildPermission(1L, OWNER_USER_ID, CrmPermissionLevelEnum.OWNER),
                buildPermission(1L, LOGIN_USER_ID, CrmPermissionLevelEnum.WRITE));
        when(adminUserApi.getUserListBySubordinate(LOGIN_USER_ID)).thenReturn(Collections.emptyList());

        // 调用，并断言异常：读写成员没有负责人权限
        assertServiceException(() -> targetProxy.own(1L), CRM_PERMISSION_DENIED, BIZ_TYPE_NAME);
    }

    @Test
    public void testOwner_owner() {
        // mock 方法：当前用户是负责人
        mockCrmAdmin(false);
        mockPermissions(1L, buildPermission(1L, LOGIN_USER_ID, CrmPermissionLevelEnum.OWNER));

        // 调用
        String result = targetProxy.own(1L);
        // 断言
        assertEquals("own", result);
        verifyNoInteractions(adminUserApi);
    }

    @Test
    public void testOwner_crmAdmin() {
        // mock 方法：当前用户是 CRM 管理员，不在团队内
        mockCrmAdmin(true);
        mockPermissions(1L, buildPermission(1L, OWNER_USER_ID, CrmPermissionLevelEnum.OWNER));

        // 调用
        String result = targetProxy.own(1L);
        // 断言：CRM 管理员直接放行
        assertEquals("own", result);
        verifyNoInteractions(adminUserApi);
    }

    // ========== 多个数据编号 ==========

    @Test
    public void testWriteList_allPass() {
        // mock 方法：当前用户是两个数据的读写成员、负责人
        mockCrmAdmin(false);
        when(crmPermissionService.getPermissionListByBiz(BIZ_TYPE, new HashSet<>(Arrays.asList(1L, 2L))))
                .thenReturn(Arrays.asList(buildPermission(1L, LOGIN_USER_ID, CrmPermissionLevelEnum.WRITE),
                        buildPermission(2L, LOGIN_USER_ID, CrmPermissionLevelEnum.OWNER)));

        // 调用
        String result = targetProxy.writeList(Arrays.asList(1L, 2L));
        // 断言
        assertEquals("writeList", result);
        verifyNoInteractions(adminUserApi);
    }

    @Test
    public void testWriteList_oneDenied() {
        // mock 方法：当前用户是数据 1 的读写成员，但数据 2 的负责人是其他人
        mockCrmAdmin(false);
        when(crmPermissionService.getPermissionListByBiz(BIZ_TYPE, new HashSet<>(Arrays.asList(1L, 2L))))
                .thenReturn(Arrays.asList(buildPermission(1L, LOGIN_USER_ID, CrmPermissionLevelEnum.WRITE),
                        buildPermission(2L, OWNER_USER_ID, CrmPermissionLevelEnum.OWNER)));
        when(adminUserApi.getUserListBySubordinate(LOGIN_USER_ID)).thenReturn(Collections.emptyList());

        // 调用，并断言异常：任一数据没有权限，整体拒绝
        assertServiceException(() -> targetProxy.writeList(Arrays.asList(1L, 2L)), CRM_PERMISSION_DENIED, BIZ_TYPE_NAME);
    }

    // ========== 类型表达式、无登录用户 ==========

    @Test
    public void testReadByType_bizTypeValue() {
        // mock 方法：按参数里的数据类型（联系人）查询数据权限，该数据没有任何数据权限
        mockCrmAdmin(false);
        when(crmPermissionService.getPermissionListByBiz(CrmBizTypeEnum.CRM_CONTACT.getType(), Collections.singleton(5L)))
                .thenReturn(Collections.emptyList());

        // 调用
        String result = targetProxy.readByType(CrmBizTypeEnum.CRM_CONTACT.getType(), 5L);
        // 断言
        assertEquals("readByType", result);
        verify(crmPermissionService).getPermissionListByBiz(CrmBizTypeEnum.CRM_CONTACT.getType(), Collections.singleton(5L));
    }

    @Test
    public void testOwner_noLoginUser() {
        // mock 数据：没有登录用户，模拟定时任务等系统调用
        RequestContextHolder.resetRequestAttributes();
        SecurityContextHolder.clearContext();

        // 调用
        String result = targetProxy.own(1L);
        // 断言：不校验数据权限，直接放行
        assertEquals("own", result);
        verifyNoInteractions(crmPermissionService, adminUserApi);
    }

    private void mockCrmAdmin(boolean crmAdmin) {
        springUtilMockedStatic.when(() -> SpringUtil.getBean(PermissionCommonApi.class)).thenReturn(permissionCommonApi);
        when(permissionCommonApi.hasAnyRoles(LOGIN_USER_ID, RoleCodeEnum.CRM_ADMIN.getCode())).thenReturn(crmAdmin);
    }

    private void mockPermissions(Long bizId, CrmPermissionDO... permissions) {
        List<CrmPermissionDO> list = Arrays.asList(permissions);
        when(crmPermissionService.getPermissionListByBiz(BIZ_TYPE, Collections.singleton(bizId))).thenReturn(list);
    }

    private static CrmPermissionDO buildPermission(Long bizId, Long userId, CrmPermissionLevelEnum level) {
        return new CrmPermissionDO().setBizType(BIZ_TYPE).setBizId(bizId)
                .setUserId(userId).setLevel(level.getLevel());
    }

    /**
     * 测试用的目标对象，方法上标注不同的 {@link CrmPermission}
     *
     * @author 芋道源码
     */
    public static class TestTarget {

        @CrmPermission(bizType = CrmBizTypeEnum.CRM_CUSTOMER, bizId = "#id", level = CrmPermissionLevelEnum.READ)
        public String read(Long id) {
            return "read";
        }

        @CrmPermission(bizType = CrmBizTypeEnum.CRM_CUSTOMER, bizId = "#id", level = CrmPermissionLevelEnum.OWNER)
        public String own(Long id) {
            return "own";
        }

        @CrmPermission(bizType = CrmBizTypeEnum.CRM_CUSTOMER, bizId = "#ids", level = CrmPermissionLevelEnum.WRITE)
        public String writeList(Collection<Long> ids) {
            return "writeList";
        }

        @CrmPermission(bizTypeValue = "#bizType", bizId = "#bizId", level = CrmPermissionLevelEnum.READ)
        public String readByType(Integer bizType, Long bizId) {
            return "readByType";
        }

    }

}
