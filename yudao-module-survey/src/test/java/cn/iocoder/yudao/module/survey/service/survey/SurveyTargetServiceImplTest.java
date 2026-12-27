package cn.iocoder.yudao.module.survey.service.survey;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.collection.SetUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.target.SurveyTargetCreateUserListReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.target.SurveyTargetExternalSaveReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.target.SurveyTargetImportRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.target.SurveyTargetPageReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.target.SurveyTargetRespVO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyTargetDO;
import cn.iocoder.yudao.module.survey.dal.mysql.answer.SurveyAnswerMapper;
import cn.iocoder.yudao.module.survey.dal.mysql.survey.SurveyMapper;
import cn.iocoder.yudao.module.survey.dal.mysql.survey.SurveyTargetMapper;
import cn.iocoder.yudao.module.survey.enums.answer.SurveyAnswerStatusEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyTargetScopeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyTargetSourceEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyTargetTypeEnum;
import cn.iocoder.yudao.module.survey.service.survey.bo.SurveyAccessRespBO;
import cn.iocoder.yudao.module.survey.service.survey.bo.SurveyUnfilledUserRespBO;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import jakarta.annotation.Resource;
import org.apache.fesod.sheet.FesodSheet;
import org.apache.ibatis.annotations.Mapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;

import java.io.ByteArrayOutputStream;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.survey.enums.ErrorCodeConstants.*;
import static cn.iocoder.yudao.module.survey.service.answer.SurveySubmitTestData.*;
import static cn.iocoder.yudao.module.survey.service.survey.SurveyTestData.OWNER_ID;
import static cn.iocoder.yudao.module.survey.service.survey.SurveyTestData.TENANT_ID;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.AdditionalAnswers.delegatesTo;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * {@link SurveyTargetServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import({SurveyTargetServiceImpl.class, SurveyTargetExcelServiceImpl.class,
        SurveyTestData.TenantConfiguration.class})
public class SurveyTargetServiceImplTest extends BaseDbUnitTest {

    @Resource
    private SurveyTargetServiceImpl targetService;
    @Resource
    private SurveyTargetExcelServiceImpl targetExcelService;

    @Resource
    private SurveyTargetMapper targetMapper;
    @Resource
    private SurveyMapper surveyMapper;
    @Resource
    private SurveyAnswerMapper answerMapper;

    @Resource
    private PlatformTransactionManager transactionManager;

    @MockitoBean
    private SurveyPermissionService permissionService;
    @MockitoBean
    private AdminUserApi adminUserApi;
    @MockitoBean
    private DeptApi deptApi;

    private SurveyDO survey;

    @BeforeEach
    public void setUp() {
        TenantContextHolder.setTenantId(TENANT_ID);
        setLoginUser(OWNER_ID);
        survey = buildSurvey(new SurveyDO.Collect());
        surveyMapper.insert(survey);
        when(permissionService.validatePermission(any(), any(), any())).thenReturn(survey);
        when(permissionService.validateVisible(any(), any())).thenReturn(survey);
        when(permissionService.getAccess(any(), any())).thenReturn(new SurveyAccessRespBO().setCanViewData(true));
    }

    @AfterEach
    public void tearDown() {
        // 还原 mockAfterSelect 替换的 Mapper，避免影响共用 Spring 上下文的用例
        ReflectionTestUtils.setField(targetService, "targetMapper", targetMapper);
        TenantContextHolder.clear();
        SecurityContextHolder.clearContext();
    }

    @Test
    public void testCreateUserTargetList_success() {
        // mock 数据：10 已自动登记且提交过，11 已在名单
        SurveyTargetDO autoTarget = createTarget(10L, SurveyTargetSourceEnum.AUTO, 2);
        createTarget(11L, SurveyTargetSourceEnum.ASSIGNED, 0);
        // mock 方法：13 已停用
        when(adminUserApi.getUserList(anyCollection())).thenReturn(Arrays.asList(buildUser(10L, true),
                buildUser(11L, true), buildUser(12L, true), buildUser(13L, false)));

        // 调用
        Integer count = targetService.createUserTargetList(OWNER_ID, new SurveyTargetCreateUserListReqVO()
                .setSurveyId(survey.getId()).setUserIds(SetUtils.asSet(10L, 11L, 12L, 13L)));
        // 断言：新增 12、升级 10，已提交次数保留
        assertEquals(2, count);
        assertEquals(3, targetMapper.selectCount());
        SurveyTargetDO target = targetMapper.selectById(autoTarget.getId());
        assertEquals(SurveyTargetSourceEnum.ASSIGNED.getSource(), target.getSource());
        assertEquals(2, target.getSubmitCount());
    }

    @Test
    public void testCreateUserTargetList_concurrently() throws Exception {
        // 准备参数
        SurveyTargetCreateUserListReqVO reqVO = new SurveyTargetCreateUserListReqVO()
                .setSurveyId(survey.getId()).setUserIds(SetUtils.asSet(10L, 11L, 12L));
        // mock 方法
        when(adminUserApi.getUserList(anyCollection())).thenReturn(Arrays.asList(buildUser(10L, true),
                buildUser(11L, true), buildUser(12L, true)));

        // 调用
        AtomicInteger count = new AtomicInteger();
        List<Throwable> errors = runConcurrently(8, index -> {
            setLoginUser(OWNER_ID);
            count.addAndGet(targetService.createUserTargetList(OWNER_ID, reqVO));
        });
        // 断言：每人只登记、计数一次
        assertTrue(errors.isEmpty(), () -> errors.get(0).toString());
        assertEquals(3, count.get());
        assertEquals(3, targetMapper.selectCount());
    }

    @Test
    public void testCreateUserTargetList_removedRepeatedly() {
        // mock 方法
        when(adminUserApi.getUserList(anyCollection())).thenReturn(Collections.singletonList(buildUser(10L, true)));
        // 准备参数
        SurveyTargetCreateUserListReqVO reqVO = new SurveyTargetCreateUserListReqVO()
                .setSurveyId(survey.getId()).setUserIds(SetUtils.asSet(10L));

        // 调用，并断言：未提交过的员工移出名单后，可以反复重新加入
        for (int i = 0; i < 3; i++) {
            assertEquals(1, targetService.createUserTargetList(OWNER_ID, reqVO));
            SurveyTargetDO target = targetMapper.selectBySurveyIdAndUserId(survey.getId(), 10L);
            targetService.deleteTargetList(OWNER_ID, survey.getId(), Collections.singletonList(target.getId()));
            assertNull(targetMapper.selectBySurveyIdAndUserId(survey.getId(), 10L));
        }
    }

    @Test
    public void testCreateTarget_surveyDeleted() {
        // mock 数据：权限校验通过后，问卷被删除
        surveyMapper.deleteById(survey.getId());
        // mock 方法
        when(adminUserApi.getUserList(anyCollection())).thenReturn(Collections.singletonList(buildUser(10L, true)));

        // 调用，并断言异常
        assertServiceException(() -> targetService.createUserTargetList(OWNER_ID, new SurveyTargetCreateUserListReqVO()
                .setSurveyId(survey.getId()).setUserIds(SetUtils.asSet(10L))), SURVEY_NOT_EXISTS);
        assertServiceException(() -> targetService.createExternalTarget(OWNER_ID, new SurveyTargetExternalSaveReqVO()
                .setSurveyId(survey.getId()).setExtKey("13800000000").setExtName("张三")), SURVEY_NOT_EXISTS);
        // 断言：写入已回滚
        assertEquals(0, targetMapper.selectCount());
    }

    @Test
    public void testImportTargetList_surveyDeleted() {
        // 准备参数
        MockMultipartFile file = buildImportFile("13800000000");
        // mock 数据：权限校验通过后，问卷被删除
        surveyMapper.deleteById(survey.getId());

        // 调用，并断言异常
        assertServiceException(() -> targetExcelService.importTargetList(OWNER_ID, survey.getId(), false, file),
                SURVEY_NOT_EXISTS);
        // 断言：该批写入已回滚
        assertEquals(0, targetMapper.selectCount());
    }

    @Test
    public void testImportTargetList_autoConcurrently() {
        // 准备参数
        MockMultipartFile file = buildImportFile("13800000000");
        // mock 方法：查询已有对象之后、写入之前，出现凭证相同的自动登记对象
        PlatformTransactionManager mockTransactionManager = mock(PlatformTransactionManager.class,
                delegatesTo(transactionManager));
        doAnswer(invocation -> {
            createExternalTarget("13800000000", SurveyTargetSourceEnum.AUTO, 1);
            return transactionManager.getTransaction(invocation.getArgument(0));
        }).when(mockTransactionManager).getTransaction(any());
        ReflectionTestUtils.setField(targetExcelService, "transactionManager", mockTransactionManager);

        try {
            // 调用
            SurveyTargetImportRespVO respVO = targetExcelService.importTargetList(OWNER_ID, survey.getId(), false, file);
            // 断言：与普通新增的结果一致，不提示凭证已存在
            assertEquals(1, respVO.getCreateCount());
            assertTrue(respVO.getFailures().isEmpty());
        } finally {
            ReflectionTestUtils.setField(targetExcelService, "transactionManager", transactionManager);
        }
        // 断言：升级为管理员指定，已提交次数保留
        assertEquals(1, targetMapper.selectCount());
        SurveyTargetDO target = targetMapper.selectBySurveyIdAndExtKey(survey.getId(), "13800000000");
        assertEquals(SurveyTargetSourceEnum.ASSIGNED.getSource(), target.getSource());
        assertNull(target.getExtEmail());
        assertEquals(1, target.getSubmitCount());
    }

    @Test
    public void testDeleteTargetList_downgrade() {
        // mock 数据
        SurveyTargetDO filled = createTarget(10L, SurveyTargetSourceEnum.ASSIGNED, 1);
        SurveyTargetDO unfilled = createTarget(11L, SurveyTargetSourceEnum.ASSIGNED, 0);

        // 调用
        targetService.deleteTargetList(OWNER_ID, survey.getId(), Arrays.asList(filled.getId(), unfilled.getId()));
        // 断言：已填的降级为自动登记，未填的删除
        SurveyTargetDO target = targetMapper.selectById(filled.getId());
        assertEquals(SurveyTargetSourceEnum.AUTO.getSource(), target.getSource());
        assertEquals(1, target.getSubmitCount());
        assertEquals(String.valueOf(OWNER_ID), target.getUpdater());
        assertNull(targetMapper.selectById(unfilled.getId()));
    }

    @Test
    public void testDeleteTargetList_invalidAnswer() {
        // mock 数据：唯一的答卷已作废，提交次数已归零
        SurveyTargetDO target = createTarget(10L, SurveyTargetSourceEnum.ASSIGNED, 0);
        answerMapper.insert(SurveyTestData.buildAnswer(survey.getId(), SurveyAnswerStatusEnum.INVALID)
                .setTargetId(target.getId()));
        // mock 方法
        when(adminUserApi.getUserList(anyCollection())).thenReturn(Collections.singletonList(buildUser(10L, true)));

        // 调用：移除
        targetService.deleteTargetList(OWNER_ID, survey.getId(), Collections.singletonList(target.getId()));
        // 断言：仍被答卷引用，保留并降级
        assertEquals(SurveyTargetSourceEnum.AUTO.getSource(), targetMapper.selectById(target.getId()).getSource());

        // 调用：重新加入
        targetService.createUserTargetList(OWNER_ID, new SurveyTargetCreateUserListReqVO()
                .setSurveyId(survey.getId()).setUserIds(SetUtils.asSet(10L)));
        // 断言：沿用原对象，恢复旧答卷时仍能校验限次
        assertEquals(1, targetMapper.selectCount());
        assertEquals(SurveyTargetSourceEnum.ASSIGNED.getSource(), targetMapper.selectById(target.getId()).getSource());
    }

    @Test
    public void testCreateExternalTarget_success() {
        // 准备参数
        SurveyTargetExternalSaveReqVO reqVO = new SurveyTargetExternalSaveReqVO().setSurveyId(survey.getId())
                .setExtKey(" A001 ").setExtName("张三").setExtEmail("test@example.com");

        // 调用
        Long id = targetService.createExternalTarget(OWNER_ID, reqVO);
        // 断言
        SurveyTargetDO target = targetMapper.selectById(id);
        assertEquals("A001", target.getExtKey());
        assertEquals("张三", target.getExtName());
        assertEquals(SurveyTargetSourceEnum.ASSIGNED.getSource(), target.getSource());
        assertEquals(0, target.getSubmitCount());

        // 调用，并断言异常
        assertServiceException(() -> targetService.createExternalTarget(OWNER_ID, reqVO), TARGET_KEY_DUPLICATE, "A001");
        assertServiceException(() -> targetService.createExternalTarget(OWNER_ID, reqVO.setExtEmail("abc")),
                TARGET_EMAIL_INVALID, "abc");

        // 调用：凭证留空
        id = targetService.createExternalTarget(OWNER_ID, reqVO.setExtKey("").setExtEmail(null));
        // 断言：自动生成
        assertEquals(12, targetMapper.selectById(id).getExtKey().length());
    }

    @Test
    public void testCreateExternalTarget_removed() {
        // mock 数据：匿名问卷，已提交的对象被移出名单
        survey.setAnonymous(true);
        SurveyTargetDO target = createExternalTarget("13800000000", SurveyTargetSourceEnum.ASSIGNED, 1);
        targetService.deleteTargetList(OWNER_ID, survey.getId(), Collections.singletonList(target.getId()));
        assertEquals(SurveyTargetSourceEnum.AUTO.getSource(), targetMapper.selectById(target.getId()).getSource());

        // 调用：重新加入
        SurveyTargetExternalSaveReqVO reqVO = buildUpdateReqVO(null, "13800000000");
        Long id = targetService.createExternalTarget(OWNER_ID, reqVO);
        // 断言：沿用原对象，已提交次数保留
        assertEquals(target.getId(), id);
        assertEquals(1, targetMapper.selectCount());
        SurveyTargetDO dbTarget = targetMapper.selectById(id);
        assertEquals(SurveyTargetSourceEnum.ASSIGNED.getSource(), dbTarget.getSource());
        assertEquals("李四", dbTarget.getExtName());
        assertEquals(1, dbTarget.getSubmitCount());

        // 调用，并断言异常：已在名单中的才算重复
        assertServiceException(() -> targetService.createExternalTarget(OWNER_ID, reqVO), TARGET_KEY_DUPLICATE,
                "13800000000");
    }

    @Test
    public void testCreateExternalTarget_removedRepeatedly() {
        // 调用，并断言：未提交过的对象移出名单后，可以用相同凭证反复重新加入
        for (int i = 0; i < 3; i++) {
            Long id = targetService.createExternalTarget(OWNER_ID, buildUpdateReqVO(null, "13800000000"));
            assertEquals(id, targetMapper.selectBySurveyIdAndExtKey(survey.getId(), "13800000000").getId());
            targetService.deleteTargetList(OWNER_ID, survey.getId(), Collections.singletonList(id));
            assertNull(targetMapper.selectById(id));
        }
    }

    @Test
    public void testCreateExternalTarget_concurrently() throws Exception {
        // 调用
        List<Throwable> errors = runConcurrently(8, index -> {
            setLoginUser(OWNER_ID);
            targetService.createExternalTarget(OWNER_ID, buildUpdateReqVO(null, "13800000000"));
        });
        // 断言：只有一个成功，其余提示凭证重复
        assertEquals(7, errors.size());
        errors.forEach(error -> assertEquals(TARGET_KEY_DUPLICATE.getCode(),
                assertInstanceOf(ServiceException.class, error).getCode()));
        assertEquals(1, targetMapper.selectCount());
    }

    @Test
    public void testUpdateExternalTarget_concurrently() throws Exception {
        // mock 数据
        SurveyTargetDO target = createExternalTarget("13800000000", SurveyTargetSourceEnum.ASSIGNED, 0);
        SurveyTargetDO otherTarget = createExternalTarget("13800000001", SurveyTargetSourceEnum.ASSIGNED, 0);

        // 调用：两个对象同时改为相同的凭证
        List<Throwable> errors = runConcurrently(2, index -> {
            setLoginUser(OWNER_ID);
            targetService.updateExternalTarget(OWNER_ID, buildUpdateReqVO(
                    index == 0 ? target.getId() : otherTarget.getId(), "13800000002"));
        });
        // 断言：只有一个成功
        assertEquals(1, errors.size());
        assertEquals(TARGET_KEY_DUPLICATE.getCode(),
                assertInstanceOf(ServiceException.class, errors.get(0)).getCode());
        assertEquals(1, targetMapper.selectListBySurveyIdAndExtKeys(survey.getId(),
                Collections.singleton("13800000002")).size());
    }

    @Test
    public void testUpdateExternalTarget_success() {
        // mock 数据：指定且已提交
        SurveyTargetDO target = createExternalTarget("13800000000", SurveyTargetSourceEnum.ASSIGNED, 1);
        createExternalTarget("13800000001", SurveyTargetSourceEnum.ASSIGNED, 0);

        // 调用：凭证留空，重复提交相同内容
        targetService.updateExternalTarget(OWNER_ID, buildUpdateReqVO(target.getId(), null));
        targetService.updateExternalTarget(OWNER_ID, buildUpdateReqVO(target.getId(), null));
        // 断言：凭证沿用原值，邮箱清空，来源与已提交次数保留
        SurveyTargetDO dbTarget = targetMapper.selectById(target.getId());
        assertEquals("13800000000", dbTarget.getExtKey());
        assertEquals("李四", dbTarget.getExtName());
        assertNull(dbTarget.getExtEmail());
        assertEquals(SurveyTargetSourceEnum.ASSIGNED.getSource(), dbTarget.getSource());
        assertEquals(1, dbTarget.getSubmitCount());

        // 调用：修改凭证
        targetService.updateExternalTarget(OWNER_ID, buildUpdateReqVO(target.getId(), "13800000002"));
        // 断言
        assertEquals("13800000002", targetMapper.selectById(target.getId()).getExtKey());

        // 调用，并断言异常：凭证与其它对象重复
        assertServiceException(() -> targetService.updateExternalTarget(OWNER_ID,
                buildUpdateReqVO(target.getId(), "13800000001")), TARGET_KEY_DUPLICATE, "13800000001");
    }

    @Test
    public void testUpdateExternalTarget_autoVisible() {
        // mock 数据：自动登记且已提交
        SurveyTargetDO target = createExternalTarget("13800000000", SurveyTargetSourceEnum.AUTO, 1);

        // 调用：实名问卷且有数据权限
        targetService.updateExternalTarget(OWNER_ID, buildUpdateReqVO(target.getId(), "13800000001"));
        // 断言：资料已更新，不会升级为管理员指定
        SurveyTargetDO dbTarget = targetMapper.selectById(target.getId());
        assertEquals("13800000001", dbTarget.getExtKey());
        assertEquals("李四", dbTarget.getExtName());
        assertEquals(SurveyTargetSourceEnum.AUTO.getSource(), dbTarget.getSource());
        assertEquals(1, dbTarget.getSubmitCount());
    }

    @Test
    public void testUpdateExternalTarget_noDataPermission() {
        // mock 数据
        SurveyTargetDO autoTarget = createExternalTarget("13800000000", SurveyTargetSourceEnum.AUTO, 1);
        SurveyTargetDO assignedTarget = createExternalTarget("13800000001", SurveyTargetSourceEnum.ASSIGNED, 1);
        // mock 方法：仅可编辑
        when(permissionService.getAccess(any(), any())).thenReturn(new SurveyAccessRespBO().setCanEdit(true));

        // 调用，并断言异常：隐藏的对象与不存在的对象错误一致
        assertServiceException(() -> targetService.updateExternalTarget(OWNER_ID,
                buildUpdateReqVO(autoTarget.getId(), null)), TARGET_NOT_EXISTS);
        assertServiceException(() -> targetService.updateExternalTarget(OWNER_ID,
                buildUpdateReqVO(-1L, null)), TARGET_NOT_EXISTS);

        // 调用，并断言异常：填写凭证时统一拒绝，依次为与隐藏对象重复、与原值相同、未使用
        for (Long id : Arrays.asList(assignedTarget.getId(), autoTarget.getId(), -1L)) {
            for (String extKey : Arrays.asList("13800000000", "13800000001", "13800000002")) {
                assertServiceException(() -> targetService.updateExternalTarget(OWNER_ID,
                        buildUpdateReqVO(id, extKey)), SURVEY_NO_PERMISSION);
            }
        }
        // 断言：对象未被修改
        assertExternalTargetUnchanged(autoTarget);
        assertExternalTargetUnchanged(assignedTarget);

        // 调用：指定的对象仍可编辑
        targetService.updateExternalTarget(OWNER_ID, buildUpdateReqVO(assignedTarget.getId(), null));
        // 断言：资料已更新，凭证不变
        SurveyTargetDO dbTarget = targetMapper.selectById(assignedTarget.getId());
        assertEquals("李四", dbTarget.getExtName());
        assertEquals("13800000001", dbTarget.getExtKey());
    }

    @Test
    public void testUpdateExternalTarget_anonymous() {
        // mock 数据
        SurveyTargetDO autoTarget = createExternalTarget("13800000000", SurveyTargetSourceEnum.AUTO, 1);
        SurveyTargetDO assignedTarget = createExternalTarget("13800000001", SurveyTargetSourceEnum.ASSIGNED, 1);
        // mock 方法：匿名问卷，有数据权限
        survey.setAnonymous(true);

        // 调用，并断言异常：隐藏的对象按不存在处理
        assertServiceException(() -> targetService.updateExternalTarget(OWNER_ID,
                buildUpdateReqVO(autoTarget.getId(), null)), TARGET_NOT_EXISTS);

        // 调用，并断言异常：填写凭证时统一拒绝，依次为与隐藏对象重复、与原值相同、未使用
        for (Long id : Arrays.asList(assignedTarget.getId(), autoTarget.getId(), -1L)) {
            for (String extKey : Arrays.asList("13800000000", "13800000001", "13800000002")) {
                assertServiceException(() -> targetService.updateExternalTarget(OWNER_ID,
                        buildUpdateReqVO(id, extKey)), TARGET_ANONYMOUS_NOT_ALLOWED, "修改凭证");
            }
        }
        // 断言：对象未被修改
        assertExternalTargetUnchanged(autoTarget);
        assertExternalTargetUnchanged(assignedTarget);

        // 调用：指定的对象仍可编辑
        targetService.updateExternalTarget(OWNER_ID, buildUpdateReqVO(assignedTarget.getId(), null));
        // 断言：资料已更新，凭证不变
        SurveyTargetDO dbTarget = targetMapper.selectById(assignedTarget.getId());
        assertEquals("李四", dbTarget.getExtName());
        assertEquals("13800000001", dbTarget.getExtKey());
    }

    @Test
    public void testUpdateExternalTarget_extKeyChangedConcurrently() {
        // mock 数据
        SurveyTargetDO target = createExternalTarget("13800000000", SurveyTargetSourceEnum.ASSIGNED, 1);
        // mock 方法：读取对象之后、更新之前，凭证被其他人修改
        mockAfterSelect(target, () -> targetMapper.updateById(
                new SurveyTargetDO().setId(target.getId()).setExtKey("CODE0001")));

        // 调用：凭证留空
        targetService.updateExternalTarget(OWNER_ID, buildUpdateReqVO(target.getId(), null));
        // 断言：资料已更新，没有写回旧凭证
        SurveyTargetDO dbTarget = targetMapper.selectById(target.getId());
        assertEquals("李四", dbTarget.getExtName());
        assertEquals("CODE0001", dbTarget.getExtKey());
        assertEquals(1, dbTarget.getSubmitCount());
    }

    @Test
    public void testUpdateExternalTarget_removedConcurrently() {
        // mock 数据：已提交的移出后降级
        SurveyTargetDO target = createExternalTarget("13800000000", SurveyTargetSourceEnum.ASSIGNED, 1);
        // mock 方法：读取对象之后、更新之前，对象被移出名单
        mockRemoveAfterSelect(target);

        // 调用：有数据权限，降级后的对象仍可见
        targetService.updateExternalTarget(OWNER_ID, buildUpdateReqVO(target.getId(), null));
        // 断言：资料已更新，没有被重新激活
        SurveyTargetDO dbTarget = targetMapper.selectById(target.getId());
        assertEquals("李四", dbTarget.getExtName());
        assertEquals(SurveyTargetSourceEnum.AUTO.getSource(), dbTarget.getSource());
        assertEquals(1, dbTarget.getSubmitCount());
    }

    @Test
    public void testUpdateExternalTarget_deletedConcurrently() {
        // mock 数据
        SurveyTargetDO target = createExternalTarget("13800000000", SurveyTargetSourceEnum.ASSIGNED, 0);
        // mock 方法：读取对象之后、更新之前，对象被移出名单
        mockRemoveAfterSelect(target);

        // 调用，并断言异常
        assertServiceException(() -> targetService.updateExternalTarget(OWNER_ID,
                buildUpdateReqVO(target.getId(), null)), TARGET_NOT_EXISTS);
        // 断言：对象已删除
        assertNull(targetMapper.selectById(target.getId()));
    }

    @Test
    public void testUpdateExternalTarget_hiddenConcurrently() {
        // mock 数据
        SurveyTargetDO target = createExternalTarget("13800000000", SurveyTargetSourceEnum.ASSIGNED, 1);
        // mock 方法：仅可编辑；读取对象之后、更新之前，对象被移出名单
        when(permissionService.getAccess(any(), any())).thenReturn(new SurveyAccessRespBO().setCanEdit(true));
        mockRemoveAfterSelect(target);

        // 调用，并断言异常
        assertServiceException(() -> targetService.updateExternalTarget(OWNER_ID,
                buildUpdateReqVO(target.getId(), null)), TARGET_NOT_EXISTS);
        // 断言：已降级，资料未被修改
        assertEquals(SurveyTargetSourceEnum.AUTO.getSource(), targetMapper.selectById(target.getId()).getSource());
        assertExternalTargetUnchanged(target);
    }

    @Test
    public void testGetTargetPage_anonymous() {
        // mock 数据：10 自动登记，11 指定且已提交
        createTarget(10L, SurveyTargetSourceEnum.AUTO, 1);
        createTarget(11L, SurveyTargetSourceEnum.ASSIGNED, 1);
        // 准备参数
        SurveyTargetPageReqVO pageReqVO = new SurveyTargetPageReqVO().setSurveyId(survey.getId())
                .setTargetType(SurveyTargetTypeEnum.INTERNAL.getType());

        // 调用，并断言：实名问卷返回全部
        assertEquals(2L, targetService.getTargetPage(OWNER_ID, pageReqVO).getTotal());

        // 调用，并断言：匿名问卷不返回自动登记的对象与提交次数
        survey.setAnonymous(true);
        PageResult<SurveyTargetRespVO> pageResult = targetService.getTargetPage(OWNER_ID, pageReqVO);
        assertEquals(1L, pageResult.getTotal());
        assertEquals(11L, pageResult.getList().get(0).getUserId());
        assertNull(pageResult.getList().get(0).getSubmitCount());

        // 调用，并断言异常
        assertServiceException(() -> targetService.getTargetPage(OWNER_ID, pageReqVO.setFilled(true)),
                TARGET_ANONYMOUS_NOT_ALLOWED, "按填写状态筛选");
    }

    @Test
    public void testGetTargetPage_noDataPermission() {
        // mock 数据：10 自动登记且已提交，11 指定且已提交，12 指定未提交
        createTarget(10L, SurveyTargetSourceEnum.AUTO, 1);
        SurveyTargetDO filledTarget = createTarget(11L, SurveyTargetSourceEnum.ASSIGNED, 0);
        targetMapper.updateSubmitCountIncr(filledTarget.getId(), null, null, LocalDateTime.now());
        createTarget(12L, SurveyTargetSourceEnum.ASSIGNED, 0);
        // 准备参数
        SurveyTargetPageReqVO pageReqVO = new SurveyTargetPageReqVO().setSurveyId(survey.getId())
                .setTargetType(SurveyTargetTypeEnum.INTERNAL.getType());

        // 调用：有数据权限，按已填写筛选
        PageResult<SurveyTargetRespVO> pageResult = targetService.getTargetPage(OWNER_ID, pageReqVO.setFilled(true));
        // 断言：返回自动登记的对象、提交次数与时间
        assertEquals(2L, pageResult.getTotal());
        assertEquals(Arrays.asList(1, 1), convertList(pageResult.getList(), SurveyTargetRespVO::getSubmitCount));
        assertTrue(pageResult.getList().stream().anyMatch(target -> target.getLastSubmitTime() != null));

        // mock 方法：仅可编辑
        when(permissionService.getAccess(any(), any())).thenReturn(new SurveyAccessRespBO().setCanEdit(true));

        // 调用：没有数据权限
        pageResult = targetService.getTargetPage(OWNER_ID, pageReqVO.setFilled(null));
        // 断言：只返回指定的对象，且看不出谁填过
        assertEquals(2L, pageResult.getTotal());
        assertEquals(2, pageResult.getList().size());
        pageResult.getList().forEach(target -> {
            assertEquals(SurveyTargetSourceEnum.ASSIGNED.getSource(), target.getSource());
            assertNull(target.getSubmitCount());
            assertNull(target.getLastSubmitTime());
        });

        // 调用，并断言异常：不能通过筛选推算
        assertServiceException(() -> targetService.getTargetPage(OWNER_ID, pageReqVO.setFilled(true)),
                SURVEY_NO_PERMISSION);
        assertServiceException(() -> targetService.getTargetPage(OWNER_ID, pageReqVO.setFilled(false)),
                SURVEY_NO_PERMISSION);
    }

    @Test
    public void testEnsureTargetExists_concurrently() throws Exception {
        // 调用
        List<Throwable> errors = runConcurrently(8, index -> assertNotNull(
                targetService.ensureTargetExists(survey, 10L)));
        // 断言：只登记一条
        assertTrue(errors.isEmpty(), () -> errors.get(0).toString());
        assertEquals(1, targetMapper.selectCount());
    }

    @Test
    public void testEnsureTargetExists_exists() {
        // mock 数据
        SurveyTargetDO target = createTarget(10L, SurveyTargetSourceEnum.ASSIGNED, 1);

        // 调用，并断言：已登记的直接返回，不改变来源
        SurveyTargetDO dbTarget = targetService.ensureTargetExists(survey, 10L);
        assertEquals(target.getId(), dbTarget.getId());
        assertEquals(SurveyTargetSourceEnum.ASSIGNED.getSource(), dbTarget.getSource());
        assertEquals(1, targetMapper.selectCount());
    }

    @Test
    public void testGetUnfilledUser() {
        // mock 数据：10 已填，11 未填，12 自动登记
        createTarget(10L, SurveyTargetSourceEnum.ASSIGNED, 1);
        createTarget(11L, SurveyTargetSourceEnum.ASSIGNED, 0);
        createTarget(12L, SurveyTargetSourceEnum.AUTO, 0);
        // mock 方法
        List<AdminUserRespDTO> users = Arrays.asList(buildUser(10L, true), buildUser(11L, true));
        when(adminUserApi.getUserList(anyCollection())).thenReturn(users);
        when(adminUserApi.getUserListByStatus(any())).thenReturn(Arrays.asList(buildUser(10L, true),
                buildUser(11L, true), buildUser(12L, true)));

        // 调用：指定名单
        SurveyUnfilledUserRespBO unfilledUser = targetService.getUnfilledUser(
                survey.setTargetScope(SurveyTargetScopeEnum.SPECIFIED.getScope()));
        // 断言
        assertEquals(Collections.singletonList(11L), convertList(unfilledUser.getUsers(), AdminUserRespDTO::getId));

        // 调用：全员可填
        unfilledUser = targetService.getUnfilledUser(survey.setTargetScope(SurveyTargetScopeEnum.ALL.getScope()));
        // 断言
        assertEquals(Arrays.asList(11L, 12L), convertList(unfilledUser.getUsers(), AdminUserRespDTO::getId));
    }

    private SurveyTargetDO createTarget(Long userId, SurveyTargetSourceEnum source, int submitCount) {
        SurveyTargetDO target = new SurveyTargetDO().setSurveyId(survey.getId())
                .setTargetType(SurveyTargetTypeEnum.INTERNAL.getType()).setSource(source.getSource()).setUserId(userId)
                .setSubmitCount(submitCount);
        target.setCreator("");
        targetMapper.insert(target);
        return target;
    }

    private SurveyTargetDO createExternalTarget(String extKey, SurveyTargetSourceEnum source, int submitCount) {
        SurveyTargetDO target = new SurveyTargetDO().setSurveyId(survey.getId())
                .setTargetType(SurveyTargetTypeEnum.EXTERNAL.getType()).setSource(source.getSource())
                .setExtKey(extKey).setExtName("张三")
                .setExtEmail("test@example.com").setSubmitCount(submitCount);
        target.setCreator("");
        targetMapper.insert(target);
        return target;
    }

    private SurveyTargetExternalSaveReqVO buildUpdateReqVO(Long id, String extKey) {
        return new SurveyTargetExternalSaveReqVO().setId(id).setSurveyId(survey.getId())
                .setExtKey(extKey).setExtName("李四");
    }

    private static MockMultipartFile buildImportFile(String extKey) {
        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
        FesodSheet.write(outputStream).sheet().doWrite(Arrays.asList(
                Arrays.asList("凭证（留空时自动生成）", "姓名", "邮箱"), Arrays.asList(extKey, "张三", "")));
        return new MockMultipartFile("file", outputStream.toByteArray());
    }

    /**
     * 模拟并发移出名单：编辑时读取对象之后、更新之前移出
     */
    private void mockRemoveAfterSelect(SurveyTargetDO target) {
        mockAfterSelect(target, () -> targetService.deleteTargetList(OWNER_ID, survey.getId(),
                Collections.singletonList(target.getId())));
    }

    /**
     * 在 Service 首次读取对象之后执行动作；包装真实 Mapper，读写仍落在测试数据库
     */
    private void mockAfterSelect(SurveyTargetDO target, Runnable action) {
        SurveyTargetMapper mapper = mock(SurveyTargetMapper.class, delegatesTo(targetMapper));
        doAnswer(invocation -> {
            SurveyTargetDO dbTarget = targetMapper.selectById(target.getId());
            ReflectionTestUtils.setField(targetService, "targetMapper", targetMapper);
            action.run();
            return dbTarget;
        }).when(mapper).selectById(eq(target.getId()));
        ReflectionTestUtils.setField(targetService, "targetMapper", mapper);
    }

    private void assertExternalTargetUnchanged(SurveyTargetDO target) {
        SurveyTargetDO dbTarget = targetMapper.selectById(target.getId());
        assertEquals(target.getExtKey(), dbTarget.getExtKey());
        assertEquals(target.getExtName(), dbTarget.getExtName());
        assertEquals(target.getExtEmail(), dbTarget.getExtEmail());
        assertEquals(target.getSubmitCount(), dbTarget.getSubmitCount());
    }

    private static AdminUserRespDTO buildUser(Long id, boolean enabled) {
        AdminUserRespDTO user = new AdminUserRespDTO();
        user.setId(id);
        user.setStatus(enabled ? CommonStatusEnum.ENABLE.getStatus() : CommonStatusEnum.DISABLE.getStatus());
        return user;
    }

}
