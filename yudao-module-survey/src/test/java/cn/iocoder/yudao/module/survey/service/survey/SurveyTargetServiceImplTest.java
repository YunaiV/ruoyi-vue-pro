package cn.iocoder.yudao.module.survey.service.survey;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.collection.SetUtils;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbAndRedisUnitTest;
import cn.iocoder.yudao.framework.web.config.WebProperties;
import cn.iocoder.yudao.module.infra.api.file.FileApi;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.target.SurveyMailInviteSendReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.target.SurveyMailSubmitRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.target.SurveyTargetCreateUserListReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.target.SurveyTargetExternalSaveReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.target.SurveyTargetImportRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.target.SurveyTargetPageReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.target.SurveyTargetRemindReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.target.SurveyTargetRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.target.SurveyTargetUnfilledCountRespVO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyTargetDO;
import cn.iocoder.yudao.module.survey.dal.mysql.answer.SurveyAnswerMapper;
import cn.iocoder.yudao.module.survey.dal.mysql.survey.SurveyMapper;
import cn.iocoder.yudao.module.survey.dal.mysql.survey.SurveyTargetMapper;
import cn.iocoder.yudao.module.survey.enums.answer.SurveyAnswerStatusEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyAccessModeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyStatusEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyTargetScopeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyTargetSourceEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyTargetTypeEnum;
import cn.iocoder.yudao.module.survey.framework.config.SurveyProperties;
import cn.iocoder.yudao.module.survey.service.answer.SurveyAnswerQueryServiceImpl;
import cn.iocoder.yudao.module.survey.service.survey.bo.SurveyTargetSheetRespBO;
import cn.iocoder.yudao.module.survey.service.survey.bo.SurveyUnfilledUserRespBO;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.mail.MailSendApi;
import cn.iocoder.yudao.module.system.api.mail.dto.MailSendSingleToUserReqDTO;
import cn.iocoder.yudao.module.system.api.notify.NotifyMessageSendApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import jakarta.annotation.Resource;
import org.apache.fesod.sheet.FesodSheet;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;

import java.io.ByteArrayOutputStream;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.survey.controller.admin.survey.vo.target.SurveyMailInviteSendReqVO.*;
import static cn.iocoder.yudao.module.survey.controller.admin.survey.vo.target.SurveyTargetRemindReqVO.CHANNEL_MAIL;
import static cn.iocoder.yudao.module.survey.controller.admin.survey.vo.target.SurveyTargetRemindReqVO.CHANNEL_NOTIFY;
import static cn.iocoder.yudao.module.survey.enums.ErrorCodeConstants.*;
import static cn.iocoder.yudao.module.survey.service.answer.SurveySubmitTestData.*;
import static cn.iocoder.yudao.module.survey.service.survey.SurveyTestData.OWNER_ID;
import static cn.iocoder.yudao.module.survey.service.survey.SurveyTestData.TENANT_ID;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.AdditionalAnswers.delegatesTo;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * {@link SurveyTargetServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import({SurveyTargetServiceImpl.class, SurveyAnswerQueryServiceImpl.class, SurveyProperties.class,
        SurveyTestData.TenantConfiguration.class})
@MockitoBean(types = FileApi.class)
public class SurveyTargetServiceImplTest extends BaseDbAndRedisUnitTest {

    private static final List<String> HEADS = Arrays.asList("凭证（留空时自动生成）", "姓名", "邮箱");

    @MockitoSpyBean
    private SurveyTargetServiceImpl targetService;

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
    private SurveyVersionService versionService;
    @MockitoBean
    private SurveyOptionQuotaService optionQuotaService;
    @MockitoBean
    private AdminUserApi adminUserApi;
    @MockitoBean
    private DeptApi deptApi;
    @MockitoBean
    private MailSendApi mailSendApi;
    @MockitoBean
    private NotifyMessageSendApi notifyMessageSendApi;
    @MockitoBean
    private WebProperties webProperties;

    private SurveyDO survey;

    @BeforeEach
    public void setUp() {
        TenantContextHolder.setTenantId(TENANT_ID);
        setLoginUser(OWNER_ID);
        survey = buildSurvey(new SurveyDO.Collect()).setCode("Ab12Cd34");
        surveyMapper.insert(survey);
        when(permissionService.validateSurveyReadable(any(), any())).thenReturn(survey);
        when(permissionService.validateSurveyWritable(any(), any())).thenReturn(survey);
        when(versionService.getPublishedTitle(any())).thenReturn("发布版标题");
        WebProperties.Ui ui = new WebProperties.Ui();
        ui.setUrl("https://www.iocoder.cn/");
        when(webProperties.getAdminUi()).thenReturn(ui);
    }

    @AfterEach
    public void tearDown() {
        // 还原 mockAfterSelect 替换的 Mapper，避免影响共用 Spring 上下文的用例
        ReflectionTestUtils.setField(targetService, "targetMapper", targetMapper);
        TenantContextHolder.clear();
        SecurityContextHolder.clearContext();
    }

    @Test
    public void testValidateUserTarget() {
        // mock 数据：10 在名单中，11 已移出名单
        SurveyTargetDO target = createTarget(10L, SurveyTargetSourceEnum.ASSIGNED, 0);
        SurveyTargetDO autoTarget = createTarget(11L, SurveyTargetSourceEnum.AUTO, 1);

        // 调用，并断言：全员问卷，首次填写的员工没有填报对象
        survey.setTargetScope(SurveyTargetScopeEnum.ALL.getScope());
        assertEquals(autoTarget.getId(), targetService.validateUserTarget(survey, 11L).getId());
        assertNull(targetService.validateUserTarget(survey, 12L));

        // 调用，并断言：指定成员的问卷，在名单中
        survey.setTargetScope(SurveyTargetScopeEnum.SPECIFIED.getScope());
        assertEquals(target.getId(), targetService.validateUserTarget(survey, 10L).getId());

        // 调用，并断言异常：已移出名单、不在名单
        assertServiceException(() -> targetService.validateUserTarget(survey, 11L), INTERNAL_NOT_TARGET);
        assertServiceException(() -> targetService.validateUserTarget(survey, 12L), INTERNAL_NOT_TARGET);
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
        Integer count = targetService.createUserTargetList(new SurveyTargetCreateUserListReqVO()
                .setSurveyId(survey.getId()).setUserIds(SetUtils.asSet(10L, 11L, 12L, 13L)), OWNER_ID);
        // 断言：新增 12、升级 10，已提交次数保留
        assertEquals(2, count);
        assertEquals(3, targetMapper.selectCount());
        SurveyTargetDO target = targetMapper.selectById(autoTarget.getId());
        assertEquals(SurveyTargetSourceEnum.ASSIGNED.getSource(), target.getSource());
        assertEquals(2, target.getSubmitCount());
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
            assertEquals(1, targetService.createUserTargetList(reqVO, OWNER_ID));
            SurveyTargetDO target = targetMapper.selectBySurveyIdAndUserId(survey.getId(), 10L);
            targetService.deleteTargetList(survey.getId(), Collections.singletonList(target.getId()), OWNER_ID);
            assertNull(targetMapper.selectBySurveyIdAndUserId(survey.getId(), 10L));
        }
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
        ReflectionTestUtils.setField(targetService, "transactionManager", mockTransactionManager);

        try {
            // 调用
            SurveyTargetImportRespVO respVO = targetService.importTargetList(survey.getId(), false, file, OWNER_ID);
            // 断言：与普通新增的结果一致，不提示凭证已存在
            assertEquals(1, respVO.getCreateCount());
            assertTrue(respVO.getFailures().isEmpty());
        } finally {
            ReflectionTestUtils.setField(targetService, "transactionManager", transactionManager);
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
        targetService.deleteTargetList(survey.getId(), Arrays.asList(filled.getId(), unfilled.getId()), OWNER_ID);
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
        targetService.deleteTargetList(survey.getId(), Collections.singletonList(target.getId()), OWNER_ID);
        // 断言：仍被答卷引用，保留并降级
        assertEquals(SurveyTargetSourceEnum.AUTO.getSource(), targetMapper.selectById(target.getId()).getSource());

        // 调用：重新加入
        targetService.createUserTargetList(new SurveyTargetCreateUserListReqVO()
                .setSurveyId(survey.getId()).setUserIds(SetUtils.asSet(10L)), OWNER_ID);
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
        Long id = targetService.createExternalTarget(reqVO, OWNER_ID);
        // 断言
        SurveyTargetDO target = targetMapper.selectById(id);
        assertEquals("A001", target.getExtKey());
        assertEquals("张三", target.getExtName());
        assertEquals(SurveyTargetSourceEnum.ASSIGNED.getSource(), target.getSource());
        assertEquals(0, target.getSubmitCount());

        // 调用，并断言异常
        assertServiceException(() -> targetService.createExternalTarget(reqVO, OWNER_ID), TARGET_KEY_DUPLICATE, "A001");
        assertServiceException(() -> targetService.createExternalTarget(reqVO.setExtEmail("abc"), OWNER_ID),
                TARGET_EMAIL_INVALID, "abc");

        // 调用：凭证留空
        id = targetService.createExternalTarget(reqVO.setExtKey("").setExtEmail(null), OWNER_ID);
        // 断言：自动生成
        assertEquals(12, targetMapper.selectById(id).getExtKey().length());
    }

    @Test
    public void testCreateExternalTarget_removed() {
        // mock 数据：匿名问卷，已提交的对象被移出名单
        survey.setAnonymous(true);
        SurveyTargetDO target = createExternalTarget("13800000000", SurveyTargetSourceEnum.ASSIGNED, 1);
        targetService.deleteTargetList(survey.getId(), Collections.singletonList(target.getId()), OWNER_ID);
        assertEquals(SurveyTargetSourceEnum.AUTO.getSource(), targetMapper.selectById(target.getId()).getSource());

        // 调用：重新加入
        SurveyTargetExternalSaveReqVO reqVO = buildUpdateReqVO(null, "13800000000");
        Long id = targetService.createExternalTarget(reqVO, OWNER_ID);
        // 断言：沿用原对象，已提交次数保留
        assertEquals(target.getId(), id);
        assertEquals(1, targetMapper.selectCount());
        SurveyTargetDO dbTarget = targetMapper.selectById(id);
        assertEquals(SurveyTargetSourceEnum.ASSIGNED.getSource(), dbTarget.getSource());
        assertEquals("李四", dbTarget.getExtName());
        assertEquals(1, dbTarget.getSubmitCount());

        // 调用，并断言异常：已在名单中的才算重复
        assertServiceException(() -> targetService.createExternalTarget(reqVO, OWNER_ID), TARGET_KEY_DUPLICATE,
                "13800000000");
    }

    @Test
    public void testCreateExternalTarget_removedRepeatedly() {
        // 调用，并断言：未提交过的对象移出名单后，可以用相同凭证反复重新加入
        for (int i = 0; i < 3; i++) {
            Long id = targetService.createExternalTarget(buildUpdateReqVO(null, "13800000000"), OWNER_ID);
            assertEquals(id, targetMapper.selectBySurveyIdAndExtKey(survey.getId(), "13800000000").getId());
            targetService.deleteTargetList(survey.getId(), Collections.singletonList(id), OWNER_ID);
            assertNull(targetMapper.selectById(id));
        }
    }

    @Test
    public void testUpdateExternalTarget_success() {
        // mock 数据：指定且已提交
        SurveyTargetDO target = createExternalTarget("13800000000", SurveyTargetSourceEnum.ASSIGNED, 1);
        createExternalTarget("13800000001", SurveyTargetSourceEnum.ASSIGNED, 0);

        // 调用：凭证留空，重复提交相同内容
        targetService.updateExternalTarget(buildUpdateReqVO(target.getId(), null), OWNER_ID);
        targetService.updateExternalTarget(buildUpdateReqVO(target.getId(), null), OWNER_ID);
        // 断言：凭证沿用原值，邮箱清空，来源与已提交次数保留
        SurveyTargetDO dbTarget = targetMapper.selectById(target.getId());
        assertEquals("13800000000", dbTarget.getExtKey());
        assertEquals("李四", dbTarget.getExtName());
        assertNull(dbTarget.getExtEmail());
        assertEquals(SurveyTargetSourceEnum.ASSIGNED.getSource(), dbTarget.getSource());
        assertEquals(1, dbTarget.getSubmitCount());

        // 调用：修改凭证
        targetService.updateExternalTarget(buildUpdateReqVO(target.getId(), "13800000002"), OWNER_ID);
        // 断言
        assertEquals("13800000002", targetMapper.selectById(target.getId()).getExtKey());

        // 调用，并断言异常：凭证与其它对象重复
        assertServiceException(() -> targetService.updateExternalTarget(
                buildUpdateReqVO(target.getId(), "13800000001"), OWNER_ID), TARGET_KEY_DUPLICATE, "13800000001");
    }

    @Test
    public void testUpdateExternalTarget_autoVisible() {
        // mock 数据：自动登记且已提交
        SurveyTargetDO target = createExternalTarget("13800000000", SurveyTargetSourceEnum.AUTO, 1);

        // 调用：实名问卷
        targetService.updateExternalTarget(buildUpdateReqVO(target.getId(), "13800000001"), OWNER_ID);
        // 断言：资料已更新，不会升级为管理员指定
        SurveyTargetDO dbTarget = targetMapper.selectById(target.getId());
        assertEquals("13800000001", dbTarget.getExtKey());
        assertEquals("李四", dbTarget.getExtName());
        assertEquals(SurveyTargetSourceEnum.AUTO.getSource(), dbTarget.getSource());
        assertEquals(1, dbTarget.getSubmitCount());
    }

    @Test
    public void testUpdateExternalTarget_anonymous() {
        // mock 数据
        SurveyTargetDO autoTarget = createExternalTarget("13800000000", SurveyTargetSourceEnum.AUTO, 1);
        SurveyTargetDO assignedTarget = createExternalTarget("13800000001", SurveyTargetSourceEnum.ASSIGNED, 1);
        // mock 方法：匿名问卷
        survey.setAnonymous(true);

        // 调用，并断言异常：隐藏的对象按不存在处理
        assertServiceException(() -> targetService.updateExternalTarget(
                buildUpdateReqVO(autoTarget.getId(), null), OWNER_ID), TARGET_NOT_EXISTS);

        // 调用，并断言异常：填写凭证时统一拒绝，依次为与隐藏对象重复、与原值相同、未使用
        for (Long id : Arrays.asList(assignedTarget.getId(), autoTarget.getId(), -1L)) {
            for (String extKey : Arrays.asList("13800000000", "13800000001", "13800000002")) {
                assertServiceException(() -> targetService.updateExternalTarget(
                        buildUpdateReqVO(id, extKey), OWNER_ID), TARGET_ANONYMOUS_NOT_ALLOWED, "修改凭证");
            }
        }
        // 断言：对象未被修改
        assertExternalTargetUnchanged(autoTarget);
        assertExternalTargetUnchanged(assignedTarget);

        // 调用：指定的对象仍可编辑
        targetService.updateExternalTarget(buildUpdateReqVO(assignedTarget.getId(), null), OWNER_ID);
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
        targetService.updateExternalTarget(buildUpdateReqVO(target.getId(), null), OWNER_ID);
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

        // 调用：实名问卷，降级后的对象仍可见
        targetService.updateExternalTarget(buildUpdateReqVO(target.getId(), null), OWNER_ID);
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
        assertServiceException(() -> targetService.updateExternalTarget(
                buildUpdateReqVO(target.getId(), null), OWNER_ID), TARGET_NOT_EXISTS);
        // 断言：对象已删除
        assertNull(targetMapper.selectById(target.getId()));
    }

    @Test
    public void testUpdateExternalTarget_hiddenConcurrently() {
        // mock 数据
        SurveyTargetDO target = createExternalTarget("13800000000", SurveyTargetSourceEnum.ASSIGNED, 1);
        // mock 方法：匿名问卷；读取对象之后、更新之前，对象被移出名单
        survey.setAnonymous(true);
        mockRemoveAfterSelect(target);

        // 调用，并断言异常
        assertServiceException(() -> targetService.updateExternalTarget(
                buildUpdateReqVO(target.getId(), null), OWNER_ID), TARGET_NOT_EXISTS);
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
        assertEquals(2L, targetService.getTargetPage(pageReqVO, OWNER_ID).getTotal());

        // 调用，并断言：匿名问卷不返回自动登记的对象与提交次数
        survey.setAnonymous(true);
        PageResult<SurveyTargetRespVO> pageResult = targetService.getTargetPage(pageReqVO, OWNER_ID);
        assertEquals(1L, pageResult.getTotal());
        assertEquals(11L, pageResult.getList().get(0).getUserId());
        assertNull(pageResult.getList().get(0).getSubmitCount());

        // 调用，并断言异常
        assertServiceException(() -> targetService.getTargetPage(pageReqVO.setFilled(true), OWNER_ID),
                TARGET_ANONYMOUS_NOT_ALLOWED, "按填写状态筛选");
    }

    @Test
    public void testGetTargetPage_filled() {
        // mock 数据：10 自动登记且已提交，11 指定且已提交，12 指定未提交
        createTarget(10L, SurveyTargetSourceEnum.AUTO, 1);
        SurveyTargetDO filledTarget = createTarget(11L, SurveyTargetSourceEnum.ASSIGNED, 0);
        targetMapper.updateSubmitCountIncr(filledTarget.getId(), null, null, LocalDateTime.now());
        createTarget(12L, SurveyTargetSourceEnum.ASSIGNED, 0);
        // 准备参数
        SurveyTargetPageReqVO pageReqVO = new SurveyTargetPageReqVO().setSurveyId(survey.getId())
                .setTargetType(SurveyTargetTypeEnum.INTERNAL.getType());

        // 调用
        PageResult<SurveyTargetRespVO> pageResult = targetService.getTargetPage(pageReqVO.setFilled(true), OWNER_ID);
        // 断言：返回自动登记的对象、提交次数与时间
        assertEquals(2L, pageResult.getTotal());
        assertEquals(Arrays.asList(1, 1), convertList(pageResult.getList(), SurveyTargetRespVO::getSubmitCount));
        assertTrue(pageResult.getList().stream().anyMatch(target -> target.getLastSubmitTime() != null));
        // 断言：只要求只读权限
        verify(permissionService).validateSurveyReadable(survey.getId(), OWNER_ID);
    }

    @Test
    public void testEnsureTargetExists_notExists() {
        // 调用
        SurveyTargetDO target = targetService.ensureTargetExists(survey, 10L);
        // 断言：自动登记
        SurveyTargetDO dbTarget = targetMapper.selectById(target.getId());
        assertEquals(10L, dbTarget.getUserId());
        assertEquals(SurveyTargetSourceEnum.AUTO.getSource(), dbTarget.getSource());
        assertEquals(0, dbTarget.getSubmitCount());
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

    @Test
    public void testGetImportTemplate() {
        assertEquals(HEADS, convertList(targetService.getImportTemplate(survey.getId(), OWNER_ID).getHeads(),
                head -> head.get(0)));
    }

    @Test
    public void testImportTargetList() {
        // mock 数据：已填 1 次
        SurveyTargetDO exist = createTarget("13800000000", "旧姓名", 1);
        // 准备参数
        MockMultipartFile file = buildFile(HEADS,
                Arrays.asList(" 13800000000 ", "张三", ""),
                Arrays.asList("", "李四", "li@iocoder.cn"),
                Arrays.asList("A001", "王五", "abc"),
                Arrays.asList("A002", StrUtil.repeat('赵', 51), ""),
                Arrays.asList("13800000000", "", ""));

        // 调用：更新已有
        SurveyTargetImportRespVO respVO = targetService.importTargetList(survey.getId(), true, file, OWNER_ID);
        // 断言：失败的行按 Excel 行号报错
        assertEquals(1, respVO.getCreateCount());
        assertEquals(1, respVO.getUpdateCount());
        assertEquals(0, respVO.getSkipCount());
        assertEquals(Arrays.asList(4, 5, 6),
                convertList(respVO.getFailures(), SurveyTargetImportRespVO.Failure::getRow));
        assertEquals("凭证已存在：13800000000", respVO.getFailures().get(2).getMessage());
        // 断言：更新不影响已提交次数
        SurveyTargetDO target = targetMapper.selectById(exist.getId());
        assertEquals("张三", target.getExtName());
        assertEquals(1, target.getSubmitCount());
        // 断言：自动生成凭证
        SurveyTargetDO codeTarget = targetMapper.selectOne(SurveyTargetDO::getExtName, "李四");
        assertEquals(12, codeTarget.getExtKey().length());

        // 调用：跳过已有
        respVO = targetService.importTargetList(survey.getId(), false,
                buildFile(HEADS, Arrays.asList("13800000000", "王五", "")), OWNER_ID);
        // 断言
        assertEquals(1, respVO.getSkipCount());
        assertEquals("张三", targetMapper.selectById(exist.getId()).getExtName());
    }

    @Test
    public void testImportTargetList_upgradeAuto() {
        // mock 数据：已提交过，后被移出名单
        SurveyTargetDO exist = createTarget("13800000000", "旧姓名", 1);
        targetMapper.updateById(new SurveyTargetDO().setId(exist.getId())
                .setSource(SurveyTargetSourceEnum.AUTO.getSource()));

        // 调用
        SurveyTargetImportRespVO respVO = targetService.importTargetList(survey.getId(), false,
                buildFile(HEADS, Arrays.asList("13800000000", "张三", "")), OWNER_ID);
        // 断言：按新增处理，恢复资格并保留已提交次数
        assertEquals(1, respVO.getCreateCount());
        assertEquals(0, respVO.getSkipCount());
        SurveyTargetDO target = targetMapper.selectById(exist.getId());
        assertEquals(SurveyTargetSourceEnum.ASSIGNED.getSource(), target.getSource());
        assertEquals("张三", target.getExtName());
        assertEquals(1, target.getSubmitCount());
    }

    @Test
    public void testImportTargetList_invalid() {
        // 调用，并断言异常
        assertServiceException(() -> targetService.importTargetList(survey.getId(), true,
                buildFile(HEADS), OWNER_ID), TARGET_IMPORT_EMPTY);
        assertServiceException(() -> targetService.importTargetList(survey.getId(), true,
                buildFile(Arrays.asList("姓名", "凭证"), Arrays.asList("张三", "13800000000")), OWNER_ID),
                IMPORT_FILE_INVALID, "表头与模板不一致");
    }

    @Test
    public void testGetExportSheet() {
        // mock 数据
        createTarget("13800000000", "张三", 1);
        // 准备参数
        SurveyTargetPageReqVO reqVO = new SurveyTargetPageReqVO().setSurveyId(survey.getId())
                .setTargetType(SurveyTargetTypeEnum.EXTERNAL.getType());

        // 调用
        SurveyTargetSheetRespBO sheet = targetService.getExportSheet(reqVO, OWNER_ID);
        // 断言
        verify(permissionService).validateSurveyWritable(survey.getId(), OWNER_ID);
        assertEquals(Collections.singletonList(Arrays.<Object>asList("13800000000", "张三", "", 1, "")),
                sheet.getRows());

        // 调用：匿名问卷不导出填写情况
        survey.setAnonymous(true);
        targetMapper.updateById(new SurveyTargetDO().setId(createTarget("13800000001", "李四", 1).getId())
                .setSource(SurveyTargetSourceEnum.AUTO.getSource()));
        sheet = targetService.getExportSheet(reqVO, OWNER_ID);
        // 断言
        assertEquals(Collections.singletonList(Arrays.<Object>asList("13800000000", "张三", "")),
                sheet.getRows());

        // 调用，并断言异常
        assertServiceException(() -> targetService.getExportSheet(reqVO.setFilled(true), OWNER_ID),
                TARGET_ANONYMOUS_NOT_ALLOWED, "按填写状态筛选");
    }

    @Test
    public void testSendMailInvite_manual() {
        // mock 方法：第一封发送失败
        when(mailSendApi.sendSingleMailToAdmin(any())).thenThrow(new IllegalStateException("发送失败")).thenReturn(1L);

        // 调用
        SurveyMailSubmitRespVO respVO = targetService.sendMailInvite(buildInviteReqVO(RANGE_MANUAL,
                "a@iocoder.cn", " A@iocoder.cn ", "", "b@iocoder.cn"), OWNER_ID);
        // 断言：去重后逐人单发，互不影响
        assertEquals(new SurveyMailSubmitRespVO(2, 0), respVO);
        List<MailSendSingleToUserReqDTO> reqDTOs = getMailList(2);
        assertEquals(Arrays.asList(Collections.singletonList("a@iocoder.cn"), Collections.singletonList("b@iocoder.cn")),
                convertList(reqDTOs, MailSendSingleToUserReqDTO::getToMails));
        assertEquals("发布版标题", reqDTOs.get(0).getTemplateParams().get("title"));
        assertEquals("https://www.iocoder.cn/survey/share/Ab12Cd34?ch=mail", reqDTOs.get(0).getTemplateParams().get("url"));
    }

    @Test
    public void testSendMailInvite_internalUnfilled() {
        // mock 方法
        mockUnfilledUser();
        // mock 数据
        survey.setAccessMode(SurveyAccessModeEnum.PRIVATE.getMode());

        // 调用
        SurveyMailSubmitRespVO respVO = targetService.sendMailInvite(buildInviteReqVO(RANGE_INTERNAL_UNFILLED), OWNER_ID);
        // 断言：没有邮箱的跳过
        assertEquals(new SurveyMailSubmitRespVO(2, 1), respVO);
        assertEquals("用户10", getMailList(2).get(0).getTemplateParams().get("name"));

        // 调用，并断言异常：手工邮箱无法对应到员工
        assertServiceException(() -> targetService.sendMailInvite(
                buildInviteReqVO(RANGE_MANUAL, "a@iocoder.cn"), OWNER_ID), MAIL_INVITE_INTERNAL_MANUAL);
    }

    @Test
    public void testSendMailInvite_whitelist() {
        // mock 方法
        survey.setAccessMode(SurveyAccessModeEnum.WHITELIST.getMode());
        when(versionService.getPublishedTitle(any())).thenReturn(StrUtil.repeat('问', 200));
        doReturn(Arrays.asList(
                new SurveyTargetDO().setExtKey("CODE1").setExtEmail("a@iocoder.cn").setExtName(StrUtil.repeat('张', 50)),
                new SurveyTargetDO().setExtKey("CODE2")))
                .when(targetService).getUnfilledExternalTargetList(eq(survey.getId()));

        // 调用
        SurveyMailSubmitRespVO respVO = targetService.sendMailInvite(buildInviteReqVO(RANGE_WHITELIST_UNFILLED), OWNER_ID);
        // 断言：没有邮箱的跳过，地址带上本人的凭证
        assertEquals(new SurveyMailSubmitRespVO(1, 1), respVO);
        MailSendSingleToUserReqDTO reqDTO = getMailList(1).get(0);
        assertEquals("https://www.iocoder.cn/survey/share/Ab12Cd34?ch=mail&k=CODE1", reqDTO.getTemplateParams().get("url"));
        // 断言：标题与姓名都很长时，模板参数不超过邮件日志的字段长度
        assertTrue(JsonUtils.toJsonString(reqDTO.getTemplateParams()).length() <= 255);
    }

    @Test
    public void testSendMailInvite_whitelistManual() {
        // mock 方法：名单中只有 1 个未填写的对象
        survey.setAccessMode(SurveyAccessModeEnum.WHITELIST.getMode()).setAnonymous(false);
        doReturn(Collections.singletonList(
                new SurveyTargetDO().setExtKey("CODE1").setExtEmail("A@iocoder.cn").setExtName("张三")))
                .when(targetService).getUnfilledExternalTargetList(eq(survey.getId()));

        // 调用，并断言异常：包含名单外的邮箱时整体拒绝
        assertServiceException(() -> targetService.sendMailInvite(
                buildInviteReqVO(RANGE_MANUAL, "a@iocoder.cn", "c@iocoder.cn"), OWNER_ID),
                MAIL_INVITE_NOT_IN_LIST, "c@iocoder.cn");
        // 断言：没有发出邮件
        verifyNoInteractions(mailSendApi);

        // 调用：名单内的邮箱，不区分大小写
        targetService.sendMailInvite(buildInviteReqVO(RANGE_MANUAL, "a@iocoder.cn"), OWNER_ID);
        // 断言：使用名单对象自己的填报地址
        MailSendSingleToUserReqDTO reqDTO = getMailList(1).get(0);
        assertEquals(Collections.singletonList("A@iocoder.cn"), reqDTO.getToMails());
        assertEquals("https://www.iocoder.cn/survey/share/Ab12Cd34?ch=mail&k=CODE1", reqDTO.getTemplateParams().get("url"));
    }

    @Test
    public void testSendMailInvite_whitelistManualAnonymous() {
        // mock 数据
        survey.setAccessMode(SurveyAccessModeEnum.WHITELIST.getMode()).setAnonymous(true);

        // 调用，并断言异常：不能借邮箱校验试探谁填写过
        assertServiceException(() -> targetService.sendMailInvite(
                buildInviteReqVO(RANGE_MANUAL, "a@iocoder.cn"), OWNER_ID), TARGET_ANONYMOUS_NOT_ALLOWED, "手工填写邮箱");
        // 断言：没有发出邮件
        verifyNoInteractions(mailSendApi);
    }

    @Test
    public void testSendMailInvite_invalid() {
        // 调用，并断言异常
        assertServiceException(() -> targetService.sendMailInvite(buildInviteReqVO(RANGE_MANUAL, "abc"), OWNER_ID),
                MAIL_INVITE_ADDRESS_INVALID, "abc");
        assertServiceException(() -> targetService.sendMailInvite(buildInviteReqVO(RANGE_INTERNAL_UNFILLED), OWNER_ID),
                MAIL_INVITE_EMPTY);

        // 调用，并断言异常：名额已满
        when(optionQuotaService.isCollectStopped(any(), any())).thenReturn(true);
        assertServiceException(() -> targetService.sendMailInvite(
                buildInviteReqVO(RANGE_MANUAL, "a@iocoder.cn"), OWNER_ID), PUBLIC_NOT_OPEN, "问卷名额已满");

        // 调用，并断言异常：已暂停、未发布
        survey.setStatus(SurveyStatusEnum.PAUSED.getStatus());
        assertServiceException(() -> targetService.sendMailInvite(
                buildInviteReqVO(RANGE_MANUAL, "a@iocoder.cn"), OWNER_ID), SURVEY_STATUS_ERROR);
        survey.setVersion(null);
        assertServiceException(() -> targetService.sendMailInvite(
                buildInviteReqVO(RANGE_MANUAL, "a@iocoder.cn"), OWNER_ID), SURVEY_NOT_PUBLISHED);
        // 断言：没有发出邮件
        verifyNoInteractions(mailSendApi);
    }

    @Test
    public void testSendMailInvite_noPermission() {
        // mock 方法：没有读写权限
        when(permissionService.validateSurveyWritable(any(), any()))
                .thenThrow(exception(SURVEY_NO_PERMISSION));

        // 调用，并断言异常
        assertServiceException(() -> targetService.sendMailInvite(
                buildInviteReqVO(RANGE_MANUAL, "a@iocoder.cn"), OWNER_ID), SURVEY_NO_PERMISSION);
        assertServiceException(() -> targetService.sendMailInvite(buildInviteReqVO(RANGE_INTERNAL_UNFILLED), OWNER_ID),
                SURVEY_NO_PERMISSION);
        // 断言：没有查询名单，也没有发送
        verify(targetService, never()).getUnfilledUser(any());
        verifyNoInteractions(mailSendApi);
    }

    @Test
    public void testGetUnfilledCount() {
        // mock 方法
        mockUnfilledUser();
        // mock 数据
        survey.setAccessMode(SurveyAccessModeEnum.PRIVATE.getMode()).setAnonymous(false);

        // 调用
        SurveyTargetUnfilledCountRespVO respVO = targetService.getUnfilledCount(survey.getId(), OWNER_ID);
        // 断言
        assertEquals(new SurveyTargetUnfilledCountRespVO().setTargetCount(5).setFilledCount(2).setUnfilledCount(3)
                .setNoMailCount(1).setAnonymous(false), respVO);

        // 调用，并断言：公开问卷没有内部对象
        survey.setAccessMode(SurveyAccessModeEnum.PUBLIC.getMode());
        assertEquals(0, targetService.getUnfilledCount(survey.getId(), OWNER_ID).getTargetCount());
    }

    @Test
    public void testRemindUnfilled_success() {
        // mock 方法
        mockUnfilledUser();
        // mock 数据
        survey.setAccessMode(SurveyAccessModeEnum.PRIVATE.getMode())
                .setEndTime(LocalDateTime.of(2099, 12, 31, 18, 0));
        // mock 方法：站内信第 1 条失败，不影响其它人与邮件
        when(notifyMessageSendApi.sendSingleMessageToAdmin(any())).thenThrow(new IllegalStateException("模板不存在"))
                .thenReturn(1L);

        // 调用
        SurveyMailSubmitRespVO respVO = targetService.remindUnfilled(buildRemindReqVO(CHANNEL_NOTIFY, CHANNEL_MAIL), OWNER_ID);
        // 断言：站内信发给所有人，邮件只发给有邮箱的
        assertEquals(new SurveyMailSubmitRespVO(3, 0), respVO);
        verify(notifyMessageSendApi, times(3)).sendSingleMessageToAdmin(any());
        Map<String, Object> templateParams = getMailList(2).get(0).getTemplateParams();
        assertEquals("发布版标题", templateParams.get("title"));
        assertEquals("2099-12-31 18:00", templateParams.get("endTime"));
    }

    @Test
    public void testRemindUnfilled_onlyMail() {
        // mock 方法
        mockUnfilledUser();
        // mock 数据
        survey.setAccessMode(SurveyAccessModeEnum.PRIVATE.getMode());

        // 调用，并断言：没有邮箱的跳过
        assertEquals(new SurveyMailSubmitRespVO(2, 1),
                targetService.remindUnfilled(buildRemindReqVO(CHANNEL_MAIL), OWNER_ID));
        // 断言：只发送邮件
        verify(mailSendApi, times(2)).sendSingleMailToAdmin(any());
        verifyNoInteractions(notifyMessageSendApi);
    }

    @Test
    public void testRemindUnfilled_invalid() {
        // 调用，并断言异常：公开问卷没有内部对象
        assertServiceException(() -> targetService.remindUnfilled(buildRemindReqVO(CHANNEL_NOTIFY), OWNER_ID),
                TARGET_REMIND_EMPTY);

        // 调用，并断言异常：未在收集中
        survey.setStatus(SurveyStatusEnum.PAUSED.getStatus());
        assertServiceException(() -> targetService.remindUnfilled(buildRemindReqVO(CHANNEL_NOTIFY), OWNER_ID),
                SURVEY_STATUS_ERROR);
        // 断言：没有发送
        verifyNoInteractions(mailSendApi, notifyMessageSendApi);
    }

    @Test
    public void testRemindUnfilled_noPermission() {
        // mock 方法：没有读写权限
        when(permissionService.validateSurveyWritable(any(), any()))
                .thenThrow(exception(SURVEY_NO_PERMISSION));

        // 调用，并断言异常
        assertServiceException(() -> targetService.getUnfilledCount(survey.getId(), OWNER_ID), SURVEY_NO_PERMISSION);
        assertServiceException(() -> targetService.remindUnfilled(buildRemindReqVO(CHANNEL_NOTIFY), OWNER_ID),
                SURVEY_NO_PERMISSION);
        // 断言：没有查询未填员工，也没有发送
        verify(targetService, never()).getUnfilledUser(any());
        verifyNoInteractions(mailSendApi, notifyMessageSendApi);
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
        mockAfterSelect(target, () -> targetService.deleteTargetList(survey.getId(),
                Collections.singletonList(target.getId()), OWNER_ID));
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

    private SurveyTargetDO createTarget(String extKey, String name, int submitCount) {
        SurveyTargetDO target = new SurveyTargetDO().setSurveyId(survey.getId())
                .setTargetType(SurveyTargetTypeEnum.EXTERNAL.getType())
                .setSource(SurveyTargetSourceEnum.ASSIGNED.getSource())
                .setExtKey(extKey).setExtName(name)
                .setSubmitCount(submitCount);
        targetMapper.insert(target);
        return target;
    }

    @SafeVarargs
    private static MockMultipartFile buildFile(List<String>... rows) {
        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
        FesodSheet.write(outputStream).sheet("填报对象").doWrite(Arrays.asList(rows));
        return new MockMultipartFile("file", "target.xlsx", null, outputStream.toByteArray());
    }

    /**
     * 模拟 5 名应填员工中有 3 名未填：10、11 有邮箱，12 没有邮箱
     */
    private void mockUnfilledUser() {
        doReturn(new SurveyUnfilledUserRespBO(5, Arrays.asList(buildUser(10L, "a@iocoder.cn"),
                buildUser(11L, "b@iocoder.cn"), buildUser(12L, "")))).when(targetService).getUnfilledUser(any());
    }

    private SurveyMailInviteSendReqVO buildInviteReqVO(String range, String... mails) {
        return new SurveyMailInviteSendReqVO().setSurveyId(survey.getId()).setRange(range).setMails(Arrays.asList(mails));
    }

    private SurveyTargetRemindReqVO buildRemindReqVO(String... channels) {
        return new SurveyTargetRemindReqVO().setSurveyId(survey.getId())
                .setChannels(new HashSet<>(Arrays.asList(channels)));
    }

    private static AdminUserRespDTO buildUser(Long id, String email) {
        AdminUserRespDTO user = new AdminUserRespDTO();
        user.setId(id);
        user.setNickname("用户" + id);
        user.setEmail(email);
        return user;
    }

    private List<MailSendSingleToUserReqDTO> getMailList(int count) {
        ArgumentCaptor<MailSendSingleToUserReqDTO> captor = ArgumentCaptor.forClass(MailSendSingleToUserReqDTO.class);
        verify(mailSendApi, times(count)).sendSingleMailToAdmin(captor.capture());
        return captor.getAllValues();
    }

}
