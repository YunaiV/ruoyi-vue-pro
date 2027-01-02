package cn.iocoder.yudao.module.report.service.ajreport.report;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.report.enums.ajreport.report.AjReportViewScopeEnum;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.report.vo.AjReportSaveReqVO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.report.AjReportDO;
import cn.iocoder.yudao.module.report.dal.mysql.ajreport.report.AjReportMapper;
import cn.iocoder.yudao.module.report.service.ajreport.share.AjShareServiceImpl;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import cn.iocoder.yudao.module.system.api.permission.RoleApi;
import cn.iocoder.yudao.module.system.api.permission.dto.RoleRespDTO;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.*;
import static cn.iocoder.yudao.module.report.enums.PermissionConstants.AJ_DASHBOARD_DESIGN;
import static cn.iocoder.yudao.module.report.enums.PermissionConstants.AJ_DOCUMENT_DESIGN;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * {@link AjReportServiceImpl} 可见范围规则的单元测试类：读权限校验、修改可见范围的规则、按设计权限查看
 *
 * @author HUIHUI
 */
@Import({AjReportServiceImpl.class, AjShareServiceImpl.class})
public class AjReportAccessScopeTest extends BaseDbUnitTest {

    /**
     * 报表类型：大屏
     */
    private static final String SCREEN = "screen";
    /**
     * 报表类型：Excel
     */
    private static final String EXCEL = "excel";
    /**
     * 报表类型：Word
     */
    private static final String WORD = "word";
    /**
     * 报表类型：PDF
     */
    private static final String PDF = "pdf";
    /**
     * 报表类型：打印
     */
    private static final String PRINT = "print";
    /**
     * 全部报表类型
     */
    private static final List<String> ALL_TYPES = Arrays.asList(SCREEN, EXCEL, WORD, PDF, PRINT);

    @Resource
    private AjReportServiceImpl reportService;
    @Resource
    private AjReportMapper reportMapper;

    // 系统模块的接口、权限判断都是 Mock；默认不是管理员、没有设计权限
    @MockitoBean
    private SecurityFrameworkService securityFrameworkService;
    @MockitoBean
    private AdminUserApi adminUserApi;
    @MockitoBean
    private RoleApi roleApi;
    @MockitoBean
    private PermissionApi permissionApi;

    @AfterEach
    public void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private void loginAs(Long userId) {
        SecurityFrameworkUtils.setLoginUser(new LoginUser().setId(userId).setTenantId(1L), new MockHttpServletRequest());
    }

    private void mockAdminRole(Long userId, String roleCode) {
        when(permissionApi.getEnabledUserRoleCodeList(userId)).thenReturn(Collections.singleton(roleCode));
    }

    /**
     * 内存里的报表（不落库）：可见范围为「指定」
     */
    private static AjReportDO assignReport(String type, String creator, List<Long> userIds, List<Long> roleIds) {
        AjReportDO report = new AjReportDO().setCode("r").setName("n").setType(type)
                .setViewScope(AjReportViewScopeEnum.ASSIGN.getScope()).setViewUserIds(userIds).setViewRoleIds(roleIds);
        report.setCreator(creator);
        report.setStatus(CommonStatusEnum.ENABLE.getStatus());
        return report;
    }

    private static RoleRespDTO role(Long id, CommonStatusEnum status) {
        RoleRespDTO role = new RoleRespDTO();
        role.setId(id);
        role.setStatus(status.getStatus());
        return role;
    }

    /**
     * 落库的报表：可见范围为「指定」，创建人是 creator
     */
    private AjReportDO insertAssignReport(String code, String type, String creator, List<Long> userIds, List<Long> roleIds) {
        AjReportDO report = assignReport(type, creator, userIds, roleIds).setCode(code).setName("名称-" + code)
                .setDownloadCount(0L);
        reportMapper.insert(report);
        return report;
    }

    private AjReportDO selectMeta(Long id) {
        return reportMapper.selectMetaById(id, ALL_TYPES);
    }

    private static AjReportSaveReqVO newUpdateReq(AjReportDO report, String newName) {
        AjReportSaveReqVO reqVO = new AjReportSaveReqVO();
        reqVO.setId(report.getId());
        reqVO.setCode(report.getCode());
        reqVO.setType(report.getType());
        reqVO.setVersion(report.getVersion() == null ? 0 : report.getVersion());
        reqVO.setName(newName);
        reqVO.setStatus(CommonStatusEnum.ENABLE.getStatus());
        return reqVO;
    }

    private static AjReportSaveReqVO newSaveReq(String code, String type) {
        AjReportSaveReqVO reqVO = new AjReportSaveReqVO();
        reqVO.setName("名称-" + code);
        reqVO.setCode(code);
        reqVO.setType(type);
        reqVO.setStatus(CommonStatusEnum.ENABLE.getStatus());
        return reqVO;
    }

    @Test
    public void testReadable_scopeAll_passes() {
        // 范围是全部（含没有范围值）：不限制，没有登录用户也通过
        AjReportDO all = new AjReportDO().setType(SCREEN).setViewScope(AjReportViewScopeEnum.ALL.getScope())
                .setViewUserIds(Collections.singletonList(100L));
        reportService.validateReportReadable(all);
        reportService.validateReportReadable(new AjReportDO().setType(EXCEL));
        loginAs(2L);
        reportService.validateReportReadable(all);
        verifyNoInteractions(permissionApi, roleApi);
    }

    @Test
    public void testReadable_assign_noLoginUser_denied() {
        // 范围是指定、没有登录用户：不通过，不查角色
        assertServiceException(() -> reportService.validateReportReadable(
                assignReport(SCREEN, "2", Collections.singletonList(2L), Collections.singletonList(5L))), AJ_REPORT_NO_ACCESS);
        verifyNoInteractions(permissionApi, roleApi);
    }

    @Test
    public void testReadable_assign_creatorPasses() {
        // 创建人（creator 存的是用户编号字符串）：即使不在名单里也通过
        loginAs(5L);
        reportService.validateReportReadable(assignReport(SCREEN, "5", Collections.<Long>emptyList(), Collections.<Long>emptyList()));
        // 别人创建的、名单里没有 5：不通过
        assertServiceException(() -> reportService.validateReportReadable(
                assignReport(SCREEN, "50", Collections.singletonList(7L), Collections.<Long>emptyList())), AJ_REPORT_NO_ACCESS);
    }

    @Test
    public void testReadable_assign_creatorBlank_notMatched() {
        // creator 为空（初始化、搬迁的数据）：不命中创建人，也不会因 "null" 之类的字符串误命中
        loginAs(5L);
        for (String creator : new String[]{null, "", "null", " 5", "5 "}) {
            assertServiceException(() -> reportService.validateReportReadable(
                    assignReport(SCREEN, creator, Collections.singletonList(7L), null)), AJ_REPORT_NO_ACCESS);
        }
    }

    @Test
    public void testReadable_assign_listedUserPasses() {
        // 名单里的用户通过，名单为 null 时没人通过
        loginAs(7L);
        reportService.validateReportReadable(assignReport(SCREEN, "100", Arrays.asList(1L, 7L), null));
        assertServiceException(() -> reportService.validateReportReadable(
                assignReport(SCREEN, "100", null, null)), AJ_REPORT_NO_ACCESS);
        assertServiceException(() -> reportService.validateReportReadable(
                assignReport(SCREEN, "100", Arrays.asList(1L, 8L), Collections.<Long>emptyList())), AJ_REPORT_NO_ACCESS);
    }

    @Test
    public void testReadable_assign_enabledRolePasses() {
        // mock 数据：角色 5 启用，拥有角色 5 的用户是 7、8（接口返回的是拥有这些角色的用户编号）
        loginAs(7L);
        when(roleApi.getRoleList(Collections.singletonList(5L))).thenReturn(Collections.singletonList(role(5L, CommonStatusEnum.ENABLE)));
        when(permissionApi.getUserRoleIdListByRoleIds(Collections.singleton(5L))).thenReturn(new HashSet<>(Arrays.asList(7L, 8L)));
        AjReportDO report = assignReport(SCREEN, "100", Collections.singletonList(1L), Collections.singletonList(5L));

        // 调用
        reportService.validateReportReadable(report);
        // 断言：命中启用的角色
        verify(permissionApi).getUserRoleIdListByRoleIds(Collections.singleton(5L));
    }

    @Test
    public void testReadable_assign_roleNotContainingUser_denied() {
        // mock 数据：角色 5 启用，但用户 7 不属于它（拥有该角色的用户是别人）
        loginAs(7L);
        when(roleApi.getRoleList(Collections.singletonList(5L))).thenReturn(Collections.singletonList(role(5L, CommonStatusEnum.ENABLE)));
        when(permissionApi.getUserRoleIdListByRoleIds(Collections.singleton(5L))).thenReturn(Collections.singleton(99L));

        // 调用，并断言异常
        assertServiceException(() -> reportService.validateReportReadable(
                assignReport(SCREEN, "100", null, Collections.singletonList(5L))), AJ_REPORT_NO_ACCESS);
    }

    @Test
    public void testReadable_assign_disabledRoleIgnored() {
        // mock 数据：角色 5 被禁用；就算用户 7 还挂在这个角色上，也不命中
        loginAs(7L);
        when(roleApi.getRoleList(Collections.singletonList(5L))).thenReturn(Collections.singletonList(role(5L, CommonStatusEnum.DISABLE)));

        // 调用，并断言异常：禁用的角色被过滤掉，不再去查用户所属的角色
        assertServiceException(() -> reportService.validateReportReadable(
                assignReport(SCREEN, "100", null, Collections.singletonList(5L))), AJ_REPORT_NO_ACCESS);
        // 断言
        verify(permissionApi, never()).getUserRoleIdListByRoleIds(any());

        // 一个启用、一个禁用：只用启用的那个去匹配；用户只属于被禁用的角色，不通过
        when(roleApi.getRoleList(Arrays.asList(5L, 6L))).thenReturn(Arrays.asList(
                role(5L, CommonStatusEnum.DISABLE), role(6L, CommonStatusEnum.ENABLE)));
        when(permissionApi.getUserRoleIdListByRoleIds(Collections.singleton(6L))).thenReturn(Collections.<Long>emptySet());
        assertServiceException(() -> reportService.validateReportReadable(
                assignReport(SCREEN, "100", null, Arrays.asList(5L, 6L))), AJ_REPORT_NO_ACCESS);
        verify(permissionApi).getUserRoleIdListByRoleIds(Collections.singleton(6L));
        // 用户属于启用的那个（拥有角色 6 的用户里有 7）：通过
        when(permissionApi.getUserRoleIdListByRoleIds(Collections.singleton(6L))).thenReturn(Collections.singleton(7L));
        reportService.validateReportReadable(assignReport(SCREEN, "100", null, Arrays.asList(5L, 6L)));
    }

    @Test
    public void testReadable_assign_adminPasses() {
        // 超级管理员、租户管理员：不在名单里、不是创建人也通过
        loginAs(9L);
        AjReportDO report = assignReport(SCREEN, "100", Collections.singletonList(1L), null);
        mockAdminRole(9L, "super_admin");
        reportService.validateReportReadable(report);
        mockAdminRole(9L, "tenant_admin");
        reportService.validateReportReadable(report);
        // 别的角色不算管理员
        mockAdminRole(9L, "common");
        assertServiceException(() -> reportService.validateReportReadable(report), AJ_REPORT_NO_ACCESS);
    }

    @Test
    public void testReadable_print_alwaysPasses() {
        // 打印模板不启用可见范围：行上即使存了指定范围，没有登录用户、不在名单里都直接通过
        AjReportDO print = assignReport(PRINT, "100", Collections.singletonList(1L), Collections.singletonList(5L));
        reportService.validateReportReadable(print);
        loginAs(2L);
        reportService.validateReportReadable(print);
        verifyNoInteractions(permissionApi, roleApi);
    }

    @Test
    public void testUpdate_scopeNotPassed_notChanged() {
        // mock 数据：指定范围的报表（创建人 100，名单用户 2、7，角色 3）；用户 2 在名单里
        AjReportDO report = insertAssignReport("r1", EXCEL, "100", Arrays.asList(2L, 7L), Collections.singletonList(3L));
        loginAs(2L);

        // 调用：三个可见范围字段都不传，只改名称
        reportService.updateReport(newUpdateReq(report, "新名称"), ALL_TYPES);
        // 断言：可见范围不变，不去校验名单；名称、版本更新
        AjReportDO after = selectMeta(report.getId());
        assertEquals("新名称", after.getName());
        assertEquals(1, after.getVersion());
        assertEquals(AjReportViewScopeEnum.ASSIGN.getScope(), after.getViewScope());
        assertEquals(Arrays.asList(2L, 7L), after.getViewUserIds());
        assertEquals(Collections.singletonList(3L), after.getViewRoleIds());
        verifyNoInteractions(adminUserApi);
        verify(roleApi, never()).validRoleList(any());
    }

    @Test
    public void testUpdate_sameSetDifferentOrder_treatedAsUnchanged() {
        // mock 数据：指定范围的报表（创建人 100，名单用户 2、7、9，角色 3、4）；用户 2 在名单里、不是创建人也不是管理员
        AjReportDO report = insertAssignReport("r1", EXCEL, "100", Arrays.asList(2L, 7L, 9L), Arrays.asList(3L, 4L));
        loginAs(2L);
        // 准备参数：同一个集合，换了顺序、带重复
        AjReportSaveReqVO reqVO = newUpdateReq(report, "新名称");
        reqVO.setViewScope(AjReportViewScopeEnum.ASSIGN.getScope());
        reqVO.setViewUserIds(Arrays.asList(9L, 2L, 7L, 7L));
        reqVO.setViewRoleIds(Arrays.asList(4L, 3L));

        // 调用：不算修改可见范围，非创建人也可以改名称
        reportService.updateReport(reqVO, ALL_TYPES);
        // 断言：名称更新；名单不重新校验
        AjReportDO after = selectMeta(report.getId());
        assertEquals("新名称", after.getName());
        assertEquals(1, after.getVersion());
        assertEquals(new HashSet<>(Arrays.asList(2L, 7L, 9L)), new HashSet<>(after.getViewUserIds()));
        verifyNoInteractions(adminUserApi);
        verify(roleApi, never()).validRoleList(any());
    }

    @Test
    public void testUpdate_readableNonCreatorChangesScope_allowed() {
        // mock 数据：指定范围的报表；用户 2 在名单里，但不是创建人、不是管理员
        AjReportDO report = insertAssignReport("r1", EXCEL, "100", Arrays.asList(2L, 7L), Collections.<Long>emptyList());
        loginAs(2L);
        // 准备参数：同时改名称、给名单加上用户 9、角色 3
        AjReportSaveReqVO reqVO = newUpdateReq(report, "新名称");
        reqVO.setViewScope(AjReportViewScopeEnum.ASSIGN.getScope());
        reqVO.setViewUserIds(Arrays.asList(2L, 7L, 9L));
        reqVO.setViewRoleIds(Collections.singletonList(3L));

        // 调用：有更新权限（由接口校验）、在可见范围内的人都可以改可见范围
        reportService.updateReport(reqVO, ALL_TYPES);
        // 断言：名称、名单一起写入；名单按当前租户校验
        AjReportDO after = selectMeta(report.getId());
        assertEquals("新名称", after.getName());
        assertEquals(1, after.getVersion());
        assertEquals(Arrays.asList(2L, 7L, 9L), after.getViewUserIds());
        assertEquals(Collections.singletonList(3L), after.getViewRoleIds());
        verify(adminUserApi).validateUserList(Arrays.asList(2L, 7L, 9L));
        verify(roleApi).validRoleList(Collections.singletonList(3L));
    }

    @Test
    public void testUpdate_readableNonCreatorChangesScope_invalidUser_notWritten() {
        // mock 数据：指定范围的报表；用户 2 在名单里，不是创建人；名单校验不通过（例如其它租户的用户）
        AjReportDO report = insertAssignReport("r1", EXCEL, "100", Arrays.asList(2L, 7L), Collections.<Long>emptyList());
        loginAs(2L);
        doThrow(new IllegalStateException("用户无效")).when(adminUserApi).validateUserList(any());
        // 准备参数：名单里换上无效的用户 99
        AjReportSaveReqVO reqVO = newUpdateReq(report, "新名称");
        reqVO.setViewScope(AjReportViewScopeEnum.ASSIGN.getScope());
        reqVO.setViewUserIds(Arrays.asList(2L, 99L));

        // 调用，并断言异常：名单不合法时整体拒绝
        assertThrows(IllegalStateException.class, () -> reportService.updateReport(reqVO, ALL_TYPES));
        // 断言：基本信息、名单都没有写入
        AjReportDO after = selectMeta(report.getId());
        assertEquals("名称-r1", after.getName());
        assertEquals(0, after.getVersion());
        assertEquals(Arrays.asList(2L, 7L), after.getViewUserIds());
    }

    @Test
    public void testUpdate_creatorChangesScope_validatedAndKeptAsIs() {
        // mock 数据：全部可见的报表，创建人 100
        AjReportDO report = new AjReportDO().setCode("r1").setName("名称-r1").setType(EXCEL).setDownloadCount(0L);
        report.setCreator("100");
        report.setStatus(CommonStatusEnum.ENABLE.getStatus());
        reportMapper.insert(report);
        loginAs(100L);
        // 准备参数：改为指定，名单乱序、带重复
        AjReportSaveReqVO reqVO = newUpdateReq(report, "新名称");
        reqVO.setViewScope(AjReportViewScopeEnum.ASSIGN.getScope());
        reqVO.setViewUserIds(Arrays.asList(9L, 3L, 3L));
        reqVO.setViewRoleIds(Collections.singletonList(8L));

        // 调用
        reportService.updateReport(reqVO, ALL_TYPES);
        // 断言：名单按请求原样落库（不去重、不排序）；用名单校验用户、角色存在
        AjReportDO after = selectMeta(report.getId());
        assertEquals(AjReportViewScopeEnum.ASSIGN.getScope(), after.getViewScope());
        assertEquals(Arrays.asList(9L, 3L, 3L), after.getViewUserIds());
        assertEquals(Collections.singletonList(8L), after.getViewRoleIds());
        assertEquals("新名称", after.getName());
        assertEquals(1, after.getVersion());
        verify(adminUserApi).validateUserList(Arrays.asList(9L, 3L, 3L));
        verify(roleApi).validRoleList(Collections.singletonList(8L));
    }

    @Test
    public void testUpdate_adminChangesScopeEvenIfNotCreator() {
        // mock 数据：指定范围的报表，创建人 100；租户管理员 9 既不是创建人也不在名单里
        AjReportDO report = insertAssignReport("r1", EXCEL, "100", Collections.singletonList(2L), Collections.<Long>emptyList());
        loginAs(9L);
        mockAdminRole(9L, "tenant_admin");
        AjReportSaveReqVO reqVO = newUpdateReq(report, "管理员改");
        reqVO.setViewScope(AjReportViewScopeEnum.ASSIGN.getScope());
        reqVO.setViewUserIds(Arrays.asList(2L, 5L));
        reqVO.setViewRoleIds(Collections.<Long>emptyList());

        // 调用
        reportService.updateReport(reqVO, ALL_TYPES);
        // 断言
        AjReportDO after = selectMeta(report.getId());
        assertEquals(Arrays.asList(2L, 5L), after.getViewUserIds());
        assertEquals("管理员改", after.getName());
        verify(adminUserApi).validateUserList(Arrays.asList(2L, 5L));
        // 超级管理员同样可以
        loginAs(10L);
        mockAdminRole(10L, "super_admin");
        AjReportSaveReqVO second = newUpdateReq(selectMeta(report.getId()), "超管改");
        second.setViewScope(AjReportViewScopeEnum.ASSIGN.getScope());
        second.setViewUserIds(Collections.singletonList(5L));
        second.setViewRoleIds(Collections.<Long>emptyList());
        reportService.updateReport(second, ALL_TYPES);
        assertEquals(Collections.singletonList(5L), selectMeta(report.getId()).getViewUserIds());
    }

    @Test
    public void testUpdate_scopeBackToAll_listsCleared() {
        // mock 数据：指定范围的报表，创建人 100，名单用户 1、2，角色 3
        AjReportDO report = insertAssignReport("r1", EXCEL, "100", Arrays.asList(1L, 2L), Collections.singletonList(3L));
        loginAs(100L);
        // 准备参数：范围改回全部，请求里仍带着旧名单
        AjReportSaveReqVO reqVO = newUpdateReq(report, "新名称");
        reqVO.setViewScope(AjReportViewScopeEnum.ALL.getScope());
        reqVO.setViewUserIds(Arrays.asList(1L, 2L));
        reqVO.setViewRoleIds(Collections.singletonList(3L));

        // 调用
        reportService.updateReport(reqVO, ALL_TYPES);
        // 断言：范围为全部，名单清空；名单为空不需要校验
        AjReportDO after = selectMeta(report.getId());
        assertEquals(AjReportViewScopeEnum.ALL.getScope(), after.getViewScope());
        assertTrue(CollUtil.isEmpty(after.getViewUserIds()));
        assertTrue(CollUtil.isEmpty(after.getViewRoleIds()));
        verifyNoInteractions(adminUserApi);
        verify(roleApi, never()).validRoleList(any());
        // 改回全部以后，谁都可以看（没有登录用户也通过）
        SecurityContextHolder.clearContext();
        reportService.validateReportReadable(after);
    }

    @Test
    public void testUpdate_scopeAll_withStrayLists_notAChange() {
        // mock 数据：全部可见的报表，创建人 100；用户 2 不是创建人也不是管理员
        AjReportDO report = new AjReportDO().setCode("r1").setName("名称-r1").setType(EXCEL).setDownloadCount(0L);
        report.setCreator("100");
        report.setStatus(CommonStatusEnum.ENABLE.getStatus());
        reportMapper.insert(report);
        loginAs(2L);
        // 准备参数：范围仍是全部，请求里带着无意义的名单：范围为全部时名单一律清空，所以不算修改
        AjReportSaveReqVO reqVO = newUpdateReq(report, "新名称");
        reqVO.setViewScope(AjReportViewScopeEnum.ALL.getScope());
        reqVO.setViewUserIds(Arrays.asList(5L, 6L));
        reqVO.setViewRoleIds(Collections.singletonList(7L));

        // 调用：非创建人也可以改名称
        reportService.updateReport(reqVO, ALL_TYPES);
        // 断言
        AjReportDO after = selectMeta(report.getId());
        assertEquals("新名称", after.getName());
        assertEquals(AjReportViewScopeEnum.ALL.getScope(), after.getViewScope());
        assertTrue(CollUtil.isEmpty(after.getViewUserIds()));
        verifyNoInteractions(adminUserApi);
    }

    @Test
    public void testUpdate_notInScope_noAccess() {
        // mock 数据：只指定用户 100 可见的报表；用户 2 登录，不在范围内
        AjReportDO report = insertAssignReport("r1", EXCEL, "100", Collections.singletonList(100L), Collections.<Long>emptyList());
        loginAs(2L);

        // 调用，并断言异常：先校验可见范围，看不到的报表不能改，也不会写入
        assertServiceException(() -> reportService.updateReport(newUpdateReq(report, "新名称"), ALL_TYPES), AJ_REPORT_NO_ACCESS);
        // 断言
        assertEquals("名称-r1", selectMeta(report.getId()).getName());
        assertEquals(0, selectMeta(report.getId()).getVersion());
    }

    @Test
    public void testUpdate_viewIdsTooLong_dbErrorNotSwallowed() {
        // mock 数据：全部可见的报表，创建人 100
        AjReportDO report = new AjReportDO().setCode("r1").setName("名称-r1").setType(EXCEL).setDownloadCount(0L);
        report.setCreator("100");
        report.setStatus(CommonStatusEnum.ENABLE.getStatus());
        reportMapper.insert(report);
        loginAs(100L);
        // 准备参数：用户编号拼接后超过 1024 个字符
        List<Long> manyUsers = new ArrayList<>();
        for (long i = 0; i < 200; i++) {
            manyUsers.add(1_000_000L + i);
        }
        AjReportSaveReqVO reqVO = newUpdateReq(report, "新名称");
        reqVO.setViewScope(AjReportViewScopeEnum.ASSIGN.getScope());
        reqVO.setViewUserIds(manyUsers);

        // 调用，并断言异常：应用层不校验长度，超过 view_user_ids 列长度时数据库报错原样抛出，不截断，数据没有写入
        assertThrows(DataIntegrityViolationException.class, () -> reportService.updateReport(reqVO, ALL_TYPES));
        // 断言
        assertEquals("名称-r1", selectMeta(report.getId()).getName());
        assertEquals(AjReportViewScopeEnum.ALL.getScope(), selectMeta(report.getId()).getViewScope());
    }

    @Test
    public void testCreate_withViewScope_keptAsIs() {
        // 准备参数：创建时指定范围，名单乱序、带重复；用户 5 登录
        loginAs(5L);
        AjReportSaveReqVO assign = newSaveReq("c1", EXCEL);
        assign.setViewScope(AjReportViewScopeEnum.ASSIGN.getScope());
        assign.setViewUserIds(Arrays.asList(9L, 3L, 3L));
        assign.setViewRoleIds(Collections.singletonList(2L));
        AjReportSaveReqVO all = newSaveReq("c2", EXCEL);
        all.setViewScope(AjReportViewScopeEnum.ALL.getScope());
        all.setViewUserIds(Arrays.asList(1L, 2L));

        // 调用
        Long assignId = reportService.createReport(assign, ALL_TYPES);
        Long allId = reportService.createReport(all, ALL_TYPES);
        // 断言：指定范围的名单按请求原样落库；全部范围的名单清空；创建人是登录用户
        AjReportDO assigned = selectMeta(assignId);
        assertEquals(AjReportViewScopeEnum.ASSIGN.getScope(), assigned.getViewScope());
        assertEquals(Arrays.asList(9L, 3L, 3L), assigned.getViewUserIds());
        assertEquals(Collections.singletonList(2L), assigned.getViewRoleIds());
        assertEquals("5", assigned.getCreator());
        AjReportDO allScope = selectMeta(allId);
        assertEquals(AjReportViewScopeEnum.ALL.getScope(), allScope.getViewScope());
        assertTrue(CollUtil.isEmpty(allScope.getViewUserIds()));
    }

    @Test
    public void testCreate_invalidViewUser_rejectedNoRowInserted() {
        // mock 方法：名单里的用户无效
        doThrow(new IllegalStateException("用户无效")).when(adminUserApi).validateUserList(any());
        AjReportSaveReqVO reqVO = newSaveReq("bad_user", EXCEL);
        reqVO.setViewScope(AjReportViewScopeEnum.ASSIGN.getScope());
        reqVO.setViewUserIds(Arrays.asList(3L, 9L));

        // 调用，并断言异常：创建失败，没有插入行
        assertThrows(IllegalStateException.class, () -> reportService.createReport(reqVO, ALL_TYPES));
        // 断言
        assertNull(reportMapper.selectMetaByCode("bad_user"));
    }

    @Test
    public void testCreate_invalidViewRole_rejectedNoRowInserted() {
        // mock 方法：名单里的角色无效
        doThrow(new IllegalStateException("角色无效")).when(roleApi).validRoleList(any());
        AjReportSaveReqVO reqVO = newSaveReq("bad_role", EXCEL);
        reqVO.setViewScope(AjReportViewScopeEnum.ASSIGN.getScope());
        reqVO.setViewRoleIds(Collections.singletonList(8L));

        // 调用，并断言异常：创建失败，没有插入行
        assertThrows(IllegalStateException.class, () -> reportService.createReport(reqVO, ALL_TYPES));
        // 断言
        assertNull(reportMapper.selectMetaByCode("bad_role"));
    }

    @Test
    public void testCreate_listsWithoutViewScope_paramRequired() {
        // 只传名单不传 viewScope：既不默认为全部，也不默认为指定
        AjReportSaveReqVO reqVO = newSaveReq("no_scope", EXCEL);
        reqVO.setViewUserIds(Collections.singletonList(3L));

        assertServiceException(() -> reportService.createReport(reqVO, ALL_TYPES), AJ_PARAM_REQUIRED, "可见范围");
        assertNull(reportMapper.selectMetaByCode("no_scope"));
        verifyNoInteractions(adminUserApi);
    }

    @Test
    public void testUpdate_listsWithoutViewScope_paramRequired_notWritten() {
        // mock 数据：指定范围的报表，创建人 100 登录；只传名单、不传 viewScope，不沿用库里的值
        AjReportDO report = insertAssignReport("r1", EXCEL, "100", Arrays.asList(2L, 7L), Collections.<Long>emptyList());
        loginAs(100L);
        AjReportSaveReqVO reqVO = newUpdateReq(report, "想改的名称");
        reqVO.setViewRoleIds(Collections.singletonList(3L));

        // 调用，并断言异常：基本信息、可见范围都没有写入
        assertServiceException(() -> reportService.updateReport(reqVO, ALL_TYPES), AJ_PARAM_REQUIRED, "可见范围");
        // 断言
        AjReportDO after = selectMeta(report.getId());
        assertEquals("名称-r1", after.getName());
        assertEquals(0, after.getVersion());
        assertEquals(AjReportViewScopeEnum.ASSIGN.getScope(), after.getViewScope());
        assertEquals(Arrays.asList(2L, 7L), after.getViewUserIds());
        assertTrue(CollUtil.isEmpty(after.getViewRoleIds()));
    }

    @Test
    public void testUpdate_allThreeFieldsAbsent_scopeKept() {
        // mock 数据：指定范围的报表，创建人 100 登录；三个字段都不传表示不修改
        AjReportDO report = insertAssignReport("r1", EXCEL, "100", Arrays.asList(2L, 7L), Collections.singletonList(3L));
        loginAs(100L);

        // 调用
        reportService.updateReport(newUpdateReq(report, "只改名称"), ALL_TYPES);
        // 断言
        AjReportDO after = selectMeta(report.getId());
        assertEquals("只改名称", after.getName());
        assertEquals(AjReportViewScopeEnum.ASSIGN.getScope(), after.getViewScope());
        assertEquals(Arrays.asList(2L, 7L), after.getViewUserIds());
        assertEquals(Collections.singletonList(3L), after.getViewRoleIds());
    }

    @Test
    public void testUpdate_explicitEmptyList_cleared() {
        // mock 数据：指定范围的报表，创建人 100 登录；名单用户 2、7，角色 3
        AjReportDO report = insertAssignReport("r1", EXCEL, "100", Arrays.asList(2L, 7L), Collections.singletonList(3L));
        loginAs(100L);
        // 准备参数：仍是指定，用户名单只留 2，角色名单显式传空
        AjReportSaveReqVO reqVO = newUpdateReq(report, "新名称");
        reqVO.setViewScope(AjReportViewScopeEnum.ASSIGN.getScope());
        reqVO.setViewUserIds(Collections.singletonList(2L));
        reqVO.setViewRoleIds(Collections.<Long>emptyList());

        // 调用
        reportService.updateReport(reqVO, ALL_TYPES);
        // 断言：显式的空名单落库为空，清掉旧的角色
        AjReportDO after = selectMeta(report.getId());
        assertEquals(Collections.singletonList(2L), after.getViewUserIds());
        assertTrue(CollUtil.isEmpty(after.getViewRoleIds()));
        assertEquals(1, after.getVersion());
    }

    // validateReportViewable：设计权限与关闭状态

    private AjReportDO viewableReport(String type, CommonStatusEnum status) {
        AjReportDO report = new AjReportDO().setCode("r").setName("n").setType(type).setViewScope(AjReportViewScopeEnum.ALL.getScope());
        report.setStatus(status.getStatus());
        return report;
    }

    @Test
    public void testViewable_designPermissionAndStatus() {
        // 大屏看 report:aj:dashboard:design，其它（Excel、Word、PDF）看 report:aj:document:design
        for (String type : new String[]{SCREEN, EXCEL, WORD, PDF}) {
            String design = SCREEN.equals(type) ? AJ_DASHBOARD_DESIGN : AJ_DOCUMENT_DESIGN;

            // 有设计权限、开启：可看，返回 true
            when(securityFrameworkService.hasPermission(design)).thenReturn(true);
            assertTrue(reportService.validateReportViewable(viewableReport(type, CommonStatusEnum.ENABLE)), type);
            // 有设计权限、已关闭：仍可看（能设计的人看得到关闭的报表），返回 true
            assertTrue(reportService.validateReportViewable(viewableReport(type, CommonStatusEnum.DISABLE)), type);

            // 没有设计权限、开启：可看，返回 false
            when(securityFrameworkService.hasPermission(design)).thenReturn(false);
            assertFalse(reportService.validateReportViewable(viewableReport(type, CommonStatusEnum.ENABLE)), type);
            // 没有设计权限、已关闭：按不存在处理
            AjReportDO closed = viewableReport(type, CommonStatusEnum.DISABLE);
            assertServiceException(() -> reportService.validateReportViewable(closed), AJ_REPORT_NOT_EXISTS);
        }
    }

    @Test
    public void testViewable_designPermissionIsPerDomain() {
        // 只有文档的设计权限：不能当大屏的设计权限（关闭的大屏仍然看不到）
        when(securityFrameworkService.hasPermission(AJ_DOCUMENT_DESIGN)).thenReturn(true);
        when(securityFrameworkService.hasPermission(AJ_DASHBOARD_DESIGN)).thenReturn(false);
        assertFalse(reportService.validateReportViewable(viewableReport(SCREEN, CommonStatusEnum.ENABLE)));
        assertServiceException(() -> reportService.validateReportViewable(viewableReport(SCREEN, CommonStatusEnum.DISABLE)),
                AJ_REPORT_NOT_EXISTS);
        assertTrue(reportService.validateReportViewable(viewableReport(EXCEL, CommonStatusEnum.DISABLE)));

        // 只有大屏的设计权限：不能当文档的设计权限
        when(securityFrameworkService.hasPermission(AJ_DOCUMENT_DESIGN)).thenReturn(false);
        when(securityFrameworkService.hasPermission(AJ_DASHBOARD_DESIGN)).thenReturn(true);
        assertFalse(reportService.validateReportViewable(viewableReport(EXCEL, CommonStatusEnum.ENABLE)));
        assertServiceException(() -> reportService.validateReportViewable(viewableReport(WORD, CommonStatusEnum.DISABLE)),
                AJ_REPORT_NOT_EXISTS);
        assertTrue(reportService.validateReportViewable(viewableReport(SCREEN, CommonStatusEnum.DISABLE)));
    }

    @Test
    public void testViewable_stillChecksReadable() {
        // mock 数据：只指定用户 100 可见的大屏；用户 2 登录
        loginAs(2L);
        AjReportDO enabled = assignReport(SCREEN, "100", Collections.singletonList(100L), null);
        AjReportDO disabled = assignReport(SCREEN, "100", Collections.singletonList(100L), null);
        disabled.setStatus(CommonStatusEnum.DISABLE.getStatus());

        // 有设计权限也要在可见范围内
        when(securityFrameworkService.hasPermission(AJ_DASHBOARD_DESIGN)).thenReturn(true);

        // 调用，并断言异常
        assertServiceException(() -> reportService.validateReportViewable(enabled), AJ_REPORT_NO_ACCESS);
        assertServiceException(() -> reportService.validateReportViewable(disabled), AJ_REPORT_NO_ACCESS);
        // 没有设计权限：开启的不在范围内 -> 无访问权限；关闭的先按不存在处理（不暴露它的范围）
        when(securityFrameworkService.hasPermission(AJ_DASHBOARD_DESIGN)).thenReturn(false);
        assertServiceException(() -> reportService.validateReportViewable(enabled), AJ_REPORT_NO_ACCESS);
        assertServiceException(() -> reportService.validateReportViewable(disabled), AJ_REPORT_NOT_EXISTS);

        // 准备参数：在范围内（名单用户）登录
        loginAs(100L);

        // 调用，并断言：按设计权限返回，没有设计权限时为 false
        assertFalse(reportService.validateReportViewable(enabled));

        // mock 方法：有设计权限
        when(securityFrameworkService.hasPermission(AJ_DASHBOARD_DESIGN)).thenReturn(true);

        // 调用，并断言：有设计权限时为 true
        assertTrue(reportService.validateReportViewable(disabled));
    }

}
