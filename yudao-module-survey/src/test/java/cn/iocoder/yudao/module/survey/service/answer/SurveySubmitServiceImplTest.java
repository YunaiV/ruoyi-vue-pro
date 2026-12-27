package cn.iocoder.yudao.module.survey.service.answer;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbAndRedisUnitTest;
import cn.iocoder.yudao.module.survey.controller.admin.open.vo.SurveySubmitRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.statistics.vo.SurveyQuestionStatRespVO;
import cn.iocoder.yudao.module.survey.dal.dataobject.answer.SurveyAnswerDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyOptionQuotaDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyTargetDO;
import cn.iocoder.yudao.module.survey.dal.mysql.answer.SurveyAnswerMapper;
import cn.iocoder.yudao.module.survey.dal.mysql.survey.SurveyMapper;
import cn.iocoder.yudao.module.survey.dal.mysql.survey.SurveyOptionQuotaMapper;
import cn.iocoder.yudao.module.survey.dal.mysql.survey.SurveyTargetMapper;
import cn.iocoder.yudao.module.survey.dal.redis.answer.SurveyIpLimitRedisDAO;
import cn.iocoder.yudao.module.survey.enums.answer.SurveyAnswerStatusEnum;
import cn.iocoder.yudao.module.survey.enums.answer.SurveySubmitOutcomeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyAccessModeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyIpLimitPeriodEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyResultTypeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyStatusEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyTargetScopeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyTargetSourceEnum;
import cn.iocoder.yudao.module.survey.enums.webhook.SurveyWebhookEventEnum;
import cn.iocoder.yudao.module.survey.framework.config.SurveyProperties;
import cn.iocoder.yudao.module.survey.framework.engine.core.score.SurveyScoreEngine;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveySlotKeyUtils;
import cn.iocoder.yudao.module.survey.service.answer.bo.SurveySubmitReqBO;
import cn.iocoder.yudao.module.survey.service.open.SurveyCaptchaValidator;
import cn.iocoder.yudao.module.survey.service.open.SurveyFormServiceImpl;
import cn.iocoder.yudao.module.survey.service.statistics.SurveyStatisticsService;
import cn.iocoder.yudao.module.survey.service.survey.SurveyOptionQuotaServiceImpl;
import cn.iocoder.yudao.module.survey.service.survey.SurveyPermissionService;
import cn.iocoder.yudao.module.survey.service.survey.SurveyTargetServiceImpl;
import cn.iocoder.yudao.module.survey.service.survey.SurveyTestData;
import cn.iocoder.yudao.module.survey.service.survey.SurveyVersionService;
import cn.iocoder.yudao.module.survey.service.survey.bo.SurveyAccessRespBO;
import cn.iocoder.yudao.module.survey.service.webhook.SurveyWebhookLogService;
import cn.iocoder.yudao.module.survey.util.SurveyPrivacyUtils;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.MockedStatic;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.survey.enums.ErrorCodeConstants.*;
import static cn.iocoder.yudao.module.survey.service.answer.SurveySubmitTestData.*;
import static cn.iocoder.yudao.module.survey.service.survey.SurveyTestData.TENANT_ID;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * {@link SurveySubmitServiceImpl} 的单元测试类，落库、名额、限次均使用真实实现
 *
 * @author 芋道源码
 */
@ExtendWith(OutputCaptureExtension.class)
@Import({SurveySubmitServiceImpl.class, SurveyAnswerTxServiceImpl.class, SurveyOptionQuotaServiceImpl.class,
        SurveyTargetServiceImpl.class, SurveyFormServiceImpl.class, SurveyIpLimitRedisDAO.class, SurveyProperties.class,
        SurveyTestData.TenantConfiguration.class})
public class SurveySubmitServiceImplTest extends BaseDbAndRedisUnitTest {

    private static final Long USER_ID = 100L;

    @Resource
    private SurveySubmitServiceImpl submitService;
    @Resource
    private SurveyOptionQuotaServiceImpl optionQuotaService;

    @Resource
    private SurveyMapper surveyMapper;
    @Resource
    private SurveyAnswerMapper answerMapper;
    @Resource
    private SurveyOptionQuotaMapper optionQuotaMapper;
    @Resource
    private SurveyTargetMapper targetMapper;

    @MockitoBean
    private SurveyVersionService versionService;
    @MockitoBean
    private SurveyPermissionService permissionService;
    @MockitoBean
    private SurveyStatisticsService statisticsService;
    @MockitoBean
    private SurveyWebhookLogService webhookLogService;
    @MockitoBean
    private SurveyOwnerMailService ownerMailService;
    @MockitoBean
    private AdminUserApi adminUserApi;
    @MockitoBean
    private DeptApi deptApi;
    @MockitoBean
    private SurveyCaptchaValidator captchaValidator;

    @BeforeEach
    public void setUp() {
        TenantContextHolder.setTenantId(TENANT_ID);
        when(versionService.getSchema(any(), any())).thenAnswer(invocation -> buildSchema());
    }

    @AfterEach
    public void tearDown() {
        TenantContextHolder.clear();
    }

    @Test
    public void testSubmit_success() {
        // mock 数据
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect().setResultType(SurveyResultTypeEnum.EVALUATION.getType())));
        SurveyOptionQuotaDO quota = createQuota(survey, "a", 5);
        // 准备参数
        SurveySubmitReqBO submitBO = buildSubmitBO(survey, "q_radio", choice("a"), "q_name", " 芋艿 ", "q_secret", "  ")
                .setChannelCode("unknown").setExt("order-1");

        // 调用
        SurveySubmitRespVO respVO = submitService.submit(submitBO);
        // 断言：返回结果
        assertEquals(SurveySubmitOutcomeEnum.SUBMITTED.getOutcome(), respVO.getOutcome());
        assertEquals(SurveyResultTypeEnum.EVALUATION.getType(), respVO.getResultType());
        assertEquals("提交成功，感谢您的参与", respVO.getMessage());
        assertEquals(0, BigDecimal.TEN.compareTo(respVO.getEvaluation().getTotal()));
        // 断言：答卷
        SurveyAnswerDO answer = getAnswer(submitBO);
        assertEquals(SurveyAnswerStatusEnum.VALID.getStatus(), answer.getStatus());
        assertEquals("default", answer.getChannelCode());
        assertEquals("order-1", answer.getExtValue());
        assertEquals(submitBO.getUserIp(), answer.getUserIp());
        assertEquals(VERSION, answer.getVersion());
        assertEquals("", answer.getCreator());
        assertEquals(0, BigDecimal.TEN.compareTo(answer.getTotalScore()));
        assertNotNull(answer.getDimensionScores());
        assertEquals(60, answer.getDuration());
        assertEquals(answer.getEndTime().minusSeconds(60), answer.getStartTime());
        // 断言：普通文本保留原文，仅含空白的视为未答
        assertEquals(map("q_radio", choice("a"), "q_name", " 芋艿 "), answer.getAnswers());
        // 断言：计数、名额与推送
        assertEquals(1, surveyMapper.selectById(survey.getId()).getAnswerCount());
        assertEquals(1, optionQuotaMapper.selectById(quota.getId()).getUsedCount());
        verify(webhookLogService).createWebhookLogList(any(), any(),
                eq(SurveyWebhookEventEnum.ANSWER_SUBMIT), eq("create"));
    }

    @Test
    public void testSubmit_duplicated() {
        // mock 数据
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect().setResultType(SurveyResultTypeEnum.EVALUATION.getType())));
        SurveySubmitReqBO submitBO = buildSubmitBO(survey, "q_radio", choice("a"));
        submitService.submit(submitBO);
        // mock 数据：重试时问卷已暂停
        surveyMapper.updateById(new SurveyDO().setId(survey.getId())
                .setStatus(SurveyStatusEnum.PAUSED.getStatus()));
        submitBO.setSurvey(surveyMapper.selectById(survey.getId()));

        // 调用
        SurveySubmitRespVO respVO = submitService.submit(submitBO);
        // 断言
        assertEquals(SurveySubmitOutcomeEnum.DUPLICATED.getOutcome(), respVO.getOutcome());
        assertNull(respVO.getEvaluation());
        assertEquals(1L, answerMapper.selectCount());
        assertEquals(1, surveyMapper.selectById(survey.getId()).getAnswerCount());
    }

    @Test
    public void testSubmit_duplicatedMinimalAnswer() {
        // mock 数据：该提交标识已有答卷
        String clientAnswerId = "0f8fad5bd9cb469fa16570867728950e";
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect()));
        answerMapper.insert(buildAnswer(survey.getId(), "q_radio", choice("a")).setClientAnswerId(clientAnswerId));
        // 准备参数：只带问卷与提交标识，重复提交不依赖其它参数
        SurveySubmitReqBO submitBO = new SurveySubmitReqBO().setSurvey(survey).setClientAnswerId(clientAnswerId);

        // 调用
        SurveySubmitRespVO respVO = submitService.submit(submitBO);
        // 断言：服务端仍可识别提交结果
        assertEquals(SurveySubmitOutcomeEnum.DUPLICATED.getOutcome(), respVO.getOutcome());
        // 断言：对外只有重复标记，值为空的字段也不输出
        assertEquals(map("outcome", SurveySubmitOutcomeEnum.DUPLICATED.getOutcome()),
                JsonUtils.parseMap(JsonUtils.toJsonString(respVO)));
        // 断言：没有新增答卷
        assertEquals(1L, answerMapper.selectCount());
    }

    @Test
    public void testSubmit_duplicatedConcurrently() throws Exception {
        // mock 数据
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect()));
        SurveySubmitReqBO submitBO = buildSubmitBO(survey, "q_radio", choice("a"));

        // 调用
        List<Throwable> errors = runConcurrently(5, index -> submitService.submit(submitBO));
        // 断言
        assertTrue(errors.isEmpty(), () -> errors.toString());
        assertEquals(1L, answerMapper.selectCount());
        assertEquals(1, surveyMapper.selectById(survey.getId()).getAnswerCount());
    }

    @Test
    public void testSubmit_clientAnswerIdUsedByOtherSurvey() {
        // mock 数据
        SurveyDO otherSurvey = createSurvey(buildSurvey(new SurveyDO.Collect()));
        SurveySubmitReqBO otherSubmitBO = buildSubmitBO(otherSurvey, "q_radio", choice("a"));
        submitService.submit(otherSubmitBO);
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect()));
        // 准备参数
        SurveySubmitReqBO submitBO = buildSubmitBO(survey, "q_radio", choice("a"))
                .setClientAnswerId(otherSubmitBO.getClientAnswerId());

        // 调用
        SurveySubmitRespVO respVO = submitService.submit(submitBO);
        // 断言：提交标识只在同一份问卷内唯一，互不影响
        assertEquals(SurveySubmitOutcomeEnum.SUBMITTED.getOutcome(), respVO.getOutcome());
        assertEquals(2L, answerMapper.selectCount());
    }

    @Test
    public void testSubmit_quotaFull() {
        // mock 数据：IP 限 1 次，名额已满
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect().setIpLimitPeriod(SurveyIpLimitPeriodEnum.TOTAL.getPeriod()).setIpLimitCount(1)));
        SurveyOptionQuotaDO quota = createQuota(survey, "a", 1);
        submitService.submit(buildSubmitBO(survey, "q_radio", choice("a")));
        SurveySubmitReqBO submitBO = buildSubmitBO(survey, "q_radio", choice("a"));

        // 调用，并断言异常
        assertServiceException(() -> submitService.submit(submitBO), QUOTA_FULL, "1", "甲");
        // 断言：整体回滚
        assertNull(getAnswer(submitBO));
        assertEquals(1, optionQuotaMapper.selectById(quota.getId()).getUsedCount());
        assertEquals(1, surveyMapper.selectById(survey.getId()).getAnswerCount());

        // 调用，并断言：IP 次数已退回，改选后可以提交
        assertEquals(SurveySubmitOutcomeEnum.SUBMITTED.getOutcome(),
                submitService.submit(submitBO.setAnswers(map("q_radio", choice("b")))).getOutcome());
    }

    @Test
    public void testSubmit_bookingWithoutQuota() {
        // mock 数据
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect()));
        SurveySubmitReqBO submitBO = buildSubmitBO(survey, "q_radio", choice("b"),
                "q_booking", map("date", "20990101", "slot", "0900-1000"));

        // 调用，并断言异常：未生成的时段不能预约
        ServiceException exception = assertThrows(ServiceException.class, () -> submitService.submit(submitBO));
        // 断言：提示名额已满，且没有写入答卷
        assertEquals(QUOTA_FULL.getCode(), exception.getCode());
        assertEquals(0L, answerMapper.selectCount());
    }

    @Test
    public void testSubmit_totalFullConcurrently() throws Exception {
        // mock 数据
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect()).setMaxAnswerCount(3));
        SurveyOptionQuotaDO quota = createQuota(survey, "a", 100);

        // 调用：10 个请求都读到未满的问卷
        List<Throwable> errors = runConcurrently(10, index ->
                submitService.submit(buildSubmitBO(survey, "q_radio", choice("a"))));
        // 断言
        assertEquals(7, errors.size());
        errors.forEach(error -> assertEquals(ANSWER_TOTAL_FULL.getCode(),
                assertInstanceOf(ServiceException.class, error).getCode()));
        assertEquals(3L, answerMapper.selectCount());
        assertEquals(3, surveyMapper.selectById(survey.getId()).getAnswerCount());
        assertEquals(3, optionQuotaMapper.selectById(quota.getId()).getUsedCount());
    }

    @Test
    public void testSubmit_concurrentWithReconcile() throws Exception {
        // mock 数据：名额计数有偏差
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect()));
        SurveyOptionQuotaDO quota = createQuota(survey, "a", 100);
        optionQuotaMapper.updateById(new SurveyOptionQuotaDO().setId(quota.getId()).setUsedCount(50));
        when(permissionService.getAccess(any(), any())).thenReturn(new SurveyAccessRespBO().setCanViewData(true));
        when(permissionService.validatePermission(any(), any(), any())).thenAnswer(invocation ->
                surveyMapper.selectById(survey.getId()));

        // 调用：提交的同时，暂停收集并校准名额
        List<Throwable> errors = runConcurrently(8, index -> {
            if (index > 0) {
                submitService.submit(buildSubmitBO(survey, "q_radio", choice("a")));
                return;
            }
            surveyMapper.updateById(new SurveyDO().setId(survey.getId())
                    .setStatus(SurveyStatusEnum.PAUSED.getStatus()));
            optionQuotaService.reconcileQuotaList(USER_ID, survey.getId());
        });
        // 断言：暂停后的提交全部回滚，校准后的占用数与有效答卷数一致
        errors.forEach(error -> assertEquals(PUBLIC_NOT_OPEN.getCode(),
                assertInstanceOf(ServiceException.class, error).getCode()));
        int count = 7 - errors.size();
        assertEquals((long) count, answerMapper.selectCount());
        assertEquals(count, surveyMapper.selectById(survey.getId()).getAnswerCount());
        assertEquals(count, optionQuotaMapper.selectById(quota.getId()).getUsedCount());
    }

    @Test
    public void testSubmit_ipLimit() {
        // mock 数据
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect()
                .setIpLimitPeriod(SurveyIpLimitPeriodEnum.TOTAL.getPeriod()).setIpLimitCount(2)));
        String ip = randomIp();

        // 调用
        submitService.submit(buildSubmitBO(survey, "q_radio", choice("a")).setUserIp(ip));
        submitService.submit(buildSubmitBO(survey, "q_radio", choice("a")).setUserIp(ip));

        // 调用，并断言异常
        assertServiceException(() -> submitService.submit(buildSubmitBO(survey, "q_radio", choice("a")).setUserIp(ip)),
                PUBLIC_IP_LIMIT_EXCEEDED);
        // 断言：没有写入第 3 份
        assertEquals(2L, answerMapper.selectCount());
    }

    @Test
    public void testSubmit_ipLimit_coldStart() {
        // mock 数据：计数键不存在，库中已有 1 份
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect().setIpLimitPeriod(SurveyIpLimitPeriodEnum.TOTAL.getPeriod()).setIpLimitCount(1)));
        String ip = randomIp();
        answerMapper.insert(buildAnswer(survey.getId(), "q_radio", choice("a")).setUserIp(ip));

        // 调用，并断言异常
        assertServiceException(() -> submitService.submit(buildSubmitBO(survey, "q_radio", choice("a")).setUserIp(ip)),
                PUBLIC_IP_LIMIT_EXCEEDED);
    }

    @Test
    public void testSubmit_ipLimit_internal() {
        // mock 数据：旧设置残留了 IP 限 1 次
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect()
                .setIpLimitPeriod(SurveyIpLimitPeriodEnum.TOTAL.getPeriod()).setIpLimitCount(1))
                .setAccessMode(SurveyAccessModeEnum.PRIVATE.getMode()).setPerTargetLimit(1)
                .setTargetScope(SurveyTargetScopeEnum.ALL.getScope()));
        // 准备参数：两名员工使用同一出口 IP
        String ip = randomIp();
        Long otherUserId = 101L;
        // mock 方法
        when(adminUserApi.getUser(any())).thenReturn(new AdminUserRespDTO().setDeptId(10L));

        // 调用
        SurveySubmitRespVO respVO = submitService.submit(
                buildSubmitBO(survey, "q_radio", choice("a")).setUserId(USER_ID).setUserIp(ip));
        SurveySubmitRespVO otherRespVO = submitService.submit(
                buildSubmitBO(survey, "q_radio", choice("a")).setUserId(otherUserId).setUserIp(ip));
        // 断言：互不影响
        assertEquals(SurveySubmitOutcomeEnum.SUBMITTED.getOutcome(), respVO.getOutcome());
        assertEquals(SurveySubmitOutcomeEnum.SUBMITTED.getOutcome(), otherRespVO.getOutcome());
        assertEquals(2L, answerMapper.selectCount());

        // 调用，并断言异常：仍按账号限次
        assertServiceException(() -> submitService.submit(
                buildSubmitBO(survey, "q_radio", choice("a")).setUserId(USER_ID).setUserIp(ip)), PUBLIC_LIMIT_EXCEEDED);
    }

    @Test
    public void testSubmit_ipLimit_anonymous() {
        // mock 数据：匿名的公开问卷，IP 限 1 次
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect()
                .setIpLimitPeriod(SurveyIpLimitPeriodEnum.TOTAL.getPeriod()).setIpLimitCount(1)).setAnonymous(true));
        SurveySubmitReqBO submitBO = buildSubmitBO(survey, "q_radio", choice("a"));

        // 调用
        submitService.submit(submitBO);
        // 断言：IP 照常落库，用于限次；对外展示时再隐藏
        assertEquals(submitBO.getUserIp(), getAnswer(submitBO).getUserIp());

        // 调用，并断言异常
        assertServiceException(() -> submitService.submit(
                buildSubmitBO(survey, "q_radio", choice("a")).setUserIp(submitBO.getUserIp())), PUBLIC_IP_LIMIT_EXCEEDED);
    }

    @Test
    public void testSubmit_anonymous() {
        // mock 数据：匿名的内部全员问卷
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect().setIpLimitPeriod(SurveyIpLimitPeriodEnum.TOTAL.getPeriod()).setIpLimitCount(1))
                .setAccessMode(SurveyAccessModeEnum.PRIVATE.getMode()).setPerTargetLimit(1)
                .setTargetScope(SurveyTargetScopeEnum.ALL.getScope()).setAnonymous(true));
        // 准备参数
        SurveySubmitReqBO submitBO = buildSubmitBO(survey, "q_radio", choice("a")).setUserId(USER_ID).setExt("ext");
        // mock 方法
        when(adminUserApi.getUser(eq(USER_ID))).thenReturn(new AdminUserRespDTO().setId(USER_ID).setDeptId(10L));

        // 调用
        SurveySubmitRespVO respVO = submitService.submit(submitBO);
        // 断言：身份照常落库，并标记为匿名
        assertEquals(SurveySubmitOutcomeEnum.SUBMITTED.getOutcome(), respVO.getOutcome());
        SurveyAnswerDO answer = getAnswer(submitBO);
        SurveyTargetDO target = targetMapper.selectBySurveyIdAndUserId(survey.getId(), USER_ID);
        assertTrue(answer.getAnonymous());
        assertEquals(USER_ID, answer.getUserId());
        assertEquals(10L, answer.getDeptId());
        assertEquals(target.getId(), answer.getTargetId());
        assertEquals(1, target.getSubmitCount());
        // 断言：对外展示的答卷不含任何身份信息
        SurveyAnswerDO hidden = SurveyPrivacyUtils.hideIdentity(answer);
        assertNull(hidden.getUserId());
        assertNull(hidden.getDeptId());
        assertNull(hidden.getTargetId());
        assertNull(hidden.getUserIp());
        assertNull(hidden.getUserAgent());
        assertNull(hidden.getExtValue());
        assertNull(hidden.getCreator());
        assertEquals(answer.getEndTime().toLocalDate().atStartOfDay(), hidden.getEndTime());
    }

    @Test
    public void testSubmit_resultException(CapturedOutput output) {
        // mock 数据：匿名的公开测评问卷
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect()
                .setResultType(SurveyResultTypeEnum.EVALUATION.getType()).setResultMessage("感谢填写")).setAnonymous(true));
        // 准备参数
        SurveySubmitReqBO submitBO = buildSubmitBO(survey, "q_radio", choice("a"));

        // mock 方法：提交时正常计分，答卷落库且事务结束后，组装结果页时计分出错
        try (MockedStatic<SurveyScoreEngine> ignored = mockStatic(SurveyScoreEngine.class, invocation -> {
            if (!TransactionSynchronizationManager.isActualTransactionActive() && answerMapper.selectCount() > 0) {
                throw new IllegalStateException("计分出错");
            }
            return invocation.callRealMethod();
        })) {
            // 调用
            SurveySubmitRespVO respVO = submitService.submit(submitBO);
            // 断言：提交成功，退回感谢语
            assertEquals(SurveySubmitOutcomeEnum.SUBMITTED.getOutcome(), respVO.getOutcome());
            assertEquals(SurveyResultTypeEnum.THANKS.getType(), respVO.getResultType());
            assertEquals("感谢填写", respVO.getMessage());
            assertNull(respVO.getEvaluation());
        }
        // 断言：答卷已落库
        assertNotNull(getAnswer(submitBO).getTotalScore());
        assertEquals(1, surveyMapper.selectById(survey.getId()).getAnswerCount());
        // 断言：打印了异常
        assertTrue(output.getAll().contains("[buildResult]"));
    }

    @ParameterizedTest
    @CsvSource({"team01,team01", "mail,mail", "unknown,default"})
    public void testSubmit_channel(String channelCode, String expectedChannelCode) {
        // mock 数据：已配置渠道 team01
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect()).setChannels(
                Collections.singletonList(new SurveyDO.Channel().setCode("team01").setName("一组"))));
        // 准备参数
        SurveySubmitReqBO submitBO = buildSubmitBO(survey, "q_radio", choice("a")).setChannelCode(channelCode);

        // 调用
        submitService.submit(submitBO);
        // 断言：保留已配置的渠道与邮件渠道，其余归为默认渠道
        assertEquals(expectedChannelCode, getAnswer(submitBO).getChannelCode());
        verify(webhookLogService).createWebhookLogList(any(),
                argThat(answer -> expectedChannelCode.equals(answer.getChannelCode())),
                eq(SurveyWebhookEventEnum.ANSWER_SUBMIT), eq("create"));
    }

    @Test
    public void testSubmit_internalTarget() {
        // mock 数据：全员问卷，每人 1 次
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect())
                .setAccessMode(SurveyAccessModeEnum.PRIVATE.getMode()).setPerTargetLimit(1)
                .setTargetScope(SurveyTargetScopeEnum.ALL.getScope()));
        when(adminUserApi.getUser(eq(USER_ID))).thenReturn(new AdminUserRespDTO().setId(USER_ID).setDeptId(10L));
        SurveySubmitReqBO submitBO = buildSubmitBO(survey, "q_radio", choice("a")).setUserId(USER_ID);

        // 调用
        submitService.submit(submitBO);
        // 断言：自动登记填报对象
        SurveyTargetDO target = targetMapper.selectBySurveyIdAndUserId(survey.getId(), USER_ID);
        assertEquals(SurveyTargetSourceEnum.AUTO.getSource(), target.getSource());
        assertEquals(1, target.getSubmitCount());
        SurveyAnswerDO answer = getAnswer(submitBO);
        assertEquals(USER_ID, answer.getUserId());
        assertEquals(10L, answer.getDeptId());
        assertEquals(target.getId(), answer.getTargetId());

        // 调用，并断言异常：首次读取时还没有登记，由事务内的条件更新拦截
        assertServiceException(() -> submitService.submit(
                buildSubmitBO(survey, "q_radio", choice("a")).setUserId(USER_ID)), PUBLIC_LIMIT_EXCEEDED);
        // 断言：答卷数与计数没有变化
        assertEquals(1L, answerMapper.selectCount());
        assertEquals(1, surveyMapper.selectById(survey.getId()).getAnswerCount());
    }

    @Test
    public void testSubmit_screened() {
        // mock 数据：IP 限 1 次
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect()
                .setIpLimitPeriod(SurveyIpLimitPeriodEnum.TOTAL.getPeriod()).setIpLimitCount(1)));
        SurveyOptionQuotaDO quota = createQuota(survey, "c", 5);
        SurveySubmitReqBO submitBO = buildSubmitBO(survey, "q_radio", choice("c"));

        // 调用
        SurveySubmitRespVO respVO = submitService.submit(submitBO);
        // 断言
        assertEquals(SurveySubmitOutcomeEnum.SCREENED_OUT.getOutcome(), respVO.getOutcome());
        assertEquals("感谢参与，您不符合本次调查的条件", respVO.getMessage());
        SurveyAnswerDO answer = getAnswer(submitBO);
        assertEquals(SurveyAnswerStatusEnum.SCREENED.getStatus(), answer.getStatus());
        assertNull(answer.getTotalScore());
        assertEquals(0, surveyMapper.selectById(survey.getId()).getAnswerCount());
        assertEquals(0, optionQuotaMapper.selectById(quota.getId()).getUsedCount());
        verifyNoInteractions(webhookLogService, ownerMailService);

        // 调用，并断言异常：甄别淘汰同样占用 IP 次数，不能反复试填
        assertServiceException(() -> submitService.submit(
                buildSubmitBO(survey, "q_radio", choice("a")).setUserIp(submitBO.getUserIp())), PUBLIC_IP_LIMIT_EXCEEDED);
    }

    @Test
    public void testSubmit_ownerMail() {
        // mock 数据：开启了提醒负责人
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect().setOwnerMailEnabled(true)));
        // mock 方法：提醒失败
        doThrow(new IllegalStateException("线程池已满")).when(ownerMailService).sendOwnerMailAsync(survey.getId());

        // 调用
        SurveySubmitRespVO respVO = submitService.submit(buildSubmitBO(survey, "q_radio", choice("a")));
        // 断言：不影响提交结果
        assertEquals(SurveySubmitOutcomeEnum.SUBMITTED.getOutcome(), respVO.getOutcome());
        assertEquals(1L, answerMapper.selectCount());
        verify(ownerMailService).sendOwnerMailAsync(survey.getId());

        // mock 数据：没有开启
        SurveyDO otherSurvey = createSurvey(buildSurvey(new SurveyDO.Collect()));

        // 调用
        submitService.submit(buildSubmitBO(otherSurvey, "q_radio", choice("a")));
        // 断言
        verify(ownerMailService, never()).sendOwnerMailAsync(otherSurvey.getId());
    }

    @Test
    public void testSubmit_vote() {
        // mock 数据
        SurveyDO.Collect collect = new SurveyDO.Collect().setResultType(SurveyResultTypeEnum.VOTE.getType());
        SurveyDO survey = createSurvey(buildSurvey(collect));
        SurveyDO anonymousSurvey = createSurvey(buildSurvey(collect).setAnonymous(true));
        // mock 方法
        List<SurveyQuestionStatRespVO> votes = Collections.singletonList(new SurveyQuestionStatRespVO());
        when(statisticsService.getVoteStatList(eq(survey.getId()), eq(Collections.singletonList("q_radio"))))
                .thenReturn(votes);

        // 调用
        SurveySubmitRespVO respVO = submitService.submit(buildSubmitBO(survey, "q_radio", choice("a")));
        // 断言：只展示可投票的题目
        assertEquals(SurveyResultTypeEnum.VOTE.getType(), respVO.getResultType());
        assertEquals(votes, respVO.getVotes());

        // 调用：匿名问卷
        SurveySubmitRespVO anonymousRespVO = submitService.submit(
                buildSubmitBO(anonymousSurvey, "q_radio", choice("a")));
        // 断言：不公开投票结果，退回感谢语
        assertEquals(SurveyResultTypeEnum.THANKS.getType(), anonymousRespVO.getResultType());
        assertNull(anonymousRespVO.getVotes());
    }

    @Test
    public void testSubmit_captcha() {
        // mock 数据：开启了人机验证
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect().setCaptchaEnabled(true)));
        SurveySubmitReqBO submitBO = buildSubmitBO(survey, "q_radio", choice("a")).setCaptchaVerification("token");

        // 调用
        submitService.submit(submitBO);
        // 断言
        verify(captchaValidator).validate("token");

        // 调用：断网后重试
        submitService.submit(submitBO);
        // 断言：重复提交不再校验，避免误报验证码失效
        verify(captchaValidator).validate(any());
    }

    @Test
    public void testSubmit_notOpen() {
        // mock 数据
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect().setClosedMessage("<p>已截止</p>"))
                .setEndTime(LocalDateTime.now().minusMinutes(1)));

        // 调用，并断言异常
        assertServiceException(() -> submitService.submit(buildSubmitBO(survey, "q_radio", choice("a"))),
                PUBLIC_NOT_OPEN, "已截止");
    }

    @Test
    public void testSubmit_pausedAfterRead() {
        // mock 数据：读取后、写入前被暂停
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect()));
        surveyMapper.updateById(new SurveyDO().setId(survey.getId())
                .setStatus(SurveyStatusEnum.PAUSED.getStatus()));

        // 调用，并断言异常
        assertServiceException(() -> submitService.submit(buildSubmitBO(survey, "q_radio", choice("a"))),
                PUBLIC_NOT_OPEN, "问卷已停止收集");
        // 断言：没有写入答卷
        assertEquals(0L, answerMapper.selectCount());
    }

    @Test
    public void testSubmit_pausedReleaseIpLimit() {
        // mock 数据：未设回收上限，IP 限 1 次；读取后、写入前被暂停
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect().setIpLimitPeriod(SurveyIpLimitPeriodEnum.TOTAL.getPeriod()).setIpLimitCount(1)));
        SurveyOptionQuotaDO quota = createQuota(survey, "a", 5);
        surveyMapper.updateById(new SurveyDO().setId(survey.getId())
                .setStatus(SurveyStatusEnum.PAUSED.getStatus()));
        // 准备参数
        SurveySubmitReqBO submitBO = buildSubmitBO(survey, "q_radio", choice("a"));

        // 调用，并断言异常
        assertServiceException(() -> submitService.submit(submitBO), PUBLIC_NOT_OPEN, "问卷已停止收集");
        // 断言：没有写入
        assertNull(getAnswer(submitBO));
        assertEquals(0, optionQuotaMapper.selectById(quota.getId()).getUsedCount());
        assertEquals(0, surveyMapper.selectById(survey.getId()).getAnswerCount());

        // mock 数据：恢复收集
        surveyMapper.updateById(new SurveyDO().setId(survey.getId())
                .setStatus(SurveyStatusEnum.COLLECTING.getStatus()));

        // 调用，并断言：IP 次数已退回，可以重新提交
        assertEquals(SurveySubmitOutcomeEnum.SUBMITTED.getOutcome(), submitService.submit(submitBO).getOutcome());
    }

    @Test
    public void testSubmit_versionOutdated() {
        // mock 数据：重新发布时改为匿名
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect()));
        when(versionService.getVersion(any(), any())).thenReturn(buildVersion(survey).setAnonymous(true));

        // 调用，并断言异常
        assertServiceException(() -> submitService.submit(buildSubmitBO(survey, "q_radio", choice("a"))),
                PUBLIC_VERSION_OUTDATED);

        // mock 方法：版本不存在
        when(versionService.getVersion(any(), any())).thenReturn(null);

        // 调用，并断言异常
        assertServiceException(() -> submitService.submit(buildSubmitBO(survey, "q_radio", choice("a"))),
                PUBLIC_VERSION_OUTDATED);
    }

    @Test
    public void testSubmit_answerInvalid() {
        // mock 数据
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect()));

        // 调用，并断言异常：必填、无效选项、附件地址不是 http(s)
        assertAnswerInvalid(buildSubmitBO(survey, "q_name", "芋艿"));
        assertAnswerInvalid(buildSubmitBO(survey, "q_radio", choice("x")));
        assertAnswerInvalid(buildSubmitBO(survey, "q_radio", choice("b"), "q_upload", Collections.singletonList(
                map("name", "a.png", "url", "javascript:alert(1)//a.png", "size", 1))));
        // 断言：没有写入答卷
        assertEquals(0L, answerMapper.selectCount());
    }

    private void assertAnswerInvalid(SurveySubmitReqBO submitBO) {
        ServiceException exception = assertThrows(ServiceException.class, () -> submitService.submit(submitBO));
        assertEquals(ANSWER_INVALID.getCode(), exception.getCode());
    }

    private SurveyDO createSurvey(SurveyDO survey) {
        surveyMapper.insert(survey);
        when(versionService.getVersion(survey.getId(), VERSION)).thenReturn(buildVersion(survey));
        return survey;
    }

    private SurveyOptionQuotaDO createQuota(SurveyDO survey, String optionKey, int limitCount) {
        SurveyOptionQuotaDO quota = buildQuota(survey.getId(), SurveySlotKeyUtils.option("q_radio", optionKey),
                limitCount, 0);
        optionQuotaMapper.insert(quota);
        return quota;
    }

    private SurveyAnswerDO getAnswer(SurveySubmitReqBO submitBO) {
        return answerMapper.selectOne(SurveyAnswerDO::getClientAnswerId, submitBO.getClientAnswerId());
    }

}
