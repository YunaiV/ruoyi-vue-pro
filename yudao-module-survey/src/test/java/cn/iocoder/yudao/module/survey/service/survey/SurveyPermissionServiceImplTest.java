package cn.iocoder.yudao.module.survey.service.survey;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.validation.ValidationUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.permission.SurveyPermissionCreateListReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.permission.SurveyPermissionUpdateReqVO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyPermissionDO;
import cn.iocoder.yudao.module.survey.dal.mysql.survey.SurveyMapper;
import cn.iocoder.yudao.module.survey.dal.mysql.survey.SurveyPermissionMapper;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyPermissionLevelEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyStatusEnum;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import jakarta.annotation.Resource;
import jakarta.validation.ConstraintViolationException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.randomLongId;
import static cn.iocoder.yudao.module.survey.enums.ErrorCodeConstants.*;
import static cn.iocoder.yudao.module.survey.service.survey.SurveyTestData.*;
import static org.junit.jupiter.api.Assertions.*;
import static cn.iocoder.yudao.module.survey.service.answer.SurveySubmitTestData.runConcurrently;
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
        assertLevel(OWNER_ID, SurveyPermissionLevelEnum.OWNER, true, true, true);
    }

    @Test
    public void testValidatePermission_admin() {
        // mock 方法
        when(permissionApi.hasAnyRoles(eq(ADMIN_ID), any(String[].class))).thenReturn(true);

        // 调用，并断言：管理员等同负责人
        assertLevel(ADMIN_ID, SurveyPermissionLevelEnum.OWNER, true, true, true);
    }

    @Test
    public void testValidatePermission_readLevel() {
        // mock 数据
        createPermission(USER_ID, SurveyPermissionLevelEnum.READ);

        // 调用，并断言：只能查看
        assertLevel(USER_ID, SurveyPermissionLevelEnum.READ, false, false, true);
    }

    @Test
    public void testValidatePermission_writeLevel() {
        // mock 数据
        createPermission(USER_ID, SurveyPermissionLevelEnum.WRITE);

        // 调用，并断言：可编辑、可查看，但不能管理协作者、转交或删除
        assertLevel(USER_ID, SurveyPermissionLevelEnum.WRITE, false, true, true);
    }

    @Test
    public void testValidatePermission_stranger() {
        assertLevel(USER_ID, null, false, false, false);
    }

    @Test
    public void testValidatePermission_recycled() {
        // mock 数据：问卷在回收站中
        surveyMapper.updateById(new SurveyDO().setId(survey.getId()).setStatus(SurveyStatusEnum.RECYCLED.getStatus()));

        // 调用，并断言异常：负责人也不能查看或编辑
        for (SurveyPermissionLevelEnum level : SurveyPermissionLevelEnum.values()) {
            assertServiceException(() -> permissionService.validatePermission(survey.getId(), OWNER_ID, level),
                    SURVEY_NOT_EXISTS);
        }
        assertServiceException(() -> permissionService.createPermissionList(buildCreateReqVO(USER_ID), OWNER_ID),
                SURVEY_NOT_EXISTS);
    }

    @Test
    public void testValidatePermission_otherTenant() {
        TenantContextHolder.setTenantId(OTHER_TENANT_ID);
        assertServiceException(() -> permissionService.validatePermission(survey.getId(), OWNER_ID,
                SurveyPermissionLevelEnum.READ), SURVEY_NOT_EXISTS);
    }

    @Test
    public void testGetPermissionLevelMap() {
        // mock 数据：负责、协作、无关各一份
        createPermission(USER_ID, SurveyPermissionLevelEnum.WRITE);
        SurveyDO owned = buildSurvey().setOwnerId(USER_ID);
        SurveyDO stranger = buildSurvey();
        surveyMapper.insertBatch(Arrays.asList(owned, stranger));
        List<SurveyDO> surveys = Arrays.asList(survey, owned, stranger);

        // 调用
        Map<Long, Integer> levelMap = permissionService.getPermissionLevelMap(surveys, USER_ID);
        // 断言：没有权限的问卷不在其中，且与单个查询一致
        assertEquals(2, levelMap.size());
        assertEquals(SurveyPermissionLevelEnum.WRITE.getLevel(), levelMap.get(survey.getId()));
        assertEquals(SurveyPermissionLevelEnum.OWNER.getLevel(), levelMap.get(owned.getId()));
        surveys.forEach(item -> assertEquals(permissionService.getPermissionLevel(item, USER_ID),
                levelMap.get(item.getId())));

        // mock 方法：管理员
        when(permissionApi.hasAnyRoles(eq(USER_ID), any(String[].class))).thenReturn(true);

        // 调用，并断言：等同全部问卷的负责人
        assertEquals(Collections.singleton(SurveyPermissionLevelEnum.OWNER.getLevel()),
                new HashSet<>(permissionService.getPermissionLevelMap(surveys, USER_ID).values()));
    }

    @Test
    public void testPermissionReqVO_level() {
        // 准备参数
        SurveyPermissionCreateListReqVO createReqVO = buildCreateReqVO(USER_ID);
        SurveyPermissionUpdateReqVO updateReqVO = buildUpdateReqVO(1L);

        // 调用，并断言：只读、读写都可以设置
        for (SurveyPermissionLevelEnum level : Arrays.asList(SurveyPermissionLevelEnum.READ, SurveyPermissionLevelEnum.WRITE)) {
            ValidationUtils.validate(createReqVO.setLevel(level.getLevel()));
            ValidationUtils.validate(updateReqVO.setLevel(level.getLevel()));
        }

        // 调用，并断言异常：不能把协作者设为负责人
        createReqVO.setLevel(SurveyPermissionLevelEnum.OWNER.getLevel());
        updateReqVO.setLevel(SurveyPermissionLevelEnum.OWNER.getLevel());
        assertThrows(ConstraintViolationException.class, () -> ValidationUtils.validate(createReqVO));
        assertThrows(ConstraintViolationException.class, () -> ValidationUtils.validate(updateReqVO));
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
        createPermission(USER_ID, SurveyPermissionLevelEnum.WRITE);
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
    public void testCreatePermissionList_concurrently() throws Exception {
        // 调用：同时添加同一个用户
        List<Throwable> errors = runConcurrently(5, index ->
                permissionService.createPermissionList(buildCreateReqVO(USER_ID), OWNER_ID));
        // 断言：只有一次成功，没有重复的协作者
        assertEquals(4, errors.size(), errors::toString);
        errors.forEach(error -> assertEquals(PERMISSION_EXISTS.getCode(),
                assertInstanceOf(ServiceException.class, error).getCode()));
        assertEquals(1, permissionMapper.selectCount());
    }

    @Test
    public void testCreatePermissionList_surveyDeleted() {
        // mock 数据：问卷已被彻底删除
        surveyMapper.deleteById(survey.getId());

        // 调用，并断言异常
        assertServiceException(() -> permissionService.createPermissionList(buildCreateReqVO(300L), OWNER_ID),
                SURVEY_NOT_EXISTS);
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
        // 断言：逻辑删除，可以重新添加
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
     * 断言用户的权限级别，以及对各级别要求的校验结果，为 false 的都应当拒绝
     */
    private void assertLevel(Long userId, SurveyPermissionLevelEnum level, boolean owner, boolean write, boolean read) {
        assertEquals(level != null ? level.getLevel() : null, permissionService.getPermissionLevel(survey, userId));
        assertAllowed(owner, () -> permissionService.validatePermission(survey.getId(), userId,
                SurveyPermissionLevelEnum.OWNER));
        assertAllowed(write, () -> permissionService.validatePermission(survey.getId(), userId,
                SurveyPermissionLevelEnum.WRITE));
        assertAllowed(read, () -> permissionService.validatePermission(survey.getId(), userId,
                SurveyPermissionLevelEnum.READ));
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
