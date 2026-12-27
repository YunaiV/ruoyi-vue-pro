package cn.iocoder.yudao.module.survey.service.open;

import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.biz.system.tenant.TenantCommonApi;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbAndRedisUnitTest;
import cn.iocoder.yudao.module.survey.controller.admin.open.vo.*;
import cn.iocoder.yudao.module.survey.dal.dataobject.answer.SurveyAnswerDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyOptionQuotaDO;
import cn.iocoder.yudao.module.survey.dal.mysql.answer.SurveyAnswerMapper;
import cn.iocoder.yudao.module.survey.dal.mysql.survey.SurveyMapper;
import cn.iocoder.yudao.module.survey.dal.mysql.survey.SurveyOptionQuotaMapper;
import cn.iocoder.yudao.module.survey.dal.redis.open.SurveyPublicFailRedisDAO;
import cn.iocoder.yudao.module.survey.enums.answer.SurveyAnswerStatusEnum;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyQuestion;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveySchema;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveySlotKeyUtils;
import cn.iocoder.yudao.module.survey.service.answer.SurveyAnswerTxServiceImpl;
import cn.iocoder.yudao.module.survey.service.answer.SurveyOwnerMailService;
import cn.iocoder.yudao.module.survey.service.survey.SurveyOptionQuotaServiceImpl;
import cn.iocoder.yudao.module.survey.service.survey.SurveyPermissionService;
import cn.iocoder.yudao.module.survey.service.survey.SurveyTestData;
import cn.iocoder.yudao.module.survey.service.survey.SurveyVersionService;
import cn.iocoder.yudao.module.survey.service.webhook.SurveyWebhookLogService;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.*;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.filterList;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.survey.enums.ErrorCodeConstants.*;
import static cn.iocoder.yudao.module.survey.service.answer.SurveySubmitTestData.*;
import static cn.iocoder.yudao.module.survey.service.survey.SurveyTestData.TENANT_ID;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link SurveyPublicQueryServiceImpl} 的单元测试类，落库与名额使用真实实现
 *
 * @author 芋道源码
 */
@Import({SurveyPublicQueryServiceImpl.class, SurveyPublicTenantExecutor.class, SurveyAnswerTxServiceImpl.class,
        SurveyOptionQuotaServiceImpl.class, SurveyPublicFailRedisDAO.class, SurveyTestData.TenantConfiguration.class})
public class SurveyPublicQueryServiceImplTest extends BaseDbAndRedisUnitTest {

    @Resource
    private SurveyPublicQueryServiceImpl publicQueryService;

    @Resource
    private SurveyMapper surveyMapper;
    @Resource
    private SurveyAnswerMapper answerMapper;
    @Resource
    private SurveyOptionQuotaMapper optionQuotaMapper;

    @MockitoBean
    private TenantCommonApi tenantCommonApi;
    @MockitoBean
    private SurveyVersionService versionService;
    @MockitoBean
    private SurveyPermissionService permissionService;
    @MockitoBean
    private SurveyWebhookLogService webhookLogService;
    @MockitoBean
    private SurveyOwnerMailService ownerMailService;

    /**
     * 历史版本号
     */
    private static final Integer OLD_VERSION = 999;

    private final String ip = randomIp();

    private SurveyDO survey;
    private SurveyOptionQuotaDO quotaA;
    private SurveyOptionQuotaDO quotaB;
    private SurveyAnswerDO answer;
    private String queryCode;

    /**
     * 查询页：按姓名查询；q_name 可见，q_radio 可修改，q_extra 与 q_secret 不可见
     */
    @BeforeEach
    public void setUp() {
        when(versionService.getSchema(any(), any())).thenAnswer(invocation -> buildSchema());

        survey = buildSurvey(new SurveyDO.Collect()).setAnswerCount(1);
        queryCode = survey.getCode() + "_a1b2c3d4e5";
        savePublicQuery(true, map2("q_name", 1, "q_radio", 2, "q_secret", 0), "q_name");
        TenantUtils.execute(TENANT_ID, () -> {
            surveyMapper.insert(survey);
            quotaA = buildQuota(survey.getId(), SurveySlotKeyUtils.option("q_radio", "a"), 1, 0);
            quotaB = buildQuota(survey.getId(), SurveySlotKeyUtils.option("q_radio", "b"), 1, 1);
            optionQuotaMapper.insertBatch(Arrays.asList(quotaA, quotaB));
            answer = buildAnswer(survey.getId(), "q_radio", choice("b"), "q_name", "芋艿", "q_secret", "机密");
            answerMapper.insert(answer);
        });
        when(versionService.getVersion(any(), any())).thenReturn(buildVersion(survey));
    }

    @Test
    public void testGetPublicQuery() {
        // mock 方法
        when(versionService.getPublishedTitle(any())).thenReturn("发布版标题");

        // 调用
        SurveyPublicQueryRespVO respVO = publicQueryService.getPublicQuery(queryCode);
        // 断言
        assertEquals("发布版标题", respVO.getSurveyTitle());
        assertTrue(respVO.getHasPassword());
        assertTrue(respVO.getAllowUpdate());
        assertEquals(Collections.singletonList("q_name"),
                convertList(respVO.getConditions(), SurveyPublicQueryRespVO.Condition::getQuestionKey));
    }

    @Test
    public void testQueryAnswerList_success() {
        // 调用
        SurveyPublicQueryResultRespVO respVO = publicQueryService.queryAnswerList(buildQueryReqVO("芋艿"), ip);
        // 断言：只返回可见题目
        assertEquals(Arrays.asList("q_radio", "q_name"), convertList(respVO.getSchema().getQuestions(), SurveyQuestion::getKey));
        assertNull(respVO.getSchema().getEvaluation());
        assertTrue(respVO.getSchema().getLogicRules().isEmpty());
        assertEquals(1, respVO.getAnswerList().size());
        // 断言：返回可修改的题目与对应的名额
        SurveyPublicQueryResultRespVO.Answer result = respVO.getAnswerList().get(0);
        assertEquals(answer.getId(), result.getAnswerId());
        assertEquals(new HashSet<>(Arrays.asList("q_radio", "q_name")), result.getAnswers().keySet());
        assertEquals(map2("q_name", 1, "q_radio", 2), result.getFields());
        assertEquals(2, result.getQuotas().size());
    }

    @Test
    public void testQueryAnswerList_updateForbidden() {
        // mock 数据：不允许自助修改
        updatePublicQuery(false, map2("q_name", 1, "q_radio", 2), "q_name");

        // 调用
        SurveyPublicQueryResultRespVO.Answer result = publicQueryService.queryAnswerList(
                buildQueryReqVO("芋艿"), ip).getAnswerList().get(0);
        // 断言：全部按只读返回
        assertEquals(map2("q_name", 1, "q_radio", 1), result.getFields());
        assertTrue(result.getQuotas().isEmpty());
    }

    @Test
    public void testQueryAnswerList_anonymous() {
        // mock 数据
        TenantUtils.execute(TENANT_ID, () -> {
            answerMapper.updateById(new SurveyAnswerDO().setId(answer.getId()).setAnonymous(true));
        });

        // 调用，并断言：匿名答卷查不到
        assertTrue(publicQueryService.queryAnswerList(buildQueryReqVO("芋艿"), ip).getAnswerList().isEmpty());
    }

    @Test
    public void testQueryAnswerList_invalid() {
        // 调用，并断言异常：条件未填、查询码不存在
        assertServiceException(() -> publicQueryService.queryAnswerList(buildQueryReqVO(""), ip),
                PUBLIC_QUERY_CONDITION_REQUIRED);
        assertServiceException(() -> publicQueryService.queryAnswerList(
                buildQueryReqVO("芋艿").setQueryCode(survey.getCode() + "_x"), ip), PUBLIC_QUERY_INVALID);
        assertServiceException(() -> publicQueryService.queryAnswerList(
                buildQueryReqVO("芋艿").setQueryCode("none_x"), ip), PUBLIC_QUERY_INVALID);

        // 调用，并断言：密码不正确与没有匹配的答卷一起计数
        assertTrue(publicQueryService.queryAnswerList(buildQueryReqVO("芋艿").setPassword("0"), ip).getAnswerList().isEmpty());
        for (int i = 0; i < 4; i++) {
            assertTrue(publicQueryService.queryAnswerList(buildQueryReqVO("芋"), ip).getAnswerList().isEmpty());
        }

        // 调用，并断言异常：连续 5 次后锁定
        assertServiceException(() -> publicQueryService.queryAnswerList(buildQueryReqVO("芋艿"), ip), PUBLIC_RATE_LIMITED);

        // 调用，并断言：其它 IP 不受影响
        assertEquals(1, publicQueryService.queryAnswerList(buildQueryReqVO("芋艿"), randomIp()).getAnswerList().size());
    }

    @Test
    public void testQueryAnswerList_passwordErrorSameAsEmpty() {
        // 调用
        SurveyPublicQueryResultRespVO passwordErrorRespVO = publicQueryService.queryAnswerList(
                buildQueryReqVO("芋艿").setPassword("0"), ip);
        SurveyPublicQueryResultRespVO emptyRespVO = publicQueryService.queryAnswerList(buildQueryReqVO("芋"), ip);
        // 断言：响应完全相同，且不带出题目
        assertEquals(JsonUtils.toJsonString(emptyRespVO), JsonUtils.toJsonString(passwordErrorRespVO));
        assertTrue(passwordErrorRespVO.getSchema().getQuestions().isEmpty());
        assertTrue(passwordErrorRespVO.getAnswerList().isEmpty());
    }

    @Test
    public void testQueryAnswerList_versionSchema() {
        // mock 方法（历史版本）
        when(versionService.getSchema(any(), eq(OLD_VERSION))).thenAnswer(invocation -> {
            SurveySchema schema = buildSchema();
            getQuestion(schema, "q_name").setTitle("旧标题");
            return schema;
        });
        // mock 数据：两份历史版本的答卷
        createAnswer(OLD_VERSION, "q_radio", choice("a"), "q_name", "芋艿");
        createAnswer(OLD_VERSION, "q_radio", choice("b"), "q_name", "芋艿");
        clearInvocations(versionService);

        // 调用
        SurveyPublicQueryResultRespVO respVO = publicQueryService.queryAnswerList(buildQueryReqVO("芋艿"), ip);
        // 断言：各答卷使用所属版本
        assertEquals(3, respVO.getAnswerList().size());
        assertEquals(2, filterList(respVO.getAnswerList(), answer ->
                "旧标题".equals(getQuestion(answer.getSchema(), "q_name").getTitle())).size());
        assertNotEquals("旧标题", getQuestion(respVO.getSchema(), "q_name").getTitle());
        respVO.getAnswerList().forEach(answer -> assertEquals(Arrays.asList("q_radio", "q_name"),
                convertList(answer.getSchema().getQuestions(), SurveyQuestion::getKey)));
        // 断言：匹配与裁剪各加载一次，不随答卷份数增加
        verify(versionService, times(2)).getSchema(any(), eq(OLD_VERSION));
    }

    @Test
    public void testQueryAnswerList_longText() {
        // mock 数据：目标答卷之后，还有超过一批的其它超长答案
        String name = StrUtil.repeat("A", 129);
        createAnswer(answer.getVersion(), "q_radio", choice("a"), "q_name", name);
        for (int i = 0; i < 101; i++) {
            createAnswer(answer.getVersion(), "q_radio", choice("a"), "q_name", name + i);
        }

        // 调用，并断言：完整原文命中
        List<SurveyPublicQueryResultRespVO.Answer> answerList = publicQueryService.queryAnswerList(
                buildQueryReqVO(name), randomIp()).getAnswerList();
        assertEquals(1, answerList.size());
        assertEquals(name, answerList.get(0).getAnswers().get("q_name"));

        // 调用，并断言：尾随空格、大小写不同、通配符均不命中
        for (String value : Arrays.asList(name + " ", name.toLowerCase(), name + "%")) {
            assertTrue(publicQueryService.queryAnswerList(buildQueryReqVO(value), randomIp()).getAnswerList().isEmpty());
        }
    }

    @Test
    public void testQueryAnswerList_multipleConditions() {
        // mock 数据：同名但选项不同
        createAnswer(answer.getVersion(), "q_radio", choice("a"), "q_name", "芋艿");
        updatePublicQuery(true, map2("q_name", 1, "q_radio", 2, "q_secret", 0), "q_name", "q_radio");

        // 调用
        List<SurveyPublicQueryResultRespVO.Answer> answerList = publicQueryService.queryAnswerList(
                buildQueryReqVO("芋艿").setConditions(map("q_name", "芋艿", "q_radio", "a")), ip).getAnswerList();
        // 断言：同时满足全部条件
        assertEquals(1, answerList.size());
        assertTrue(JsonUtils.toJsonString(answerList.get(0).getAnswers().get("q_radio")).contains("\"a\""));
    }

    @Test
    public void testQueryAnswerList_typeChanged() {
        // mock 方法（历史版本中为多选题）
        when(versionService.getSchema(any(), eq(OLD_VERSION))).thenAnswer(invocation -> {
            SurveySchema schema = buildSchema();
            getQuestion(schema, "q_radio").setType("checkbox");
            return schema;
        });
        // mock 数据：历史答卷同时选中甲、乙
        createAnswer(OLD_VERSION, "q_radio", Collections.singletonMap("keys", Arrays.asList("a", "b")),
                "q_name", "历史答卷");
        updatePublicQuery(true, map2("q_name", 1, "q_radio", 2, "q_secret", 0), "q_radio");

        // 调用
        List<SurveyPublicQueryResultRespVO.Answer> answerList = publicQueryService.queryAnswerList(
                buildQueryReqVO("").setConditions(map("q_radio", "b")), ip).getAnswerList();
        // 断言：只命中单选答卷
        assertEquals(1, answerList.size());
        assertEquals("芋艿", answerList.get(0).getAnswers().get("q_name"));
    }

    @Test
    public void testUpdateAnswer_conditionReadonly() {
        // mock 数据：旧配置将条件题设为可修改
        updatePublicQuery(true, map2("q_name", 2, "q_radio", 2, "q_secret", 0), "q_name");

        // 调用，并断言：条件题按只读返回，其它题目的权限不变
        assertEquals(map2("q_name", 1, "q_radio", 2), publicQueryService.queryAnswerList(
                buildQueryReqVO("芋艿"), ip).getAnswerList().get(0).getFields());

        // 调用，并断言异常：条件题不能修改
        assertServiceException(() -> publicQueryService.updateAnswer(buildUpdateReqVO("q_name", "李四"), ip),
                PUBLIC_QUERY_FIELD_FORBIDDEN);
        // 断言：答卷没有被修改
        assertAnswerNotUpdated();

        // 调用：修改其它题目
        publicQueryService.updateAnswer(buildUpdateReqVO("q_radio", choice("a")), ip);
        // 断言：条件题的答案保留
        assertEquals("芋艿", getAnswer().getAnswers().get("q_name"));
        assertEquals(1, getUsedCount(quotaA));
    }

    @Test
    public void testUpdateAnswer_success() {
        // 调用
        publicQueryService.updateAnswer(buildUpdateReqVO("q_radio", choice("a")), ip);
        // 断言：答案、得分与名额一并更新
        SurveyAnswerDO dbAnswer = getAnswer();
        Map<String, Object> answers = dbAnswer.getAnswers();
        assertEquals(Collections.singletonList("a"), ((Map<?, ?>) answers.get("q_radio")).get("keys"));
        assertEquals("机密", answers.get("q_secret"));
        assertEquals(10, dbAnswer.getTotalScore().intValue());
        assertEquals(1, getUsedCount(quotaA));
        assertEquals(0, getUsedCount(quotaB));
    }

    @Test
    public void testUpdateAnswer_notMatched() {
        // mock 数据：其它人的答卷
        Long otherId = createAnswer(answer.getVersion(), "q_radio", choice("b"), "q_name", "李四");

        // 调用，并断言异常：密码、条件、答卷编号任一不符，提示相同
        SurveyPublicQueryUpdateReqVO passwordReqVO = buildUpdateReqVO("q_radio", choice("a"));
        passwordReqVO.setPassword("0");
        assertUpdateNotExists(passwordReqVO);
        SurveyPublicQueryUpdateReqVO conditionReqVO = buildUpdateReqVO("q_radio", choice("a"));
        conditionReqVO.setConditions(map("q_name", "芋"));
        assertUpdateNotExists(conditionReqVO);
        assertUpdateNotExists(buildUpdateReqVO("q_radio", choice("a")).setAnswerId(otherId));
        assertUpdateNotExists(buildUpdateReqVO("q_radio", choice("a")).setAnswerId(-1L));

        // mock 数据：答卷已作废
        TenantUtils.execute(TENANT_ID, () -> {
            answerMapper.updateById(new SurveyAnswerDO().setId(answer.getId())
                    .setStatus(SurveyAnswerStatusEnum.INVALID.getStatus()));
        });

        // 调用，并断言异常
        assertUpdateNotExists(buildUpdateReqVO("q_radio", choice("a")));
        // 断言：答卷没有被修改
        assertAnswerNotUpdated();
    }

    @Test
    public void testUpdateAnswer_attemptLocked() {
        // 准备参数：条件不匹配
        SurveyPublicQueryUpdateReqVO reqVO = buildUpdateReqVO("q_radio", choice("a"));
        reqVO.setConditions(map("q_name", "芋"));

        // 调用，并断言：查询与修改的失败一起计数
        for (int i = 0; i < 3; i++) {
            assertServiceException(() -> publicQueryService.updateAnswer(reqVO, ip), ANSWER_NOT_EXISTS);
        }
        for (int i = 0; i < 2; i++) {
            assertTrue(publicQueryService.queryAnswerList(buildQueryReqVO("芋"), ip).getAnswerList().isEmpty());
        }

        // 调用，并断言异常：连续 5 次后锁定
        assertServiceException(() -> publicQueryService.updateAnswer(buildUpdateReqVO("q_radio", choice("a")), ip),
                PUBLIC_RATE_LIMITED);
    }

    @Test
    public void testUpdateAnswer_notAllowed() {
        // mock 数据：不允许自助修改
        updatePublicQuery(false, map2("q_name", 1, "q_radio", 2), "q_name");

        // 调用，并断言异常
        assertServiceException(() -> publicQueryService.updateAnswer(buildUpdateReqVO("q_radio", choice("a")), ip),
                PUBLIC_QUERY_UPDATE_FORBIDDEN);
        // 断言：答卷没有被修改
        assertAnswerNotUpdated();
    }

    @Test
    public void testUpdateAnswer_forbidden() {
        // 调用，并断言异常：只读、不可见的题目
        assertServiceException(() -> publicQueryService.updateAnswer(buildUpdateReqVO("q_name", "李四"), ip),
                PUBLIC_QUERY_FIELD_FORBIDDEN);
        assertServiceException(() -> publicQueryService.updateAnswer(buildUpdateReqVO("q_secret", "1"), ip),
                PUBLIC_QUERY_FIELD_FORBIDDEN);

        // 调用，并断言异常：触发甄别
        assertServiceException(() -> publicQueryService.updateAnswer(buildUpdateReqVO("q_radio", choice("c")), ip),
                PUBLIC_QUERY_VERSION_CHANGED);
        // 断言：答卷没有被修改
        assertAnswerNotUpdated();
    }

    @Test
    public void testUpdateAnswer_hideOtherAnswer() {
        // mock 数据：选甲后填写了补充说明，补充说明不可见
        TenantUtils.execute(TENANT_ID, () -> {
            answerMapper.updateById(new SurveyAnswerDO().setId(answer.getId())
                    .setAnswers(
                    map("q_radio", choice("a"), "q_name", "芋艿", "q_extra", "补充")));
        });

        // 调用，并断言异常：改选乙会隐藏并清空补充说明
        assertServiceException(() -> publicQueryService.updateAnswer(buildUpdateReqVO("q_radio", choice("b")), ip),
                PUBLIC_QUERY_VERSION_CHANGED);
        // 断言：原有的补充说明保留
        assertEquals("补充", getAnswer().getAnswers().get("q_extra"));
    }

    @Test
    public void testUpdateAnswer_errorWithoutHiddenAnswer() {
        // mock 方法（标题引用了不可见题目）
        when(versionService.getSchema(any(), any())).thenAnswer(invocation -> {
            SurveySchema schema = buildSchema();
            getQuestion(schema, "q_radio").setTitle("请选择{{q_secret}}");
            return schema;
        });

        // 调用，并断言异常：选项不存在
        ServiceException exception = assertThrows(ServiceException.class, () -> publicQueryService.updateAnswer(
                buildUpdateReqVO("q_radio", choice("not_exists")), ip));
        // 断言：提示中没有不可见题目的答案
        assertEquals(ANSWER_INVALID.getCode(), exception.getCode());
        assertFalse(exception.getMessage().contains("机密"));
        assertAnswerNotUpdated();
    }

    private void assertUpdateNotExists(SurveyPublicQueryUpdateReqVO reqVO) {
        // 每次更换 IP，避免触发锁定
        assertServiceException(() -> publicQueryService.updateAnswer(reqVO, randomIp()), ANSWER_NOT_EXISTS);
    }

    /**
     * 断言答案与名额都没有变化
     */
    private void assertAnswerNotUpdated() {
        assertEquals(JsonUtils.toJsonString(answer.getAnswers()), JsonUtils.toJsonString(getAnswer().getAnswers()));
        assertEquals(0, getUsedCount(quotaA));
        assertEquals(1, getUsedCount(quotaB));
    }

    private void savePublicQuery(boolean allowUpdate, Map<String, Integer> fields, String... conditionKeys) {
        survey.setPublicQueries(Collections.singletonList(new SurveyDO.PublicQuery().setQueryCode(queryCode).setName("查询")
                .setEnabled(true).setPassword("123456").setConditionKeys(Arrays.asList(conditionKeys))
                .setFields(fields).setAllowUpdate(allowUpdate)));
    }

    private void updatePublicQuery(boolean allowUpdate, Map<String, Integer> fields, String... conditionKeys) {
        savePublicQuery(allowUpdate, fields, conditionKeys);
        TenantUtils.execute(TENANT_ID, () -> {
            surveyMapper.updateById(new SurveyDO().setId(survey.getId()).setPublicQueries(survey.getPublicQueries()));
        });
    }

    private Long createAnswer(Integer version, Object... answers) {
        SurveyAnswerDO newAnswer = buildAnswer(survey.getId(), answers).setId(null)
                .setClientAnswerId(IdUtil.fastUUID()).setVersion(version);
        TenantUtils.execute(TENANT_ID, () -> {
            answerMapper.insert(newAnswer);
        });
        return newAnswer.getId();
    }

    private static SurveyQuestion getQuestion(SurveySchema schema, String key) {
        return filterList(schema.getQuestions(), question -> key.equals(question.getKey())).get(0);
    }

    private static Map<String, Integer> map2(Object... values) {
        Map<String, Integer> result = new LinkedHashMap<>();
        map(values).forEach((key, value) -> result.put(key, (Integer) value));
        return result;
    }

    private SurveyPublicQueryReqVO buildQueryReqVO(String name) {
        return new SurveyPublicQueryReqVO().setQueryCode(queryCode).setPassword("123456").setConditions(map("q_name", name));
    }

    private SurveyPublicQueryUpdateReqVO buildUpdateReqVO(Object... answers) {
        SurveyPublicQueryUpdateReqVO reqVO = new SurveyPublicQueryUpdateReqVO().setAnswerId(answer.getId())
                .setAnswers(map(answers));
        reqVO.setQueryCode(queryCode).setPassword("123456").setConditions(map("q_name", "芋艿"));
        return reqVO;
    }

    private SurveyAnswerDO getAnswer() {
        return TenantUtils.execute(TENANT_ID, () -> answerMapper.selectById(answer.getId()));
    }

    private Integer getUsedCount(SurveyOptionQuotaDO quota) {
        return TenantUtils.execute(TENANT_ID, () -> optionQuotaMapper.selectById(quota.getId()).getUsedCount());
    }

}
