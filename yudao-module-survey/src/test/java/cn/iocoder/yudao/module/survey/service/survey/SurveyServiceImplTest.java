package cn.iocoder.yudao.module.survey.service.survey;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.exception.ErrorCode;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.survey.*;
import cn.iocoder.yudao.module.survey.dal.dataobject.answer.SurveyAnswerDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.group.SurveyGroupDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyOptionQuotaDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyPermissionDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyTargetDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyVersionDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.webhook.SurveyWebhookLogDO;
import cn.iocoder.yudao.module.survey.dal.mysql.answer.SurveyAnswerMapper;
import cn.iocoder.yudao.module.survey.dal.mysql.group.SurveyGroupMapper;
import cn.iocoder.yudao.module.survey.dal.mysql.survey.SurveyMapper;
import cn.iocoder.yudao.module.survey.dal.mysql.survey.SurveyOptionQuotaMapper;
import cn.iocoder.yudao.module.survey.dal.mysql.survey.SurveyPermissionMapper;
import cn.iocoder.yudao.module.survey.dal.mysql.survey.SurveyTargetMapper;
import cn.iocoder.yudao.module.survey.dal.mysql.survey.SurveyVersionMapper;
import cn.iocoder.yudao.module.survey.dal.mysql.webhook.SurveyWebhookLogMapper;
import cn.iocoder.yudao.module.survey.enums.answer.SurveyAnswerStatusEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyAccessModeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyPermissionLevelEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyQuotaFullStrategyEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyResultTypeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyStatusEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyTargetSourceEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyTargetTypeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyViewTypeEnum;
import cn.iocoder.yudao.module.survey.enums.webhook.SurveyWebhookEventEnum;
import cn.iocoder.yudao.module.survey.enums.webhook.SurveyWebhookLogStatusEnum;
import cn.iocoder.yudao.module.survey.enums.webhook.SurveyWebhookPresetEnum;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveySlot;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveySlotKeyUtils;
import cn.iocoder.yudao.module.survey.service.group.SurveyGroupServiceImpl;
import cn.iocoder.yudao.module.survey.service.template.SurveyTemplateService;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import com.baomidou.mybatisplus.core.toolkit.support.SFunction;
import jakarta.annotation.Resource;
import org.apache.ibatis.annotations.Mapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.AdditionalAnswers;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import javax.sql.DataSource;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.survey.enums.ErrorCodeConstants.*;
import static cn.iocoder.yudao.module.survey.service.survey.SurveyTestData.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * {@link SurveyServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import({SurveyServiceImpl.class, SurveyPermissionServiceImpl.class, SurveyGroupServiceImpl.class,
        SurveyVersionServiceImpl.class, SurveyTestData.TenantConfiguration.class})
public class SurveyServiceImplTest extends BaseDbUnitTest {

    @Resource
    private SurveyServiceImpl surveyService;
    @Resource
    private SurveyGroupServiceImpl groupService;
    @Resource
    private SurveyMapper surveyMapper;
    @Resource
    private SurveyVersionMapper versionMapper;
    @Resource
    private SurveyGroupMapper groupMapper;
    @Resource
    private SurveyPermissionMapper permissionMapper;
    @Resource
    private SurveyOptionQuotaMapper optionQuotaMapper;
    @Resource
    private SurveyAnswerMapper answerMapper;
    @Resource
    private SurveyWebhookLogMapper webhookLogMapper;
    @Resource
    private SurveyTargetMapper targetMapper;

    @Resource
    private PlatformTransactionManager transactionManager;
    @Resource
    private DataSource dataSource;

    @MockitoBean
    private SurveyTemplateService templateService;
    @MockitoBean
    private SurveyMessageService messageService;
    @MockitoBean
    private PermissionApi permissionApi;
    @MockitoBean
    private AdminUserApi adminUserApi;

    @BeforeEach
    public void setUp() {
        initContext();
    }

    @AfterEach
    public void tearDown() {
        clearContext();
    }

    @Test
    public void testCreateSurvey_success() {
        // 调用
        Long id = surveyService.createSurvey(OWNER_ID, new SurveyCreateReqVO().setTitle("新问卷")
                .setTags(Arrays.asList("客户", "客户", "年度")));
        // 断言
        SurveyDO survey = surveyMapper.selectById(id);
        assertTrue(survey.getCode().matches("[0-9a-zA-Z]{8,10}"));
        assertEquals(OWNER_ID, survey.getOwnerId());
        assertEquals(TENANT_ID, survey.getTenantId());
        assertEquals(Arrays.asList("客户", "年度"), survey.getTags());
        assertEquals(SurveyStatusEnum.DRAFT.getStatus(), survey.getStatus());
        assertNull(survey.getGroupId());
        assertNull(survey.getVersion());
        // 断言：内容补全默认样式，设置写入默认值
        assertNotNull(survey.getContent().getStyle().getPrimaryColor());
        assertEquals(SurveyAccessModeEnum.PUBLIC.getMode(), survey.getAccessMode());
        assertEquals(SurveyResultTypeEnum.THANKS.getType(), survey.getCollect().getResultType());
        assertTrue(survey.getWebhooks().isEmpty());
        assertTrue(survey.getPublicQueries().isEmpty());
    }

    @Test
    public void testCreateSurvey_codeUsed() {
        // mock 方法：前 2 次生成的短码已被其他租户使用
        SurveyMapper mapper = mock(SurveyMapper.class, AdditionalAnswers.delegatesTo(surveyMapper));
        doReturn(1L, 1L, 0L).when(mapper).selectCount(any(SFunction.class), any());
        ReflectionTestUtils.setField(surveyService, "surveyMapper", mapper);
        try {
            // 调用
            Long id = surveyService.createSurvey(OWNER_ID, new SurveyCreateReqVO().setTitle("新问卷"));
            // 断言：换用未使用的短码
            assertNotNull(surveyMapper.selectById(id).getCode());
            verify(mapper, times(3)).selectCount(any(SFunction.class), any());

            // mock 方法：短码始终已被使用
            doReturn(1L).when(mapper).selectCount(any(SFunction.class), any());

            // 调用，并断言异常
            assertServiceException(() -> surveyService.createSurvey(OWNER_ID, new SurveyCreateReqVO().setTitle("新问卷")),
                    SURVEY_CODE_GENERATE_FAIL);
        } finally {
            ReflectionTestUtils.setField(surveyService, "surveyMapper", surveyMapper);
        }
    }

    @Test
    public void testUpdateSurvey_anonymousLocked() {
        // mock 数据：只有一份作废答卷，且已被删除
        Long id = createSurvey(buildSurvey());
        SurveyAnswerDO answer = buildAnswer(id, SurveyAnswerStatusEnum.INVALID);
        answerMapper.insert(answer);
        answerMapper.deleteById(answer.getId());

        // 准备参数
        SurveyUpdateReqVO reqVO = buildUpdateReqVO(id).setAnonymous(true);

        // 调用，并断言异常
        assertServiceException(() -> surveyService.updateSurvey(OWNER_ID, reqVO), SURVEY_ANONYMOUS_LOCKED);
        // 断言：匿名设置已锁定
        assertEquals(Collections.singleton(id), surveyService.getAnonymousLockedSurveyIds(Collections.singleton(id)));
    }

    @Test
    public void testUpdateSurvey_anonymousChangeable() {
        // mock 数据
        Long id = createSurvey(buildSurvey());

        // 调用，并断言
        surveyService.updateSurvey(OWNER_ID, buildUpdateReqVO(id).setAnonymous(true));
        SurveyDO survey = surveyMapper.selectById(id);
        assertTrue(survey.getAnonymous());
    }

    @Test
    public void testCreateSurveyFromTemplate() {
        // 准备参数
        SurveyCreateFromTemplateReqVO reqVO = new SurveyCreateFromTemplateReqVO().setTitle("来自模板").setTemplateId(1L);
        // mock 方法
        when(templateService.getEnableTemplateSchema(eq(1L))).thenReturn(buildSchema());

        // 调用
        Long id = surveyService.createSurveyFromTemplate(OWNER_ID, reqVO);
        // 断言
        SurveyDO survey = surveyMapper.selectById(id);
        assertEquals("来自模板", survey.getTitle());
        assertEquals(buildSchema().getQuestions(), survey.getContent().getQuestions());
    }

    @Test
    public void testUpdateSurvey_anonymousPublicQuery() {
        // mock 数据：已启用公开查询
        Long id = createSurvey(buildSurvey().setPublicQueries(buildPublicQueries(true)));

        // 调用，并断言异常
        assertServiceException(() -> surveyService.updateSurvey(OWNER_ID, buildUpdateReqVO(id).setAnonymous(true)),
                SETTING_ANONYMOUS_NOT_ALLOWED, "公开查询，请先停用");
        // 断言：匿名设置没有变化
        SurveyDO survey = surveyMapper.selectById(id);
        assertFalse(survey.getAnonymous());

        // mock 数据：停用公开查询
        surveyMapper.updateById(new SurveyDO().setId(id)
                .setPublicQueries(buildPublicQueries(false)));

        // 调用：重新切换
        surveyService.updateSurvey(OWNER_ID, buildUpdateReqVO(id).setAnonymous(true));
        // 断言
        assertTrue(surveyMapper.selectById(id).getAnonymous());
    }

    @Test
    public void testUpdateSurvey_anonymousVote() {
        // mock 数据：已公开投票结果
        Long id = createSurvey(buildSurvey().setCollect(
                new SurveyDO.Collect().setResultType(SurveyResultTypeEnum.VOTE.getType())));

        // 调用，并断言异常
        assertServiceException(() -> surveyService.updateSurvey(OWNER_ID, buildUpdateReqVO(id).setAnonymous(true)),
                SETTING_ANONYMOUS_NOT_ALLOWED, "公开投票结果，请先关闭公开投票");
        // 断言：匿名设置没有变化
        SurveyDO survey = surveyMapper.selectById(id);
        assertFalse(survey.getAnonymous());

        // mock 数据：改为感谢语
        surveyMapper.updateById(new SurveyDO().setId(id).setCollect(
                new SurveyDO.Collect().setResultType(SurveyResultTypeEnum.THANKS.getType())));

        // 调用：重新切换
        surveyService.updateSurvey(OWNER_ID, buildUpdateReqVO(id).setAnonymous(true));
        // 断言
        assertTrue(surveyMapper.selectById(id).getAnonymous());
    }

    @Test
    public void testUpdateSurvey_tags() {
        // mock 数据
        Long id = createSurvey(buildSurvey());

        // 调用，并断言
        surveyService.updateSurvey(OWNER_ID, buildUpdateReqVO(id).setTags(Collections.singletonList("重点")));
        SurveyDO survey = surveyMapper.selectById(id);
        assertEquals(Collections.singletonList("重点"), survey.getTags());
    }

    @Test
    public void testUpdateSurvey_group() {
        // mock 数据：可编辑的协作者
        Long groupId = createGroup("公共分组");
        Long id = createSurvey(buildSurvey());
        createPermission(id, SurveyPermissionLevelEnum.WRITE);

        // 调用，并断言：协作者可以设置分组
        surveyService.updateSurvey(OTHER_USER_ID, buildUpdateReqVO(id).setGroupId(groupId));
        assertEquals(groupId, surveyMapper.selectById(id).getGroupId());

        // 调用，并断言：协作者可以移到未分组
        surveyService.updateSurvey(OTHER_USER_ID, buildUpdateReqVO(id).setGroupId(null));
        assertNull(surveyMapper.selectById(id).getGroupId());

        // 调用，并断言异常：分组不存在
        assertServiceException(() -> surveyService.updateSurvey(OWNER_ID, buildUpdateReqVO(id).setGroupId(groupId + 1)),
                GROUP_NOT_EXISTS);
    }

    @Test
    public void testUpdateSurveyListGroupId() {
        // mock 数据：一份读写，一份只读
        Long groupId = createGroup("公共分组");
        Long writeId = createSurvey(buildSurvey());
        createPermission(writeId, SurveyPermissionLevelEnum.WRITE);
        Long readId = createSurvey(buildSurvey());
        createPermission(readId, SurveyPermissionLevelEnum.READ);

        // 调用，并断言异常：分组不存在
        assertServiceException(() -> surveyService.updateSurveyListGroupId(OWNER_ID, Collections.singleton(writeId), groupId + 1),
                GROUP_NOT_EXISTS);

        // 调用，并断言异常：任意一份不存在
        assertServiceException(() -> surveyService.updateSurveyListGroupId(OWNER_ID, Arrays.asList(writeId, -1L), groupId),
                SURVEY_NOT_EXISTS);

        // 调用，并断言：没有选择问卷时直接返回
        surveyService.updateSurveyListGroupId(OWNER_ID, Collections.emptyList(), groupId);

        // 调用，并断言异常：任意一份没有编辑权限
        assertServiceException(() -> surveyService.updateSurveyListGroupId(OTHER_USER_ID, Arrays.asList(writeId, readId), groupId),
                SURVEY_NO_PERMISSION);
        // 断言：整批都不移动
        assertNull(surveyMapper.selectById(writeId).getGroupId());

        // 调用，并断言：可编辑的协作者移动
        surveyService.updateSurveyListGroupId(OTHER_USER_ID, Collections.singleton(writeId), groupId);
        assertEquals(groupId, surveyMapper.selectById(writeId).getGroupId());
        assertNull(surveyMapper.selectById(readId).getGroupId());

        // 调用，并断言：负责人移到未分组
        surveyService.updateSurveyListGroupId(OWNER_ID, Arrays.asList(writeId, readId), null);
        assertNull(surveyMapper.selectById(writeId).getGroupId());
    }

    @Test
    public void testUpdateSurveyListGroupId_admin() {
        // mock 数据
        Long groupId = createGroup("公共分组");
        Long id = createSurvey(buildSurvey());
        // mock 方法：租户管理员，不是负责人与协作者
        when(permissionApi.hasAnyRoles(eq(OTHER_USER_ID), any(String[].class))).thenReturn(true);

        // 调用
        surveyService.updateSurveyListGroupId(OTHER_USER_ID, Collections.singleton(id), groupId);
        // 断言
        assertEquals(groupId, surveyMapper.selectById(id).getGroupId());
    }

    @Test
    public void testUpdateSurvey_transferredConcurrently() {
        // mock 数据
        Long id = createSurvey(buildSurvey());
        Long groupId = createGroup("公共分组");
        // mock 方法
        when(adminUserApi.getUser(OTHER_USER_ID)).thenReturn(new AdminUserRespDTO().setId(OTHER_USER_ID)
                .setStatus(CommonStatusEnum.ENABLE.getStatus()));

        // 调用，并断言：转交提交后，原负责人的修改不再生效
        assertRejectedAfterCommit(() -> surveyService.transferSurveyOwner(OWNER_ID,
                        new SurveyTransferOwnerReqVO().setId(id).setNewOwnerId(OTHER_USER_ID)
                                .setKeepCollaborator(false)),
                () -> surveyService.updateSurvey(OWNER_ID, buildUpdateReqVO(id).setGroupId(groupId)),
                SURVEY_NO_PERMISSION);
        // 断言
        SurveyDO survey = surveyMapper.selectById(id);
        assertEquals(OTHER_USER_ID, survey.getOwnerId());
        assertNull(survey.getGroupId());
    }

    @Test
    public void testTransferSurveyOwner() {
        // mock 数据
        Long groupId = createGroup("公共分组");
        Long id = createSurvey(buildSurvey().setGroupId(groupId));
        permissionMapper.insert(new SurveyPermissionDO().setSurveyId(id).setUserId(OTHER_USER_ID)
                .setLevel(SurveyPermissionLevelEnum.WRITE.getLevel()));
        when(adminUserApi.getUser(OTHER_USER_ID)).thenReturn(new AdminUserRespDTO().setId(OTHER_USER_ID)
                .setStatus(CommonStatusEnum.ENABLE.getStatus()));

        // 调用
        surveyService.transferSurveyOwner(OWNER_ID, new SurveyTransferOwnerReqVO().setId(id)
                .setNewOwnerId(OTHER_USER_ID).setKeepCollaborator(true));
        // 断言：新负责人不再是协作者，原负责人保留为协作者，分组保持不变
        SurveyDO survey = surveyMapper.selectById(id);
        assertEquals(OTHER_USER_ID, survey.getOwnerId());
        assertEquals(groupId, survey.getGroupId());
        List<SurveyPermissionDO> collaborators = permissionMapper.selectList(SurveyPermissionDO::getSurveyId, id);
        assertEquals(Collections.singletonList(OWNER_ID), convertList(collaborators, SurveyPermissionDO::getUserId));
        assertEquals(SurveyPermissionLevelEnum.WRITE.getLevel(), collaborators.get(0).getLevel());
        verify(messageService).sendTransferOwnerMessage(OTHER_USER_ID, OWNER_ID, survey.getTitle());
    }

    @Test
    public void testResumeSurvey_anonymousNotPublished() {
        // mock 数据：线上版本为实名，暂停后改为匿名
        Long id = createSurvey(buildSurvey().setStatus(SurveyStatusEnum.PAUSED.getStatus()).setAnonymous(true));
        SurveyVersionDO version = createVersion(id);
        surveyMapper.updateById(new SurveyDO().setId(id).setVersion(version.getVersion()));

        // 调用，并断言异常
        assertServiceException(() -> surveyService.resumeSurvey(OWNER_ID, id), SURVEY_ANONYMOUS_NOT_PUBLISHED);
    }

    @Test
    public void testResumeSurvey_success() {
        // mock 数据
        Long id = createPausedSurvey();

        // 调用
        surveyService.resumeSurvey(OWNER_ID, id);
        // 断言
        assertEquals(SurveyStatusEnum.COLLECTING.getStatus(), surveyMapper.selectById(id).getStatus());
    }

    @Test
    public void testResumeSurvey_changedConcurrently() {
        // mock 数据
        Long anonymousId = createPausedSurvey();
        Long publishedId = createPausedSurvey();

        // 调用，并断言：匿名设置先被修改，不能恢复
        assertRejectedAfterCommit(
                () -> surveyService.updateSurvey(OWNER_ID, buildUpdateReqVO(anonymousId).setAnonymous(true)),
                () -> surveyService.resumeSurvey(OWNER_ID, anonymousId), SURVEY_ANONYMOUS_NOT_PUBLISHED);

        // 调用，并断言：线上版本先被切换，不能恢复
        assertRejectedAfterCommit(
                () -> surveyMapper.updateById(new SurveyDO().setId(publishedId).setVersion(-1)),
                () -> surveyService.resumeSurvey(OWNER_ID, publishedId), SURVEY_NOT_PUBLISHED);
        // 断言：仍为暂停
        assertEquals(SurveyStatusEnum.PAUSED.getStatus(), surveyMapper.selectById(anonymousId).getStatus());
        assertEquals(SurveyStatusEnum.PAUSED.getStatus(), surveyMapper.selectById(publishedId).getStatus());
    }

    @Test
    public void testCopySurvey() {
        // mock 数据：设置含密码、渠道、推送与公开查询
        SurveyDO source = buildSurvey().setStatus(SurveyStatusEnum.COLLECTING.getStatus()).setVersion(3)
                .setAnswerCount(5).setViewCount(9).setAccessMode(SurveyAccessModeEnum.PASSWORD.getMode())
                .setCollect(new SurveyDO.Collect().setPassword("abc123")
                        .setResultType(SurveyResultTypeEnum.THANKS.getType()).setResultMessage("感谢"))
                .setChannels(Collections.singletonList(new SurveyDO.Channel().setCode("wechat").setName("公众号")))
                .setWebhooks(Collections.singletonList(new SurveyDO.Webhook().setId("w_1").setSecret("SEC123")))
                .setPublicQueries(buildPublicQueries(true));
        Long id = createSurvey(source);
        createQuota(id, SurveySlotKeyUtils.option("q_1", "o_yes"));

        // 调用
        Long newId = surveyService.copySurvey(OWNER_ID, id);
        // 断言：主档
        SurveyDO copy = surveyMapper.selectById(newId);
        assertEquals("满意度调查 - 副本", copy.getTitle());
        assertNotEquals(source.getCode(), copy.getCode());
        assertEquals(SurveyStatusEnum.DRAFT.getStatus(), copy.getStatus());
        assertNull(copy.getVersion());
        assertEquals(0, copy.getAnswerCount());
        assertEquals(0, copy.getViewCount());
        // 断言：内容一致
        assertEquals(surveyMapper.selectById(id).getContent(), copy.getContent());
        // 断言：密码、推送与公开查询不复制
        assertNull(copy.getCollect().getPassword());
        assertEquals("感谢", copy.getCollect().getResultMessage());
        assertEquals("wechat", copy.getChannels().get(0).getCode());
        assertTrue(copy.getWebhooks().isEmpty());
        assertTrue(copy.getPublicQueries().isEmpty());
        // 断言：名额从 0 开始占用
        List<SurveyOptionQuotaDO> quotas = optionQuotaMapper.selectList(SurveyOptionQuotaDO::getSurveyId, newId);
        assertEquals(1, quotas.size());
        assertEquals("q_1", quotas.get(0).getQuestionKey());
        assertEquals("o_yes", quotas.get(0).getItemKey());
        assertEquals(10, quotas.get(0).getLimitCount());
        assertEquals(0, quotas.get(0).getUsedCount());
    }

    @Test
    public void testCopySurvey_collaborator() {
        // mock 数据
        Long groupId = createGroup("公共分组");
        Long id = createSurvey(buildSurvey().setGroupId(groupId));
        createPermission(id, SurveyPermissionLevelEnum.WRITE);

        // 调用
        Long newId = surveyService.copySurvey(OTHER_USER_ID, id);
        // 断言：继承原问卷的分组
        SurveyDO copy = surveyMapper.selectById(newId);
        assertEquals(OTHER_USER_ID, copy.getOwnerId());
        assertEquals(groupId, copy.getGroupId());
    }

    @Test
    public void testDeleteSurvey_collecting() {
        Long id = createSurvey(buildSurvey().setStatus(SurveyStatusEnum.COLLECTING.getStatus()));
        assertServiceException(() -> surveyService.deleteSurvey(OWNER_ID, id), SURVEY_DELETE_FAIL_COLLECTING);
    }

    @Test
    public void testPauseSurvey_viewDataCollaborator() {
        // mock 数据：只读的协作者
        Long id = createSurvey(buildSurvey().setStatus(SurveyStatusEnum.COLLECTING.getStatus()));
        permissionMapper.insert(new SurveyPermissionDO().setSurveyId(id).setUserId(OTHER_USER_ID)
                .setLevel(SurveyPermissionLevelEnum.READ.getLevel()));

        // 调用，并断言异常
        assertThrows(ServiceException.class, () -> surveyService.pauseSurvey(OTHER_USER_ID, id));
        // 断言：仍在收集中
        assertEquals(SurveyStatusEnum.COLLECTING.getStatus(), surveyMapper.selectById(id).getStatus());
    }

    @Test
    public void testDeleteSurvey_collaborator() {
        // mock 数据：读写的协作者
        Long id = createSurvey(buildSurvey());
        permissionMapper.insert(new SurveyPermissionDO().setSurveyId(id).setUserId(OTHER_USER_ID)
                .setLevel(SurveyPermissionLevelEnum.WRITE.getLevel()));

        // 调用，并断言异常
        assertThrows(ServiceException.class, () -> surveyService.deleteSurvey(OTHER_USER_ID, id));
        // 断言：问卷未移入回收站
        assertEquals(SurveyStatusEnum.DRAFT.getStatus(), surveyMapper.selectById(id).getStatus());
    }

    @Test
    public void testChangeStatus_transferredConcurrently() {
        // mock 数据：收集中、已暂停、草稿各一份
        Long collectingId = createSurvey(buildSurvey().setStatus(SurveyStatusEnum.COLLECTING.getStatus()));
        Long pausedId = createPausedSurvey();
        Long draftId = createSurvey(buildSurvey());

        // 调用，并断言：转交提交后，原负责人不能再暂停、恢复收集或删除
        assertRejectedAfterCommit(() -> updateOwner(collectingId),
                () -> surveyService.pauseSurvey(OWNER_ID, collectingId), SURVEY_NO_PERMISSION);
        assertRejectedAfterCommit(() -> updateOwner(pausedId),
                () -> surveyService.resumeSurvey(OWNER_ID, pausedId), SURVEY_NO_PERMISSION);
        assertRejectedAfterCommit(() -> updateOwner(draftId),
                () -> surveyService.deleteSurvey(OWNER_ID, draftId), SURVEY_NO_PERMISSION);
        // 断言：状态没有变化
        assertEquals(SurveyStatusEnum.COLLECTING.getStatus(), surveyMapper.selectById(collectingId).getStatus());
        assertEquals(SurveyStatusEnum.PAUSED.getStatus(), surveyMapper.selectById(pausedId).getStatus());
        assertEquals(SurveyStatusEnum.DRAFT.getStatus(), surveyMapper.selectById(draftId).getStatus());
    }

    @Test
    public void testChangeStatus_statusError() {
        // mock 数据
        Long draftId = createSurvey(buildSurvey());
        Long collectingId = createPausedSurvey();
        surveyService.resumeSurvey(OWNER_ID, collectingId);

        // 调用，并断言异常：未在收集中不能暂停，收集中不能重复恢复
        assertServiceException(() -> surveyService.pauseSurvey(OWNER_ID, draftId), SURVEY_STATUS_ERROR);
        assertServiceException(() -> surveyService.resumeSurvey(OWNER_ID, collectingId), SURVEY_STATUS_ERROR);

        // 调用：暂停
        surveyService.pauseSurvey(OWNER_ID, collectingId);
        // 断言
        assertEquals(SurveyStatusEnum.PAUSED.getStatus(), surveyMapper.selectById(collectingId).getStatus());
    }

    @Test
    public void testDeleteAndRestoreSurvey() {
        // mock 数据
        Long id = createSurvey(buildSurvey());

        // 调用：移入回收站
        surveyService.deleteSurvey(OWNER_ID, id);
        // 断言：没有删除，只改为回收站状态
        assertEquals(SurveyStatusEnum.RECYCLED.getStatus(), surveyMapper.selectById(id).getStatus());
        assertEquals(Collections.singletonList(id), getRecycleIds(OWNER_ID));

        // 调用，并断言：其他用户看不到
        assertTrue(getRecycleIds(OTHER_USER_ID).isEmpty());

        // 调用，并断言异常：其他用户不能恢复
        assertServiceException(() -> surveyService.restoreSurvey(OTHER_USER_ID, id), SURVEY_NO_PERMISSION);

        // mock 数据：切换到其他租户
        TenantContextHolder.setTenantId(OTHER_TENANT_ID);

        // 调用，并断言：其他租户看不到
        assertTrue(getRecycleIds(OWNER_ID).isEmpty());

        // 调用，并断言异常：其他租户不能恢复或彻底删除
        assertServiceException(() -> surveyService.restoreSurvey(OWNER_ID, id), SURVEY_NOT_IN_RECYCLE);
        assertServiceException(() -> surveyService.deleteSurveyPermanently(OWNER_ID, id, "满意度调查"), SURVEY_NOT_IN_RECYCLE);

        // mock 数据：切换回本租户
        TenantContextHolder.setTenantId(TENANT_ID);

        // 调用：恢复
        surveyService.restoreSurvey(OWNER_ID, id);
        // 断言：从未发布的恢复为草稿
        assertEquals(SurveyStatusEnum.DRAFT.getStatus(), surveyMapper.selectById(id).getStatus());

        // 调用，并断言异常：不能重复恢复
        assertServiceException(() -> surveyService.restoreSurvey(OWNER_ID, id), SURVEY_NOT_IN_RECYCLE);
    }

    @Test
    public void testRestoreSurvey_published() {
        // mock 数据：发布过的问卷
        Long id = createPausedSurvey();
        surveyService.deleteSurvey(OWNER_ID, id);

        // 调用
        surveyService.restoreSurvey(OWNER_ID, id);
        // 断言：恢复为已暂停
        assertEquals(SurveyStatusEnum.PAUSED.getStatus(), surveyMapper.selectById(id).getStatus());
    }

    @Test
    public void testRecycledSurvey_hidden() {
        // mock 数据：发布过、有协作者的问卷，移入回收站
        Long id = createPausedSurvey();
        createPermission(id, SurveyPermissionLevelEnum.WRITE);
        surveyService.deleteSurvey(OWNER_ID, id);

        // 调用，并断言：各列表都不展示
        assertTrue(getPageIds(OWNER_ID, SurveyViewTypeEnum.OWNED).isEmpty());
        assertTrue(getPageIds(OWNER_ID, SurveyViewTypeEnum.ALL).isEmpty());
        assertTrue(getPageIds(OTHER_USER_ID, SurveyViewTypeEnum.COLLABORATED).isEmpty());
        assertTrue(surveyService.getRecentSurveyList(OWNER_ID, null, 10).isEmpty());
        assertTrue(surveyService.getSurveyList(Collections.singleton(id)).isEmpty());
        assertEquals(0L, surveyService.getSurveyStatusCount(OWNER_ID, buildPageReqVO(SurveyViewTypeEnum.OWNED)).getTotal());

        // 调用，并断言异常：负责人也不能查看或操作
        assertServiceException(() -> surveyService.getSurvey(OWNER_ID, id), SURVEY_NOT_EXISTS);
        assertServiceException(() -> surveyService.updateSurvey(OWNER_ID, buildUpdateReqVO(id)), SURVEY_NOT_EXISTS);
        assertServiceException(() -> surveyService.copySurvey(OWNER_ID, id), SURVEY_NOT_EXISTS);
        assertServiceException(() -> surveyService.resumeSurvey(OWNER_ID, id), SURVEY_NOT_EXISTS);
        assertServiceException(() -> surveyService.deleteSurvey(OWNER_ID, id), SURVEY_NOT_EXISTS);
        assertServiceException(() -> surveyService.updateSurveyListGroupId(OWNER_ID, Collections.singleton(id), null),
                SURVEY_NOT_EXISTS);
    }

    @Test
    public void testDeleteSurveyPermanently() {
        // mock 数据
        Long id = createSurveyWithRelations();
        Long otherId = createSurveyWithRelations();
        surveyService.deleteSurvey(OWNER_ID, id);

        // 调用，并断言异常：标题不一致
        assertServiceException(() -> surveyService.deleteSurveyPermanently(OWNER_ID, id, "错误标题"), SURVEY_PURGE_TITLE_NOT_MATCH);

        // 调用
        surveyService.deleteSurveyPermanently(OWNER_ID, id, "满意度调查");
        // 断言：主档与关联数据均逻辑删除，其他问卷不受影响
        assertPermanentlyDeleted(id);
        assertNotNull(surveyMapper.selectById(otherId));
        assertRelationCount(otherId, 1);
    }

    @Test
    public void testDeleteSurveyPermanently_deletedAnswer() {
        // mock 数据：答卷此前已被逻辑删除
        Long id = createSurveyWithRelations();
        answerMapper.deleteById(answerMapper.selectOne(SurveyAnswerDO::getSurveyId, id).getId());
        surveyService.deleteSurvey(OWNER_ID, id);

        // 调用
        surveyService.deleteSurveyPermanently(OWNER_ID, id, "满意度调查");
        // 断言：此前已删除的答卷不影响清除
        assertPermanentlyDeleted(id);

        // 调用，并断言异常：不能恢复，也不能重复清除
        assertServiceException(() -> surveyService.restoreSurvey(OWNER_ID, id), SURVEY_NOT_IN_RECYCLE);
        assertServiceException(() -> surveyService.deleteSurveyPermanently(OWNER_ID, id, "满意度调查"),
                SURVEY_NOT_IN_RECYCLE);
    }

    @Test
    public void testGetSurveyPage_viewType() {
        // mock 数据：负责、协作、无关、其他租户各一个
        Long ownedId = createSurvey(buildSurvey());
        Long collaboratedId = createSurvey(buildSurvey().setOwnerId(OTHER_USER_ID));
        permissionMapper.insert(new SurveyPermissionDO().setSurveyId(collaboratedId).setUserId(OWNER_ID)
                .setLevel(SurveyPermissionLevelEnum.WRITE.getLevel()));
        Long strangerId = createSurvey(buildSurvey().setOwnerId(OTHER_USER_ID));
        TenantContextHolder.setTenantId(OTHER_TENANT_ID);
        createSurvey(buildSurvey());
        TenantContextHolder.setTenantId(TENANT_ID);

        // 调用，并断言
        assertEquals(Collections.singletonList(ownedId), getPageIds(OWNER_ID, SurveyViewTypeEnum.OWNED));
        assertEquals(Collections.singletonList(collaboratedId), getPageIds(OWNER_ID, SurveyViewTypeEnum.COLLABORATED));
        assertEquals(Arrays.asList(collaboratedId, ownedId), getPageIds(OWNER_ID, SurveyViewTypeEnum.ALL));

        // mock 方法：管理员
        when(permissionApi.hasAnyRoles(eq(OWNER_ID), any(String[].class))).thenReturn(true);

        // 调用，并断言：管理员可见全部
        assertEquals(Arrays.asList(strangerId, collaboratedId, ownedId), getPageIds(OWNER_ID, SurveyViewTypeEnum.ALL));

        // 调用，并断言：不返回大字段
        SurveyDO survey = surveyService.getSurveyPage(OWNER_ID, buildPageReqVO(SurveyViewTypeEnum.OWNED))
                .getList().get(0);
        assertNull(survey.getContent());
        assertNull(survey.getCollect());
        assertNull(survey.getWebhooks());
        assertNull(survey.getPublicQueries());
    }

    @Test
    public void testGetSurveyPage_groupAndTag() {
        // mock 数据
        Long parentId = createGroup("上级");
        SurveyGroupDO child = new SurveyGroupDO().setParentId(parentId).setName("下级").setSort(0);
        groupMapper.insert(child);
        Long id = createSurvey(buildSurvey().setGroupId(child.getId()).setTags(Arrays.asList("客户", "年度")));
        Long ungroupedId = createSurvey(buildSurvey().setTags(Collections.singletonList("客户满意")));

        // 调用，并断言：按上级分组查询时包含下级
        SurveyPageReqVO reqVO = buildPageReqVO(SurveyViewTypeEnum.OWNED).setGroupId(parentId);
        assertEquals(Collections.singletonList(id), convertList(surveyService.getSurveyPage(OWNER_ID, reqVO).getList(), SurveyDO::getId));

        // 调用，并断言：标签按完整匹配
        reqVO = buildPageReqVO(SurveyViewTypeEnum.OWNED).setTag("客户");
        assertEquals(Collections.singletonList(id), convertList(surveyService.getSurveyPage(OWNER_ID, reqVO).getList(), SurveyDO::getId));

        // 调用，并断言：只查未分组的
        reqVO = buildPageReqVO(SurveyViewTypeEnum.OWNED).setGroupId(SurveyPageReqVO.GROUP_ID_UNGROUPED);
        assertEquals(Collections.singletonList(ungroupedId), convertList(surveyService.getSurveyPage(OWNER_ID, reqVO).getList(), SurveyDO::getId));

        // 调用，并断言：分组不存在时查无结果，不会退化为查询全部
        reqVO = buildPageReqVO(SurveyViewTypeEnum.OWNED).setGroupId(child.getId() + 1);
        assertTrue(surveyService.getSurveyPage(OWNER_ID, reqVO).getList().isEmpty());
        assertEquals(0L, surveyService.getSurveyStatusCount(OWNER_ID, reqVO).getTotal());
    }

    @Test
    public void testGetSurveyPage_groupAllViews() {
        // mock 数据：负责人与协作者共用同一个分组
        Long groupId = createGroup("公共分组");
        Long groupedId = createSurvey(buildSurvey().setGroupId(groupId));
        createPermission(groupedId, SurveyPermissionLevelEnum.WRITE);
        Long ungroupedId = createSurvey(buildSurvey());
        createPermission(ungroupedId, SurveyPermissionLevelEnum.WRITE);
        Long recycledId = createSurvey(buildSurvey().setGroupId(groupId));
        surveyService.deleteSurvey(OWNER_ID, recycledId);
        Long recycledUngroupedId = createSurvey(buildSurvey());
        surveyService.deleteSurvey(OWNER_ID, recycledUngroupedId);

        // 调用，并断言：各视图都按分组筛选
        assertGroupPage(OWNER_ID, SurveyViewTypeEnum.OWNED, groupId, groupedId, ungroupedId);
        assertGroupPage(OTHER_USER_ID, SurveyViewTypeEnum.COLLABORATED, groupId, groupedId, ungroupedId);
        assertGroupPage(OTHER_USER_ID, SurveyViewTypeEnum.ALL, groupId, groupedId, ungroupedId);
        assertGroupPage(OWNER_ID, SurveyViewTypeEnum.RECYCLE, groupId, recycledId, recycledUngroupedId);

        // 调用，并断言：状态数量同样按分组筛选
        assertEquals(1L, surveyService.getSurveyStatusCount(OTHER_USER_ID,
                buildPageReqVO(SurveyViewTypeEnum.COLLABORATED).setGroupId(groupId)).getTotal());
    }

    @Test
    public void testGetSurveyCountMapByGroupId() {
        // mock 数据：两个负责人各一份，另有未分组、回收站内的问卷
        Long groupId = createGroup("公共分组");
        createSurvey(buildSurvey().setGroupId(groupId));
        createSurvey(buildSurvey().setGroupId(groupId).setOwnerId(OTHER_USER_ID));
        createSurvey(buildSurvey());
        surveyService.deleteSurvey(OWNER_ID, createSurvey(buildSurvey().setGroupId(groupId)));

        // 调用，并断言
        assertEquals(Collections.singletonMap(groupId, 2), surveyService.getSurveyCountMapByGroupId());
    }

    @Test
    public void testGetSurveyStatusCount() {
        // mock 数据
        createSurvey(buildSurvey());
        createSurvey(buildSurvey().setStatus(SurveyStatusEnum.COLLECTING.getStatus()));
        createSurvey(buildSurvey().setStatus(SurveyStatusEnum.PAUSED.getStatus()));
        createSurvey(buildSurvey().setStatus(SurveyStatusEnum.PAUSED.getStatus()));

        // 调用，并断言
        SurveyStatusCountRespVO count = surveyService.getSurveyStatusCount(OWNER_ID,
                buildPageReqVO(SurveyViewTypeEnum.OWNED));
        assertEquals(new SurveyStatusCountRespVO().setTotal(4L).setDraft(1L).setCollecting(1L).setPaused(2L), count);
    }

    /**
     * 断言先执行的事务未提交时，后执行的写入需要等待；提交后，后者按最新数据拒绝
     */
    private void assertRejectedAfterCommit(Runnable first, Runnable second, ErrorCode errorCode) {
        FutureTask<Void> task = new FutureTask<>(() -> {
            initContext();
            try {
                second.run();
            } finally {
                clearContext();
            }
        }, null);
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            first.run();
            new Thread(task).start();
            assertThrows(TimeoutException.class, () -> task.get(200, TimeUnit.MILLISECONDS));
        });
        ExecutionException ex = assertThrows(ExecutionException.class, () -> task.get(10, TimeUnit.SECONDS));
        assertServiceException(() -> {
            throw ex.getCause();
        }, errorCode);
    }

    private void updateOwner(Long id) {
        surveyMapper.updateById(new SurveyDO().setId(id).setOwnerId(OTHER_USER_ID));
    }

    private Long createSurvey(SurveyDO survey) {
        surveyMapper.insert(survey);
        return survey.getId();
    }

    private Long createGroup(String name) {
        SurveyGroupDO group = new SurveyGroupDO().setParentId(SurveyGroupDO.PARENT_ID_ROOT).setName(name).setSort(0);
        groupMapper.insert(group);
        return group.getId();
    }

    private void createPermission(Long surveyId, SurveyPermissionLevelEnum level) {
        permissionMapper.insert(new SurveyPermissionDO().setSurveyId(surveyId).setUserId(OTHER_USER_ID)
                .setLevel(level.getLevel()));
    }

    private void assertGroupPage(Long userId, SurveyViewTypeEnum viewType, Long groupId, Long groupedId, Long ungroupedId) {
        assertEquals(Collections.singletonList(groupedId), convertList(surveyService.getSurveyPage(userId,
                buildPageReqVO(viewType).setGroupId(groupId)).getList(), SurveyDO::getId));
        assertEquals(Collections.singletonList(ungroupedId), convertList(surveyService.getSurveyPage(userId,
                buildPageReqVO(viewType).setGroupId(SurveyPageReqVO.GROUP_ID_UNGROUPED)).getList(), SurveyDO::getId));
    }

    private static List<SurveyDO.PublicQuery> buildPublicQueries(boolean enabled) {
        return Collections.singletonList(new SurveyDO.PublicQuery().setQueryCode("queryCode").setEnabled(enabled));
    }

    private void createQuota(Long surveyId, SurveySlot slot) {
        optionQuotaMapper.insert(new SurveyOptionQuotaDO().setSurveyId(surveyId).setQuestionKey(slot.getQuestionKey())
                .setType(slot.getType()).setItemKey(slot.getItemKey()).setLimitCount(10).setUsedCount(3)
                .setFullStrategy(SurveyQuotaFullStrategyEnum.DISABLE_OPTION.getStrategy()));
    }

    private Long createPausedSurvey() {
        Long id = createSurvey(buildSurvey().setStatus(SurveyStatusEnum.PAUSED.getStatus()));
        surveyMapper.updateById(new SurveyDO().setId(id).setVersion(createVersion(id).getVersion()));
        return id;
    }

    private SurveyVersionDO createVersion(Long surveyId) {
        SurveyVersionDO version = new SurveyVersionDO().setSurveyId(surveyId).setVersion(1).setTitle("满意度调查")
                .setDescription("").setAnonymous(false).setContent(buildSchema());
        versionMapper.insert(version);
        return version;
    }

    private Long createSurveyWithRelations() {
        Long id = createSurvey(buildSurvey());
        createVersion(id);
        createQuota(id, SurveySlotKeyUtils.option("q_1", "o_yes"));
        permissionMapper.insert(new SurveyPermissionDO().setSurveyId(id).setUserId(OTHER_USER_ID)
                .setLevel(SurveyPermissionLevelEnum.WRITE.getLevel()));
        SurveyAnswerDO answer = buildAnswer(id, SurveyAnswerStatusEnum.VALID);
        answerMapper.insert(answer);
        targetMapper.insert(new SurveyTargetDO().setSurveyId(id).setTargetType(SurveyTargetTypeEnum.INTERNAL.getType())
                .setSource(SurveyTargetSourceEnum.AUTO.getSource()).setUserId(OTHER_USER_ID).setSubmitCount(1));
        webhookLogMapper.insert(new SurveyWebhookLogDO().setSurveyId(id).setWebhookId("w_1")
                .setPreset(SurveyWebhookPresetEnum.GENERIC.getPreset())
                .setEventType(SurveyWebhookEventEnum.ANSWER_SUBMIT.getType()).setAnswerId(answer.getId())
                .setRequestUrl("http://127.0.0.1/***").setRequestBody("{\"a\":1}")
                .setStatus(SurveyWebhookLogStatusEnum.FAILED.getStatus()).setSendCount(3));
        return id;
    }

    private void assertRelationCount(Long surveyId, long expected) {
        assertEquals(expected, versionMapper.selectCount(SurveyVersionDO::getSurveyId, surveyId));
        assertEquals(expected, optionQuotaMapper.selectCount(SurveyOptionQuotaDO::getSurveyId, surveyId));
        assertEquals(expected, permissionMapper.selectCount(SurveyPermissionDO::getSurveyId, surveyId));
        assertEquals(expected, answerMapper.selectCount(SurveyAnswerDO::getSurveyId, surveyId));
        assertEquals(expected, targetMapper.selectCount(SurveyTargetDO::getSurveyId, surveyId));
        assertEquals(expected, webhookLogMapper.selectCount(SurveyWebhookLogDO::getSurveyId, surveyId));
    }

    /**
     * 断言问卷已彻底删除：主档与关联数据均为逻辑删除；Mapper 查询会过滤逻辑删除的记录，因此直接统计表内行数
     */
    private void assertPermanentlyDeleted(Long surveyId) {
        JdbcTemplate jdbcTemplate = new JdbcTemplate(dataSource);
        assertEquals(1L, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM survey_survey WHERE id = ? AND deleted = 1", Long.class, surveyId));
        for (String table : Arrays.asList("survey_target", "survey_answer", "survey_webhook_log",
                "survey_option_quota", "survey_permission", "survey_version")) {
            assertEquals(1L, jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM " + table + " WHERE survey_id = ? AND deleted = 1", Long.class, surveyId), table);
        }
        assertRelationCount(surveyId, 0);
    }

    private List<Long> getRecycleIds(Long userId) {
        return getPageIds(userId, SurveyViewTypeEnum.RECYCLE);
    }

    private List<Long> getPageIds(Long userId, SurveyViewTypeEnum viewType) {
        PageResult<SurveyDO> pageResult = surveyService.getSurveyPage(userId, buildPageReqVO(viewType));
        assertEquals(pageResult.getList().size(), pageResult.getTotal());
        return convertList(pageResult.getList(), SurveyDO::getId);
    }

    private static SurveyPageReqVO buildPageReqVO(SurveyViewTypeEnum viewType) {
        return new SurveyPageReqVO().setViewType(viewType.getType());
    }

    private static SurveyUpdateReqVO buildUpdateReqVO(Long id) {
        return new SurveyUpdateReqVO().setId(id).setTitle("满意度调查").setDescription("").setAnonymous(false);
    }

}
