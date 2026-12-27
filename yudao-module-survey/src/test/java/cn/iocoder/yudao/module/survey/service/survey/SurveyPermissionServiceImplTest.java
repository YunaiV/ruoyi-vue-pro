package cn.iocoder.yudao.module.survey.service.survey;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.permission.SurveyPermissionCreateListReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.permission.SurveyPermissionUpdateReqVO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyPermissionDO;
import cn.iocoder.yudao.module.survey.dal.mysql.survey.SurveyMapper;
import cn.iocoder.yudao.module.survey.dal.mysql.survey.SurveyPermissionMapper;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyPermissionLevelEnum;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import jakarta.annotation.Resource;
import org.apache.ibatis.exceptions.PersistenceException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.randomLongId;
import static cn.iocoder.yudao.module.survey.enums.ErrorCodeConstants.*;
import static cn.iocoder.yudao.module.survey.service.survey.SurveyTestData.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * {@link SurveyPermissionServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import({SurveyPermissionServiceImpl.class, SurveyTestData.TenantConfiguration.class})
public class SurveyPermissionServiceImplTest extends BaseDbUnitTest {

    private static final Long USER_ID = 300L;
    private static final Long ADMIN_ID = 400L;

    @Resource
    private SurveyPermissionServiceImpl permissionService;

    @Resource
    private SurveyMapper surveyMapper;
    @Resource
    private SurveyPermissionMapper permissionMapper;

    @MockitoBean
    private SurveyMessageService messageService;
    @MockitoBean
    private PermissionApi permissionApi;
    @MockitoBean
    private AdminUserApi adminUserApi;

    private SurveyDO survey;

    @BeforeEach
    public void setUp() {
        initContext();
        survey = buildSurvey();
        surveyMapper.insert(survey);
    }

    @AfterEach
    public void tearDown() {
        clearContext();
    }

    @Test
    public void testValidatePermission_owner() {
        assertAccess(OWNER_ID, true, true, true, true);
        assertTrue(permissionService.getAccess(survey, OWNER_ID).getOwner());
    }

    @Test
    public void testValidatePermission_admin() {
        // mock 方法
        when(permissionApi.hasAnyRoles(eq(ADMIN_ID), any(String[].class))).thenReturn(true);

        // 调用，并断言
        assertAccess(ADMIN_ID, true, true, true, true);
        assertFalse(permissionService.getAccess(survey, ADMIN_ID).getOwner());
    }

    @Test
    public void testValidatePermission_adminLevel() {
        // mock 数据
        createPermission(USER_ID, SurveyPermissionLevelEnum.ADMIN);

        // 调用，并断言：可编辑、可看数据，但不能管理协作者、转交或删除
        assertAccess(USER_ID, true, true, true, false);
    }

    @Test
    public void testValidatePermission_readLevel() {
        // mock 数据
        createPermission(USER_ID, SurveyPermissionLevelEnum.READ);

        // 调用，并断言
        assertAccess(USER_ID, false, true, false, false);
    }

    @Test
    public void testValidatePermission_writeLevel() {
        // mock 数据
        createPermission(USER_ID, SurveyPermissionLevelEnum.WRITE);

        // 调用，并断言
        assertAccess(USER_ID, false, false, true, false);
    }

    @Test
    public void testValidatePermission_stranger() {
        assertAccess(USER_ID, false, false, false, false);
        assertServiceException(() -> permissionService.validateVisible(survey.getId(), USER_ID), SURVEY_NO_PERMISSION);
    }

    @Test
    public void testValidatePermission_otherTenant() {
        TenantContextHolder.setTenantId(OTHER_TENANT_ID);
        assertServiceException(() -> permissionService.validateVisible(survey.getId(), OWNER_ID), SURVEY_NOT_EXISTS);
    }

    @Test
    public void testGetAccessMap_sameAsSingle() {
        // mock 数据
        createPermission(USER_ID, SurveyPermissionLevelEnum.WRITE);

        // 调用，并断言
        for (Long userId : Arrays.asList(OWNER_ID, USER_ID, OTHER_USER_ID)) {
            assertEquals(permissionService.getAccess(survey, userId),
                    permissionService.getAccessMap(Collections.singletonList(survey), userId).get(survey.getId()));
        }
    }

    @Test
    public void testCreatePermissionList_success() {
        // 准备参数
        SurveyPermissionCreateListReqVO reqVO = buildCreateReqVO(300L, 301L);

        // 调用
        permissionService.createPermissionList(reqVO, OWNER_ID);
        // 断言
        List<SurveyPermissionDO> permissions = permissionService.getPermissionList(survey.getId(), OWNER_ID);
        assertEquals(reqVO.getUserIds(), convertSet(permissions, SurveyPermissionDO::getUserId));
        assertEquals(Collections.singleton(SurveyPermissionLevelEnum.WRITE.getLevel()),
                convertSet(permissions, SurveyPermissionDO::getLevel));
        verify(messageService).sendCollaboratorAddMessage(eq(reqVO.getUserIds()), eq(OWNER_ID), eq(survey.getTitle()));
    }

    @Test
    public void testCreatePermissionList_invalid() {
        // mock 数据
        createPermission(USER_ID, SurveyPermissionLevelEnum.ADMIN);
        // mock 方法
        when(adminUserApi.getUserMap(anyCollection())).thenReturn(Collections.singletonMap(USER_ID,
                new AdminUserRespDTO().setId(USER_ID).setNickname("张三")));

        // 调用，并断言异常：协作者不能管理协作者
        assertServiceException(() -> permissionService.createPermissionList(buildCreateReqVO(301L), USER_ID),
                SURVEY_NO_PERMISSION);

        // 调用，并断言异常：负责人、已有的协作者
        assertServiceException(() -> permissionService.createPermissionList(buildCreateReqVO(OWNER_ID), OWNER_ID),
                PERMISSION_USER_IS_OWNER);
        assertServiceException(() -> permissionService.createPermissionList(buildCreateReqVO(USER_ID, 301L), OWNER_ID),
                PERMISSION_EXISTS, "张三");
        // 断言：没有写入，也没有通知
        assertEquals(1, permissionMapper.selectCount());
        verifyNoInteractions(messageService);
    }

    @Test
    public void testCreatePermissionList_duplicateKey() {
        // mock 数据：唯一键不含租户，用其它租户的记录模拟查询之后才写入的冲突
        TenantUtils.execute(OTHER_TENANT_ID, () -> {
            createPermission(301L, SurveyPermissionLevelEnum.WRITE);
        });

        // 调用，并断言异常
        assertThrows(PersistenceException.class,
                () -> permissionService.createPermissionList(buildCreateReqVO(300L, 301L, 302L), OWNER_ID));
        // 断言：不冲突的用户也没有写入，且没有通知
        assertEquals(0, permissionMapper.selectCount());
        verifyNoInteractions(messageService);
    }

    @Test
    public void testCreatePermissionList_surveyDeleted() {
        // mock 方法：校验权限之后，问卷被移入回收站
        doAnswer(invocation -> surveyMapper.updateDeletedByIdAndStatus(survey.getId(), survey.getStatus(),
                String.valueOf(OWNER_ID), LocalDateTime.now())).when(adminUserApi).validateUserList(any());

        // 调用，并断言异常
        assertServiceException(() -> permissionService.createPermissionList(buildCreateReqVO(300L), OWNER_ID),
                SURVEY_STATUS_ERROR);
        // 断言：没有留下孤儿记录，且没有通知
        assertEquals(0, permissionMapper.selectCount());
        verifyNoInteractions(messageService);
    }

    @Test
    public void testCreatePermissionList_messageFail() {
        // mock 方法
        doThrow(new IllegalStateException("通知失败")).when(messageService).sendCollaboratorAddMessage(any(), any(), any());

        // 调用，并断言异常
        assertThrows(IllegalStateException.class,
                () -> permissionService.createPermissionList(buildCreateReqVO(300L), OWNER_ID));
        // 断言：协作者一并回滚
        assertEquals(0, permissionMapper.selectCount());
    }

    @Test
    public void testUpdatePermission_success() {
        // mock 数据
        SurveyPermissionDO permission = createPermission(USER_ID, SurveyPermissionLevelEnum.WRITE);

        // 调用
        permissionService.updatePermission(buildUpdateReqVO(permission.getId()), OWNER_ID);
        // 断言
        assertEquals(SurveyPermissionLevelEnum.READ.getLevel(), permissionMapper.selectById(permission.getId()).getLevel());

        // 调用，并断言异常
        assertServiceException(() -> permissionService.updatePermission(buildUpdateReqVO(-1L), OWNER_ID),
                PERMISSION_NOT_EXISTS);
    }

    @Test
    public void testDeletePermission_success() {
        // mock 数据
        SurveyPermissionDO permission = createPermission(USER_ID, SurveyPermissionLevelEnum.WRITE);

        // 调用
        permissionService.deletePermission(permission.getId(), OWNER_ID);
        // 断言：物理删除，可以重新添加
        assertNull(permissionMapper.selectById(permission.getId()));
        permissionService.createPermissionList(buildCreateReqVO(USER_ID), OWNER_ID);
        assertEquals(1, permissionMapper.selectCount());
    }

    @Test
    public void testChangePermission_ownerTransferred() {
        // mock 数据
        SurveyPermissionDO permission = createPermission(USER_ID, SurveyPermissionLevelEnum.WRITE);
        // mock 方法：读取问卷之后、写入之前，问卷被转交
        when(permissionApi.hasAnyRoles(eq(ADMIN_ID), any(String[].class))).thenAnswer(invocation -> {
            surveyMapper.updateById(new SurveyDO().setId(survey.getId()).setOwnerId(randomLongId()));
            return true;
        });

        // 调用，并断言异常
        assertServiceException(() -> permissionService.createPermissionList(buildCreateReqVO(301L), ADMIN_ID),
                SURVEY_STATUS_ERROR);
        assertServiceException(() -> permissionService.updatePermission(buildUpdateReqVO(permission.getId()), ADMIN_ID),
                SURVEY_STATUS_ERROR);
        assertServiceException(() -> permissionService.deletePermission(permission.getId(), ADMIN_ID),
                SURVEY_STATUS_ERROR);
        // 断言：协作者没有变化，且没有通知
        assertEquals(1, permissionMapper.selectCount());
        assertEquals(SurveyPermissionLevelEnum.WRITE.getLevel(), permissionMapper.selectById(permission.getId()).getLevel());
        verifyNoInteractions(messageService);
    }

    /**
     * 断言各项权限，为 false 的都应当拒绝
     */
    private void assertAccess(Long userId, boolean admin, boolean read, boolean write, boolean manage) {
        Map<SurveyPermissionLevelEnum, Boolean> levels = new LinkedHashMap<>();
        levels.put(SurveyPermissionLevelEnum.ADMIN, admin);
        levels.put(SurveyPermissionLevelEnum.READ, read);
        levels.put(SurveyPermissionLevelEnum.WRITE, write);
        levels.forEach((level, allowed) -> assertAllowed(allowed,
                () -> permissionService.validatePermission(survey.getId(), userId, level)));
        assertAllowed(manage, () -> permissionService.validateManage(survey.getId(), userId));
        assertAllowed(read || write, () -> permissionService.validateVisible(survey.getId(), userId));
    }

    private void assertAllowed(boolean allowed, Supplier<SurveyDO> supplier) {
        if (allowed) {
            assertEquals(survey.getId(), supplier.get().getId());
        } else {
            assertServiceException(supplier::get, SURVEY_NO_PERMISSION);
        }
    }

    private SurveyPermissionDO createPermission(Long userId, SurveyPermissionLevelEnum level) {
        SurveyPermissionDO permission = new SurveyPermissionDO().setSurveyId(survey.getId()).setUserId(userId)
                .setLevel(level.getLevel());
        permissionMapper.insert(permission);
        return permission;
    }

    private SurveyPermissionCreateListReqVO buildCreateReqVO(Long... userIds) {
        return new SurveyPermissionCreateListReqVO().setSurveyId(survey.getId())
                .setUserIds(new HashSet<>(Arrays.asList(userIds))).setLevel(SurveyPermissionLevelEnum.WRITE.getLevel());
    }

    private static SurveyPermissionUpdateReqVO buildUpdateReqVO(Long id) {
        return new SurveyPermissionUpdateReqVO().setId(id).setLevel(SurveyPermissionLevelEnum.READ.getLevel());
    }

}
