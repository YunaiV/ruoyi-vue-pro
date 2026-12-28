package cn.iocoder.yudao.module.survey.service.survey;

import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.draft.SurveyPublishCheckRespVO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyOptionQuotaDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyTargetDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyVersionDO;
import cn.iocoder.yudao.module.survey.dal.mysql.survey.SurveyOptionQuotaMapper;
import cn.iocoder.yudao.module.survey.dal.mysql.survey.SurveyTargetMapper;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyAccessModeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyOptionQuotaTypeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyQuestionTypeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyQuotaFullStrategyEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyResultTypeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyTargetScopeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyTargetSourceEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyTargetTypeEnum;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyQuestion;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveySchema;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveySlot;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveySlotKeyUtils;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.module.survey.service.survey.SurveyTestData.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

/**
 * {@link SurveyPublishCheckServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import({SurveyPublishCheckServiceImpl.class, SurveyTestData.TenantConfiguration.class})
public class SurveyPublishCheckServiceImplTest extends BaseDbUnitTest {

    private static final Long SURVEY_ID = 1024L;
    private static final Long OTHER_SURVEY_ID = 2048L;

    @Resource
    private SurveyPublishCheckServiceImpl publishCheckService;

    @Resource
    private SurveyTargetMapper targetMapper;
    @Resource
    private SurveyOptionQuotaMapper optionQuotaMapper;

    @MockitoBean
    private SurveyVersionService versionService;

    @BeforeEach
    public void setUp() {
        initContext();
    }

    @AfterEach
    public void tearDown() {
        clearContext();
    }

    @Test
    public void testCheckSurvey_success() {
        assertTrue(publishCheckService.checkSurvey(createSurvey()).isEmpty());
    }

    @Test
    public void testCheckSurvey_schema() {
        // 准备参数：单选题没有选项
        SurveyDO survey = createSurvey();
        survey.getContent().getQuestions().get(0).setOptions(Collections.emptyList());

        // 调用
        List<SurveyPublishCheckRespVO> items = publishCheckService.checkSurvey(survey);
        // 断言：返回问卷内容的检查结果，并定位到题目
        assertTrue(convertList(items, SurveyPublishCheckRespVO::getQuestionKey).contains("q_1"));
    }

    @Test
    public void testCheckSurvey_password() {
        // 准备参数
        SurveyDO survey = createSurvey().setAccessMode(SurveyAccessModeEnum.PASSWORD.getMode());

        // 调用，并断言：未设置密码
        assertItem(survey, "E10", "setting", "已选择密码访问，请设置访问密码");

        // 调用，并断言：已设置密码
        survey.getCollect().setPassword("abc123");
        assertTrue(publishCheckService.checkSurvey(survey).isEmpty());
    }

    @Test
    public void testCheckSurvey_whitelist() {
        // 准备参数
        SurveyDO survey = createSurvey().setAccessMode(SurveyAccessModeEnum.WHITELIST.getMode());
        // mock 数据：其它来源、内部员工与其它问卷不计入
        createExternalTarget(SURVEY_ID, SurveyTargetSourceEnum.AUTO, "E01");
        createInternalTarget(SURVEY_ID, SurveyTargetSourceEnum.ASSIGNED, 1L);
        createExternalTarget(OTHER_SURVEY_ID, SurveyTargetSourceEnum.ASSIGNED, "E02");

        // 调用，并断言：没有指定对象
        assertItem(survey, "E10", "target", "已选择外部白名单，请先添加名单");

        // mock 数据：添加指定对象
        createExternalTarget(SURVEY_ID, SurveyTargetSourceEnum.ASSIGNED, "E03");

        // 调用，并断言
        assertTrue(publishCheckService.checkSurvey(survey).isEmpty());
    }

    @Test
    public void testCheckSurvey_private() {
        // 准备参数
        SurveyDO survey = createSurvey().setAccessMode(SurveyAccessModeEnum.PRIVATE.getMode());
        // mock 数据：其它来源与其它问卷不计入
        createInternalTarget(SURVEY_ID, SurveyTargetSourceEnum.AUTO, 1L);
        createInternalTarget(OTHER_SURVEY_ID, SurveyTargetSourceEnum.ASSIGNED, 2L);

        // 调用，并断言：未设置填写范围
        assertItem(survey, "E10", "setting", "已选择内部员工填写，请设置填写范围");

        // 调用，并断言：全员填写不需要名单
        survey.setTargetScope(SurveyTargetScopeEnum.ALL.getScope());
        assertTrue(publishCheckService.checkSurvey(survey).isEmpty());

        // 调用，并断言：没有指定员工
        survey.setTargetScope(SurveyTargetScopeEnum.SPECIFIED.getScope());
        assertItem(survey, "E10", "target", "已选择指定员工填写，请先添加员工");

        // mock 数据：添加指定员工
        createInternalTarget(SURVEY_ID, SurveyTargetSourceEnum.ASSIGNED, 3L);

        // 调用，并断言
        assertTrue(publishCheckService.checkSurvey(survey).isEmpty());
    }

    @Test
    public void testCheckSurvey_anonymous() {
        // 准备参数：公开查询与公开投票都会让他人看到答案
        SurveyDO survey = createSurvey().setAnonymous(true)
                .setPublicQueries(Collections.singletonList(buildPublicQuery("q_1")));
        survey.getCollect().setResultType(SurveyResultTypeEnum.VOTE.getType());

        // 调用，并断言
        assertEquals(Arrays.asList("E05", "E05"),
                convertList(publishCheckService.checkSurvey(survey), SurveyPublishCheckRespVO::getCode));

        // 调用，并断言：实名问卷可以使用
        assertTrue(publishCheckService.checkSurvey(survey.setAnonymous(false)).isEmpty());
    }

    @Test
    public void testCheckSurvey_publicQuery() {
        // 准备参数：条件题的题型不支持
        SurveyDO survey = createSurvey();
        survey.getContent().getQuestions().get(0).setType(SurveyQuestionTypeEnum.CHECKBOX.getType());
        survey.setPublicQueries(Collections.singletonList(buildPublicQuery("q_1")));

        // 调用，并断言
        assertItem(survey, "E10", "query", "公开查询「结果查询」的条件题须为单行文本、数字、日期或单选题，请重新选择或停用");

        // 调用，并断言：停用后不再检查
        survey.getPublicQueries().get(0).setEnabled(false);
        assertTrue(publishCheckService.checkSurvey(survey).isEmpty());
    }

    @Test
    public void testCheckSurvey_publicQueryQuestionRemoved() {
        // 准备参数：草稿已删除条件题
        SurveyDO survey = createSurvey().setPublicQueries(Collections.singletonList(buildPublicQuery("q_removed")));

        // 调用，并断言
        assertItem(survey, "E10", "query", "公开查询「结果查询」的条件题已被删除，请重新选择或停用");

        // 调用，并断言：停用后不再检查
        survey.getPublicQueries().get(0).setEnabled(false);
        assertTrue(publishCheckService.checkSurvey(survey).isEmpty());
    }

    @Test
    public void testCheckSurvey_booking() {
        // 准备参数
        SurveyDO survey = createSurvey().setContent(buildSchema().setLogicRules(Collections.emptyList())
                .setQuestions(Collections.singletonList(new SurveyQuestion().setKey("q_booking").setTitle("预约时间")
                        .setType(SurveyQuestionTypeEnum.BOOKING.getType()))));

        // 调用，并断言：未设置时段
        assertItem(survey, "E06", "booking", "第 1 题尚未设置预约时段");

        // mock 数据：同一题只有选项名额
        optionQuotaMapper.insert(new SurveyOptionQuotaDO().setSurveyId(SURVEY_ID).setQuestionKey("q_booking")
                .setType(SurveyOptionQuotaTypeEnum.OPTION.getType()).setItemKey("a").setLimitCount(10).setUsedCount(0)
                .setFullStrategy(SurveyQuotaFullStrategyEnum.DISABLE_OPTION.getStrategy()));

        // 调用，并断言：选项名额不算预约时段
        assertItem(survey, "E06", "booking", "第 1 题尚未设置预约时段");

        // mock 数据：添加时段
        SurveySlot slot = SurveySlotKeyUtils.booking("q_booking", "20991231", "0900-1000");
        optionQuotaMapper.insert(new SurveyOptionQuotaDO().setSurveyId(SURVEY_ID).setQuestionKey(slot.getQuestionKey())
                .setType(slot.getType()).setItemKey(slot.getItemKey()).setLimitCount(10).setUsedCount(0)
                .setFullStrategy(SurveyQuotaFullStrategyEnum.DISABLE_OPTION.getStrategy()));

        // 调用，并断言
        assertTrue(publishCheckService.checkSurvey(survey).isEmpty());
    }

    @Test
    public void testCheckSurvey_shape() {
        // 准备参数：v1 的 q_1 为单选，v2 已删除 q_1，草稿以相同标识加入文本题
        SurveySchema draft = buildSchema().setLogicRules(Collections.emptyList());
        draft.getQuestions().get(0).setType(SurveyQuestionTypeEnum.INPUT_TEXT.getType()).setOptions(null);
        SurveyDO survey = createSurvey().setVersion(2).setContent(draft);
        // mock 方法
        SurveySchema second = buildSchema();
        second.setQuestions(second.getQuestions().subList(1, 2));
        mockVersions(buildSchema(), second);

        // 调用，并断言：与任一历史版本冲突都阻断
        assertItem(survey, "E09", "question", "第 1 题已由单选改为单行文本，请删除后新建题目");
    }

    @Test
    public void testCheckSurvey_removedQuestion() {
        // 准备参数：相对线上版本删除了 q_2
        SurveySchema draft = buildSchema().setLogicRules(Collections.emptyList());
        draft.setQuestions(draft.getQuestions().subList(0, 1));
        // mock 方法
        mockVersions(buildSchema());

        // 调用，并断言：不影响发布
        assertTrue(publishCheckService.checkSurvey(createSurvey().setVersion(1).setContent(draft)).isEmpty());
    }

    /**
     * 按版本号从 1 开始模拟历史版本
     */
    private void mockVersions(SurveySchema... schemas) {
        List<SurveyVersionDO> versions = new ArrayList<>();
        for (int i = 0; i < schemas.length; i++) {
            SurveyVersionDO version = new SurveyVersionDO().setSurveyId(SURVEY_ID).setVersion(i + 1).setContent(schemas[i]);
            versions.add(new SurveyVersionDO().setSurveyId(SURVEY_ID).setVersion(i + 1));
            when(versionService.getVersionFromCache(eq(SURVEY_ID), eq(i + 1))).thenReturn(version);
        }
        when(versionService.getVersionListBySurveyId(eq(SURVEY_ID))).thenReturn(versions);
    }

    private void assertItem(SurveyDO survey, String code, String target, String message) {
        List<SurveyPublishCheckRespVO> items = publishCheckService.checkSurvey(survey);
        assertEquals(1, items.size(), items::toString);
        assertEquals(code, items.get(0).getCode());
        assertEquals(target, items.get(0).getTarget());
        assertEquals(message, items.get(0).getMessage());
    }

    private static SurveyDO createSurvey() {
        return buildSurvey().setId(SURVEY_ID).setAccessMode(SurveyAccessModeEnum.PUBLIC.getMode())
                .setAnonymous(false).setContent(buildSchema());
    }

    private static SurveyDO.PublicQuery buildPublicQuery(String conditionKey) {
        return new SurveyDO.PublicQuery().setQueryCode("queryCode").setName("结果查询").setEnabled(true)
                .setConditionKeys(Collections.singletonList(conditionKey));
    }

    private void createExternalTarget(Long surveyId, SurveyTargetSourceEnum source, String extKey) {
        targetMapper.insert(new SurveyTargetDO().setSurveyId(surveyId).setSource(source.getSource())
                .setTargetType(SurveyTargetTypeEnum.EXTERNAL.getType()).setExtKey(extKey).setSubmitCount(0));
    }

    private void createInternalTarget(Long surveyId, SurveyTargetSourceEnum source, Long userId) {
        targetMapper.insert(new SurveyTargetDO().setSurveyId(surveyId).setSource(source.getSource())
                .setTargetType(SurveyTargetTypeEnum.INTERNAL.getType()).setUserId(userId).setSubmitCount(0));
    }

}
