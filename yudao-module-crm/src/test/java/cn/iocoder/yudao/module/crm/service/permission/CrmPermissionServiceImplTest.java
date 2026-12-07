package cn.iocoder.yudao.module.crm.service.permission;

import cn.hutool.extra.spring.SpringUtil;
import cn.iocoder.yudao.framework.common.biz.system.permission.PermissionCommonApi;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.crm.controller.admin.permission.vo.CrmPermissionSaveReqVO;
import cn.iocoder.yudao.module.crm.controller.admin.permission.vo.CrmPermissionUpdateReqVO;
import cn.iocoder.yudao.module.crm.dal.dataobject.contact.CrmContactDO;
import cn.iocoder.yudao.module.crm.service.business.CrmBusinessService;
import cn.iocoder.yudao.module.crm.service.contact.CrmContactService;
import cn.iocoder.yudao.module.crm.service.contract.CrmContractService;
import cn.iocoder.yudao.module.crm.service.permission.bo.CrmPermissionCreateReqBO;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import cn.iocoder.yudao.module.crm.dal.dataobject.permission.CrmPermissionDO;
import cn.iocoder.yudao.module.crm.dal.mysql.permission.CrmPermissionMapper;
import cn.iocoder.yudao.module.crm.enums.common.CrmBizTypeEnum;
import cn.iocoder.yudao.module.crm.enums.permission.CrmPermissionLevelEnum;
import cn.iocoder.yudao.module.crm.service.permission.bo.CrmPermissionTransferReqBO;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.enums.permission.RoleCodeEnum;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.crm.enums.ErrorCodeConstants.*;
import static cn.iocoder.yudao.module.system.enums.ErrorCodeConstants.USER_NOT_EXISTS;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.*;

/**
 * {@link CrmPermissionServiceImpl} 的单元测试类
 *
 * 重点覆盖 {@link CrmPermissionServiceImpl#transferPermission(CrmPermissionTransferReqBO)}：区分操作人的权限、数据实际的负责人
 *
 * @author 芋道源码
 */
public class CrmPermissionServiceImplTest extends BaseMockitoUnitTest {

    private static final Integer BIZ_TYPE = CrmBizTypeEnum.CRM_CUSTOMER.getType();
    private static final String BIZ_TYPE_NAME = CrmBizTypeEnum.CRM_CUSTOMER.getName();
    private static final Long BIZ_ID = 10L;

    private static final Long LOGIN_USER_ID = 100L;
    private static final Long OWNER_USER_ID = 200L;
    private static final Long NEW_OWNER_USER_ID = 300L;

    private static final Long OWNER_PERMISSION_ID = 1L;
    private static final Long LOGIN_USER_PERMISSION_ID = 2L;
    private static final Long NEW_OWNER_PERMISSION_ID = 3L;

    @InjectMocks
    private CrmPermissionServiceImpl permissionService;

    @Mock
    private CrmPermissionMapper permissionMapper;
    @Mock
    private CrmContactService contactService;
    @Mock
    private CrmBusinessService businessService;
    @Mock
    private CrmContractService contractService;
    @Mock
    private AdminUserApi adminUserApi;
    @Mock
    private PermissionCommonApi permissionCommonApi;

    private MockedStatic<SpringUtil> springUtilMockedStatic;

    @BeforeEach
    public void setUp() {
        // mock CrmPermissionUtils#isCrmAdmin() 使用的 PermissionCommonApi，在 mockCrmAdmin 方法中按需 mock 返回值
        springUtilMockedStatic = mockStatic(SpringUtil.class);
        // mock 登录用户
        SecurityFrameworkUtils.setLoginUser(new LoginUser().setId(LOGIN_USER_ID), new MockHttpServletRequest());
    }

    @AfterEach
    public void tearDown() {
        springUtilMockedStatic.close();
        SecurityContextHolder.clearContext();
    }

    // ========== 负责人转移 ==========

    @Test
    public void testTransferPermission_ownerRemoveOldOwner() {
        // mock 方法：当前用户是负责人，新负责人不在团队中
        mockPermissions(buildPermission(LOGIN_USER_PERMISSION_ID, LOGIN_USER_ID, CrmPermissionLevelEnum.OWNER));

        // 调用：老负责人移除
        permissionService.transferPermission(buildTransferReqBO(NEW_OWNER_USER_ID, null));
        // 断言：新增新负责人；删除老负责人（当前用户）
        verify(adminUserApi).validateUserList(Collections.singletonList(NEW_OWNER_USER_ID));
        verify(permissionMapper).selectListByBizTypeAndBizId(BIZ_TYPE, BIZ_ID);
        verifyNewOwnerInserted();
        verify(permissionMapper).deleteById(LOGIN_USER_PERMISSION_ID);
        verifyNoMoreInteractions(permissionMapper);
    }

    @Test
    public void testTransferPermission_ownerKeepOldOwnerAndPromoteTeamMember() {
        // mock 方法：当前用户是负责人，新负责人已有 READ 团队权限
        mockPermissions(buildPermission(LOGIN_USER_PERMISSION_ID, LOGIN_USER_ID, CrmPermissionLevelEnum.OWNER),
                buildPermission(NEW_OWNER_PERMISSION_ID, NEW_OWNER_USER_ID, CrmPermissionLevelEnum.READ));

        // 调用：老负责人保留为 WRITE
        permissionService.transferPermission(buildTransferReqBO(NEW_OWNER_USER_ID, CrmPermissionLevelEnum.WRITE.getLevel()));
        // 断言：新负责人的团队权限提升为负责人，不重复新增；老负责人（当前用户）改为 WRITE
        verify(permissionMapper).selectListByBizTypeAndBizId(BIZ_TYPE, BIZ_ID);
        verifyLevelUpdated(NEW_OWNER_PERMISSION_ID, CrmPermissionLevelEnum.OWNER);
        verifyLevelUpdated(LOGIN_USER_PERMISSION_ID, CrmPermissionLevelEnum.WRITE);
        verifyNoMoreInteractions(permissionMapper);
    }

    @Test
    public void testTransferPermission_ownerToSelf() {
        // mock 方法：当前用户是负责人
        mockPermissions(buildPermission(LOGIN_USER_PERMISSION_ID, LOGIN_USER_ID, CrmPermissionLevelEnum.OWNER));

        // 调用，并断言异常：转移给自己
        assertServiceException(() -> permissionService.transferPermission(buildTransferReqBO(LOGIN_USER_ID, null)),
                CRM_PERMISSION_MODEL_TRANSFER_FAIL_OWNER_USER_EXISTS, BIZ_TYPE_NAME);
        assertNoPermissionWrite();
        verifyNoInteractions(adminUserApi);
    }

    // ========== 非负责人、非 CRM 管理员 ==========

    @Test
    public void testTransferPermission_teamMemberDenied() {
        // mock 方法：当前用户只有 WRITE 团队权限，不是 CRM 管理员
        mockPermissions(buildPermission(OWNER_PERMISSION_ID, OWNER_USER_ID, CrmPermissionLevelEnum.OWNER),
                buildPermission(LOGIN_USER_PERMISSION_ID, LOGIN_USER_ID, CrmPermissionLevelEnum.WRITE));
        mockCrmAdmin(false);

        // 调用，并断言异常
        assertServiceException(() -> permissionService.transferPermission(buildTransferReqBO(NEW_OWNER_USER_ID, null)),
                CRM_PERMISSION_DENIED, BIZ_TYPE_NAME);
        assertNoPermissionWrite();
        verifyNoInteractions(adminUserApi);
    }

    @Test
    public void testTransferPermission_noPermissionDenied() {
        // mock 方法：当前用户没有任何权限，不是 CRM 管理员
        mockPermissions(buildPermission(OWNER_PERMISSION_ID, OWNER_USER_ID, CrmPermissionLevelEnum.OWNER));
        mockCrmAdmin(false);

        // 调用，并断言异常
        assertServiceException(() -> permissionService.transferPermission(buildTransferReqBO(NEW_OWNER_USER_ID, null)),
                CRM_PERMISSION_DENIED, BIZ_TYPE_NAME);
        assertNoPermissionWrite();
        verifyNoInteractions(adminUserApi);
    }

    // ========== CRM 管理员转移 ==========

    @Test
    public void testTransferPermission_crmAdminWithoutPermission() {
        // mock 方法：CRM 管理员没有权限，数据的负责人是其他人（修复前：先新增新负责人，再因 NPE 失败）
        mockPermissions(buildPermission(OWNER_PERMISSION_ID, OWNER_USER_ID, CrmPermissionLevelEnum.OWNER));
        mockCrmAdmin(true);

        // 调用：老负责人移除
        permissionService.transferPermission(buildTransferReqBO(NEW_OWNER_USER_ID, null));
        // 断言：新增新负责人；删除实际的老负责人
        verify(adminUserApi).validateUserList(Collections.singletonList(NEW_OWNER_USER_ID));
        verify(permissionMapper).selectListByBizTypeAndBizId(BIZ_TYPE, BIZ_ID);
        verifyNewOwnerInserted();
        verify(permissionMapper).deleteById(OWNER_PERMISSION_ID);
        verifyNoMoreInteractions(permissionMapper);
    }

    @Test
    public void testTransferPermission_crmAdminWithTeamPermission() {
        // mock 方法：CRM 管理员有 WRITE 团队权限，数据的负责人是其他人
        mockPermissions(buildPermission(OWNER_PERMISSION_ID, OWNER_USER_ID, CrmPermissionLevelEnum.OWNER),
                buildPermission(LOGIN_USER_PERMISSION_ID, LOGIN_USER_ID, CrmPermissionLevelEnum.WRITE));
        mockCrmAdmin(true);

        // 调用：老负责人保留为 READ
        permissionService.transferPermission(buildTransferReqBO(NEW_OWNER_USER_ID, CrmPermissionLevelEnum.READ.getLevel()));
        // 断言：新增新负责人；实际的老负责人改为 READ；管理员自己的团队权限不变
        verify(permissionMapper).selectListByBizTypeAndBizId(BIZ_TYPE, BIZ_ID);
        verifyNewOwnerInserted();
        verifyLevelUpdated(OWNER_PERMISSION_ID, CrmPermissionLevelEnum.READ);
        verifyNoMoreInteractions(permissionMapper);
    }

    @Test
    public void testTransferPermission_crmAdminToSelf() {
        // mock 方法：CRM 管理员有 READ 团队权限，数据的负责人是其他人
        mockPermissions(buildPermission(OWNER_PERMISSION_ID, OWNER_USER_ID, CrmPermissionLevelEnum.OWNER),
                buildPermission(LOGIN_USER_PERMISSION_ID, LOGIN_USER_ID, CrmPermissionLevelEnum.READ));
        mockCrmAdmin(true);

        // 调用：转移给自己，老负责人移除
        permissionService.transferPermission(buildTransferReqBO(LOGIN_USER_ID, null));
        // 断言：管理员的团队权限提升为负责人，不重复新增；删除实际的老负责人
        verify(adminUserApi).validateUserList(Collections.singletonList(LOGIN_USER_ID));
        verify(permissionMapper).selectListByBizTypeAndBizId(BIZ_TYPE, BIZ_ID);
        verifyLevelUpdated(LOGIN_USER_PERMISSION_ID, CrmPermissionLevelEnum.OWNER);
        verify(permissionMapper).deleteById(OWNER_PERMISSION_ID);
        verifyNoMoreInteractions(permissionMapper);
    }

    @Test
    public void testTransferPermission_crmAdminNewOwnerIsOwner() {
        // mock 方法：CRM 管理员没有权限，新负责人已经是负责人
        mockPermissions(buildPermission(OWNER_PERMISSION_ID, OWNER_USER_ID, CrmPermissionLevelEnum.OWNER));
        mockCrmAdmin(true);

        // 调用，并断言异常
        assertServiceException(() -> permissionService.transferPermission(buildTransferReqBO(OWNER_USER_ID, null)),
                CRM_PERMISSION_MODEL_TRANSFER_FAIL_OWNER_USER_EXISTS, BIZ_TYPE_NAME);
        assertNoPermissionWrite();
        verifyNoInteractions(adminUserApi);
    }

    @Test
    public void testTransferPermission_crmAdminOwnerNotExists() {
        // mock 方法：CRM 管理员有 WRITE 团队权限，但数据缺少负责人
        mockPermissions(buildPermission(LOGIN_USER_PERMISSION_ID, LOGIN_USER_ID, CrmPermissionLevelEnum.WRITE),
                buildPermission(NEW_OWNER_PERMISSION_ID, NEW_OWNER_USER_ID, CrmPermissionLevelEnum.READ));
        mockCrmAdmin(true);

        // 调用，并断言异常：在修改任何权限前失败
        assertServiceException(() -> permissionService.transferPermission(buildTransferReqBO(NEW_OWNER_USER_ID, null)),
                CRM_PERMISSION_NOT_EXISTS);
        assertNoPermissionWrite();
        verifyNoInteractions(adminUserApi);
    }

    @Test
    public void testTransferPermission_newOwnerNotExists() {
        // mock 方法：CRM 管理员没有权限，数据的负责人是其他人
        mockPermissions(buildPermission(OWNER_PERMISSION_ID, OWNER_USER_ID, CrmPermissionLevelEnum.OWNER));
        mockCrmAdmin(true);
        // mock 方法：新负责人不存在
        doThrow(exception(USER_NOT_EXISTS)).when(adminUserApi)
                .validateUserList(Collections.singletonList(NEW_OWNER_USER_ID));

        // 调用，并断言异常：在修改任何权限前失败
        assertServiceException(() -> permissionService.transferPermission(buildTransferReqBO(NEW_OWNER_USER_ID, null)),
                USER_NOT_EXISTS);
        assertNoPermissionWrite();
    }

    // ========== 老负责人的权限级别 ==========

    @Test
    public void testTransferPermission_ownerKeepOldOwnerRead() {
        // mock 方法：当前用户是负责人，新负责人不在团队中
        mockPermissions(buildPermission(LOGIN_USER_PERMISSION_ID, LOGIN_USER_ID, CrmPermissionLevelEnum.OWNER));

        // 调用：老负责人保留为 READ
        permissionService.transferPermission(buildTransferReqBO(NEW_OWNER_USER_ID, CrmPermissionLevelEnum.READ.getLevel()));
        // 断言：新增新负责人；老负责人（当前用户）改为 READ
        verify(permissionMapper).selectListByBizTypeAndBizId(BIZ_TYPE, BIZ_ID);
        verifyNewOwnerInserted();
        verifyLevelUpdated(LOGIN_USER_PERMISSION_ID, CrmPermissionLevelEnum.READ);
        verifyNoMoreInteractions(permissionMapper);
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 0, -1, 4, Integer.MAX_VALUE, Integer.MIN_VALUE}) // 1 是 OWNER，其它是不存在的级别
    public void testTransferPermission_ownerInvalidOldOwnerPermissionLevel(int oldOwnerPermissionLevel) {
        // mock 方法：当前用户是负责人
        mockPermissions(buildPermission(LOGIN_USER_PERMISSION_ID, LOGIN_USER_ID, CrmPermissionLevelEnum.OWNER));

        // 调用，并断言异常：在修改任何权限前失败
        assertServiceException(() -> permissionService.transferPermission(buildTransferReqBO(NEW_OWNER_USER_ID, oldOwnerPermissionLevel)),
                CRM_PERMISSION_MODEL_TRANSFER_FAIL_OLD_OWNER_PERMISSION_LEVEL_ERROR, BIZ_TYPE_NAME);
        assertNoPermissionWrite();
        verifyNoInteractions(adminUserApi);
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 0, -1, 4, Integer.MAX_VALUE, Integer.MIN_VALUE}) // 1 是 OWNER，其它是不存在的级别
    public void testTransferPermission_crmAdminInvalidOldOwnerPermissionLevel(int oldOwnerPermissionLevel) {
        // mock 方法：CRM 管理员没有权限，数据的负责人是其他人（修复前：老负责人被更新回 OWNER，留下两个负责人）
        mockPermissions(buildPermission(OWNER_PERMISSION_ID, OWNER_USER_ID, CrmPermissionLevelEnum.OWNER));
        mockCrmAdmin(true);

        // 调用，并断言异常：在修改任何权限前失败
        assertServiceException(() -> permissionService.transferPermission(buildTransferReqBO(NEW_OWNER_USER_ID, oldOwnerPermissionLevel)),
                CRM_PERMISSION_MODEL_TRANSFER_FAIL_OLD_OWNER_PERMISSION_LEVEL_ERROR, BIZ_TYPE_NAME);
        assertNoPermissionWrite();
        verifyNoInteractions(adminUserApi);
    }

    @Test
    public void testTransferPermission_teamMemberDeniedBeforeOldOwnerPermissionLevel() {
        // mock 方法：当前用户只有 WRITE 团队权限，不是 CRM 管理员
        mockPermissions(buildPermission(OWNER_PERMISSION_ID, OWNER_USER_ID, CrmPermissionLevelEnum.OWNER),
                buildPermission(LOGIN_USER_PERMISSION_ID, LOGIN_USER_ID, CrmPermissionLevelEnum.WRITE));
        mockCrmAdmin(false);

        // 调用，并断言异常：先校验数据权限，再校验老负责人的权限级别
        assertServiceException(() -> permissionService.transferPermission(buildTransferReqBO(NEW_OWNER_USER_ID,
                        CrmPermissionLevelEnum.OWNER.getLevel())),
                CRM_PERMISSION_DENIED, BIZ_TYPE_NAME);
        assertNoPermissionWrite();
        verifyNoInteractions(adminUserApi);
    }

    @Test
    public void testTransferPermission_crmAdminOldOwnerPermissionLevelBeforeOwnerNotExists() {
        // mock 方法：CRM 管理员有 WRITE 团队权限，但数据缺少负责人
        mockPermissions(buildPermission(LOGIN_USER_PERMISSION_ID, LOGIN_USER_ID, CrmPermissionLevelEnum.WRITE));
        mockCrmAdmin(true);

        // 调用，并断言异常：先校验老负责人的权限级别（请求参数），再校验数据的负责人
        assertServiceException(() -> permissionService.transferPermission(buildTransferReqBO(NEW_OWNER_USER_ID,
                        CrmPermissionLevelEnum.OWNER.getLevel())),
                CRM_PERMISSION_MODEL_TRANSFER_FAIL_OLD_OWNER_PERMISSION_LEVEL_ERROR, BIZ_TYPE_NAME);
        assertNoPermissionWrite();
        verifyNoInteractions(adminUserApi);
    }

    // ========== 创建数据权限 ==========

    @Test
    public void testCreatePermission_withToBizTypes() {
        // 准备参数：给客户添加只读成员，并同时添加至联系人
        CrmPermissionSaveReqVO reqVO = new CrmPermissionSaveReqVO().setUserId(NEW_OWNER_USER_ID)
                .setBizType(BIZ_TYPE).setBizId(BIZ_ID).setLevel(CrmPermissionLevelEnum.READ.getLevel())
                .setToBizTypes(Collections.singletonList(CrmBizTypeEnum.CRM_CONTACT.getType()));
        // mock 方法（当前用户负责的联系人；被添加人在该联系人上还没有权限）
        when(contactService.getContactListByCustomerIdAndOwnerUserId(BIZ_ID, LOGIN_USER_ID))
                .thenReturn(Collections.singletonList(new CrmContactDO().setId(20L).setName("联系人甲")));
        when(permissionMapper.selectListByBizTypeAndBizId(CrmBizTypeEnum.CRM_CONTACT.getType(), 20L))
                .thenReturn(Collections.emptyList());

        // 调用
        permissionService.createPermission(reqVO, LOGIN_USER_ID);
        // 断言：新增客户的数据权限
        verify(permissionMapper).insert(argThat((CrmPermissionDO permission) ->
                Objects.equals(permission.getBizType(), BIZ_TYPE)
                        && Objects.equals(permission.getBizId(), BIZ_ID)
                        && Objects.equals(permission.getUserId(), NEW_OWNER_USER_ID)
                        && CrmPermissionLevelEnum.isRead(permission.getLevel())));
        // 断言：批量新增联系人的数据权限；没有勾选的商机、合同不处理
        verify(permissionMapper).insertBatch(argThat((Collection<CrmPermissionDO> permissions) -> {
            if (permissions.size() != 1) {
                return false;
            }
            CrmPermissionDO permission = permissions.iterator().next();
            return Objects.equals(permission.getBizType(), CrmBizTypeEnum.CRM_CONTACT.getType())
                    && Objects.equals(permission.getBizId(), 20L)
                    && Objects.equals(permission.getUserId(), NEW_OWNER_USER_ID)
                    && CrmPermissionLevelEnum.isRead(permission.getLevel());
        }));
        verifyNoInteractions(businessService, contractService);
    }

    @Test
    public void testCreatePermission_toBizTypeExists() {
        // 准备参数：给客户添加只读成员，并同时添加至联系人
        CrmPermissionSaveReqVO reqVO = new CrmPermissionSaveReqVO().setUserId(NEW_OWNER_USER_ID)
                .setBizType(BIZ_TYPE).setBizId(BIZ_ID).setLevel(CrmPermissionLevelEnum.READ.getLevel())
                .setToBizTypes(Collections.singletonList(CrmBizTypeEnum.CRM_CONTACT.getType()));
        // mock 方法（被添加人在该联系人上已有读写权限）
        when(contactService.getContactListByCustomerIdAndOwnerUserId(BIZ_ID, LOGIN_USER_ID))
                .thenReturn(Collections.singletonList(new CrmContactDO().setId(20L).setName("联系人甲")));
        when(permissionMapper.selectListByBizTypeAndBizId(CrmBizTypeEnum.CRM_CONTACT.getType(), 20L))
                .thenReturn(Collections.singletonList(new CrmPermissionDO().setId(9L)
                        .setBizType(CrmBizTypeEnum.CRM_CONTACT.getType()).setBizId(20L)
                        .setUserId(NEW_OWNER_USER_ID).setLevel(CrmPermissionLevelEnum.WRITE.getLevel())));
        when(adminUserApi.getUser(NEW_OWNER_USER_ID)).thenReturn(new AdminUserRespDTO().setNickname("芋道"));

        // 调用，并断言异常
        assertServiceException(() -> permissionService.createPermission(reqVO, LOGIN_USER_ID),
                CRM_PERMISSION_CREATE_FAIL_EXISTS, "芋道", CrmBizTypeEnum.CRM_CONTACT.getName(), "联系人甲",
                CrmPermissionLevelEnum.WRITE.getName());
        // 断言：未批量新增联系人的数据权限
        verify(permissionMapper, never()).insertBatch(anyCollection());
    }

    @Test
    public void testCreatePermissionList_exists() {
        // 准备参数
        CrmPermissionCreateReqBO createReqBO = new CrmPermissionCreateReqBO().setUserId(NEW_OWNER_USER_ID)
                .setBizType(BIZ_TYPE).setBizId(BIZ_ID).setLevel(CrmPermissionLevelEnum.OWNER.getLevel());
        // mock 方法（该用户在该数据上已有权限）
        when(permissionMapper.selectCountByBizTypesAndBizIdsAndUserIds(Collections.singleton(BIZ_TYPE),
                Collections.singleton(BIZ_ID), Collections.singleton(NEW_OWNER_USER_ID))).thenReturn(1L);

        // 调用，并断言异常
        assertServiceException(() -> permissionService.createPermissionList(Collections.singletonList(createReqBO)),
                CRM_PERMISSION_CREATE_FAIL);
        // 断言：未校验用户，未新增
        verifyNoInteractions(adminUserApi);
        verify(permissionMapper, never()).insertBatch(anyCollection());
    }

    // ========== 更新数据权限 ==========

    @Test
    public void testUpdatePermission_success() {
        // 准备参数
        CrmPermissionUpdateReqVO reqVO = new CrmPermissionUpdateReqVO().setIds(Arrays.asList(1L, 2L))
                .setBizType(BIZ_TYPE).setBizId(BIZ_ID).setLevel(CrmPermissionLevelEnum.WRITE.getLevel());
        // mock 方法（数据权限都存在）
        when(permissionMapper.selectByIds(reqVO.getIds())).thenReturn(Arrays.asList(
                buildPermission(1L, OWNER_USER_ID, CrmPermissionLevelEnum.READ),
                buildPermission(2L, NEW_OWNER_USER_ID, CrmPermissionLevelEnum.READ)));

        // 调用
        permissionService.updatePermission(reqVO);
        // 断言：只更新权限级别
        verify(permissionMapper).updateBatch(argThat((Collection<CrmPermissionDO> permissions) ->
                permissions.size() == 2 && permissions.stream().allMatch(permission ->
                        reqVO.getIds().contains(permission.getId())
                                && CrmPermissionLevelEnum.isWrite(permission.getLevel())
                                && permission.getUserId() == null)));
    }

    @Test
    public void testUpdatePermission_notExists() {
        // 准备参数
        CrmPermissionUpdateReqVO reqVO = new CrmPermissionUpdateReqVO().setIds(Arrays.asList(1L, 2L))
                .setBizType(BIZ_TYPE).setBizId(BIZ_ID).setLevel(CrmPermissionLevelEnum.WRITE.getLevel());
        // mock 方法（只存在一条）
        when(permissionMapper.selectByIds(reqVO.getIds())).thenReturn(Collections.singletonList(
                buildPermission(1L, OWNER_USER_ID, CrmPermissionLevelEnum.READ)));

        // 调用，并断言异常
        assertServiceException(() -> permissionService.updatePermission(reqVO), CRM_PERMISSION_NOT_EXISTS);
        // 断言：未更新
        verify(permissionMapper, never()).updateBatch(anyCollection());
    }

    // ========== 删除数据权限 ==========

    @Test
    public void testDeletePermissionByBiz_notExists() {
        // 调用，并断言异常：一条都没有删除
        assertServiceException(() -> permissionService.deletePermissionByBiz(BIZ_TYPE, BIZ_ID), CRM_PERMISSION_NOT_EXISTS);
        // 断言
        verify(permissionMapper).deleteByBizTypeAndBizId(BIZ_TYPE, BIZ_ID);
    }

    @Test
    public void testDeletePermissionByBizAndLevel_success() {
        // mock 方法（该数据的负责人权限）
        when(permissionMapper.selectListByBizTypeAndBizIdAndLevel(BIZ_TYPE, BIZ_ID, CrmPermissionLevelEnum.OWNER.getLevel()))
                .thenReturn(Collections.singletonList(buildPermission(OWNER_PERMISSION_ID, OWNER_USER_ID, CrmPermissionLevelEnum.OWNER)));

        // 调用
        permissionService.deletePermissionByBizAndLevel(BIZ_TYPE, BIZ_ID, CrmPermissionLevelEnum.OWNER.getLevel());
        // 断言：只删除查到的负责人权限
        verify(permissionMapper).deleteByIds(Collections.singleton(OWNER_PERMISSION_ID));
    }

    @Test
    public void testDeletePermissionByBizAndLevel_notExists() {
        // 调用，并断言异常
        assertServiceException(() -> permissionService.deletePermissionByBizAndLevel(BIZ_TYPE, BIZ_ID,
                CrmPermissionLevelEnum.OWNER.getLevel()), CRM_PERMISSION_NOT_EXISTS);
        // 断言：未删除
        verify(permissionMapper, never()).deleteByIds(anyCollection());
    }

    @Test
    public void testDeletePermissionList_success() {
        // 准备参数
        List<Long> ids = Arrays.asList(NEW_OWNER_PERMISSION_ID, 4L);
        // mock 方法（两条团队成员权限属于同一个数据；操作人是负责人）
        when(permissionMapper.selectByIds(ids)).thenReturn(Arrays.asList(
                buildPermission(NEW_OWNER_PERMISSION_ID, NEW_OWNER_USER_ID, CrmPermissionLevelEnum.READ),
                buildPermission(4L, 400L, CrmPermissionLevelEnum.WRITE)));
        when(permissionMapper.selectByBizTypeAndBizIdAndUserId(BIZ_TYPE, BIZ_ID, LOGIN_USER_ID))
                .thenReturn(buildPermission(LOGIN_USER_PERMISSION_ID, LOGIN_USER_ID, CrmPermissionLevelEnum.OWNER));

        // 调用
        permissionService.deletePermissionList(ids, LOGIN_USER_ID);
        // 断言
        verify(permissionMapper).deleteByIds(ids);
    }

    @Test
    public void testDeletePermissionList_notOwner() {
        // 准备参数
        List<Long> ids = Collections.singletonList(NEW_OWNER_PERMISSION_ID);
        // mock 方法（操作人只有读写权限）
        when(permissionMapper.selectByIds(ids)).thenReturn(Collections.singletonList(
                buildPermission(NEW_OWNER_PERMISSION_ID, NEW_OWNER_USER_ID, CrmPermissionLevelEnum.READ)));
        when(permissionMapper.selectByBizTypeAndBizIdAndUserId(BIZ_TYPE, BIZ_ID, LOGIN_USER_ID))
                .thenReturn(buildPermission(LOGIN_USER_PERMISSION_ID, LOGIN_USER_ID, CrmPermissionLevelEnum.WRITE));

        // 调用，并断言异常
        assertServiceException(() -> permissionService.deletePermissionList(ids, LOGIN_USER_ID),
                CRM_PERMISSION_DELETE_DENIED);
        // 断言：未删除
        verify(permissionMapper, never()).deleteByIds(anyCollection());
    }

    @Test
    public void testDeletePermissionList_differentBizId() {
        // 准备参数
        List<Long> ids = Arrays.asList(NEW_OWNER_PERMISSION_ID, 4L);
        // mock 方法（两条权限属于不同的数据）
        when(permissionMapper.selectByIds(ids)).thenReturn(Arrays.asList(
                buildPermission(NEW_OWNER_PERMISSION_ID, NEW_OWNER_USER_ID, CrmPermissionLevelEnum.READ),
                buildPermission(4L, 400L, CrmPermissionLevelEnum.WRITE).setBizId(BIZ_ID + 1)));

        // 调用，并断言异常
        assertServiceException(() -> permissionService.deletePermissionList(ids, LOGIN_USER_ID),
                CRM_PERMISSION_DELETE_FAIL);
        // 断言：未删除
        verify(permissionMapper, never()).deleteByIds(anyCollection());
    }

    @Test
    public void testDeleteSelfPermission_success() {
        // mock 方法（当前用户的读写权限）
        when(permissionMapper.selectByIdAndUserId(LOGIN_USER_PERMISSION_ID, LOGIN_USER_ID))
                .thenReturn(buildPermission(LOGIN_USER_PERMISSION_ID, LOGIN_USER_ID, CrmPermissionLevelEnum.WRITE));

        // 调用
        permissionService.deleteSelfPermission(LOGIN_USER_PERMISSION_ID, LOGIN_USER_ID);
        // 断言
        verify(permissionMapper).deleteById(LOGIN_USER_PERMISSION_ID);
    }

    @Test
    public void testDeleteSelfPermission_owner() {
        // mock 方法（当前用户是负责人）
        when(permissionMapper.selectByIdAndUserId(LOGIN_USER_PERMISSION_ID, LOGIN_USER_ID))
                .thenReturn(buildPermission(LOGIN_USER_PERMISSION_ID, LOGIN_USER_ID, CrmPermissionLevelEnum.OWNER));

        // 调用，并断言异常：负责人不能退出团队
        assertServiceException(() -> permissionService.deleteSelfPermission(LOGIN_USER_PERMISSION_ID, LOGIN_USER_ID),
                CRM_PERMISSION_DELETE_SELF_PERMISSION_FAIL_EXIST_OWNER);
        // 断言：未删除
        verify(permissionMapper, never()).deleteById(LOGIN_USER_PERMISSION_ID);
    }

    @Test
    public void testDeleteSelfPermission_notSelf() {
        // 调用，并断言异常：不是自己的数据权限，查不到
        assertServiceException(() -> permissionService.deleteSelfPermission(OWNER_PERMISSION_ID, LOGIN_USER_ID),
                CRM_PERMISSION_NOT_EXISTS);
        // 断言：未删除
        verify(permissionMapper, never()).deleteById(OWNER_PERMISSION_ID);
    }

    private void mockCrmAdmin(boolean crmAdmin) {
        springUtilMockedStatic.when(() -> SpringUtil.getBean(PermissionCommonApi.class)).thenReturn(permissionCommonApi);
        when(permissionCommonApi.hasAnyRoles(LOGIN_USER_ID, RoleCodeEnum.CRM_ADMIN.getCode())).thenReturn(crmAdmin);
    }

    private void mockPermissions(CrmPermissionDO... permissions) {
        List<CrmPermissionDO> list = Arrays.asList(permissions);
        when(permissionMapper.selectListByBizTypeAndBizId(BIZ_TYPE, BIZ_ID)).thenReturn(list);
    }

    private void verifyNewOwnerInserted() {
        verify(permissionMapper).insert(argThat((CrmPermissionDO permission) ->
                permission.getId() == null
                        && Objects.equals(permission.getBizType(), BIZ_TYPE)
                        && Objects.equals(permission.getBizId(), BIZ_ID)
                        && Objects.equals(permission.getUserId(), NEW_OWNER_USER_ID)
                        && CrmPermissionLevelEnum.isOwner(permission.getLevel())));
    }

    private void verifyLevelUpdated(Long id, CrmPermissionLevelEnum level) {
        verify(permissionMapper).updateById(argThat((CrmPermissionDO permission) ->
                Objects.equals(permission.getId(), id) && Objects.equals(permission.getLevel(), level.getLevel())));
    }

    private void assertNoPermissionWrite() {
        verify(permissionMapper).selectListByBizTypeAndBizId(BIZ_TYPE, BIZ_ID);
        verifyNoMoreInteractions(permissionMapper);
    }

    private static CrmPermissionTransferReqBO buildTransferReqBO(Long newOwnerUserId, Integer oldOwnerPermissionLevel) {
        return new CrmPermissionTransferReqBO(LOGIN_USER_ID, BIZ_TYPE, BIZ_ID, newOwnerUserId, oldOwnerPermissionLevel);
    }

    private static CrmPermissionDO buildPermission(Long id, Long userId, CrmPermissionLevelEnum level) {
        return new CrmPermissionDO().setId(id).setBizType(BIZ_TYPE).setBizId(BIZ_ID)
                .setUserId(userId).setLevel(level.getLevel());
    }

}
