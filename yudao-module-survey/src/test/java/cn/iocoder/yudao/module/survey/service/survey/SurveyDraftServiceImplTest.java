package cn.iocoder.yudao.module.survey.service.survey;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.collection.SetUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.draft.*;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyPermissionDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyVersionDO;
import cn.iocoder.yudao.module.survey.dal.mysql.survey.SurveyMapper;
import cn.iocoder.yudao.module.survey.dal.mysql.survey.SurveyPermissionMapper;
import cn.iocoder.yudao.module.survey.dal.mysql.survey.SurveyVersionMapper;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyAccessModeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyPermissionLevelEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyResultTypeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyStatusEnum;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyQuestion;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveySchema;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.survey.enums.ErrorCodeConstants.*;
import static cn.iocoder.yudao.module.survey.service.answer.SurveySubmitTestData.runConcurrently;
import static cn.iocoder.yudao.module.survey.service.survey.SurveyTestData.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link SurveyDraftServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import({SurveyDraftServiceImpl.class, SurveyPublishCheckServiceImpl.class, SurveyPermissionServiceImpl.class,
        SurveyVersionServiceImpl.class,
        SurveyTestData.TenantConfiguration.class})
public class SurveyDraftServiceImplTest extends BaseDbUnitTest {

    @Resource
    private SurveyDraftServiceImpl draftService;
    @Resource
    private SurveyMapper surveyMapper;
    @Resource
    private SurveyVersionMapper versionMapper;
    @Resource
    private SurveyPermissionMapper permissionMapper;

    @MockitoBean
    private PermissionApi permissionApi;
    @MockitoBean
    private SurveyMessageService messageService;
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
    public void testSaveDraft_success() {
        // mock 数据
        Long id = createSurvey(buildSurvey());
        // 准备参数：标题带有脚本，应当被清洗
        SurveySchema schema = buildSchema();
        schema.getQuestions().get(0).setTitle("<b>是否参加</b><script>alert(1)</script>");

        // 调用
        draftService.saveDraft(OWNER_ID, new SurveyDraftSaveReqVO().setId(id).setTitle("新标题").setContent(schema));
        // 断言
        SurveyDO survey = surveyMapper.selectById(id);
        assertEquals("新标题", survey.getTitle());
        assertEquals("<b>是否参加</b>", survey.getContent().getQuestions().get(0).getTitle());
    }

    @Test
    public void testSaveDraft_viewDataOnly() {
        // mock 数据
        Long id = createSurvey(buildSurvey());
        permissionMapper.insert(new SurveyPermissionDO().setSurveyId(id).setUserId(OTHER_USER_ID)
                .setLevel(SurveyPermissionLevelEnum.READ.getLevel()));

        // 调用，并断言异常
        assertServiceException(() -> draftService.saveDraft(OTHER_USER_ID, new SurveyDraftSaveReqVO().setId(id)
                .setTitle("标题").setContent(buildSchema())), SURVEY_NO_PERMISSION);
    }

    @Test
    public void testPublish_versionImmutable() {
        // mock 数据
        Long id = createSurvey(buildSurvey());

        // 调用：首次发布
        Integer first = draftService.publish(OWNER_ID, id);
        // 断言
        assertEquals(1, first);
        SurveyDO survey = surveyMapper.selectById(id);
        assertEquals(first, survey.getVersion());
        assertEquals(SurveyStatusEnum.COLLECTING.getStatus(), survey.getStatus());
        SurveyVersionDO firstVersion = getVersion(id, first);
        assertEquals(survey.getContent(), firstVersion.getContent());

        // 调用：修改草稿后再次发布
        SurveySchema schema = buildSchema();
        schema.getQuestions().get(1).setTitle("修改后的标题");
        draftService.saveDraft(OWNER_ID, new SurveyDraftSaveReqVO().setId(id).setTitle("第二版").setContent(schema));
        Integer second = draftService.publish(OWNER_ID, id);
        // 断言：版本号递增，旧版本保持不变
        assertEquals(2, second);
        assertEquals(second, surveyMapper.selectById(id).getVersion());
        SurveyVersionDO oldVersion = getVersion(id, first);
        assertEquals("满意度调查", oldVersion.getTitle());
        assertEquals(firstVersion.getContent(), oldVersion.getContent());
    }

    @Test
    public void testPublish_noUnpublishedChange() {
        // mock 数据：已发布，之后只修改了立即生效的投放设置
        Long id = createSurvey(buildSurvey());
        draftService.publish(OWNER_ID, id);
        surveyMapper.updateById(new SurveyDO().setId(id)
                .setCollect(new SurveyDO.Collect().setOwnerMailEnabled(true)));

        // 调用，并断言异常
        assertServiceException(() -> draftService.publish(OWNER_ID, id), SURVEY_NO_UNPUBLISHED_CHANGE);
        // 断言：没有产生新版本
        assertEquals(1, versionMapper.selectCount());
        assertTrue(draftService.getUnpublishedChangeSurveyIds(Collections.singleton(id)).isEmpty());

        // mock 数据：只修改标题的大小写
        surveyMapper.updateById(new SurveyDO().setId(id).setTitle("Survey"));
        draftService.publish(OWNER_ID, id);
        surveyMapper.updateById(new SurveyDO().setId(id).setTitle("SURVEY"));

        // 调用，并断言：算作未发布的修改
        assertEquals(Collections.singleton(id), draftService.getUnpublishedChangeSurveyIds(Collections.singleton(id)));
        assertEquals(3, draftService.publish(OWNER_ID, id));
    }

    @Test
    public void testGetUnpublishedChangeSurveyIds() {
        // mock 数据：尚未发布、已发布、发布后修改了匿名设置
        Long draftId = createSurvey(buildSurvey());
        Long publishedId = createSurvey(buildSurvey());
        draftService.publish(OWNER_ID, publishedId);
        Long changedId = createSurvey(buildSurvey());
        draftService.publish(OWNER_ID, changedId);
        surveyMapper.updateById(new SurveyDO().setId(changedId).setAnonymous(true));

        // 调用，并断言
        assertEquals(SetUtils.asSet(draftId, changedId), draftService.getUnpublishedChangeSurveyIds(
                Arrays.asList(draftId, publishedId, changedId)));
        assertTrue(draftService.getUnpublishedChangeSurveyIds(Collections.emptySet()).isEmpty());
    }

    @Test
    public void testPublish_concurrently() throws Exception {
        // mock 数据
        Long id = createSurvey(buildSurvey());

        // 调用：同时发布同一草稿
        List<Throwable> errors = runConcurrently(4, index -> {
            initContext();
            draftService.publish(OWNER_ID, id);
        });
        // 断言：只产生一个版本
        assertEquals(3, errors.size(), errors::toString);
        errors.forEach(error -> assertEquals(SURVEY_NO_UNPUBLISHED_CHANGE.getCode(),
                assertInstanceOf(ServiceException.class, error).getCode()));
        assertEquals(1, versionMapper.selectCount());
    }

    @Test
    public void testPublish_pausedKeepsPaused() {
        // mock 数据
        Long id = createSurvey(buildSurvey().setStatus(SurveyStatusEnum.PAUSED.getStatus()));

        // 调用，并断言
        draftService.publish(OWNER_ID, id);
        assertEquals(SurveyStatusEnum.PAUSED.getStatus(), surveyMapper.selectById(id).getStatus());
    }

    @Test
    public void testPublish_passwordRequired() {
        // mock 数据
        Long id = createSurvey(buildSurvey().setAccessMode(SurveyAccessModeEnum.PASSWORD.getMode()));

        // 调用，并断言异常
        assertServiceException(() -> draftService.publish(OWNER_ID, id),
                SURVEY_PUBLISH_CHECK_FAIL, "已选择密码访问，请设置访问密码");
    }

    @Test
    public void testCheckPublish_anonymousConflict() {
        // mock 数据
        Long id = createSurvey(buildSurvey().setAnonymous(true).setCollect(
                new SurveyDO.Collect().setResultType(SurveyResultTypeEnum.VOTE.getType())));

        // 调用
        List<SurveyPublishCheckRespVO> errors = draftService.checkPublish(OWNER_ID, id);
        // 断言
        assertEquals(1, errors.size());
        assertEquals("E05", errors.get(0).getCode());

        // 调用，并断言异常：发布时重新检查
        assertServiceException(() -> draftService.publish(OWNER_ID, id),
                SURVEY_PUBLISH_CHECK_FAIL, errors.get(0).getMessage());
        // 断言：没有产生版本
        assertEquals(0, versionMapper.selectCount());
        assertNull(surveyMapper.selectById(id).getVersion());
    }

    @Test
    public void testCheckPublish_shape() {
        // mock 数据：发布后，同一题目由单选改为数字
        Long id = createSurvey(buildSurvey());
        draftService.publish(OWNER_ID, id);
        SurveySchema schema = buildSchema().setLogicRules(Collections.emptyList());
        schema.getQuestions().set(0, new SurveyQuestion().setKey("q_1").setType("input_number").setTitle("人数"));
        draftService.saveDraft(OWNER_ID, new SurveyDraftSaveReqVO().setId(id).setTitle("标题").setContent(schema));

        // 调用
        List<SurveyPublishCheckRespVO> errors = draftService.checkPublish(OWNER_ID, id);
        // 断言
        assertEquals(1, errors.size());
        assertEquals("E09", errors.get(0).getCode());
        assertEquals("q_1", errors.get(0).getQuestionKey());
    }

    @Test
    public void testRestoreDraft() {
        // mock 数据
        Long id = createSurvey(buildSurvey());
        Integer version = draftService.publish(OWNER_ID, id);
        SurveySchema schema = buildSchema();
        schema.getQuestions().get(0).setTitle("修改后");
        draftService.saveDraft(OWNER_ID, new SurveyDraftSaveReqVO().setId(id).setTitle("修改后").setContent(schema));

        // 调用，并断言异常：版本不存在
        assertServiceException(() -> draftService.restoreDraft(OWNER_ID, id, version + 1), VERSION_NOT_EXISTS);

        // 调用：恢复
        draftService.restoreDraft(OWNER_ID, id, version);
        // 断言
        SurveyDO survey = surveyMapper.selectById(id);
        assertEquals("满意度调查", survey.getTitle());
        assertEquals("是否参加", survey.getContent().getQuestions().get(0).getTitle());
    }

    private Long createSurvey(SurveyDO survey) {
        surveyMapper.insert(survey);
        return survey.getId();
    }

    private SurveyVersionDO getVersion(Long surveyId, Integer version) {
        return versionMapper.selectOne(SurveyVersionDO::getSurveyId, surveyId, SurveyVersionDO::getVersion, version);
    }

}
