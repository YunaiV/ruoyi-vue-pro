package cn.iocoder.yudao.module.survey.service.answer;

import cn.hutool.core.date.LocalDateTimeUtil;
import cn.hutool.core.io.FileUtil;
import cn.hutool.core.util.IdUtil;
import cn.hutool.crypto.digest.DigestUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.exception.ErrorCode;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.common.util.string.StrUtils;
import cn.iocoder.yudao.framework.common.util.validation.ValidationUtils;
import cn.iocoder.yudao.framework.excel.core.util.ExcelUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbAndRedisUnitTest;
import cn.iocoder.yudao.framework.web.config.WebProperties;
import cn.iocoder.yudao.module.infra.api.file.FileApi;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyAnswerAuditReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyAnswerBatchRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyAnswerCheckInReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyAnswerCheckInRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyAnswerCreateReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyAnswerExportReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyAnswerImportRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyAnswerOcrRecognizeReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyAnswerUpdateReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyAnswerUpdateStatusReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyAnswerUpdateStatusRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyAnswerUploadReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyOcrRecognizeRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveySubmitRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyUploadRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.statistics.vo.SurveyQuestionStatRespVO;
import cn.iocoder.yudao.module.survey.dal.dataobject.answer.SurveyAnswerDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyOptionQuotaDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyRespondentDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyVersionDO;
import cn.iocoder.yudao.module.survey.dal.mysql.answer.SurveyAnswerMapper;
import cn.iocoder.yudao.module.survey.dal.mysql.survey.SurveyMapper;
import cn.iocoder.yudao.module.survey.dal.mysql.survey.SurveyOptionQuotaMapper;
import cn.iocoder.yudao.module.survey.dal.mysql.survey.SurveyRespondentMapper;
import cn.iocoder.yudao.module.survey.dal.redis.answer.SurveyAnswerDraftRedisDAO;
import cn.iocoder.yudao.module.survey.dal.redis.answer.SurveyAnswerOpenTimeRedisDAO;
import cn.iocoder.yudao.module.survey.dal.redis.answer.SurveyDrawPoolRedisDAO;
import cn.iocoder.yudao.module.survey.dal.redis.answer.SurveyIpLimitRedisDAO;
import cn.iocoder.yudao.module.survey.dal.redis.answer.SurveyUploadSizeRedisDAO;
import cn.iocoder.yudao.module.survey.dal.redis.survey.SurveyHttpOptionRedisDAO;
import cn.iocoder.yudao.module.survey.enums.answer.SurveyAnswerAuditStatusEnum;
import cn.iocoder.yudao.module.survey.enums.answer.SurveyAnswerSourceEnum;
import cn.iocoder.yudao.module.survey.enums.answer.SurveyAnswerStatusEnum;
import cn.iocoder.yudao.module.survey.enums.answer.SurveySubmitOutcomeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyAccessModeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyIpLimitPeriodEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyRespondentScopeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyRespondentSourceEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyRespondentTypeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyResultTypeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyStatusEnum;
import cn.iocoder.yudao.module.survey.enums.webhook.SurveyWebhookEventEnum;
import cn.iocoder.yudao.module.survey.framework.ai.core.SurveyAiClient;
import cn.iocoder.yudao.module.survey.framework.config.SurveyProperties;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyHttpOptionConfig;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyQuestion;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveySchema;
import cn.iocoder.yudao.module.survey.framework.engine.core.score.SurveyScoreEngine;
import cn.iocoder.yudao.module.survey.framework.engine.core.score.SurveyScoreResult;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveyRandomDrawUtils;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveyRandomNumberUtils;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveySlot;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveySlotKeyUtils;
import cn.iocoder.yudao.module.survey.service.answer.bo.SurveyAnswerSubmitReqBO;
import cn.iocoder.yudao.module.survey.service.answer.bo.SurveyExportExcelRespBO;
import cn.iocoder.yudao.module.survey.service.answer.bo.SurveySubmitReqBO;
import cn.iocoder.yudao.module.survey.service.group.SurveyGroupService;
import cn.iocoder.yudao.module.survey.service.ocr.SurveyOcrService;
import cn.iocoder.yudao.module.survey.service.sensitiveword.SurveySensitiveWordService;
import cn.iocoder.yudao.module.survey.service.statistics.SurveyStatisticsService;
import cn.iocoder.yudao.module.survey.service.survey.SurveyOptionQuotaServiceImpl;
import cn.iocoder.yudao.module.survey.service.survey.SurveyOptionSourceServiceImpl;
import cn.iocoder.yudao.module.survey.service.survey.SurveyPermissionService;
import cn.iocoder.yudao.module.survey.service.survey.SurveyRespondentServiceImpl;
import cn.iocoder.yudao.module.survey.service.survey.SurveyServiceImpl;
import cn.iocoder.yudao.module.survey.service.survey.SurveyTestData;
import cn.iocoder.yudao.module.survey.service.survey.SurveyVersionService;
import cn.iocoder.yudao.module.survey.service.template.SurveyTemplateService;
import cn.iocoder.yudao.module.survey.service.webhook.SurveyWebhookLogService;
import cn.iocoder.yudao.module.survey.util.SurveyHttpOptionUtils;
import cn.iocoder.yudao.module.survey.util.SurveyPrivacyUtils;
import cn.iocoder.yudao.module.survey.util.SurveyQuestionUtils;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO;
import cn.iocoder.yudao.module.system.api.dict.DictDataApi;
import cn.iocoder.yudao.module.system.api.mail.MailSendApi;
import cn.iocoder.yudao.module.system.api.mail.dto.MailSendSingleToUserReqDTO;
import cn.iocoder.yudao.module.system.api.notify.NotifyMessageSendApi;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import cn.iocoder.yudao.module.system.api.sms.SmsCodeApi;
import cn.iocoder.yudao.module.system.api.sms.dto.code.SmsCodeSendReqDTO;
import cn.iocoder.yudao.module.system.api.sms.dto.code.SmsCodeUseReqDTO;
import cn.iocoder.yudao.module.system.api.social.SocialClientApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import cn.iocoder.yudao.module.system.enums.sms.SmsSceneEnum;
import com.github.yulichang.autoconfigure.MybatisPlusJoinAutoConfiguration;
import jakarta.annotation.Resource;
import jakarta.validation.ConstraintViolationException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.MockedStatic;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.DefaultTransactionDefinition;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import javax.sql.DataSource;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.survey.enums.ErrorCodeConstants.*;
import static cn.iocoder.yudao.module.survey.service.answer.SurveyAnswerTestData.*;
import static cn.iocoder.yudao.module.survey.service.answer.SurveyAnswerTestData.VERSION;
import static cn.iocoder.yudao.module.survey.service.answer.SurveyAnswerTestData.choice;
import static cn.iocoder.yudao.module.survey.service.answer.SurveyAnswerTestData.map;
import static cn.iocoder.yudao.module.survey.service.answer.SurveySubmitTestData.*;
import static cn.iocoder.yudao.module.survey.service.survey.SurveyTestData.OWNER_ID;
import static cn.iocoder.yudao.module.survey.service.survey.SurveyTestData.TENANT_ID;
import static cn.iocoder.yudao.module.system.enums.ErrorCodeConstants.SMS_CODE_NOT_FOUND;
import static cn.iocoder.yudao.module.survey.service.survey.SurveyTestData.buildDictData;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.*;

/**
 * {@link SurveyAnswerUpdateServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@ExtendWith(OutputCaptureExtension.class)
@Import({SurveyAnswerUpdateServiceImpl.class, SurveyAnswerQueryServiceImpl.class, SurveyServiceImpl.class,
        SurveyRespondentServiceImpl.class, SurveyOptionQuotaServiceImpl.class, SurveyAnswerDraftRedisDAO.class,
        SurveyIpLimitRedisDAO.class, SurveyProperties.class, SurveyTestData.TenantConfiguration.class,
        SurveyOptionSourceServiceImpl.class, SurveyHttpOptionRedisDAO.class, SurveyAnswerOpenTimeRedisDAO.class,
        SurveyUploadSizeRedisDAO.class, SurveyDrawPoolRedisDAO.class})
@ImportAutoConfiguration(MybatisPlusJoinAutoConfiguration.class) // 基类未引入，查询回收站时需要
@MockitoBean(types = {SurveyGroupService.class, SurveyTemplateService.class, SurveySensitiveWordService.class,
        SurveyAiClient.class, NotifyMessageSendApi.class, PermissionApi.class, SocialClientApi.class})
public class SurveyAnswerUpdateServiceImplTest extends BaseDbAndRedisUnitTest {

    private static final Long USER_ID = 1L;
    private static final SurveySlot SLOT_A = SurveySlotKeyUtils.option("q_radio", "a");
    private static final SurveySlot SLOT_B = SurveySlotKeyUtils.option("q_radio", "b");

    @MockitoSpyBean
    private SurveyAnswerUpdateServiceImpl answerUpdateService;
    @Resource
    private PlatformTransactionManager transactionManager;
    @Resource
    private SurveyAnswerQueryServiceImpl answerQueryService;
    @Resource
    private SurveyOptionQuotaServiceImpl optionQuotaService;

    @Resource
    private SurveyMapper surveyMapper;
    @Resource
    private SurveyAnswerMapper answerMapper;
    @Resource
    private SurveyOptionQuotaMapper optionQuotaMapper;
    @Resource
    private SurveyRespondentMapper respondentMapper;
    @Resource
    private SurveyIpLimitRedisDAO ipLimitRedisDAO;
    @Resource
    private DataSource dataSource;
    @MockitoSpyBean
    private SurveyAnswerDraftRedisDAO answerDraftRedisDAO;
    @Resource
    private SurveyHttpOptionRedisDAO httpOptionRedisDAO;
    @Resource
    private SurveyAnswerOpenTimeRedisDAO answerOpenTimeRedisDAO;
    @Resource
    private SurveyUploadSizeRedisDAO uploadSizeRedisDAO;
    @Resource
    private SurveyDrawPoolRedisDAO drawPoolRedisDAO;

    @MockitoBean
    private DictDataApi dictDataApi;
    @MockitoBean
    private SurveyPermissionService permissionService;
    @MockitoBean
    private SurveyVersionService versionService;
    @MockitoBean
    private SurveyStatisticsService statisticsService;
    @MockitoBean
    private SurveyWebhookLogService webhookLogService;
    @MockitoBean
    private AdminUserApi adminUserApi;
    @MockitoBean
    private DeptApi deptApi;
    @MockitoBean
    private FileApi fileApi;
    @MockitoBean
    private MailSendApi mailSendApi;
    @MockitoBean
    private SmsCodeApi smsCodeApi;
    @MockitoBean
    private WebProperties webProperties;
    @MockitoBean
    private SurveyOcrService ocrService;

    /**
     * 已提交的答卷，及其占用的名额与填报对象；由 {@link #createSubmittedAnswer()} 准备
     */
    private SurveyDO submittedSurvey;
    private SurveyOptionQuotaDO quotaA;
    private SurveyOptionQuotaDO quotaB;
    private SurveyRespondentDO submittedRespondent;
    private SurveyAnswerDO submittedAnswer;

    @BeforeEach
    public void setUp() {
        TenantContextHolder.setTenantId(TENANT_ID);
        when(versionService.getSchema(any(), any())).thenAnswer(invocation -> buildSchema());
    }

    @AfterEach
    public void tearDown() {
        TenantContextHolder.clear();
        SecurityContextHolder.clearContext();
    }

    @Test
    public void testCreateAnswer_success() {
        // mock 数据：已暂停收集，并设置了访问密码、IP 限次与最短时长；甲的名额剩余 1 个
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect().setMinAnswerDuration(60)
                .setIpLimitPeriod(SurveyIpLimitPeriodEnum.TOTAL.getPeriod()).setIpLimitCount(1))
                .setAccessMode(SurveyAccessModeEnum.PASSWORD.getMode()).setStatus(SurveyStatusEnum.PAUSED.getStatus())
                .setEndTime(LocalDateTime.now().minusDays(1))
                .setChannels(Collections.singletonList(new SurveyDO.Channel().setCode("paper"))));
        mockWritable(survey);
        SurveyOptionQuotaDO quota = createQuota(survey, "a", 1);
        // 准备参数
        SurveyAnswerCreateReqVO createReqVO = buildCreateReqVO(survey, "q_radio", choice("a"), "q_extra", "补充")
                .setChannelCode("paper").setReviewRemark("纸质问卷");

        // 调用
        Long id = answerUpdateService.createAnswer(createReqVO, USER_ID);
        // 断言：按线上版本计分，实名问卷同样不把操作人当作填写人
        SurveyAnswerDO answer = answerMapper.selectById(id);
        assertEquals(SurveyAnswerStatusEnum.VALID.getStatus(), answer.getStatus());
        assertEquals(SurveySubmitTestData.VERSION, answer.getVersion());
        assertEquals(map("q_radio", choice("a"), "q_extra", "补充"), answer.getAnswers());
        assertEquals(0, BigDecimal.TEN.compareTo(answer.getTotalScore()));
        assertEquals("paper", answer.getChannelCode());
        assertEquals("纸质问卷", answer.getReviewRemark());
        assertNotNull(answer.getEndTime());
        assertNull(answer.getStartTime());
        assertNull(answer.getDuration());
        assertNoIdentity(answer);
        assertEquals(SurveyAnswerSourceEnum.ADMIN, SurveyAnswerSourceEnum.ofClientAnswerId(answer.getClientAnswerId()));
        // 断言：占用名额与总量，并推送提交事件
        assertEquals(1, optionQuotaMapper.selectById(quota.getId()).getUsedCount());
        assertEquals(1, surveyMapper.selectById(survey.getId()).getAnswerCount());
        verify(webhookLogService).createWebhookLogList(any(), argThat(log -> id.equals(log.getId())),
                eq(SurveyWebhookEventEnum.ANSWER_SUBMIT), eq("create"));

        // 调用，并断言异常：名额已满，整体回滚
        assertServiceException(() -> answerUpdateService.createAnswer(createReqVO, USER_ID), QUOTA_FULL, "1", "甲");
        // 断言：没有写入，总量不变
        assertEquals(1L, answerMapper.selectCount());
        assertEquals(1, surveyMapper.selectById(survey.getId()).getAnswerCount());
    }

    @Test
    public void testCreateAnswer_anonymous() {
        // mock 数据
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect()).setAnonymous(true));
        mockWritable(survey);

        // 调用
        Long id = answerUpdateService.createAnswer(buildCreateReqVO(survey, "q_radio", choice("b")), USER_ID);
        // 断言：不落身份字段，未配置的渠道归为默认
        SurveyAnswerDO answer = answerMapper.selectById(id);
        assertTrue(answer.getAnonymous());
        assertEquals("default", answer.getChannelCode());
        assertNoIdentity(answer);
    }

    @Test
    public void testCreateAnswer_notPublished() {
        // mock 数据：从未发布的草稿
        SurveyDO survey = buildSurvey(new SurveyDO.Collect()).setId(SURVEY_ID)
                .setStatus(SurveyStatusEnum.DRAFT.getStatus()).setVersion(null);
        mockWritable(survey);

        // 调用，并断言异常
        assertServiceException(() -> answerUpdateService.createAnswer(
                buildCreateReqVO(survey, "q_radio", choice("b")), USER_ID), SURVEY_NOT_PUBLISHED);
        assertServiceException(() -> answerUpdateService.uploadFile(new SurveyAnswerUploadReqVO().setSurveyId(SURVEY_ID)
                .setQuestionKey("q_upload").setFile(buildFile("a.pdf", 10)), USER_ID), SURVEY_NOT_PUBLISHED);
        assertServiceException(() -> answerUpdateService.getImportTemplate(SURVEY_ID, USER_ID), SURVEY_NOT_PUBLISHED);
    }

    @Test
    public void testCreateAnswer_noPermission() {
        // mock 方法
        when(permissionService.validateSurveyWritable(eq(SURVEY_ID), eq(USER_ID)))
                .thenThrow(exception(SURVEY_NO_PERMISSION));

        // 调用，并断言异常
        assertServiceException(() -> answerUpdateService.createAnswer(new SurveyAnswerCreateReqVO()
                .setSurveyId(SURVEY_ID).setAnswers(map("q_radio", choice("b"))), USER_ID), SURVEY_NO_PERMISSION);
        // 断言：没有写入
        assertEquals(0L, answerMapper.selectCount());
    }

    @Test
    public void testCreateAnswer_invalid() {
        // mock 数据：总量上限为 1
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect()).setMaxAnswerCount(1));
        mockWritable(survey);

        // 调用，并断言异常：必填题未填
        assertServiceException(() -> answerUpdateService.createAnswer(buildCreateReqVO(survey), USER_ID),
                ANSWER_INVALID, "第 1 题「选择」不能为空");

        // 调用，并断言异常：总量已满
        answerUpdateService.createAnswer(buildCreateReqVO(survey, "q_radio", choice("b")), USER_ID);
        assertServiceException(() -> answerUpdateService.createAnswer(
                buildCreateReqVO(survey, "q_radio", choice("b")), USER_ID), ANSWER_TOTAL_FULL);
        // 断言：没有写入
        assertEquals(1L, answerMapper.selectCount());
    }

    @Test
    public void testCreateAnswer_screened() {
        // mock 数据
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect()));
        mockWritable(survey);

        // 调用
        Long id = answerUpdateService.createAnswer(buildCreateReqVO(survey, "q_radio", choice("c")), USER_ID);
        // 断言：不计总量，不推送
        assertEquals(SurveyAnswerStatusEnum.SCREENED.getStatus(), answerMapper.selectById(id).getStatus());
        assertEquals(0, surveyMapper.selectById(survey.getId()).getAnswerCount());
        verifyNoInteractions(webhookLogService);
    }

    @Test
    public void testCreateAnswer_notRepeat() {
        // mock 数据
        SurveyDO survey = createNotRepeatSurvey();
        mockWritable(survey);
        insertAnswer(buildAnswer(survey.getId(), "q_radio", choice("b"), "q_name", "芋艿"));

        // 调用，并断言异常
        assertServiceException(() -> answerUpdateService.createAnswer(
                        buildCreateReqVO(survey, "q_radio", choice("b"), "q_name", "芋艿"), USER_ID),
                ANSWER_DUPLICATE_VALUE, 2, "姓名");
        // 断言：总量已回滚
        assertEquals(0, surveyMapper.selectById(survey.getId()).getAnswerCount());
    }

    @Test
    public void testCreateAnswer_notRepeatConcurrently() throws Exception {
        // mock 数据
        SurveyDO survey = createNotRepeatSurvey();
        mockWritable(survey);

        // 调用：同时补录相同的姓名
        List<Throwable> errors = runConcurrently(5, index -> answerUpdateService.createAnswer(
                buildCreateReqVO(survey, "q_radio", choice("b"), "q_name", "芋艿"), USER_ID));
        // 断言：只有一份成功
        assertEquals(4, errors.size(), errors::toString);
        errors.forEach(error -> assertEquals(ANSWER_DUPLICATE_VALUE.getCode(),
                assertInstanceOf(ServiceException.class, error).getCode()));
        assertEquals(1L, answerMapper.selectCount());
        assertEquals(1, surveyMapper.selectById(survey.getId()).getAnswerCount());
    }

    @Test
    public void testCreateAnswer_randomNumber() {
        // mock 数据
        SurveyDO survey = createRandomNumberSurvey();
        mockWritable(survey);

        // 调用
        Long id = answerUpdateService.createAnswer(
                buildCreateReqVO(survey, "q_radio", choice("b"), "q_code", "BM-FAKE"), USER_ID);
        // 断言：由服务端生成
        String code = (String) answerMapper.selectById(id).getAnswers().get("q_code");
        assertTrue(code.matches("BM-\\d{8}-\\d{6}"), code);
    }

    @Test
    public void testCreateAnswer_smsAndOrganization() {
        // mock 数据：手机号需要短信验证码
        SurveyDO smsSurvey = createSmsSurvey(new SurveyDO.Collect());
        mockWritable(smsSurvey);

        // 调用，并断言：不要求短信验证码
        assertNotNull(answerUpdateService.createAnswer(
                buildCreateReqVO(smsSurvey, "q_radio", choice("b"), "q_mobile", "13800138000"), USER_ID));
        verifyNoInteractions(smsCodeApi);

        // mock 数据：包含成员选择题
        SurveyDO survey = createOrganizationSurvey(new SurveyDO.Collect());
        mockWritable(survey);

        // 调用
        Long id = answerUpdateService.createAnswer(buildCreateReqVO(survey, "q_radio", choice("b"),
                "q_user", map("ids", Collections.singletonList(1))), USER_ID);
        // 断言：名称以真实数据为准
        assertEquals(map("ids", Collections.singletonList(1), "names", Collections.singletonList("张三")),
                answerMapper.selectById(id).getAnswers().get("q_user"));
    }

    @Test
    public void testUpdateAnswerByAdmin_success() {
        // mock 数据：已有 1 份选了甲的有效答卷
        createSubmittedAnswer();

        // 调用：由甲改为乙
        answerUpdateService.updateAnswer(buildUpdateReqVO(submittedAnswer, "q_radio", choice("b"), "q_name", "芋艿")
                .setReviewRemark("回访更正"), USER_ID);
        // 断言：重新计分，名额按差异更新
        SurveyAnswerDO dbAnswer = answerMapper.selectById(submittedAnswer.getId());
        assertEquals(map("q_radio", choice("b"), "q_name", "芋艿"), dbAnswer.getAnswers());
        assertEquals(0, BigDecimal.valueOf(5).compareTo(dbAnswer.getTotalScore()));
        assertEquals("回访更正", dbAnswer.getReviewRemark());
        assertUsed(0, 1, 1, 1);
        verify(permissionService).validateSurveyWritable(eq(submittedSurvey.getId()), eq(USER_ID));
        verify(webhookLogService).createWebhookLogList(any(), any(),
                eq(SurveyWebhookEventEnum.ANSWER_UPDATE), eq("update"));

        // 调用，并断言：不传备注时保持原备注，未传入的题目视为未作答
        answerUpdateService.updateAnswer(buildUpdateReqVO(submittedAnswer, "q_radio", choice("b")), USER_ID);
        dbAnswer = answerMapper.selectById(submittedAnswer.getId());
        assertEquals("回访更正", dbAnswer.getReviewRemark());
        assertEquals(map("q_radio", choice("b")), dbAnswer.getAnswers());

        // 调用，并断言：传空串时清空备注
        answerUpdateService.updateAnswer(buildUpdateReqVO(submittedAnswer, "q_radio", choice("b"))
                .setReviewRemark(""), USER_ID);
        assertEquals("", answerMapper.selectById(submittedAnswer.getId()).getReviewRemark());
    }

    @Test
    public void testUpdateAnswerByAdmin_rejected() {
        // mock 数据：已有 1 份选了甲的有效答卷；乙的名额已满
        createSubmittedAnswer();
        optionQuotaMapper.updateById(new SurveyOptionQuotaDO().setId(quotaB.getId()).setUsedCount(1));

        // 调用，并断言异常：名额已满、答案不合法、会被甄别淘汰
        assertServiceException(() -> answerUpdateService.updateAnswer(
                buildUpdateReqVO(submittedAnswer, "q_radio", choice("b")), USER_ID), QUOTA_FULL, "1", "乙");
        assertServiceException(() -> answerUpdateService.updateAnswer(
                buildUpdateReqVO(submittedAnswer), USER_ID), ANSWER_INVALID, "第 1 题「选择」不能为空");
        assertServiceException(() -> answerUpdateService.updateAnswer(
                buildUpdateReqVO(submittedAnswer, "q_radio", choice("c")), USER_ID), ANSWER_UPDATE_SCREENED);
        // 断言：没有修改
        assertEquals(submittedAnswer.getAnswers(), answerMapper.selectById(submittedAnswer.getId()).getAnswers());
        assertUsed(1, 1, 1, 1);

        // 调用，并断言异常：作废、甄别淘汰的答卷不能编辑
        for (SurveyAnswerStatusEnum status : Arrays.asList(SurveyAnswerStatusEnum.INVALID, SurveyAnswerStatusEnum.SCREENED)) {
            answerMapper.updateById(new SurveyAnswerDO().setId(submittedAnswer.getId()).setStatus(status.getStatus()));
            assertServiceException(() -> answerUpdateService.updateAnswer(
                    buildUpdateReqVO(submittedAnswer, "q_radio", choice("a")), USER_ID), ANSWER_UPDATE_NOT_VALID);
        }
    }

    @Test
    public void testUpdateAnswerByAdmin_notRepeat() {
        // mock 数据
        SurveyDO survey = createNotRepeatSurvey();
        SurveyAnswerDO answer = insertAnswer(buildAnswer(survey.getId(), "q_radio", choice("b"), "q_name", "芋艿"));
        insertAnswer(buildAnswer(survey.getId(), "q_radio", choice("b"), "q_name", "源码"));

        // 调用，并断言：保留自己的姓名
        answerUpdateService.updateAnswer(
                buildUpdateReqVO(answer, "q_radio", choice("b"), "q_name", "芋艿", "q_secret", "备注"), USER_ID);
        assertEquals("备注", answerMapper.selectById(answer.getId()).getAnswers().get("q_secret"));

        // 调用，并断言异常：改为其它答卷的姓名
        assertServiceException(() -> answerUpdateService.updateAnswer(
                        buildUpdateReqVO(answer, "q_radio", choice("b"), "q_name", "源码"), USER_ID),
                ANSWER_DUPLICATE_VALUE, 2, "姓名");
    }

    @Test
    public void testUpdateAnswerByAdmin_randomNumber() {
        // mock 数据：q_code3 仅选「甲」时显示
        SurveyDO survey = createRandomNumberSurvey();
        SurveyAnswerDO answer = insertAnswer(buildAnswer(survey.getId(), "q_radio", choice("b"),
                "q_code", "BM-1", "q_code2", "ABCD1234"));

        // 调用：由乙改为甲，并伪造编号
        answerUpdateService.updateAnswer(buildUpdateReqVO(answer, "q_radio", choice("a"), "q_code", "BM-FAKE"), USER_ID);
        // 断言：保留原编号，新显示的题目补充生成
        Map<String, Object> answers = answerMapper.selectById(answer.getId()).getAnswers();
        assertEquals("BM-1", answers.get("q_code"));
        assertEquals("ABCD1234", answers.get("q_code2"));
        assertNotNull(answers.get("q_code3"));
    }

    @Test
    public void testUpdateAnswerByAdmin_organization() {
        // mock 数据：所选的王五已停用
        SurveyDO survey = createOrganizationSurvey(new SurveyDO.Collect());
        Map<String, Object> disabledUser = map("ids", Collections.singletonList(3), "names", Collections.singletonList("王五"));
        SurveyAnswerDO answer = insertAnswer(buildAnswer(survey.getId(), "q_radio", choice("b"), "q_user", disabledUser));

        // 调用，并断言：没有修改成员时，可以编辑其它题目
        answerUpdateService.updateAnswer(
                buildUpdateReqVO(answer, "q_radio", choice("b"), "q_name", "芋艿", "q_user", disabledUser), USER_ID);
        Map<String, Object> answers = answerMapper.selectById(answer.getId()).getAnswers();
        assertEquals("芋艿", answers.get("q_name"));
        assertEquals(disabledUser, answers.get("q_user"));

        // 调用，并断言异常：新选择已停用的部门
        assertServiceException(() -> answerUpdateService.updateAnswer(buildUpdateReqVO(answer, "q_radio", choice("b"),
                        "q_dept", map("ids", Collections.singletonList(200))), USER_ID),
                ANSWER_ORGANIZATION_INVALID, 7, "部门");
    }

    @Test
    public void testUpdateAnswerByAdmin_noPermission() {
        // mock 数据
        SurveyAnswerDO answer = insertAnswer(buildAnswer(VERSION));
        // mock 方法
        when(permissionService.validateSurveyWritable(eq(SURVEY_ID), eq(USER_ID)))
                .thenThrow(exception(SURVEY_NO_PERMISSION));

        // 调用，并断言异常
        assertServiceException(() -> answerUpdateService.updateAnswer(
                buildUpdateReqVO(answer, "q_radio", choice("b")), USER_ID), SURVEY_NO_PERMISSION);
        assertServiceException(() -> answerUpdateService.updateAnswer(
                new SurveyAnswerUpdateReqVO().setId(-1L).setAnswers(map()), USER_ID), ANSWER_NOT_EXISTS);
    }

    @Test
    public void testUploadFileByAdmin_success() {
        // mock 数据
        SurveyDO survey = createUploadSurvey();
        mockWritable(survey);
        // mock 方法
        when(fileApi.createFile(any(), any(), isNull(), any()))
                .thenAnswer(invocation -> "https://www.iocoder.cn/" + invocation.getArgument(1));
        // 准备参数
        SurveyAnswerUploadReqVO uploadReqVO = new SurveyAnswerUploadReqVO().setSurveyId(survey.getId())
                .setVersion(SurveySubmitTestData.VERSION).setQuestionKey("q_upload").setFile(buildFile("附件.pdf", 10));

        // 调用，并断言
        assertEquals("附件.pdf", answerUpdateService.uploadFile(uploadReqVO, USER_ID).getName());

        // 调用，并断言异常：没有编辑权限
        when(permissionService.validateSurveyWritable(eq(survey.getId()), eq(2L)))
                .thenThrow(exception(SURVEY_NO_PERMISSION));
        assertServiceException(() -> answerUpdateService.uploadFile(uploadReqVO, 2L), SURVEY_NO_PERMISSION);
        verify(fileApi, times(1)).createFile(any(), any(), any(), any());
    }

    @Test
    public void testRecognizeOcr_success() {
        // mock 数据
        SurveyDO survey = createUploadSurvey();
        mockWritable(survey);
        // mock 方法
        MockMultipartFile file = buildFile("证件.png", 10);
        SurveyOcrRecognizeRespVO respVO = new SurveyOcrRecognizeRespVO().setScene("id_card");
        when(ocrService.recognizeQuestion(eq(survey.getId()), eq(SurveySubmitTestData.VERSION), eq("q_upload"),
                same(file), eq("user:" + USER_ID), isNull())).thenReturn(respVO);
        // 准备参数
        SurveyAnswerOcrRecognizeReqVO reqVO = new SurveyAnswerOcrRecognizeReqVO().setSurveyId(survey.getId())
                .setQuestionKey("q_upload").setFile(file);

        // 调用，并断言：没有版本时取线上版本，也可以指定版本
        assertSame(respVO, answerUpdateService.recognizeOcr(reqVO, USER_ID));
        assertSame(respVO, answerUpdateService.recognizeOcr(reqVO.setVersion(SurveySubmitTestData.VERSION), USER_ID));
    }

    @Test
    public void testRecognizeOcr_version() {
        // mock 数据：打开表单后发布了新版本
        SurveyDO survey = createUploadSurvey();
        Integer newVersion = SurveySubmitTestData.VERSION + 1;
        survey.setVersion(newVersion);

        // 调用：没有版本时取线上版本，否则使用打开表单时的版本
        answerUpdateService.recognizeOcr(survey, null, "q_upload", null, "ip:127.0.0.1", 60);
        answerUpdateService.recognizeOcr(survey, SurveySubmitTestData.VERSION, "q_upload", null, "ip:127.0.0.1", 60);
        // 断言
        verify(ocrService).recognizeQuestion(eq(survey.getId()), eq(newVersion), eq("q_upload"), isNull(), eq("ip:127.0.0.1"), eq(60));
        verify(ocrService).recognizeQuestion(eq(survey.getId()), eq(SurveySubmitTestData.VERSION), eq("q_upload"), isNull(),
                eq("ip:127.0.0.1"), eq(60));

        // 调用，并断言异常：版本不存在
        assertServiceException(() -> answerUpdateService.recognizeOcr(survey, 999, "q_upload", null, "ip:127.0.0.1", 60),
                SHARE_VERSION_OUTDATED);
    }

    @Test
    public void testRecognizeOcr_noPermission() {
        // mock 数据
        SurveyDO survey = createUploadSurvey();
        // mock 方法
        when(permissionService.validateSurveyWritable(eq(survey.getId()), eq(USER_ID)))
                .thenThrow(exception(SURVEY_NO_PERMISSION));
        // 准备参数
        SurveyAnswerOcrRecognizeReqVO reqVO = new SurveyAnswerOcrRecognizeReqVO().setSurveyId(survey.getId())
                .setQuestionKey("q_upload").setFile(buildFile("证件.png", 10));

        // 调用，并断言异常
        assertServiceException(() -> answerUpdateService.recognizeOcr(reqVO, USER_ID), SURVEY_NO_PERMISSION);
        verifyNoInteractions(ocrService);
    }

    @Test
    public void testImportAnswerList_success() {
        // mock 数据：甲的名额剩余 1 个
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect()));
        mockWritable(survey);
        createQuota(survey, "a", 1);

        // 调用：直接使用导出的模板填写
        SurveyExportExcelRespBO template = answerUpdateService.getImportTemplate(survey.getId(), USER_ID);
        List<List<Object>> rows = new ArrayList<>(template.getRows());
        rows.add(Arrays.asList("甲", "补充", "芋艿", ""));
        rows.add(Arrays.asList("甲", "", "源码", ""));
        rows.add(Arrays.asList("", "", "", ""));
        rows.add(Arrays.asList("", "", "没有选择", ""));
        rows.add(Arrays.asList("丁", "", "选项错误", ""));
        rows.add(Arrays.asList("b", "", "使用选项 Key", ""));
        SurveyAnswerImportRespVO respVO = answerUpdateService.importAnswerList(survey.getId(),
                buildImportFile(template.getHeads(), rows), USER_ID);
        // 断言：模板只包含支持导入的题目，不含预约与附件
        assertTrue(template.getFilename().endsWith(".xlsx"), template.getFilename());
        assertEquals(Arrays.asList("1. 选择", "2. 补充说明", "3. 姓名", "4. 内部备注", "提交时间"),
                convertList(template.getHeads(), head -> head.get(0)));
        // 断言：跳过空行，单行失败不影响其它，行号与 Excel 一致
        assertEquals(5, respVO.getTotalCount());
        assertEquals(2, respVO.getSuccessCount());
        assertEquals(3, respVO.getFailureCount());
        assertEquals(Arrays.asList(4, 6, 7), convertList(respVO.getFailures(), SurveyAnswerImportRespVO.Failure::getRowNum));
        assertEquals("第 1 题「甲」名额已满，请重新选择", respVO.getFailures().get(0).getReason());
        assertEquals("第 1 题「选择」不能为空", respVO.getFailures().get(1).getReason());
        assertEquals("「选择」的选项「丁」不存在", respVO.getFailures().get(2).getReason());
        // 断言：失败的行没有残留
        assertEquals(2, surveyMapper.selectById(survey.getId()).getAnswerCount());
        List<SurveyAnswerDO> answers = answerMapper.selectList();
        assertEquals(Arrays.asList("芋艿", "使用选项 Key"), convertList(answers, answer -> answer.getAnswers().get("q_name")));
        answers.forEach(SurveyAnswerUpdateServiceImplTest::assertNoIdentity);
    }

    @Test
    public void testImportAnswerList_endTime() {
        // mock 数据
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect()));
        mockWritable(survey);
        LocalDateTime beginTime = LocalDateTime.now().withNano(0);

        // 调用
        SurveyAnswerImportRespVO respVO = answerUpdateService.importAnswerList(survey.getId(), buildImportFile(
                Arrays.asList(Collections.singletonList("1. 选择"), Collections.singletonList("提交时间")),
                Arrays.asList(Arrays.asList("甲", "2026-01-05 09:30"), Arrays.asList("乙", ""),
                        Arrays.asList("乙", "2999-01-01"), Arrays.asList("乙", "昨天"))), USER_ID);
        // 断言：晚于当前时间与格式不正确的行失败
        assertEquals(2, respVO.getSuccessCount());
        assertEquals(Arrays.asList("「提交时间」不能晚于当前时间", "「提交时间」格式不正确，请按 2026-01-31 09:30:00 填写"),
                convertList(respVO.getFailures(), SurveyAnswerImportRespVO.Failure::getReason));
        // 断言：开始时间与提交时间一致；没有填写时使用当前时间
        List<SurveyAnswerDO> answers = answerMapper.selectList();
        assertEquals(LocalDateTime.of(2026, 1, 5, 9, 30), answers.get(0).getEndTime());
        assertFalse(answers.get(1).getEndTime().isBefore(beginTime));
        answers.forEach(answer -> {
            assertEquals(answer.getEndTime(), answer.getStartTime());
            assertNull(answer.getDuration());
            assertEquals(SurveyAnswerSourceEnum.IMPORT, SurveyAnswerSourceEnum.ofClientAnswerId(answer.getClientAnswerId()));
        });
    }

    @Test
    public void testImportAnswerList_repeat() {
        // mock 数据：甲的名额剩余 1 个
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect()));
        mockWritable(survey);
        SurveyOptionQuotaDO quota = createQuota(survey, "a", 1);
        MockMultipartFile file = buildImportFile(Collections.singletonList(Collections.singletonList("1. 选择")),
                Arrays.asList(Collections.singletonList("甲"), Collections.singletonList("甲"), Collections.singletonList("乙")));

        // 调用，并断言：首次导入
        SurveyAnswerImportRespVO respVO = answerUpdateService.importAnswerList(survey.getId(), file, USER_ID);
        assertImportCount(respVO, 2, 0, 1);

        // mock 数据：增加名额
        optionQuotaMapper.updateById(new SurveyOptionQuotaDO().setId(quota.getId()).setLimitCount(5));

        // 调用，并断言：重复上传同一文件时，跳过已导入的行，只重试失败的行
        respVO = answerUpdateService.importAnswerList(survey.getId(), file, USER_ID);
        assertImportCount(respVO, 1, 2, 0);

        // 调用，并断言：再次上传时全部跳过
        respVO = answerUpdateService.importAnswerList(survey.getId(), file, USER_ID);
        assertImportCount(respVO, 0, 3, 0);
        assertEquals(3L, answerMapper.selectCount());
        assertEquals(3, surveyMapper.selectById(survey.getId()).getAnswerCount());

        // mock 数据：另一份问卷
        SurveyDO otherSurvey = createSurvey(buildSurvey(new SurveyDO.Collect()));
        mockWritable(otherSurvey);

        // 调用，并断言：同一文件可以导入到其它问卷
        assertImportCount(answerUpdateService.importAnswerList(otherSurvey.getId(), file, USER_ID), 3, 0, 0);
    }

    @Test
    public void testImportAnswerList_repeatConcurrently() {
        // mock 数据
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect()));
        mockWritable(survey);
        MockMultipartFile file = buildImportFile(Collections.singletonList(Collections.singletonList("1. 选择")),
                Collections.singletonList(Collections.singletonList("乙")));
        // mock 方法：写入前，另一个请求已在独立的事务中导入该行
        AtomicBoolean imported = new AtomicBoolean();
        doAnswer(invocation -> {
            if (imported.compareAndSet(false, true)) {
                executeInNewTransaction(() -> answerUpdateService.importAnswerList(survey.getId(), file, USER_ID));
            }
            return invocation.callRealMethod();
        }).when(answerUpdateService).createAnswerAndOccupy(any());

        // 调用
        SurveyAnswerImportRespVO respVO = answerUpdateService.importAnswerList(survey.getId(), file, USER_ID);
        // 断言：事务内再次判重，按跳过处理，总量不重复增加
        assertImportCount(respVO, 0, 1, 0);
        assertEquals(1L, answerMapper.selectCount());
        assertEquals(1, surveyMapper.selectById(survey.getId()).getAnswerCount());
    }

    private void executeInNewTransaction(Runnable runnable) {
        new TransactionTemplate(transactionManager, new DefaultTransactionDefinition(TransactionDefinition.PROPAGATION_REQUIRES_NEW))
                .executeWithoutResult(status -> runnable.run());
    }

    private static void assertImportCount(SurveyAnswerImportRespVO respVO, int success, int skip, int failure) {
        assertEquals(success, respVO.getSuccessCount(), () -> respVO.getFailures().toString());
        assertEquals(skip, respVO.getSkipCount(), () -> respVO.getFailures().toString());
        assertEquals(failure, respVO.getFailureCount(), () -> respVO.getFailures().toString());
        assertEquals(success + skip + failure, respVO.getTotalCount());
    }

    @Test
    public void testImportAnswerList_exported() throws Exception {
        // mock 数据：已有一份答卷，名额充足
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect()));
        mockWritable(survey);
        when(permissionService.validateSurveyReadable(eq(survey.getId()), eq(USER_ID))).thenReturn(survey);
        SurveyVersionDO version = SurveyVersionDO.builder().version(SurveySubmitTestData.VERSION).anonymous(false).build();
        when(versionService.getMergedQuestionMap(any())).thenAnswer(invocation ->
                SurveyQuestionUtils.mergeQuestionMap(Collections.singletonList(version), v -> buildSchema()));
        answerUpdateService.createAnswer(buildCreateReqVO(survey, "q_radio", choice("a"), "q_extra", "补充",
                "q_name", "=芋艿"), USER_ID);
        SurveyAnswerExportReqVO exportReqVO = new SurveyAnswerExportReqVO();
        exportReqVO.setSurveyId(survey.getId());

        // 调用：导出后直接导入
        File exportFile = answerQueryService.exportAnswerExcel(exportReqVO, USER_ID).getFile();
        byte[] content = FileUtil.readBytes(exportFile);
        FileUtil.del(exportFile);
        SurveyAnswerImportRespVO respVO = answerUpdateService.importAnswerList(survey.getId(),
                new MockMultipartFile("file", "答卷.xlsx", null, content), USER_ID);
        // 断言：固定列被忽略，答案与提交时间一致；预约与附件返回提示
        assertImportCount(respVO, 1, 0, 0);
        assertFalse(respVO.getIgnoredHeads().isEmpty());
        List<SurveyAnswerDO> answers = answerMapper.selectList();
        assertEquals(2, answers.size());
        assertEquals(answers.get(0).getAnswers(), answers.get(1).getAnswers());
        assertEquals(answers.get(0).getEndTime().withNano(0), answers.get(1).getEndTime());
    }

    @Test
    public void testImportAnswerList_unexpectedError() {
        // mock 数据
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect()));
        mockWritable(survey);
        // mock 方法：第 1 行出现意外错误
        doThrow(new IllegalStateException("数据库异常")).doCallRealMethod()
                .when(answerUpdateService).createAnswerAndOccupy(any());

        // 调用
        SurveyAnswerImportRespVO respVO = answerUpdateService.importAnswerList(survey.getId(), buildImportFile(
                Collections.singletonList(Collections.singletonList("1. 选择")),
                Arrays.asList(Collections.singletonList("乙"), Collections.singletonList("乙"))), USER_ID);
        // 断言：不影响后面的行，内部错误不外泄
        assertEquals(1, respVO.getSuccessCount());
        assertEquals(2, respVO.getFailures().get(0).getRowNum());
        assertFalse(respVO.getFailures().get(0).getReason().contains("数据库异常"));
    }

    @Test
    public void testImportAnswerList_invalidFile() {
        // mock 数据
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect()));
        mockWritable(survey);
        List<List<String>> heads = Collections.singletonList(Collections.singletonList("1. 选择"));

        // 调用，并断言异常：扩展名、空文件、文件头、大小
        assertImportFail(survey, new MockMultipartFile("file", "a.csv", null, new byte[]{1}), "只支持 .xlsx、.xls 文件");
        assertImportFail(survey, new MockMultipartFile("file", "a.xlsx", null, new byte[0]), "文件内容为空");
        assertServiceException(() -> answerUpdateService.importAnswerList(survey.getId(),
                        new MockMultipartFile("file", "a.xlsx", null, "text".getBytes(StandardCharsets.UTF_8)), USER_ID),
                SHARE_UPLOAD_INVALID, "文件内容与类型不匹配");
        assertImportFail(survey, new MockMultipartFile("file", "a.xlsx", null, new byte[10 * 1024 * 1024 + 1]),
                "文件不能超过 10 MB");

        // 调用，并断言异常：超过 500 行
        assertImportFail(survey, buildImportFile(heads, Collections.nCopies(501, Collections.singletonList("乙"))),
                "单次最多导入 500 行，请拆分后分批导入");
        // 断言：没有写入
        assertEquals(0L, answerMapper.selectCount());
    }

    @Test
    public void testGetImportTemplate_questionEmpty() {
        // mock 数据：只有附件题
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect()));
        mockWritable(survey);
        when(versionService.getSchema(any(), any())).thenReturn(new SurveySchema().setQuestions(
                Collections.singletonList(question("q_upload", "upload", "附件"))));

        // 调用，并断言异常
        assertServiceException(() -> answerUpdateService.getImportTemplate(survey.getId(), USER_ID), IMPORT_QUESTION_EMPTY);
    }

    @Test
    public void testUpdateAnswerStatusList_invalid() {
        // mock 数据
        SurveyAnswerDO success = insertAnswer(buildAnswer(VERSION));
        SurveyAnswerDO skipped = insertAnswer(buildAnswer(VERSION));
        SurveyAnswerDO rejected = insertAnswer(buildAnswer(VERSION));
        SurveyAnswerDO error = insertAnswer(buildAnswer(VERSION));
        // mock 方法
        doReturn(true).when(answerUpdateService).invalidAnswer(eq(SURVEY_ID), eq(success.getId()), eq("重复"));
        doReturn(false).when(answerUpdateService).invalidAnswer(eq(SURVEY_ID), eq(skipped.getId()), eq("重复"));
        doThrow(exception(ANSWER_NOT_EXISTS)).when(answerUpdateService).invalidAnswer(eq(SURVEY_ID), eq(rejected.getId()), eq("重复"));
        doThrow(new IllegalStateException("数据库异常")).when(answerUpdateService)
                .invalidAnswer(eq(SURVEY_ID), eq(error.getId()), eq("重复"));

        // 调用：入参乱序
        SurveyAnswerUpdateStatusRespVO respVO = updateStatus(SurveyAnswerStatusEnum.INVALID, "重复",
                error.getId(), rejected.getId(), skipped.getId(), success.getId());
        // 断言：单份失败不影响其它，失败条目按编号升序，内部错误不外泄
        assertEquals(1, respVO.getSuccess());
        assertEquals(1, respVO.getSkipped());
        assertEquals(Arrays.asList(rejected.getId(), error.getId()),
                convertList(respVO.getFailures(), SurveyAnswerUpdateStatusRespVO.Failure::getId));
        assertEquals(ANSWER_NOT_EXISTS.getMsg(), respVO.getFailures().get(0).getMessage());
        assertFalse(JsonUtils.toJsonString(respVO).contains("数据库异常"));
        verify(permissionService).validateSurveyWritable(eq(SURVEY_ID), eq(USER_ID));
    }

    @Test
    public void testUpdateAnswerStatusList_orderById() {
        // mock 数据
        SurveyAnswerDO first = insertAnswer(buildAnswer(VERSION));
        SurveyAnswerDO second = insertAnswer(buildAnswer(VERSION));
        SurveyAnswerDO third = insertAnswer(buildAnswer(VERSION));
        // mock 方法
        doReturn(true).when(answerUpdateService).invalidAnswer(anyLong(), anyLong(), eq("重复"));

        // 调用：编号乱序且有重复
        SurveyAnswerUpdateStatusRespVO respVO = updateStatus(SurveyAnswerStatusEnum.INVALID, "重复",
                third.getId(), first.getId(), second.getId(), third.getId());
        // 断言：每份只处理一次，按编号升序
        assertEquals(3, respVO.getSuccess());
        InOrder inOrder = inOrder(answerUpdateService);
        inOrder.verify(answerUpdateService).invalidAnswer(eq(SURVEY_ID), eq(first.getId()), eq("重复"));
        inOrder.verify(answerUpdateService).invalidAnswer(eq(SURVEY_ID), eq(second.getId()), eq("重复"));
        inOrder.verify(answerUpdateService).invalidAnswer(eq(SURVEY_ID), eq(third.getId()), eq("重复"));
        verify(answerUpdateService, times(3)).invalidAnswer(anyLong(), anyLong(), any());
    }

    @Test
    public void testUpdateAnswerStatusList_restoreScreened() {
        // mock 数据
        SurveyAnswerDO screened = insertAnswer(buildAnswer(VERSION)
                .setStatus(SurveyAnswerStatusEnum.SCREENED.getStatus()));
        SurveyAnswerDO invalid = insertAnswer(buildAnswer(VERSION)
                .setStatus(SurveyAnswerStatusEnum.INVALID.getStatus()));
        // mock 方法
        doThrow(exception(ANSWER_SCREENED_CANNOT_RESTORE)).when(answerUpdateService)
                .restoreAnswer(eq(SURVEY_ID), eq(screened.getId()), any());
        doReturn(true).when(answerUpdateService).restoreAnswer(eq(SURVEY_ID), eq(invalid.getId()), any());

        // 调用
        SurveyAnswerUpdateStatusRespVO respVO = updateStatus(SurveyAnswerStatusEnum.VALID, null,
                screened.getId(), invalid.getId());
        // 断言
        assertEquals(1, respVO.getSuccess());
        assertEquals(1, respVO.getFailures().size());
        assertEquals(ANSWER_SCREENED_CANNOT_RESTORE.getMsg(), respVO.getFailures().get(0).getMessage());
    }

    @Test
    public void testAuditAnswerList() {
        // mock 数据：已占用名额与填报次数的待审核答卷，以及作废的答卷
        createSubmittedAnswer();
        answerMapper.updateById(new SurveyAnswerDO().setId(submittedAnswer.getId())
                .setAuditStatus(SurveyAnswerAuditStatusEnum.PENDING.getStatus()));
        SurveyAnswerDO invalidAnswer = insertAnswer(buildAnswer(submittedSurvey.getId())
                .setStatus(SurveyAnswerStatusEnum.INVALID.getStatus()).setReviewRemark("重复"));
        // 准备参数：包含重复的编号与不存在的答卷
        Long notExistsId = invalidAnswer.getId() + 1000;
        SurveyAnswerAuditReqVO auditReqVO = new SurveyAnswerAuditReqVO().setRemark("材料不全")
                .setIds(Arrays.asList(notExistsId, invalidAnswer.getId(), submittedAnswer.getId(), submittedAnswer.getId()))
                .setAuditStatus(SurveyAnswerAuditStatusEnum.REJECTED.getStatus());

        // 调用
        SurveyAnswerBatchRespVO respVO = answerUpdateService.auditAnswerList(auditReqVO, USER_ID);
        // 断言：只审核有效答卷，单份失败不影响其它
        assertEquals(1, respVO.getSuccess());
        assertEquals(Arrays.asList(invalidAnswer.getId(), notExistsId),
                convertList(respVO.getFailures(), SurveyAnswerBatchRespVO.Failure::getId));
        assertEquals(ANSWER_AUDIT_NOT_VALID.getMsg(), respVO.getFailures().get(0).getMessage());
        assertEquals(ANSWER_NOT_EXISTS.getMsg(), respVO.getFailures().get(1).getMessage());
        assertEquals("重复", answerMapper.selectById(invalidAnswer.getId()).getReviewRemark());
        // 断言：不影响答卷状态、名额、填报次数与回收数量
        SurveyAnswerDO answer = answerMapper.selectById(submittedAnswer.getId());
        assertEquals(SurveyAnswerAuditStatusEnum.REJECTED.getStatus(), answer.getAuditStatus());
        assertEquals("材料不全", answer.getReviewRemark());
        assertEquals(SurveyAnswerStatusEnum.VALID.getStatus(), answer.getStatus());
        assertUsed(1, 0, 1, 1);
        verify(permissionService).validateSurveyWritable(eq(submittedSurvey.getId()), eq(USER_ID));

        // 调用：重新审核，不填备注
        answerUpdateService.auditAnswerList(new SurveyAnswerAuditReqVO().setIds(Collections.singletonList(answer.getId()))
                .setAuditStatus(SurveyAnswerAuditStatusEnum.APPROVED.getStatus()).setRemark(""), USER_ID);
        // 断言：清空上次的备注
        answer = answerMapper.selectById(answer.getId());
        assertEquals(SurveyAnswerAuditStatusEnum.APPROVED.getStatus(), answer.getAuditStatus());
        assertNull(answer.getReviewRemark());
    }

    @Test
    public void testAuditAnswerList_checkedIn() {
        // mock 数据：已核销，修改后重新等待审核
        SurveyAnswerDO answer = insertAnswer(buildAnswer(VERSION).setCheckInTime(LocalDateTime.now())
                .setAuditStatus(SurveyAnswerAuditStatusEnum.PENDING.getStatus()));
        SurveyAnswerAuditReqVO auditReqVO = new SurveyAnswerAuditReqVO().setIds(Collections.singletonList(answer.getId()))
                .setAuditStatus(SurveyAnswerAuditStatusEnum.REJECTED.getStatus());

        // 调用
        SurveyAnswerBatchRespVO respVO = answerUpdateService.auditAnswerList(auditReqVO, USER_ID);
        // 断言：不能审核为不通过
        assertEquals(0, respVO.getSuccess());
        assertEquals(ANSWER_AUDIT_CHECKED_IN.getMsg(), respVO.getFailures().get(0).getMessage());
        assertEquals(SurveyAnswerAuditStatusEnum.PENDING.getStatus(), answerMapper.selectById(answer.getId()).getAuditStatus());

        // 调用：审核为通过
        respVO = answerUpdateService.auditAnswerList(
                auditReqVO.setAuditStatus(SurveyAnswerAuditStatusEnum.APPROVED.getStatus()), USER_ID);
        // 断言
        assertEquals(1, respVO.getSuccess());
        assertEquals(SurveyAnswerAuditStatusEnum.APPROVED.getStatus(), answerMapper.selectById(answer.getId()).getAuditStatus());
    }

    @Test
    public void testAuditAnswerList_noPermission() {
        // mock 数据
        SurveyAnswerDO answer = insertAnswer(buildAnswer(VERSION));
        // mock 方法
        doThrow(exception(SURVEY_NOT_EXISTS)).when(permissionService).validateSurveyWritable(any(), any());

        // 调用，并断言异常：整批拒绝
        assertServiceException(() -> answerUpdateService.auditAnswerList(new SurveyAnswerAuditReqVO()
                .setIds(Collections.singletonList(answer.getId()))
                .setAuditStatus(SurveyAnswerAuditStatusEnum.APPROVED.getStatus()), USER_ID), SURVEY_NOT_EXISTS);
        // 断言：没有审核
        assertEquals(SurveyAnswerAuditStatusEnum.NONE.getStatus(), answerMapper.selectById(answer.getId()).getAuditStatus());
    }

    @Test
    public void testAuditAnswerList_invalidParam() {
        // 准备参数
        SurveyAnswerAuditReqVO auditReqVO = new SurveyAnswerAuditReqVO().setIds(Collections.singletonList(1L));

        // 调用，并断言：只能设置为通过、不通过
        for (SurveyAnswerAuditStatusEnum status : Arrays.asList(SurveyAnswerAuditStatusEnum.NONE, SurveyAnswerAuditStatusEnum.PENDING)) {
            assertThrows(ConstraintViolationException.class,
                    () -> ValidationUtils.validate(auditReqVO.setAuditStatus(status.getStatus())));
        }
        ValidationUtils.validate(auditReqVO.setAuditStatus(SurveyAnswerAuditStatusEnum.APPROVED.getStatus()));
        ValidationUtils.validate(auditReqVO.setAuditStatus(SurveyAnswerAuditStatusEnum.REJECTED.getStatus()));
    }

    @Test
    public void testCheckInAnswer() {
        // mock 数据：两份答卷，其中一份登记为员工
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect().setCheckInEnabled(true)));
        mockWritable(survey);
        SurveyAnswerDO first = insertAnswer(buildAnswer(survey.getId()).setUserId(USER_ID).setCheckInCode("CK23456789"));
        SurveyAnswerDO second = insertAnswer(buildAnswer(survey.getId()));
        // mock 方法
        when(adminUserApi.getUserMap(any())).thenReturn(Collections.singletonMap(USER_ID,
                new AdminUserRespDTO().setId(USER_ID).setNickname("芋艿")));

        // 调用：按核销码，不区分大小写，忽略首尾空白
        SurveyAnswerCheckInReqVO checkInReqVO = new SurveyAnswerCheckInReqVO().setSurveyId(survey.getId())
                .setCheckInCode(" ck23456789 ");
        SurveyAnswerCheckInRespVO respVO = answerUpdateService.checkInAnswer(checkInReqVO, USER_ID);
        // 断言
        assertEquals(first.getId(), respVO.getAnswerId());
        assertEquals("CK23456789", respVO.getCheckInCode());
        assertEquals("芋艿", respVO.getUserName());
        assertFalse(respVO.getRepeated());
        LocalDateTime checkInTime = answerMapper.selectById(first.getId()).getCheckInTime();
        assertNotNull(checkInTime);

        // 调用，并断言异常：重复核销，提示核销时间
        assertServiceException(() -> answerUpdateService.checkInAnswer(checkInReqVO, USER_ID),
                ANSWER_CHECK_IN_REPEATED, LocalDateTimeUtil.formatNormal(checkInTime));
        // 断言：不覆盖核销时间
        assertEquals(checkInTime, answerMapper.selectById(first.getId()).getCheckInTime());

        // 调用：按答卷编号，开启之前提交的答卷没有核销码
        respVO = answerUpdateService.checkInAnswer(new SurveyAnswerCheckInReqVO().setSurveyId(survey.getId())
                .setAnswerId(second.getId()), USER_ID);
        // 断言
        assertEquals(second.getId(), respVO.getAnswerId());
        assertNotNull(answerMapper.selectById(second.getId()).getCheckInTime());
    }

    @Test
    public void testCheckInAnswer_invalid() {
        // mock 数据：没有开启签到核销
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect()));
        mockWritable(survey);
        SurveyAnswerDO invalidAnswer = insertAnswer(buildAnswer(survey.getId()).setCheckInCode("CK22222222")
                .setStatus(SurveyAnswerStatusEnum.INVALID.getStatus()));
        SurveyAnswerDO anonymousAnswer = insertAnswer(buildAnswer(survey.getId()).setCheckInCode("CK33333333").setAnonymous(true));
        SurveyAnswerDO noCodeAnswer = insertAnswer(buildAnswer(survey.getId()));
        SurveyAnswerDO otherAnswer = insertAnswer(buildAnswer(survey.getId() + 1).setCheckInCode("CK44444444"));
        SurveyAnswerDO answer = insertAnswer(buildAnswer(survey.getId()).setCheckInCode("CK55555555"));

        // 调用，并断言异常
        assertCheckInFail(survey, "CK22222222", null, ANSWER_CHECK_IN_NOT_VALID);
        assertCheckInFail(survey, "CK33333333", null, ANSWER_CHECK_IN_NOT_SUPPORTED);
        assertCheckInFail(survey, null, noCodeAnswer.getId(), ANSWER_CHECK_IN_NOT_SUPPORTED);
        assertCheckInFail(survey, "CK44444444", null, ANSWER_CHECK_IN_CODE_NOT_EXISTS);
        assertCheckInFail(survey, null, otherAnswer.getId(), ANSWER_NOT_EXISTS);
        // 断言：没有核销
        for (SurveyAnswerDO item : Arrays.asList(invalidAnswer, anonymousAnswer, noCodeAnswer, otherAnswer)) {
            assertNull(answerMapper.selectById(item.getId()).getCheckInTime());
        }

        // 调用：关闭后，已生成核销码的答卷仍可核销
        answerUpdateService.checkInAnswer(new SurveyAnswerCheckInReqVO().setSurveyId(survey.getId())
                .setCheckInCode("CK55555555"), USER_ID);
        // 断言
        assertNotNull(answerMapper.selectById(answer.getId()).getCheckInTime());
    }

    @Test
    public void testCheckInAnswer_audit() {
        // mock 数据
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect().setCheckInEnabled(true).setAuditEnabled(true)));
        mockWritable(survey);
        SurveyAnswerDO answer = insertAnswer(buildAnswer(survey.getId()).setCheckInCode("CK66666666"));

        // 调用，并断言异常：待审核、审核不通过
        for (SurveyAnswerAuditStatusEnum status : Arrays.asList(SurveyAnswerAuditStatusEnum.PENDING, SurveyAnswerAuditStatusEnum.REJECTED)) {
            answerMapper.updateById(new SurveyAnswerDO().setId(answer.getId()).setAuditStatus(status.getStatus()));
            assertCheckInFail(survey, "CK66666666", null, ANSWER_CHECK_IN_NOT_APPROVED);
            assertEquals(0, answerMapper.updateCheckInTimeByIdAndStatus(answer.getId(), answer.getStatus(), LocalDateTime.now()));
        }

        // mock 数据：审核通过
        answerMapper.updateById(new SurveyAnswerDO().setId(answer.getId())
                .setAuditStatus(SurveyAnswerAuditStatusEnum.APPROVED.getStatus()));

        // 调用
        answerUpdateService.checkInAnswer(new SurveyAnswerCheckInReqVO().setSurveyId(survey.getId())
                .setCheckInCode("CK66666666"), USER_ID);
        // 断言
        assertNotNull(answerMapper.selectById(answer.getId()).getCheckInTime());
    }

    @Test
    public void testCheckInAnswer_invalidParam() {
        // 准备参数
        SurveyAnswerCheckInReqVO checkInReqVO = new SurveyAnswerCheckInReqVO().setSurveyId(1L);

        // 调用，并断言异常：核销码与答卷编号都没有传
        assertThrows(ConstraintViolationException.class, () -> ValidationUtils.validate(checkInReqVO));

        // 调用，并断言异常：核销码与答卷编号同时传
        checkInReqVO.setAnswerId(1L).setCheckInCode("CK55555555");
        assertThrows(ConstraintViolationException.class, () -> ValidationUtils.validate(checkInReqVO));

        // 调用：只传其中一个时通过
        ValidationUtils.validate(checkInReqVO.setAnswerId(null));
        ValidationUtils.validate(checkInReqVO.setAnswerId(1L).setCheckInCode(null));
    }

    private void assertCheckInFail(SurveyDO survey, String checkInCode, Long answerId, ErrorCode errorCode) {
        assertServiceException(() -> answerUpdateService.checkInAnswer(new SurveyAnswerCheckInReqVO()
                .setSurveyId(survey.getId()).setCheckInCode(checkInCode).setAnswerId(answerId), USER_ID), errorCode);
    }

    @Test
    public void testUpdateAnswerStatusList_noPermission() {
        // mock 数据
        SurveyAnswerDO answer = insertAnswer(buildAnswer(VERSION));
        SurveyAnswerDO otherAnswer = insertAnswer(buildAnswer(VERSION).setSurveyId(2048L));
        // mock 方法
        when(permissionService.validateSurveyWritable(eq(2048L), eq(USER_ID)))
                .thenThrow(exception(SURVEY_NO_PERMISSION));

        // 调用，并断言异常：混入无权限的问卷时整批拒绝
        assertServiceException(() -> updateStatus(SurveyAnswerStatusEnum.INVALID, "重复",
                answer.getId(), otherAnswer.getId()), SURVEY_NO_PERMISSION);
        verify(answerUpdateService, never()).invalidAnswer(anyLong(), anyLong(), any());
    }

    @Test
    public void testDeleteAnswer_success() {
        // mock 数据
        SurveyAnswerDO answer = insertAnswer(buildAnswer(VERSION));

        // mock 方法
        doNothing().when(answerUpdateService).deleteAnswerAndRelease(eq(SURVEY_ID), eq(answer.getId()));

        // 调用
        answerUpdateService.deleteAnswer(answer.getId(), USER_ID);
        // 断言
        verify(permissionService).validateSurveyOwner(eq(SURVEY_ID), eq(USER_ID));
        verify(answerUpdateService).deleteAnswerAndRelease(eq(SURVEY_ID), eq(answer.getId()));
    }

    @Test
    public void testDeleteAnswer_noPermission() {
        // mock 数据
        SurveyAnswerDO answer = insertAnswer(buildAnswer(VERSION));
        // mock 方法
        when(permissionService.validateSurveyOwner(eq(SURVEY_ID), eq(USER_ID)))
                .thenThrow(exception(SURVEY_NO_PERMISSION));

        // 调用，并断言异常
        assertServiceException(() -> answerUpdateService.deleteAnswer(answer.getId(), USER_ID), SURVEY_NO_PERMISSION);
        verify(answerUpdateService, never()).deleteAnswerAndRelease(anyLong(), anyLong());
    }

    @Test
    public void testDeleteAnswer_notExists() {
        // 调用，并断言异常
        assertServiceException(() -> answerUpdateService.deleteAnswer(1L, USER_ID), ANSWER_NOT_EXISTS);
    }

    @Test
    public void testRestoreRecycledAnswer_success() {
        // mock 数据：已有 1 份选了甲的有效答卷，移入回收站
        createSubmittedAnswer();
        answerUpdateService.deleteAnswer(submittedAnswer.getId(), USER_ID);
        assertUsed(0, 0, 0, 0);

        // 调用
        answerUpdateService.restoreRecycledAnswer(submittedAnswer.getId(), USER_ID);
        // 断言：重新占用名额、填报次数与总量
        SurveyAnswerDO dbAnswer = answerMapper.selectById(submittedAnswer.getId());
        assertEquals(SurveyAnswerStatusEnum.VALID.getStatus(), dbAnswer.getStatus());
        assertEquals(submittedAnswer.getAnswers(), dbAnswer.getAnswers());
        assertUsed(1, 0, 1, 1);
        verify(permissionService, times(2)).validateSurveyOwner(eq(submittedSurvey.getId()), eq(USER_ID));
        verify(webhookLogService).createWebhookLogList(any(), argThat(answer -> submittedAnswer.getId().equals(answer.getId())),
                eq(SurveyWebhookEventEnum.ANSWER_STATUS_CHANGE), eq("restore"));

        // 调用，并断言异常：已经恢复，不重复占用
        assertServiceException(() -> answerUpdateService.restoreRecycledAnswer(submittedAnswer.getId(), USER_ID),
                ANSWER_NOT_RECYCLED);
        // 断言：占用不变
        assertUsed(1, 0, 1, 1);
    }

    @Test
    public void testRestoreRecycledAnswer_notValid() {
        // mock 数据：作废、甄别淘汰的答卷，移入回收站
        createSubmittedAnswer();
        for (SurveyAnswerStatusEnum status : Arrays.asList(SurveyAnswerStatusEnum.INVALID, SurveyAnswerStatusEnum.SCREENED)) {
            SurveyAnswerDO answer = insertAnswer(buildAnswer(submittedSurvey.getId(), "q_radio", choice("b"))
                    .setStatus(status.getStatus()));
            answerMapper.deleteById(answer.getId());

            // 调用
            answerUpdateService.restoreRecycledAnswer(answer.getId(), USER_ID);
            // 断言：只恢复记录，保持原状态
            assertEquals(status.getStatus(), answerMapper.selectById(answer.getId()).getStatus());
        }
        assertUsed(1, 0, 1, 1);
        verifyNoInteractions(webhookLogService);
    }

    @Test
    public void testRestoreRecycledAnswer_conflict() {
        // mock 数据：移入回收站后，名额被他人占用
        createSubmittedAnswer();
        answerUpdateService.deleteAnswerAndRelease(submittedSurvey.getId(), submittedAnswer.getId());
        optionQuotaMapper.updateById(new SurveyOptionQuotaDO().setId(quotaA.getId()).setUsedCount(1));

        // 调用，并断言异常：名额已满
        assertServiceException(() -> answerUpdateService.restoreRecycledAnswer(submittedAnswer.getId(), USER_ID),
                QUOTA_FULL, "1", "甲");
        // 断言：整体回滚，仍在回收站
        assertNull(answerMapper.selectById(submittedAnswer.getId()));
        assertUsed(1, 0, 0, 0);

        // 调用，并断言异常：总量已满
        optionQuotaMapper.updateById(new SurveyOptionQuotaDO().setId(quotaA.getId()).setUsedCount(0));
        surveyMapper.updateById(new SurveyDO().setId(submittedSurvey.getId()).setAnswerCount(2));
        assertServiceException(() -> answerUpdateService.restoreRecycledAnswer(submittedAnswer.getId(), USER_ID),
                ANSWER_RESTORE_TOTAL_FULL);

        // 调用，并断言异常：填报次数已用完
        surveyMapper.updateById(new SurveyDO().setId(submittedSurvey.getId()).setAnswerCount(0));
        respondentMapper.updateById(new SurveyRespondentDO().setId(submittedRespondent.getId()).setSubmitCount(1));
        assertServiceException(() -> answerUpdateService.restoreRecycledAnswer(submittedAnswer.getId(), USER_ID),
                RESPONDENT_RESTORE_LIMIT_EXCEEDED);

        // 调用，并断言异常：填写人用同一个提交标识重新提交过
        respondentMapper.updateById(new SurveyRespondentDO().setId(submittedRespondent.getId()).setSubmitCount(0));
        insertAnswer(buildAnswer(submittedSurvey.getId(), "q_radio", choice("b"))
                .setClientAnswerId(submittedAnswer.getClientAnswerId()));
        assertServiceException(() -> answerUpdateService.restoreRecycledAnswer(submittedAnswer.getId(), USER_ID),
                ANSWER_RESTORE_EXISTS);
        // 断言：没有占用
        assertUsed(0, 0, 0, 0);
    }

    @Test
    public void testRestoreRecycledAnswer_notRepeat() {
        // mock 数据：移入回收站后，姓名被其它答卷使用
        SurveyDO survey = createNotRepeatSurvey();
        SurveyAnswerDO answer = insertAnswer(buildAnswer(survey.getId(), "q_radio", choice("b"), "q_name", "芋艿"));
        answerMapper.deleteById(answer.getId());
        insertAnswer(buildAnswer(survey.getId(), "q_radio", choice("b"), "q_name", "芋艿"));

        // 调用，并断言异常
        assertServiceException(() -> answerUpdateService.restoreRecycledAnswer(answer.getId(), USER_ID),
                ANSWER_DUPLICATE_VALUE, 2, "姓名");
        // 断言：整体回滚
        assertNull(answerMapper.selectById(answer.getId()));
        assertEquals(0, surveyMapper.selectById(survey.getId()).getAnswerCount());
    }

    @Test
    public void testRestoreRecycledAnswer_concurrently() throws Exception {
        // mock 数据：总量与次数充足，只由是否在回收站决定能否恢复
        createSubmittedAnswer();
        answerUpdateService.deleteAnswerAndRelease(submittedSurvey.getId(), submittedAnswer.getId());
        optionQuotaMapper.updateById(new SurveyOptionQuotaDO().setId(quotaA.getId()).setLimitCount(100));
        surveyMapper.updateById(new SurveyDO().setId(submittedSurvey.getId()).setMaxAnswerCount(100).setPerRespondentLimit(100));

        // 调用：同时恢复同一份答卷
        AtomicInteger successCount = new AtomicInteger();
        List<Throwable> errors = runConcurrently(5, index -> {
            answerUpdateService.restoreRecycledAnswer(submittedAnswer.getId(), USER_ID);
            successCount.incrementAndGet();
        });
        // 断言：只有一次成功，只占用一次
        assertEquals(1, successCount.get(), errors::toString);
        errors.forEach(error -> assertInstanceOf(ServiceException.class, error));
        assertUsed(1, 0, 1, 1);
    }

    @Test
    public void testRestoreRecycledAnswerList() {
        // mock 数据：甲的名额只剩 1 个，两份都选了甲
        createSubmittedAnswer();
        SurveyAnswerDO other = insertAnswer(buildAnswer(submittedSurvey.getId(), "q_radio", choice("a")));
        SurveyAnswerDO notRecycled = insertAnswer(buildAnswer(submittedSurvey.getId(), "q_radio", choice("b")));
        answerUpdateService.deleteAnswerAndRelease(submittedSurvey.getId(), submittedAnswer.getId());
        answerMapper.deleteById(other.getId());

        // 调用
        SurveyAnswerBatchRespVO respVO = answerUpdateService.restoreRecycledAnswerList(
                Arrays.asList(notRecycled.getId(), other.getId(), submittedAnswer.getId()), USER_ID);
        // 断言：按编号升序处理，单份失败不影响其它
        assertEquals(1, respVO.getSuccess());
        assertEquals(Arrays.asList(new SurveyAnswerBatchRespVO.Failure(other.getId(), "第 1 题「甲」名额已满，请重新选择"),
                new SurveyAnswerBatchRespVO.Failure(notRecycled.getId(), ANSWER_NOT_RECYCLED.getMsg())), respVO.getFailures());
        assertUsed(1, 0, 1, 1);
        verify(permissionService).validateSurveyOwner(eq(submittedSurvey.getId()), eq(USER_ID));
    }

    @Test
    public void testPurgeRecycledAnswer_success() {
        // mock 数据：已有 1 份选了甲的有效答卷
        createSubmittedAnswer();
        Long id = submittedAnswer.getId();

        // 调用，并断言异常：不在回收站中，不能彻底删除
        assertServiceException(() -> answerUpdateService.purgeRecycledAnswer(id, USER_ID), ANSWER_NOT_RECYCLED);
        // 断言：没有删除
        assertNotNull(answerMapper.selectById(id));

        // 调用：移入回收站后彻底删除
        answerUpdateService.deleteAnswerAndRelease(submittedSurvey.getId(), id);
        answerUpdateService.purgeRecycledAnswer(id, USER_ID);
        // 断言：物理删除，并清理投递日志；不重复释放占用
        assertEquals(0L, countAnswerRows(id));
        assertUsed(0, 0, 0, 0);
        verify(webhookLogService).deleteWebhookLogListByAnswerId(eq(id));
        assertServiceException(() -> answerUpdateService.restoreRecycledAnswer(id, USER_ID), ANSWER_NOT_RECYCLED);
    }

    @Test
    public void testPurgeRecycledAnswerList() {
        // mock 数据：第 1 份在回收站，第 2 份不在，第 3 份清理日志失败
        SurveyAnswerDO recycled = insertAnswer(buildAnswer(VERSION));
        SurveyAnswerDO notRecycled = insertAnswer(buildAnswer(VERSION));
        SurveyAnswerDO error = insertAnswer(buildAnswer(VERSION));
        answerMapper.deleteByIds(Arrays.asList(recycled.getId(), error.getId()));
        // mock 方法
        doThrow(new IllegalStateException("数据库异常")).when(webhookLogService).deleteWebhookLogListByAnswerId(eq(error.getId()));

        // 调用
        SurveyAnswerBatchRespVO respVO = answerUpdateService.purgeRecycledAnswerList(
                Arrays.asList(recycled.getId(), notRecycled.getId(), error.getId()), USER_ID);
        // 断言
        assertEquals(1, respVO.getSuccess());
        assertEquals(Arrays.asList(notRecycled.getId(), error.getId()),
                convertList(respVO.getFailures(), SurveyAnswerBatchRespVO.Failure::getId));
        assertFalse(JsonUtils.toJsonString(respVO).contains("数据库异常"));
        assertEquals(0L, countAnswerRows(recycled.getId()));
        assertNotNull(answerMapper.selectById(notRecycled.getId()));
        // 断言：清理日志失败时，答卷一并回滚
        assertEquals(1L, countAnswerRows(error.getId()));
    }

    @Test
    public void testRecycledAnswer_noPermission() {
        // mock 数据：其它租户的答卷
        SurveyAnswerDO answer = insertAnswer(buildAnswer(VERSION));
        answerMapper.deleteById(answer.getId());
        SurveyAnswerDO otherAnswer = buildAnswer(VERSION);
        TenantUtils.execute(SurveyTestData.OTHER_TENANT_ID, () -> {
            answerMapper.insert(otherAnswer);
            answerMapper.deleteById(otherAnswer.getId());
        });

        // 调用，并断言异常：不能操作其它租户的答卷
        assertServiceException(() -> answerUpdateService.restoreRecycledAnswer(otherAnswer.getId(), USER_ID), ANSWER_NOT_RECYCLED);
        assertServiceException(() -> answerUpdateService.purgeRecycledAnswer(otherAnswer.getId(), USER_ID), ANSWER_NOT_RECYCLED);
        // 断言：直接调用 Mapper 时，同样被租户条件拦截
        assertEquals(0, answerMapper.restoreByIdAndStatus(otherAnswer.getId(), otherAnswer.getStatus(),
                LocalDateTime.now()));
        assertEquals(0, answerMapper.deleteRecycledById(otherAnswer.getId()));

        // mock 方法：不是负责人
        when(permissionService.validateSurveyOwner(eq(SURVEY_ID), eq(USER_ID)))
                .thenThrow(exception(SURVEY_NO_PERMISSION));

        // 调用，并断言异常：批量时整批拒绝
        List<Long> ids = Collections.singletonList(answer.getId());
        assertServiceException(() -> answerUpdateService.restoreRecycledAnswer(answer.getId(), USER_ID), SURVEY_NO_PERMISSION);
        assertServiceException(() -> answerUpdateService.purgeRecycledAnswer(answer.getId(), USER_ID), SURVEY_NO_PERMISSION);
        assertServiceException(() -> answerUpdateService.restoreRecycledAnswerList(ids, USER_ID), SURVEY_NO_PERMISSION);
        assertServiceException(() -> answerUpdateService.purgeRecycledAnswerList(ids, USER_ID), SURVEY_NO_PERMISSION);
        // 断言：没有删除
        assertEquals(1L, countAnswerRows(answer.getId()));
    }

    @Test
    public void testSubmitAnswer_respondentUpdateTimeUnchanged() {
        // mock 数据：已有 1 份选了甲的有效答卷
        createSubmittedAnswer();
        // mock 数据：未提交过的填报对象
        LocalDateTime updateTime = LocalDateTime.of(2026, 1, 1, 0, 0);
        SurveyRespondentDO updateObj = new SurveyRespondentDO().setId(submittedRespondent.getId()).setSubmitCount(0);
        updateObj.setUpdateTime(updateTime);
        respondentMapper.updateById(updateObj);
        // 准备参数
        SurveyAnswerSubmitReqBO submitBO = buildAnswerSubmitBO("b", SLOT_B);
        submitBO.getAnswer().setRespondentId(submittedRespondent.getId());

        // 调用
        answerUpdateService.submitAnswer(submitBO);
        // 断言：次数与最后提交时间已登记，更新时间不变，不会暴露匿名问卷的提交时间
        SurveyRespondentDO dbRespondent = respondentMapper.selectById(submittedRespondent.getId());
        assertEquals(1, dbRespondent.getSubmitCount());
        assertNotNull(dbRespondent.getLastSubmitTime());
        assertEquals(updateTime, dbRespondent.getUpdateTime());
    }

    @Test
    public void testInvalidAndRestoreAnswer_success() {
        // mock 数据：已有 1 份选了甲的有效答卷
        createSubmittedAnswer();

        // 调用：作废
        assertTrue(answerUpdateService.invalidAnswer(submittedSurvey.getId(), submittedAnswer.getId(), "重复"));
        // 断言
        SurveyAnswerDO dbAnswer = answerMapper.selectById(submittedAnswer.getId());
        assertEquals(SurveyAnswerStatusEnum.INVALID.getStatus(), dbAnswer.getStatus());
        assertEquals("重复", dbAnswer.getReviewRemark());
        assertUsed(0, 0, 0, 0);
        verify(webhookLogService).createWebhookLogList(any(), any(),
                eq(SurveyWebhookEventEnum.ANSWER_STATUS_CHANGE), eq("invalid"));

        // 调用，并断言：重复作废不再扣减
        assertFalse(answerUpdateService.invalidAnswer(submittedSurvey.getId(), submittedAnswer.getId(), "重复"));
        assertUsed(0, 0, 0, 0);

        // 调用：恢复
        assertTrue(answerUpdateService.restoreAnswer(submittedSurvey.getId(), submittedAnswer.getId(), null));
        // 断言
        dbAnswer = answerMapper.selectById(submittedAnswer.getId());
        assertEquals(SurveyAnswerStatusEnum.VALID.getStatus(), dbAnswer.getStatus());
        assertNull(dbAnswer.getReviewRemark());
        assertUsed(1, 0, 1, 1);
        verify(webhookLogService).createWebhookLogList(any(), any(),
                eq(SurveyWebhookEventEnum.ANSWER_STATUS_CHANGE), eq("restore"));
    }

    @Test
    public void testRestoreAnswer_full() {
        // mock 数据：已有 1 份选了甲的有效答卷
        createSubmittedAnswer();
        // mock 数据：作废后名额被他人占用
        answerUpdateService.invalidAnswer(submittedSurvey.getId(), submittedAnswer.getId(), "重复");
        optionQuotaMapper.updateById(new SurveyOptionQuotaDO().setId(quotaA.getId()).setUsedCount(1));

        // 调用，并断言异常：名额不足时整体回滚
        assertServiceException(() -> answerUpdateService.restoreAnswer(submittedSurvey.getId(), submittedAnswer.getId(), null),
                QUOTA_FULL, "1", "甲");
        // 断言：占用与状态都没有变化
        assertUsed(1, 0, 0, 0);
        assertEquals(SurveyAnswerStatusEnum.INVALID.getStatus(),
                answerMapper.selectById(submittedAnswer.getId()).getStatus());

        // mock 数据：总量已满
        optionQuotaMapper.updateById(new SurveyOptionQuotaDO().setId(quotaA.getId()).setUsedCount(0));
        surveyMapper.updateById(new SurveyDO().setId(submittedSurvey.getId()).setAnswerCount(2));

        // 调用，并断言异常
        assertServiceException(() -> answerUpdateService.restoreAnswer(submittedSurvey.getId(), submittedAnswer.getId(), null),
                ANSWER_RESTORE_TOTAL_FULL);
        // 断言：占用没有变化
        assertUsed(0, 0, 0, 2);

        // mock 数据：填报次数已用完
        surveyMapper.updateById(new SurveyDO().setId(submittedSurvey.getId()).setAnswerCount(0));
        respondentMapper.updateById(new SurveyRespondentDO().setId(submittedRespondent.getId()).setSubmitCount(1));

        // 调用，并断言异常
        assertServiceException(() -> answerUpdateService.restoreAnswer(submittedSurvey.getId(), submittedAnswer.getId(), null),
                RESPONDENT_RESTORE_LIMIT_EXCEEDED);
        // 断言：占用没有变化
        assertUsed(0, 0, 1, 0);
    }

    @Test
    public void testRestoreAnswer_respondentReAdded() {
        // mock 数据：已有 1 份选了甲的有效答卷
        createSubmittedAnswer();
        // mock 数据：作废后移除员工，重新加入名单并再次提交
        answerMapper.updateById(new SurveyAnswerDO().setId(submittedAnswer.getId()).setUserId(USER_ID));
        answerUpdateService.invalidAnswer(submittedSurvey.getId(), submittedAnswer.getId(), "重复");
        removeRespondent();
        submittedRespondent = createRespondent(1);

        // 调用，并断言异常：新对象已达到限次
        assertServiceException(() -> answerUpdateService.restoreAnswer(submittedSurvey.getId(), submittedAnswer.getId(), null),
                RESPONDENT_RESTORE_LIMIT_EXCEEDED);
        // 断言：占用与状态都没有变化
        assertUsed(0, 0, 1, 0);
        assertEquals(SurveyAnswerStatusEnum.INVALID.getStatus(),
                answerMapper.selectById(submittedAnswer.getId()).getStatus());

        // mock 数据：新对象还没有提交
        respondentMapper.updateById(new SurveyRespondentDO().setId(submittedRespondent.getId()).setSubmitCount(0));

        // 调用：恢复
        assertTrue(answerUpdateService.restoreAnswer(submittedSurvey.getId(), submittedAnswer.getId(), null));
        // 断言：答卷关联到新对象，并登记次数
        assertEquals(submittedRespondent.getId(), answerMapper.selectById(submittedAnswer.getId()).getRespondentId());
        assertUsed(1, 0, 1, 1);
    }

    @Test
    public void testRestoreAnswer_respondentRemoved() {
        // mock 数据：已有 1 份选了甲的有效答卷
        createSubmittedAnswer();
        // mock 数据：作废后移除员工，没有重新加入
        answerMapper.updateById(new SurveyAnswerDO().setId(submittedAnswer.getId()).setUserId(USER_ID));
        answerUpdateService.invalidAnswer(submittedSurvey.getId(), submittedAnswer.getId(), "重复");
        removeRespondent();

        // 调用，并断言异常
        assertServiceException(() -> answerUpdateService.restoreAnswer(submittedSurvey.getId(), submittedAnswer.getId(), null),
                RESPONDENT_NOT_EXISTS);
        // 断言：占用与状态都没有变化
        assertEquals(SurveyAnswerStatusEnum.INVALID.getStatus(),
                answerMapper.selectById(submittedAnswer.getId()).getStatus());
        assertEquals(0, optionQuotaMapper.selectById(quotaA.getId()).getUsedCount());
        assertEquals(0, surveyMapper.selectById(submittedSurvey.getId()).getAnswerCount());
    }

    @Test
    public void testRestoreAnswer_screened() {
        // mock 数据：已有 1 份选了甲的有效答卷
        createSubmittedAnswer();
        // mock 数据
        SurveyAnswerDO screened = buildAnswer(submittedSurvey.getId(), "q_radio", choice("c"))
                .setStatus(SurveyAnswerStatusEnum.SCREENED.getStatus());
        answerMapper.insert(screened);

        // 调用，并断言异常
        assertServiceException(() -> answerUpdateService.restoreAnswer(submittedSurvey.getId(), screened.getId(), null),
                ANSWER_SCREENED_CANNOT_RESTORE);
    }

    @Test
    public void testRestoreAnswer_notRepeat() {
        // mock 数据：作废后，姓名被其它答卷使用
        SurveyDO survey = createNotRepeatSurvey();
        SurveySubmitReqBO submitBO = buildSubmitBO(survey, "q_radio", choice("b"), "q_name", "芋艿");
        answerUpdateService.submit(submitBO);
        Long id = getAnswer(submitBO).getId();
        answerUpdateService.invalidAnswer(survey.getId(), id, "重复");
        SurveySubmitReqBO otherSubmitBO = buildSubmitBO(survey, "q_radio", choice("b"), "q_name", "芋艿");
        answerUpdateService.submit(otherSubmitBO);

        // 调用，并断言异常
        assertServiceException(() -> answerUpdateService.restoreAnswer(survey.getId(), id, null),
                ANSWER_DUPLICATE_VALUE, 2, "姓名");
        // 断言：整体回滚
        assertEquals(SurveyAnswerStatusEnum.INVALID.getStatus(), answerMapper.selectById(id).getStatus());
        assertEquals(1, surveyMapper.selectById(survey.getId()).getAnswerCount());

        // mock 数据：另一份答卷也作废，姓名不再重复
        answerUpdateService.invalidAnswer(survey.getId(), getAnswer(otherSubmitBO).getId(), "重复");

        // 调用，并断言
        assertTrue(answerUpdateService.restoreAnswer(survey.getId(), id, null));
        assertEquals(1, surveyMapper.selectById(survey.getId()).getAnswerCount());
    }

    @Test
    public void testUpdateAndInvalidAnswer_concurrently() throws Exception {
        // mock 数据：已有 1 份选了甲的有效答卷；占用均为 5，避免多释放时因减到 0 而无法发现
        createSubmittedAnswer();
        optionQuotaMapper.updateById(new SurveyOptionQuotaDO().setId(quotaA.getId()).setLimitCount(100).setUsedCount(5));
        optionQuotaMapper.updateById(new SurveyOptionQuotaDO().setId(quotaB.getId()).setLimitCount(100).setUsedCount(5));
        respondentMapper.updateById(new SurveyRespondentDO().setId(submittedRespondent.getId()).setSubmitCount(5));
        surveyMapper.updateById(new SurveyDO().setId(submittedSurvey.getId()).setAnswerCount(5));

        // 调用：同时修改为乙与作废
        List<Throwable> errors = runConcurrently(6, index -> {
            if (index == 0) {
                answerUpdateService.invalidAnswer(submittedSurvey.getId(), submittedAnswer.getId(), "重复");
            } else {
                updateAnswer("b");
            }
        });
        // 断言：作废之后的修改被拒绝；无论先后，只释放这份答卷的占用，名额不漂移
        errors.forEach(error -> assertEquals(ANSWER_NOT_EXISTS.getCode(),
                assertInstanceOf(ServiceException.class, error).getCode()));
        assertEquals(SurveyAnswerStatusEnum.INVALID.getStatus(),
                answerMapper.selectById(submittedAnswer.getId()).getStatus());
        assertUsed(4, 5, 4, 4);
    }

    @Test
    public void testDeleteAnswerAndRelease_success() {
        // mock 数据：已有 1 份选了甲的有效答卷
        createSubmittedAnswer();

        // 调用
        answerUpdateService.deleteAnswerAndRelease(submittedSurvey.getId(), submittedAnswer.getId());
        // 断言：有效答卷删除后释放占用
        assertNull(answerMapper.selectById(submittedAnswer.getId()));
        assertUsed(0, 0, 0, 0);
        // 断言：先清空历史日志，再写入删除事件，否则删除事件会被一并清空
        InOrder inOrder = inOrder(webhookLogService);
        inOrder.verify(webhookLogService).clearRequestBodyByAnswerId(eq(submittedAnswer.getId()));
        inOrder.verify(webhookLogService).createWebhookLogList(
                argThat(survey -> submittedSurvey.getId().equals(survey.getId())),
                argThat(answer -> submittedAnswer.getId().equals(answer.getId())),
                eq(SurveyWebhookEventEnum.ANSWER_DELETE), eq("delete"));
    }

    @Test
    public void testDeleteAnswerAndRelease_updateTime() {
        // mock 数据：答卷在 3 天前最后一次修改
        createSubmittedAnswer();
        LocalDateTime oldUpdateTime = LocalDateTime.now().minusDays(3);
        new JdbcTemplate(dataSource).update("UPDATE survey_answer SET update_time = ? WHERE id = ?",
                oldUpdateTime, submittedAnswer.getId());

        // 调用
        answerUpdateService.deleteAnswerAndRelease(submittedSurvey.getId(), submittedAnswer.getId());
        // 断言：更新时间即删除时间
        assertNull(answerMapper.selectById(submittedAnswer.getId()));
        SurveyAnswerDO dbAnswer = answerMapper.selectRecycleListByIds(Collections.singleton(submittedAnswer.getId())).get(0);
        assertTrue(dbAnswer.getUpdateTime().isAfter(oldUpdateTime.plusDays(2)));
    }

    @Test
    public void testDeleteAnswerAndRelease_invalid() {
        // mock 数据：已有 1 份选了甲的有效答卷
        createSubmittedAnswer();
        // mock 数据：作废时已释放过
        answerUpdateService.invalidAnswer(submittedSurvey.getId(), submittedAnswer.getId(), "重复");
        optionQuotaMapper.updateById(new SurveyOptionQuotaDO().setId(quotaA.getId()).setUsedCount(1));

        // 调用
        answerUpdateService.deleteAnswerAndRelease(submittedSurvey.getId(), submittedAnswer.getId());
        // 断言：不重复释放
        assertNull(answerMapper.selectById(submittedAnswer.getId()));
        assertUsed(1, 0, 0, 0);
    }

    @Test
    public void testUpdateAnswer_success() {
        // mock 数据：已有 1 份选了甲的有效答卷
        createSubmittedAnswer();

        // 调用：由甲改为乙
        updateAnswer("b");
        // 断言
        SurveyAnswerDO dbAnswer = answerMapper.selectById(submittedAnswer.getId());
        assertEquals(map("q_radio", choice("b")), dbAnswer.getAnswers());
        assertUsed(0, 1, 1, 1);
        verify(webhookLogService).createWebhookLogList(any(),
                argThat(log -> map("q_radio", choice("b")).equals(log.getAnswers())),
                eq(SurveyWebhookEventEnum.ANSWER_UPDATE), eq("update"));

        // 调用：答案没有变化
        updateAnswer("b");
        // 断言：占用没有变化
        assertUsed(0, 1, 1, 1);
    }

    @Test
    public void testUpdateAnswer_quotaFull() {
        // mock 数据：已有 1 份选了甲的有效答卷
        createSubmittedAnswer();
        // mock 数据
        optionQuotaMapper.updateById(new SurveyOptionQuotaDO().setId(quotaB.getId()).setUsedCount(1));

        // 调用，并断言异常
        assertServiceException(() -> updateAnswer("b"), QUOTA_FULL, "1", "乙");
        // 断言：回滚，原名额仍占用
        assertEquals(submittedAnswer.getAnswers(), answerMapper.selectById(submittedAnswer.getId()).getAnswers());
        assertUsed(1, 1, 1, 1);
    }

    @Test
    public void testInvalidAndDeleteAnswer_concurrently() throws Exception {
        // mock 数据：已有 1 份选了甲的有效答卷
        createSubmittedAnswer();
        // mock 数据：各项占用均为 5，避免重复释放时因减到 0 而无法发现
        optionQuotaMapper.updateById(new SurveyOptionQuotaDO().setId(quotaA.getId()).setLimitCount(100).setUsedCount(5));
        respondentMapper.updateById(new SurveyRespondentDO().setId(submittedRespondent.getId()).setSubmitCount(5));
        surveyMapper.updateById(new SurveyDO().setId(submittedSurvey.getId()).setAnswerCount(5));

        // 调用：同时作废同一份答卷
        AtomicInteger successCount = new AtomicInteger();
        List<Throwable> errors = runConcurrently(5, index -> {
            if (answerUpdateService.invalidAnswer(submittedSurvey.getId(), submittedAnswer.getId(), "重复")) {
                successCount.incrementAndGet();
            }
        });
        // 断言：只释放一次
        assertTrue(errors.isEmpty(), errors::toString);
        assertEquals(1, successCount.get());
        assertUsed(4, 0, 4, 4);

        // mock 数据：还原为有效
        answerMapper.updateById(new SurveyAnswerDO().setId(submittedAnswer.getId())
                .setStatus(SurveyAnswerStatusEnum.VALID.getStatus()));

        // 调用：同时删除同一份答卷
        errors = runConcurrently(5, index -> answerUpdateService.deleteAnswerAndRelease(submittedSurvey.getId(), submittedAnswer.getId()));
        // 断言：只有一次成功，只释放一次
        assertEquals(4, errors.size(), errors::toString);
        errors.forEach(error -> assertEquals(ANSWER_NOT_EXISTS.getCode(),
                assertInstanceOf(ServiceException.class, error).getCode()));
        assertUsed(3, 0, 3, 3);
    }

    @Test
    public void testSubmitAnswer_paused() {
        // mock 数据：已有 1 份选了甲的有效答卷
        createSubmittedAnswer();
        // mock 数据：已暂停，总量也已满
        surveyMapper.updateById(new SurveyDO().setId(submittedSurvey.getId()).setAnswerCount(2)
                .setStatus(SurveyStatusEnum.PAUSED.getStatus()));

        // 调用，并断言异常：不能误报为已达到回收上限
        assertServiceException(() -> answerUpdateService.submitAnswer(buildAnswerSubmitBO()),
                SHARE_NOT_OPEN, "问卷已停止收集");
        assertServiceException(() -> answerUpdateService.submitAnswer(buildScreenedSubmitBO()),
                SHARE_NOT_OPEN, "问卷已停止收集");
        // 断言：没有写入
        assertEquals(1L, answerMapper.selectCount());
        assertUsed(1, 0, 1, 2);
    }

    @Test
    public void testSubmitAnswer_anonymousChanged() {
        // mock 数据：已有 1 份选了甲的有效答卷
        createSubmittedAnswer();
        // mock 数据：问卷已改为匿名，答卷仍按实名提交
        optionQuotaMapper.updateById(new SurveyOptionQuotaDO().setId(quotaA.getId()).setLimitCount(100));
        surveyMapper.updateById(new SurveyDO().setId(submittedSurvey.getId()).setAnonymous(true));

        // 调用，并断言异常
        assertServiceException(() -> answerUpdateService.submitAnswer(buildAnswerSubmitBO()), SHARE_VERSION_OUTDATED);
        // 断言：占用没有变化
        assertUsed(1, 0, 1, 1);
    }

    @Test
    public void testSubmitAnswer_totalFull() {
        // mock 数据：已有 1 份选了甲的有效答卷
        createSubmittedAnswer();
        // mock 数据：仍在收集，总量已满
        optionQuotaMapper.updateById(new SurveyOptionQuotaDO().setId(quotaA.getId()).setLimitCount(100));
        surveyMapper.updateById(new SurveyDO().setId(submittedSurvey.getId()).setAnswerCount(2));

        // 调用，并断言异常
        assertServiceException(() -> answerUpdateService.submitAnswer(buildAnswerSubmitBO()), ANSWER_TOTAL_FULL);
        // 断言：占用没有变化
        assertUsed(1, 0, 1, 2);
    }

    @Test
    public void testSubmitAnswer_olderVersion() {
        // mock 数据：已有 1 份选了甲的有效答卷
        createSubmittedAnswer();
        // mock 数据：线上为版本 2
        surveyMapper.updateById(new SurveyDO().setId(submittedSurvey.getId()).setVersion(SurveySubmitTestData.VERSION + 1));
        optionQuotaMapper.updateById(new SurveyOptionQuotaDO().setId(quotaA.getId()).setLimitCount(100));

        // 调用：按版本 1 提交有效答卷
        answerUpdateService.submitAnswer(buildAnswerSubmitBO());
        // 断言
        assertUsed(2, 0, 1, 2);

        // 调用：按版本 1 提交甄别淘汰的答卷
        answerUpdateService.submitAnswer(buildScreenedSubmitBO());
        // 断言：答卷已写入，不占名额与总量
        assertEquals(3L, answerMapper.selectCount());
        assertUsed(2, 0, 1, 2);
    }

    @Test
    public void testSubmit_dictOption() {
        // mock 数据
        SurveyDO survey = createDictSurvey();
        // 准备参数
        SurveySubmitReqBO submitBO = buildSubmitBO(survey, "q_radio", choice("a"), "q_dict", choice("0", "1"));

        // 调用，并断言：数字形式的字典值正常保存
        answerUpdateService.submit(submitBO);
        assertEquals(choiceWithLabels("0", "否", "1", "是"), getAnswer(submitBO).getAnswers().get("q_dict"));

        // 调用，并断言：已停用、不存在的字典值不能提交
        assertAnswerInvalid(buildSubmitBO(survey, "q_radio", choice("a"), "q_dict", choice("9")));
        assertAnswerInvalid(buildSubmitBO(survey, "q_radio", choice("a"), "q_dict", choice("404")));

        // mock 方法：填写期间停用 1，并启用 9
        when(dictDataApi.getDictDataList(eq("survey_level"))).thenReturn(Arrays.asList(buildDictData("0", "否", true),
                buildDictData("1", "是", false), buildDictData("9", "启用", true)));

        // 调用，并断言：提交时立即按最新字典校验
        assertAnswerInvalid(buildSubmitBO(survey, "q_radio", choice("a"), "q_dict", choice("1")));
        SurveySubmitReqBO newSubmitBO = buildSubmitBO(survey, "q_radio", choice("a"), "q_dict", choice("9"));
        answerUpdateService.submit(newSubmitBO);
        assertEquals(choiceWithLabels("9", "启用"), getAnswer(newSubmitBO).getAnswers().get("q_dict"));
    }

    @Test
    public void testSubmit_httpOption() {
        // mock 数据：q_http 的接口选项已缓存，快照中的 old 已不在接口中；q_fail 的接口最近拉取失败
        SurveyQuestion question = buildHttpQuestion("q_http");
        httpOptionRedisDAO.set(buildCacheKey(question), Arrays.asList(option("CN-SH", "上海"), option("中文", "中文")));
        SurveyQuestion failQuestion = buildHttpQuestion("q_fail");
        httpOptionRedisDAO.setFailed(buildCacheKey(failQuestion));
        mockExtraQuestions(question, failQuestion);
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect()));
        // 准备参数
        SurveySubmitReqBO submitBO = buildSubmitBO(survey, "q_radio", choice("a"),
                "q_http", choice("CN-SH"), "q_fail", choice("old"));

        // 调用
        answerUpdateService.submit(submitBO);
        // 断言：按实时选项校验；拉取失败时按兜底快照校验
        Map<String, Object> answers = getAnswer(submitBO).getAnswers();
        assertEquals(choiceWithLabels("CN-SH", "上海"), answers.get("q_http"));
        assertEquals(choiceWithLabels("old", "快照"), answers.get("q_fail"));

        // 调用，并断言异常：不能提交已不在接口、快照中的选项
        assertAnswerInvalid(buildSubmitBO(survey, "q_radio", choice("a"), "q_http", choice("old")));
        assertAnswerInvalid(buildSubmitBO(survey, "q_radio", choice("a"), "q_fail", choice("CN-SH")));
    }

    /**
     * 构建外部接口题目，兜底快照为 old；地址带随机参数，避免各用例共用缓存
     */
    private static SurveyQuestion buildHttpQuestion(String key) {
        return question(key, "select_radio", "接口").setOptionSource("http")
                .setOptionHttp(new SurveyHttpOptionConfig().setUrl("https://www.iocoder.cn/options?id=" + IdUtil.fastSimpleUUID()))
                .setOptions(Collections.singletonList(option("old", "快照")));
    }

    private static String buildCacheKey(SurveyQuestion question) {
        return SurveyHttpOptionUtils.buildCacheKey(SurveyHttpOptionUtils.normalizeConfig(question.getOptionHttp()));
    }

    @Test
    public void testUpdateAnswer_dictOptionRemoved() {
        // mock 数据：答卷选了已停用的 9，以及已删除的 404
        SurveyDO survey = createDictSurvey();
        surveyMapper.updateById(new SurveyDO().setId(survey.getId()).setAnswerCount(1));
        SurveyAnswerDO answer = insertAnswer(buildAnswer(survey.getId(),
                "q_radio", choice("b"), "q_dict", choice("9", "404")));

        // 调用：修改其它题目，并保留历史选项
        answerUpdateService.updateAnswer(buildUpdateReqVO(answer, "q_radio", choice("b"), "q_name", "芋艿",
                "q_dict", choice("0", "9", "404")), USER_ID);
        // 断言
        Map<String, Object> answers = answerMapper.selectById(answer.getId()).getAnswers();
        assertEquals("芋艿", answers.get("q_name"));
        // 断言：保存选项的文案快照；已删除且没有快照的不保存
        assertEquals(map("keys", Arrays.asList("0", "9", "404"), "labels", map("0", "否", "9", "停用")), answers.get("q_dict"));

        // mock 方法：9 也被删除
        when(dictDataApi.getDictDataList(eq("survey_level"))).thenReturn(Collections.singletonList(buildDictData("0", "否", true)));

        // 调用，并断言：仍选中的选项沿用文案快照
        answerUpdateService.updateAnswer(buildUpdateReqVO(answer, "q_radio", choice("b"), "q_dict", choice("9", "404")), USER_ID);
        assertEquals(map("keys", Arrays.asList("9", "404"), "labels", map("9", "停用")),
                answerMapper.selectById(answer.getId()).getAnswers().get("q_dict"));

        // 调用，并断言异常：不能新选不存在的选项
        assertServiceException(() -> answerUpdateService.updateAnswer(buildUpdateReqVO(answer, "q_radio", choice("b"),
                "q_dict", choice("405")), USER_ID), ANSWER_INVALID, "第 6 题「字典」包含无效的选项");
    }

    @Test
    public void testImportAnswerList_dictOption() {
        // mock 数据：0 的文案是 1，与另一个选项的 Key 相同
        SurveyDO survey = createDictSurvey();
        when(dictDataApi.getDictDataList(eq("survey_level"))).thenReturn(Arrays.asList(
                buildDictData("1", "是", true), buildDictData("0", "1", true)));

        // 调用
        SurveyExportExcelRespBO template = answerUpdateService.getImportTemplate(survey.getId(), USER_ID);
        List<List<Object>> rows = new ArrayList<>(template.getRows());
        rows.add(Arrays.asList("甲", "", "文案优先", "", "1"));
        rows.add(Arrays.asList("甲", "", "使用 Key", "", "0，是"));
        SurveyAnswerImportRespVO respVO = answerUpdateService.importAnswerList(survey.getId(),
                buildImportFile(template.getHeads(), rows), USER_ID);
        // 断言
        assertEquals(2, respVO.getSuccessCount(), () -> respVO.getFailures().toString());
        assertEquals(Arrays.asList(choiceWithLabels("0", "1"), choiceWithLabels("1", "是", "0", "1")),
                convertList(answerMapper.selectList(), answer -> answer.getAnswers().get("q_dict")));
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
        SurveySubmitRespVO respVO = answerUpdateService.submit(submitBO);
        // 断言：返回结果
        assertEquals(SurveySubmitOutcomeEnum.SUBMITTED.getOutcome(), respVO.getOutcome());
        assertEquals(SurveyResultTypeEnum.EVALUATION.getType(), respVO.getResultType());
        assertNull(respVO.getMessage()); // 没有自定义提示，由前端按填写语言展示
        assertEquals(0, BigDecimal.TEN.compareTo(respVO.getEvaluation().getTotal()));
        // 断言：答卷
        SurveyAnswerDO answer = getAnswer(submitBO);
        assertEquals(SurveyAnswerStatusEnum.VALID.getStatus(), answer.getStatus());
        assertEquals("default", answer.getChannelCode());
        assertEquals("order-1", answer.getExtValue());
        assertEquals(submitBO.getUserIp(), answer.getUserIp());
        assertEquals(SurveySubmitTestData.VERSION, answer.getVersion());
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
    public void testSubmit_questionDetail() {
        // mock 数据：结果页展示测评结果
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect().setResultType(SurveyResultTypeEnum.EVALUATION.getType())));

        // 调用，并断言：未开启时不返回逐题得分
        SurveySubmitRespVO respVO = answerUpdateService.submit(buildSubmitBO(survey, "q_radio", choice("b")));
        assertNull(respVO.getEvaluation().getQuestions());

        // mock 方法：开启逐题得分
        when(versionService.getSchema(any(), any())).thenAnswer(invocation -> {
            SurveySchema schema = buildSchema();
            schema.getEvaluation().setShowQuestionDetail(true);
            return schema;
        });

        // 调用
        respVO = answerUpdateService.submit(buildSubmitBO(survey, "q_radio", choice("b")));
        // 断言
        assertEquals(1, respVO.getEvaluation().getQuestions().size());
        SurveyScoreResult.Question question = respVO.getEvaluation().getQuestions().get(0);
        assertEquals("q_radio", question.getQuestionKey());
        assertEquals(1, question.getNumber());
        assertEquals("选择", question.getTitle());
        assertEquals("乙", question.getAnswerText());
        assertEquals(0, BigDecimal.valueOf(5).compareTo(question.getScore()));
        assertEquals(0, BigDecimal.TEN.compareTo(question.getMax()));
        assertFalse(question.getFullScore());
    }

    @Test
    public void testSubmit_duplicated() {
        // mock 数据
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect().setResultType(SurveyResultTypeEnum.EVALUATION.getType())));
        SurveySubmitReqBO submitBO = buildSubmitBO(survey, "q_radio", choice("a"));
        answerUpdateService.submit(submitBO);
        // mock 数据：重试时问卷已暂停
        surveyMapper.updateById(new SurveyDO().setId(survey.getId())
                .setStatus(SurveyStatusEnum.PAUSED.getStatus()));
        submitBO.setSurvey(surveyMapper.selectById(survey.getId()));

        // 调用
        SurveySubmitRespVO respVO = answerUpdateService.submit(submitBO);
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
        SurveySubmitRespVO respVO = answerUpdateService.submit(submitBO);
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
        List<Throwable> errors = runConcurrently(5, index -> answerUpdateService.submit(submitBO));
        // 断言
        errors.forEach(error -> assertEquals(ANSWER_EXISTS.getCode(),
                assertInstanceOf(ServiceException.class, error).getCode()));
        assertEquals(1L, answerMapper.selectCount());
        assertEquals(1, surveyMapper.selectById(survey.getId()).getAnswerCount());
    }

    @Test
    public void testSubmit_clientAnswerIdUsedByOtherSurvey() {
        // mock 数据
        SurveyDO otherSurvey = createSurvey(buildSurvey(new SurveyDO.Collect()));
        SurveySubmitReqBO otherSubmitBO = buildSubmitBO(otherSurvey, "q_radio", choice("a"));
        answerUpdateService.submit(otherSubmitBO);
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect()));
        // 准备参数
        SurveySubmitReqBO submitBO = buildSubmitBO(survey, "q_radio", choice("a"))
                .setClientAnswerId(otherSubmitBO.getClientAnswerId());

        // 调用
        SurveySubmitRespVO respVO = answerUpdateService.submit(submitBO);
        // 断言：提交标识只在同一份问卷内唯一，互不影响
        assertEquals(SurveySubmitOutcomeEnum.SUBMITTED.getOutcome(), respVO.getOutcome());
        assertEquals(2L, answerMapper.selectCount());
    }

    @Test
    public void testSubmit_quotaFull() {
        // mock 数据：IP 限 1 次，名额已满
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect().setIpLimitPeriod(SurveyIpLimitPeriodEnum.TOTAL.getPeriod()).setIpLimitCount(1)));
        SurveyOptionQuotaDO quota = createQuota(survey, "a", 1);
        answerUpdateService.submit(buildSubmitBO(survey, "q_radio", choice("a")));
        SurveySubmitReqBO submitBO = buildSubmitBO(survey, "q_radio", choice("a"));

        // 调用，并断言异常
        assertServiceException(() -> answerUpdateService.submit(submitBO), QUOTA_FULL, "1", "甲");
        // 断言：整体回滚
        assertNull(getAnswer(submitBO));
        assertEquals(1, optionQuotaMapper.selectById(quota.getId()).getUsedCount());
        assertEquals(1, surveyMapper.selectById(survey.getId()).getAnswerCount());

        // 调用，并断言：IP 次数已退回，改选后可以提交
        assertEquals(SurveySubmitOutcomeEnum.SUBMITTED.getOutcome(),
                answerUpdateService.submit(submitBO.setAnswers(map("q_radio", choice("b")))).getOutcome());
    }

    @Test
    public void testSubmit_bookingWithoutQuota() {
        // mock 数据
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect()));
        SurveySubmitReqBO submitBO = buildSubmitBO(survey, "q_radio", choice("b"),
                "q_booking", map("date", "20990101", "slot", "0900-1000"));

        // 调用，并断言异常：未生成的时段不能预约
        ServiceException exception = assertThrows(ServiceException.class, () -> answerUpdateService.submit(submitBO));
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
                answerUpdateService.submit(buildSubmitBO(survey, "q_radio", choice("a"))));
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
        when(permissionService.validateSurveyWritable(any(), any())).thenAnswer(invocation ->
                surveyMapper.selectById(survey.getId()));

        // 调用：提交的同时，暂停收集并校准名额
        List<Throwable> errors = runConcurrently(8, index -> {
            if (index > 0) {
                answerUpdateService.submit(buildSubmitBO(survey, "q_radio", choice("a")));
                return;
            }
            surveyMapper.updateById(new SurveyDO().setId(survey.getId())
                    .setStatus(SurveyStatusEnum.PAUSED.getStatus()));
            optionQuotaService.reconcileQuotaList(survey.getId(), USER_ID);
        });
        // 断言：暂停后的提交全部回滚，校准后的占用数与有效答卷数一致
        errors.forEach(error -> assertEquals(SHARE_NOT_OPEN.getCode(),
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
        answerUpdateService.submit(buildSubmitBO(survey, "q_radio", choice("a")).setUserIp(ip));
        answerUpdateService.submit(buildSubmitBO(survey, "q_radio", choice("a")).setUserIp(ip));

        // 调用，并断言异常
        assertServiceException(() -> answerUpdateService.submit(
                buildSubmitBO(survey, "q_radio", choice("a")).setUserIp(ip)),
                SHARE_IP_LIMIT_EXCEEDED);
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
        assertServiceException(() -> answerUpdateService.submit(
                buildSubmitBO(survey, "q_radio", choice("a")).setUserIp(ip)),
                SHARE_IP_LIMIT_EXCEEDED);
    }

    @Test
    public void testSubmit_ipLimit_internal() {
        // mock 数据：旧设置残留了 IP 限 1 次
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect()
                .setIpLimitPeriod(SurveyIpLimitPeriodEnum.TOTAL.getPeriod()).setIpLimitCount(1))
                .setAccessMode(SurveyAccessModeEnum.PRIVATE.getMode()).setPerRespondentLimit(1)
                .setRespondentScope(SurveyRespondentScopeEnum.ALL.getScope()));
        // 准备参数：两名员工使用同一出口 IP
        String ip = randomIp();
        Long otherUserId = 101L;
        // mock 方法
        when(adminUserApi.getUser(any())).thenReturn(new AdminUserRespDTO().setDeptId(10L));

        // 调用
        SurveySubmitRespVO respVO = answerUpdateService.submit(
                buildSubmitBO(survey, "q_radio", choice("a")).setUserId(USER_ID).setUserIp(ip));
        SurveySubmitRespVO otherRespVO = answerUpdateService.submit(
                buildSubmitBO(survey, "q_radio", choice("a")).setUserId(otherUserId).setUserIp(ip));
        // 断言：互不影响
        assertEquals(SurveySubmitOutcomeEnum.SUBMITTED.getOutcome(), respVO.getOutcome());
        assertEquals(SurveySubmitOutcomeEnum.SUBMITTED.getOutcome(), otherRespVO.getOutcome());
        assertEquals(2L, answerMapper.selectCount());

        // 调用，并断言异常：仍按账号限次
        assertServiceException(() -> answerUpdateService.submit(
                buildSubmitBO(survey, "q_radio", choice("a")).setUserId(USER_ID).setUserIp(ip)), SHARE_LIMIT_EXCEEDED);
    }

    @Test
    public void testSubmit_ipLimit_anonymous() {
        // mock 数据：匿名的公开问卷，IP 限 1 次
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect()
                .setIpLimitPeriod(SurveyIpLimitPeriodEnum.TOTAL.getPeriod()).setIpLimitCount(1)).setAnonymous(true));
        SurveySubmitReqBO submitBO = buildSubmitBO(survey, "q_radio", choice("a"));

        // 调用
        answerUpdateService.submit(submitBO);
        // 断言：IP 照常落库，用于限次；对外展示时再隐藏
        assertEquals(submitBO.getUserIp(), getAnswer(submitBO).getUserIp());

        // 调用，并断言异常
        assertServiceException(() -> answerUpdateService.submit(
                buildSubmitBO(survey, "q_radio", choice("a")).setUserIp(submitBO.getUserIp())), SHARE_IP_LIMIT_EXCEEDED);
    }

    @Test
    public void testSubmit_deviceLimit() {
        // mock 数据：单设备每年限 1 次
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect()
                .setDeviceLimitPeriod(SurveyIpLimitPeriodEnum.YEAR.getPeriod()).setDeviceLimitCount(1)));
        String deviceId = IdUtil.fastSimpleUUID();

        // 调用
        answerUpdateService.submit(buildSubmitBO(survey, "q_radio", choice("a")).setDeviceId(deviceId));

        // 调用，并断言异常：更换 IP 仍受限；无法识别设备时拒绝提交
        assertServiceException(() -> answerUpdateService.submit(
                buildSubmitBO(survey, "q_radio", choice("a")).setDeviceId(deviceId)), SHARE_DEVICE_LIMIT_EXCEEDED);
        assertServiceException(() -> answerUpdateService.submit(
                buildSubmitBO(survey, "q_radio", choice("a"))), SHARE_DEVICE_LIMIT_EXCEEDED);
        // 断言：没有写入
        assertEquals(1L, answerMapper.selectCount());

        // 调用：其它设备
        answerUpdateService.submit(buildSubmitBO(survey, "q_radio", choice("a")).setDeviceId(IdUtil.fastSimpleUUID()));
        // 断言
        assertEquals(2L, answerMapper.selectCount());
    }

    @Test
    public void testSubmit_deviceLimit_internal() {
        // mock 数据：旧设置残留了设备限 1 次
        SurveyDO survey = createSurvey(buildInternalSurvey(SurveyRespondentScopeEnum.ALL, null).setCollect(new SurveyDO.Collect()
                .setDeviceLimitPeriod(SurveyIpLimitPeriodEnum.TOTAL.getPeriod()).setDeviceLimitCount(1)));
        // mock 方法
        when(adminUserApi.getUser(any())).thenReturn(new AdminUserRespDTO().setDeptId(10L));

        // 调用，并断言：内部填报没有设备标识，不受影响
        assertEquals(SurveySubmitOutcomeEnum.SUBMITTED.getOutcome(), answerUpdateService.submit(
                buildSubmitBO(survey, "q_radio", choice("a")).setUserId(USER_ID)).getOutcome());
    }

    @Test
    public void testSubmit_wechatLimit() {
        // mock 数据：单微信号每天限 1 次
        SurveyDO survey = createSurvey(buildSurvey(buildWechatLimitCollect(SurveyIpLimitPeriodEnum.DAY)));
        String openid = IdUtil.fastSimpleUUID();
        // 准备参数
        SurveySubmitReqBO submitBO = buildSubmitBO(survey, "q_radio", choice("a")).setWechatOpenid(openid).setWechatNickname("芋艿");

        // 调用
        answerUpdateService.submit(submitBO);
        // 断言：登记微信填写人，并关联答卷
        SurveyRespondentDO respondent = respondentMapper.selectBySurveyIdAndExtKey(survey.getId(), "wx:" + openid);
        assertEquals("芋艿", respondent.getExtName());
        assertEquals(SurveyRespondentSourceEnum.AUTO.getSource(), respondent.getSource());
        assertEquals(1, respondent.getSubmitCount());
        assertEquals(respondent.getId(), getAnswer(submitBO).getRespondentId());

        // 调用，并断言异常：更换 IP 仍受限；没有微信身份时拒绝提交
        assertServiceException(() -> answerUpdateService.submit(
                buildSubmitBO(survey, "q_radio", choice("a")).setWechatOpenid(openid)), SURVEY_WECHAT_LIMIT_EXCEEDED);
        assertServiceException(() -> answerUpdateService.submit(
                buildSubmitBO(survey, "q_radio", choice("a"))), SURVEY_WECHAT_AUTH_REQUIRED);
        // 断言：没有写入
        assertEquals(1L, answerMapper.selectCount());

        // 调用：其它微信号
        answerUpdateService.submit(buildSubmitBO(survey, "q_radio", choice("a")).setWechatOpenid(IdUtil.fastSimpleUUID()));
        // 断言
        assertEquals(2L, answerMapper.selectCount());
    }

    @Test
    public void testSubmit_wechatUnlimited() {
        // mock 数据：开启微信授权，不限次数
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect().setWechatAuthEnabled(true)));
        String openid = IdUtil.fastSimpleUUID();

        // 调用：同一微信号提交 2 次，第 2 次修改了昵称
        answerUpdateService.submit(buildSubmitBO(survey, "q_radio", choice("a")).setWechatOpenid(openid).setWechatNickname("芋艿"));
        answerUpdateService.submit(buildSubmitBO(survey, "q_radio", choice("a")).setWechatOpenid(openid).setWechatNickname("芋道"));
        // 断言：只登记 1 个填写人
        assertEquals(1L, respondentMapper.selectCount());
        SurveyRespondentDO respondent = respondentMapper.selectBySurveyIdAndExtKey(survey.getId(), "wx:" + openid);
        assertEquals("芋道", respondent.getExtName());
        assertEquals(2, respondent.getSubmitCount());
    }

    @Test
    public void testSubmit_wechatLimit_anonymous() {
        // mock 数据：匿名问卷，单微信号限 1 次
        SurveyIpLimitPeriodEnum period = SurveyIpLimitPeriodEnum.TOTAL;
        SurveyDO survey = createSurvey(buildSurvey(buildWechatLimitCollect(period)).setAnonymous(true));
        String openid = IdUtil.fastSimpleUUID();
        // 准备参数
        SurveySubmitReqBO submitBO = buildSubmitBO(survey, "q_radio", choice("a")).setWechatOpenid(openid).setWechatNickname("芋艿");

        // 调用
        answerUpdateService.submit(submitBO);
        // 断言：不登记填写人，计数键不包含 openid
        assertNull(getAnswer(submitBO).getRespondentId());
        assertEquals(0L, respondentMapper.selectCount());
        String key = SurveyIpLimitRedisDAO.formatWechatKey(survey.getId(), period.getPeriod(), null, openid);
        assertFalse(key.contains(openid));
        assertEquals(1, ipLimitRedisDAO.getCount(key));

        // 调用，并断言异常：仍然限次
        assertServiceException(() -> answerUpdateService.submit(
                buildSubmitBO(survey, "q_radio", choice("a")).setWechatOpenid(openid)), SURVEY_WECHAT_LIMIT_EXCEEDED);
    }

    @Test
    public void testSubmit_wechatLimitReleased() {
        // mock 数据：单微信号限 1 次；读取后、写入前被暂停
        SurveyDO survey = createSurvey(buildSurvey(buildWechatLimitCollect(SurveyIpLimitPeriodEnum.TOTAL)));
        surveyMapper.updateById(new SurveyDO().setId(survey.getId()).setStatus(SurveyStatusEnum.PAUSED.getStatus()));
        // 准备参数
        SurveySubmitReqBO submitBO = buildSubmitBO(survey, "q_radio", choice("a")).setWechatOpenid(IdUtil.fastSimpleUUID());

        // 调用，并断言异常
        assertServiceException(() -> answerUpdateService.submit(submitBO), SHARE_NOT_OPEN, "问卷已停止收集");
        // 断言：没有登记填写人
        assertEquals(0L, respondentMapper.selectCount());

        // mock 数据：恢复收集
        surveyMapper.updateById(new SurveyDO().setId(survey.getId()).setStatus(SurveyStatusEnum.COLLECTING.getStatus()));

        // 调用，并断言：次数已退回，可以重新提交
        assertEquals(SurveySubmitOutcomeEnum.SUBMITTED.getOutcome(), answerUpdateService.submit(submitBO).getOutcome());
    }

    @Test
    public void testSubmit_deviceLimitReleasedWhenIpLimited() {
        // mock 数据：单设备、单 IP 各限 1 次，该 IP 已提交 1 次
        Integer period = SurveyIpLimitPeriodEnum.TOTAL.getPeriod();
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect().setIpLimitPeriod(period).setIpLimitCount(1)
                .setDeviceLimitPeriod(period).setDeviceLimitCount(1)));
        String ip = randomIp();
        answerMapper.insert(buildAnswer(survey.getId(), "q_radio", choice("a")).setUserIp(ip));
        // 准备参数
        SurveySubmitReqBO submitBO = buildSubmitBO(survey, "q_radio", choice("a"))
                .setUserIp(ip).setDeviceId(IdUtil.fastSimpleUUID());

        // 调用，并断言异常
        assertServiceException(() -> answerUpdateService.submit(submitBO), SHARE_IP_LIMIT_EXCEEDED);

        // 调用，并断言：设备次数已退回，更换 IP 后可以提交
        assertEquals(SurveySubmitOutcomeEnum.SUBMITTED.getOutcome(),
                answerUpdateService.submit(submitBO.setUserIp(randomIp())).getOutcome());
    }

    @Test
    public void testSubmit_pausedReleaseAllLimit() {
        // mock 数据：单设备、单 IP 各限 1 次；读取后、写入前被暂停
        Integer period = SurveyIpLimitPeriodEnum.TOTAL.getPeriod();
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect().setIpLimitPeriod(period).setIpLimitCount(1)
                .setDeviceLimitPeriod(period).setDeviceLimitCount(1)));
        surveyMapper.updateById(new SurveyDO().setId(survey.getId()).setStatus(SurveyStatusEnum.PAUSED.getStatus()));
        // 准备参数
        SurveySubmitReqBO submitBO = buildSubmitBO(survey, "q_radio", choice("a")).setDeviceId(IdUtil.fastSimpleUUID());

        // 调用，并断言异常
        assertServiceException(() -> answerUpdateService.submit(submitBO), SHARE_NOT_OPEN, "问卷已停止收集");

        // mock 数据：恢复收集
        surveyMapper.updateById(new SurveyDO().setId(survey.getId()).setStatus(SurveyStatusEnum.COLLECTING.getStatus()));

        // 调用，并断言：两个次数都已退回，可以重新提交
        assertEquals(SurveySubmitOutcomeEnum.SUBMITTED.getOutcome(), answerUpdateService.submit(submitBO).getOutcome());
    }

    @Test
    public void testSubmit_notRepeat() {
        // mock 数据
        SurveyDO survey = createNotRepeatSurvey();
        answerUpdateService.submit(buildSubmitBO(survey, "q_radio", choice("b"),
                "q_name", "芋艿", "q_email", "Yudao@iocoder.cn", "q_number", new BigDecimal("100")));

        // 调用，并断言异常：题号按填写人看到的题目计算，不含隐藏的 q_extra；邮箱不区分大小写，数值比较大小
        assertServiceException(() -> answerUpdateService.submit(buildSubmitBO(survey, "q_radio", choice("b"),
                "q_name", " 芋艿 ")), ANSWER_DUPLICATE_VALUE, 2, "姓名");
        assertServiceException(() -> answerUpdateService.submit(buildSubmitBO(survey, "q_radio", choice("b"),
                "q_email", "yudao@IOCODER.cn")), ANSWER_DUPLICATE_VALUE, 6, "邮箱");
        assertServiceException(() -> answerUpdateService.submit(buildSubmitBO(survey, "q_radio", choice("b"),
                "q_number", new BigDecimal("100.00"))), ANSWER_DUPLICATE_VALUE, 7, "工号");
        // 断言：回滚，没有计入回收数量
        assertEquals(1L, answerMapper.selectCount());
        assertEquals(1, surveyMapper.selectById(survey.getId()).getAnswerCount());

        // 调用：答案仅部分相同，或没有作答
        answerUpdateService.submit(buildSubmitBO(survey, "q_radio", choice("b"), "q_name", "芋", "q_number", new BigDecimal("10")));
        answerUpdateService.submit(buildSubmitBO(survey, "q_radio", choice("b")));
        answerUpdateService.submit(buildSubmitBO(survey, "q_radio", choice("b")));
        // 断言
        assertEquals(4L, answerMapper.selectCount());
    }

    @Test
    public void testSubmit_notRepeatIgnored() {
        // mock 数据：相同答案只出现在已作废的答卷、甄别淘汰的答卷，以及其它问卷中
        SurveyDO survey = createNotRepeatSurvey();
        SurveyDO otherSurvey = createNotRepeatSurvey();
        insertAnswer(buildAnswer(survey.getId(), "q_radio", choice("b"), "q_name", "芋艿")
                .setStatus(SurveyAnswerStatusEnum.INVALID.getStatus()));
        insertAnswer(buildAnswer(survey.getId(), "q_radio", choice("c"), "q_name", "芋艿")
                .setStatus(SurveyAnswerStatusEnum.SCREENED.getStatus()));
        insertAnswer(buildAnswer(otherSurvey.getId(), "q_radio", choice("b"), "q_name", "芋艿"));

        // 调用，并断言
        assertEquals(SurveySubmitOutcomeEnum.SUBMITTED.getOutcome(), answerUpdateService.submit(
                buildSubmitBO(survey, "q_radio", choice("b"), "q_name", "芋艿")).getOutcome());
    }

    @Test
    public void testSubmit_notRepeatConcurrently() throws Exception {
        // mock 数据
        SurveyDO survey = createNotRepeatSurvey();

        // 调用：并发提交相同的姓名
        List<Throwable> errors = runConcurrently(5, index -> answerUpdateService.submit(
                buildSubmitBO(survey, "q_radio", choice("b"), "q_name", "芋艿")));
        // 断言：只有 1 份成功
        assertEquals(4, errors.size());
        errors.forEach(error -> assertEquals(ANSWER_DUPLICATE_VALUE.getCode(), ((ServiceException) error).getCode()));
        assertEquals(1L, answerMapper.selectCount());
    }

    @Test
    public void testUpdateAnswer_notRepeat() {
        // mock 数据
        SurveyDO survey = createNotRepeatSurvey();
        SurveyAnswerDO answer = insertAnswer(buildAnswer(survey.getId(), "q_radio", choice("b"), "q_name", "芋艿"));
        insertAnswer(buildAnswer(survey.getId(), "q_radio", choice("b"), "q_name", "源码"));

        // 调用：保留自己的姓名，只修改其它题
        answerUpdateService.updateAnswer(survey.getId(), answer.getId(), dbAnswer -> new SurveyAnswerDO()
                .setAnswers(map("q_radio", choice("b"), "q_name", "芋艿", "q_secret", "备注")));
        // 断言
        assertEquals("备注", answerMapper.selectById(answer.getId()).getAnswers().get("q_secret"));

        // 调用，并断言异常：改为其它答卷的姓名
        assertServiceException(() -> answerUpdateService.updateAnswer(survey.getId(), answer.getId(),
                dbAnswer -> new SurveyAnswerDO().setAnswers(map("q_radio", choice("b"), "q_name", "源码"))),
                ANSWER_DUPLICATE_VALUE, 2, "姓名");
        // 断言：没有修改
        assertEquals("芋艿", answerMapper.selectById(answer.getId()).getAnswers().get("q_name"));
    }

    @Test
    public void testSubmit_anonymous() {
        // mock 数据：匿名的内部全员问卷
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect().setIpLimitPeriod(SurveyIpLimitPeriodEnum.TOTAL.getPeriod()).setIpLimitCount(1))
                .setAccessMode(SurveyAccessModeEnum.PRIVATE.getMode()).setPerRespondentLimit(1)
                .setRespondentScope(SurveyRespondentScopeEnum.ALL.getScope()).setAnonymous(true));
        // 准备参数
        SurveySubmitReqBO submitBO = buildSubmitBO(survey, "q_radio", choice("a")).setUserId(USER_ID).setExt("ext");
        // mock 方法
        when(adminUserApi.getUser(eq(USER_ID))).thenReturn(new AdminUserRespDTO().setId(USER_ID).setDeptId(10L));

        // 调用
        SurveySubmitRespVO respVO = answerUpdateService.submit(submitBO);
        // 断言：身份照常落库，并标记为匿名
        assertEquals(SurveySubmitOutcomeEnum.SUBMITTED.getOutcome(), respVO.getOutcome());
        SurveyAnswerDO answer = getAnswer(submitBO);
        SurveyRespondentDO respondent = respondentMapper.selectBySurveyIdAndUserId(survey.getId(), USER_ID);
        assertTrue(answer.getAnonymous());
        assertEquals(USER_ID, answer.getUserId());
        assertEquals(10L, answer.getDeptId());
        assertEquals(respondent.getId(), answer.getRespondentId());
        assertEquals(1, respondent.getSubmitCount());
        // 断言：对外展示的答卷不含任何身份信息
        SurveyAnswerDO hidden = SurveyPrivacyUtils.hideIdentity(answer);
        assertNull(hidden.getUserId());
        assertNull(hidden.getDeptId());
        assertNull(hidden.getRespondentId());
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
            SurveySubmitRespVO respVO = answerUpdateService.submit(submitBO);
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
        answerUpdateService.submit(submitBO);
        // 断言：保留已配置的渠道与邮件渠道，其余归为默认渠道
        assertEquals(expectedChannelCode, getAnswer(submitBO).getChannelCode());
        verify(webhookLogService).createWebhookLogList(any(),
                argThat(answer -> expectedChannelCode.equals(answer.getChannelCode())),
                eq(SurveyWebhookEventEnum.ANSWER_SUBMIT), eq("create"));
    }

    @Test
    public void testSubmit_channelDisabled() {
        // mock 数据：渠道 team01 启用时提交过 1 份，之后停用
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect()).setChannels(
                Collections.singletonList(new SurveyDO.Channel().setCode("team01").setName("一组").setEnabled(true))));
        SurveySubmitReqBO submitBO = buildSubmitBO(survey, "q_radio", choice("a")).setChannelCode("team01");
        answerUpdateService.submit(submitBO);
        survey.getChannels().get(0).setEnabled(false);

        // 调用，并断言异常：新的提交被拦截
        assertServiceException(() -> answerUpdateService.submit(
                buildSubmitBO(survey, "q_radio", choice("a")).setChannelCode("team01")), SHARE_CHANNEL_DISABLED);

        // 调用，并断言：停用前已提交成功的，重试时仍返回重复提交
        assertEquals(SurveySubmitOutcomeEnum.DUPLICATED.getOutcome(), answerUpdateService.submit(submitBO).getOutcome());
        assertEquals(1L, answerMapper.selectCount());
    }

    @Test
    public void testSubmit_internalRespondent() {
        // mock 数据：全员问卷，每人 1 次
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect())
                .setAccessMode(SurveyAccessModeEnum.PRIVATE.getMode()).setPerRespondentLimit(1)
                .setRespondentScope(SurveyRespondentScopeEnum.ALL.getScope()));
        when(adminUserApi.getUser(eq(USER_ID))).thenReturn(new AdminUserRespDTO().setId(USER_ID).setDeptId(10L));
        SurveySubmitReqBO submitBO = buildSubmitBO(survey, "q_radio", choice("a")).setUserId(USER_ID);

        // 调用
        answerUpdateService.submit(submitBO);
        // 断言：自动登记填报对象
        SurveyRespondentDO respondent = respondentMapper.selectBySurveyIdAndUserId(survey.getId(), USER_ID);
        assertEquals(SurveyRespondentSourceEnum.AUTO.getSource(), respondent.getSource());
        assertEquals(1, respondent.getSubmitCount());
        SurveyAnswerDO answer = getAnswer(submitBO);
        assertEquals(USER_ID, answer.getUserId());
        assertEquals(10L, answer.getDeptId());
        assertEquals(respondent.getId(), answer.getRespondentId());

        // 调用，并断言异常：首次读取时还没有登记，由事务内的条件更新拦截
        assertServiceException(() -> answerUpdateService.submit(
                buildSubmitBO(survey, "q_radio", choice("a")).setUserId(USER_ID)), SHARE_LIMIT_EXCEEDED);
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
        SurveySubmitRespVO respVO = answerUpdateService.submit(submitBO);
        // 断言
        assertEquals(SurveySubmitOutcomeEnum.SCREENED_OUT.getOutcome(), respVO.getOutcome());
        assertNull(respVO.getMessage());
        SurveyAnswerDO answer = getAnswer(submitBO);
        assertEquals(SurveyAnswerStatusEnum.SCREENED.getStatus(), answer.getStatus());
        assertNull(answer.getTotalScore());
        assertEquals(0, surveyMapper.selectById(survey.getId()).getAnswerCount());
        assertEquals(0, optionQuotaMapper.selectById(quota.getId()).getUsedCount());
        verifyNoInteractions(webhookLogService);
        verify(answerUpdateService, never()).sendOwnerMailAsync(any());

        // 调用，并断言异常：甄别淘汰同样占用 IP 次数，不能反复试填
        assertServiceException(() -> answerUpdateService.submit(
                buildSubmitBO(survey, "q_radio", choice("a")).setUserIp(submitBO.getUserIp())), SHARE_IP_LIMIT_EXCEEDED);
    }

    @Test
    public void testSubmit_minAnswerDuration() {
        // mock 数据：至少作答 30 秒
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect().setMinAnswerDuration(30)));
        // 准备参数
        SurveySubmitReqBO submitBO = buildSubmitBO(survey, "q_radio", choice("a")).setDuration(29);

        // 调用，并断言异常：时长不足；没有设置答题限时时，自动提交标识不生效
        assertServiceException(() -> answerUpdateService.submit(submitBO), SHARE_DURATION_TOO_SHORT, 30);
        assertServiceException(() -> answerUpdateService.submit(submitBO.setAutoSubmit(true)), SHARE_DURATION_TOO_SHORT, 30);
        // 断言：没有落库
        assertEquals(0L, answerMapper.selectCount());

        // 调用
        SurveySubmitRespVO respVO = answerUpdateService.submit(submitBO.setAutoSubmit(null).setDuration(30));
        // 断言
        assertEquals(SurveySubmitOutcomeEnum.SUBMITTED.getOutcome(), respVO.getOutcome());
        assertEquals(30, getAnswer(submitBO).getDuration());

        // 调用
        respVO = answerUpdateService.submit(buildSubmitBO(survey, "q_radio", choice("c")).setDuration(1));
        // 断言：甄别淘汰不受限制
        assertEquals(SurveySubmitOutcomeEnum.SCREENED_OUT.getOutcome(), respVO.getOutcome());
    }

    @Test
    public void testSubmit_durationForged() {
        // mock 数据：至少作答 30 秒，打开表单只有 10 秒
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect().setMinAnswerDuration(30)));
        SurveySubmitReqBO submitBO = buildSubmitBO(survey, "q_radio", choice("a")).setDuration(9999)
                .setDeviceId(IdUtil.fastSimpleUUID());
        mockOpenTime(submitBO, 10);

        // 调用，并断言异常：以服务端确认的已用时为准，不能上报过大的用时绕过
        assertServiceException(() -> answerUpdateService.submit(submitBO), SHARE_DURATION_TOO_SHORT, 30);
        // 断言：没有落库
        assertEquals(0L, answerMapper.selectCount());

        // mock 数据：打开表单已有 40 秒
        SurveySubmitReqBO otherSubmitBO = buildSubmitBO(survey, "q_radio", choice("a")).setDuration(9999)
                .setDeviceId(IdUtil.fastSimpleUUID());
        mockOpenTime(otherSubmitBO, 40);

        // 调用
        answerUpdateService.submit(otherSubmitBO);
        // 断言：保存修正后的用时
        Integer duration = getAnswer(otherSubmitBO).getDuration();
        assertTrue(duration >= 40 && duration < 100, duration::toString);
    }

    @Test
    public void testSubmit_auto() {
        // mock 数据：限时 1 分钟，至少作答 30 秒
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect().setAnswerTimeLimit(1).setMinAnswerDuration(30)));
        // 准备参数：必填的 q_radio 未填，预约与附件的格式不正确；时长不足
        Map<String, Object> answers = map("q_name", "芋艿", "q_booking", map("date", "2026", "slot", "上午"), "q_upload", "a.pdf");
        SurveySubmitReqBO submitBO = buildSubmitBO(survey).setAnswers(answers).setDuration(1)
                .setDeviceId(IdUtil.fastSimpleUUID());
        // mock 数据：已到限时，允许前端提前几秒
        mockOpenTime(submitBO, 56);

        // 调用，并断言异常：不是自动提交时，仍校验必填
        assertServiceException(() -> answerUpdateService.submit(submitBO), ANSWER_INVALID, "第 1 题「选择」不能为空");

        // 调用
        SurveySubmitRespVO respVO = answerUpdateService.submit(submitBO.setAutoSubmit(true));
        // 断言：只保存合法的答案，计入回收数量
        assertEquals(SurveySubmitOutcomeEnum.SUBMITTED.getOutcome(), respVO.getOutcome());
        SurveyAnswerDO answer = getAnswer(submitBO);
        assertEquals(SurveyAnswerStatusEnum.VALID.getStatus(), answer.getStatus());
        assertEquals(map("q_name", "芋艿"), answer.getAnswers());
        assertEquals(1, surveyMapper.selectById(survey.getId()).getAnswerCount());
        // 断言：不修改入参
        assertEquals(3, answers.size());
    }

    @Test
    public void testSubmit_autoForged() {
        // mock 数据：限时 1 分钟，至少作答 30 秒
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect().setAnswerTimeLimit(1).setMinAnswerDuration(30)));
        // 准备参数：打开 10 秒后提交空答卷
        SurveySubmitReqBO submitBO = buildSubmitBO(survey).setDuration(0).setAutoSubmit(true)
                .setDeviceId(IdUtil.fastSimpleUUID());
        mockOpenTime(submitBO, 10);

        // 调用，并断言异常：没有到限时，按正常提交校验必填与最短时长
        assertServiceException(() -> answerUpdateService.submit(submitBO), ANSWER_INVALID, "第 1 题「选择」不能为空");
        assertServiceException(() -> answerUpdateService.submit(submitBO.setAutoSubmit(true).setDuration(9999)
                .setAnswers(map("q_radio", choice("a")))), SHARE_DURATION_TOO_SHORT, 30);

        // 调用，并断言异常：没有打开表单的记录，同样按正常提交校验
        assertServiceException(() -> answerUpdateService.submit(buildSubmitBO(survey).setDuration(0).setAutoSubmit(true)
                .setDeviceId(IdUtil.fastSimpleUUID())), ANSWER_INVALID, "第 1 题「选择」不能为空");
        // 断言：没有落库
        assertEquals(0L, answerMapper.selectCount());
    }

    @Test
    public void testSubmit_answerTimeout() {
        // mock 数据：限时 1 分钟，打开已有 130 秒
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect().setAnswerTimeLimit(1)));
        SurveySubmitReqBO submitBO = buildSubmitBO(survey, "q_radio", choice("a")).setDeviceId(IdUtil.fastSimpleUUID());
        mockOpenTime(submitBO, 130);

        // 调用，并断言异常：手动提交已超时
        assertServiceException(() -> answerUpdateService.submit(submitBO), SHARE_ANSWER_TIMEOUT, 1);
        // 断言：没有落库
        assertEquals(0L, answerMapper.selectCount());

        // 调用：到时自动提交
        answerUpdateService.submit(submitBO.setAutoSubmit(true));
        // 断言
        assertNotNull(getAnswer(submitBO));

        // mock 数据：超过限时不久，仍在宽限时间内
        SurveySubmitReqBO otherSubmitBO = buildSubmitBO(survey, "q_radio", choice("a")).setDeviceId(IdUtil.fastSimpleUUID());
        mockOpenTime(otherSubmitBO, 80);

        // 调用
        answerUpdateService.submit(otherSubmitBO);
        // 断言
        assertNotNull(getAnswer(otherSubmitBO));
    }

    @Test
    public void testOpenAnswerForm() {
        // mock 数据：没有计时要求、设置了答题限时
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect()));
        SurveyDO limitSurvey = createSurvey(buildSurvey(new SurveyDO.Collect().setAnswerTimeLimit(30)));
        SurveySubmitReqBO submitBO = buildSubmitBO(limitSurvey, "q_radio", choice("a")).setDeviceId(IdUtil.fastSimpleUUID());

        // 调用，并断言：没有计时要求、无法识别填写人时不记录
        assertNull(answerUpdateService.openAnswerForm(buildSubmitBO(survey).setDeviceId(submitBO.getDeviceId())));
        assertNull(answerUpdateService.openAnswerForm(buildSubmitBO(limitSurvey)));

        // mock 数据：60 秒前打开过
        mockOpenTime(submitBO, 60);

        // 调用，并断言：重复打开不会重新计时
        assertTrue(answerUpdateService.openAnswerForm(submitBO) >= 60);
        assertTrue(answerUpdateService.openAnswerForm(submitBO) >= 60);

        // 调用：提交
        answerUpdateService.submit(submitBO);
        // 断言：再次填写时重新计时
        assertTrue(answerUpdateService.openAnswerForm(submitBO) < 60);
    }

    @Test
    public void testOpenAnswerForm_draft() {
        // mock 数据：开启暂存与答题限时，并已暂存，累计作答 90 秒
        SurveyDO survey = buildDraftSurvey(SurveyAccessModeEnum.PRIVATE);
        survey.getCollect().setAnswerTimeLimit(30);
        createSurvey(survey);
        SurveySubmitReqBO submitBO = buildSubmitBO(survey, "q_name", "张三").setUserId(USER_ID).setDuration(90);
        answerUpdateService.saveAnswerDraft(submitBO);

        // 调用，并断言：从已累计的用时继续计算
        Integer elapsedDuration = answerUpdateService.openAnswerForm(submitBO);
        assertTrue(elapsedDuration >= 90 && elapsedDuration < 150, elapsedDuration::toString);

        // 调用：暂存时上报过大的用时
        answerUpdateService.saveAnswerDraft(submitBO.setDuration(9999));
        // 断言：不能超过服务端确认的已用时
        Integer duration = answerDraftRedisDAO.get(survey.getId(), "u:" + USER_ID).getDuration();
        assertTrue(duration >= 90 && duration < 150, duration::toString);
    }

    @Test
    public void testSubmit_autoWithoutTimeLimit() {
        // mock 数据：没有设置答题限时
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect()));

        // 调用，并断言异常：不能绕过必填与格式校验
        assertServiceException(() -> answerUpdateService.submit(buildSubmitBO(survey, "q_name", "芋艿").setAutoSubmit(true)),
                ANSWER_INVALID, "第 1 题「选择」不能为空");
        assertAnswerInvalid(buildSubmitBO(survey, "q_radio", choice("a"), "q_upload", "a.pdf").setAutoSubmit(true));
        // 断言：没有落库
        assertEquals(0L, answerMapper.selectCount());
    }

    @Test
    public void testSubmit_switchScreenAuto() {
        // mock 数据：切屏 3 次后自动交卷，至少作答 30 秒；没有设置答题限时
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect().setSwitchScreenMonitorEnabled(true)
                .setMaxSwitchScreenCount(3).setMinAnswerDuration(30)));
        // 准备参数：必填的 q_radio 未填
        SurveySubmitReqBO submitBO = buildSubmitBO(survey, "q_name", "芋艿").setDuration(1);

        // 调用，并断言异常：未达到上限、没有上报次数，或不是自动提交时，仍按正常提交校验
        assertServiceException(() -> answerUpdateService.submit(submitBO.setAutoSubmit(true).setSwitchScreenCount(2)),
                ANSWER_INVALID, "第 1 题「选择」不能为空");
        assertServiceException(() -> answerUpdateService.submit(submitBO.setAutoSubmit(true).setSwitchScreenCount(null)),
                ANSWER_INVALID, "第 1 题「选择」不能为空");
        assertServiceException(() -> answerUpdateService.submit(submitBO.setAutoSubmit(false).setSwitchScreenCount(3)),
                ANSWER_INVALID, "第 1 题「选择」不能为空");
        // 断言：没有落库
        assertEquals(0L, answerMapper.selectCount());

        // 调用：达到上限
        answerUpdateService.submit(submitBO.setAutoSubmit(true).setSwitchScreenCount(3));
        // 断言
        SurveyAnswerDO answer = getAnswer(submitBO);
        assertEquals(map("q_name", "芋艿"), answer.getAnswers());
        assertEquals(3, answer.getSwitchScreenCount());
    }

    @Test
    public void testSubmit_switchScreenWithTimeLimit() {
        // mock 数据：限时 1 分钟，切屏 2 次后自动交卷；打开仅 10 秒
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect().setAnswerTimeLimit(1)
                .setSwitchScreenMonitorEnabled(true).setMaxSwitchScreenCount(2)));
        SurveySubmitReqBO submitBO = buildSubmitBO(survey, "q_name", "芋艿").setDeviceId(IdUtil.fastSimpleUUID());
        mockOpenTime(submitBO, 10);

        // 调用，并断言异常：既没有到限时，也没有达到切屏上限
        assertServiceException(() -> answerUpdateService.submit(submitBO.setAutoSubmit(true).setSwitchScreenCount(1)),
                ANSWER_INVALID, "第 1 题「选择」不能为空");

        // 调用：没有到限时，但已达到切屏上限
        answerUpdateService.submit(submitBO.setAutoSubmit(true).setSwitchScreenCount(2));
        // 断言
        assertEquals(2, getAnswer(submitBO).getSwitchScreenCount());
    }

    @Test
    public void testSubmit_switchScreenDisabled() {
        // mock 数据：关闭切屏监测但残留了上限、只记录不自动交卷
        SurveyDO disabledSurvey = createSurvey(buildSurvey(new SurveyDO.Collect().setSwitchScreenMonitorEnabled(false)
                .setMaxSwitchScreenCount(1)));
        SurveyDO recordSurvey = createSurvey(buildSurvey(new SurveyDO.Collect().setSwitchScreenMonitorEnabled(true)));

        // 调用，并断言异常：不能伪造切屏次数绕过必填校验
        for (SurveyDO survey : Arrays.asList(disabledSurvey, recordSurvey)) {
            assertServiceException(() -> answerUpdateService.submit(buildSubmitBO(survey, "q_name", "芋艿")
                    .setAutoSubmit(true).setSwitchScreenCount(9999)), ANSWER_INVALID, "第 1 题「选择」不能为空");
        }

        // 调用
        SurveySubmitReqBO disabledSubmitBO = buildSubmitBO(disabledSurvey, "q_radio", choice("a")).setSwitchScreenCount(5);
        SurveySubmitReqBO recordSubmitBO = buildSubmitBO(recordSurvey, "q_radio", choice("a")).setSwitchScreenCount(5);
        answerUpdateService.submit(disabledSubmitBO);
        answerUpdateService.submit(recordSubmitBO);
        // 断言：只有开启监测时才记录
        assertEquals(0, getAnswer(disabledSubmitBO).getSwitchScreenCount());
        assertEquals(5, getAnswer(recordSubmitBO).getSwitchScreenCount());
    }

    @Test
    public void testSubmit_auditStatus() {
        // mock 数据
        SurveyDO auditSurvey = createSurvey(buildSurvey(new SurveyDO.Collect().setAuditEnabled(true)));
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect()));
        mockWritable(auditSurvey);

        // 调用：有效、甄别淘汰、没有开启审核
        SurveySubmitReqBO submitBO = buildSubmitBO(auditSurvey, "q_radio", choice("a"));
        SurveySubmitReqBO screenedSubmitBO = buildSubmitBO(auditSurvey, "q_radio", choice("c"));
        SurveySubmitReqBO otherSubmitBO = buildSubmitBO(survey, "q_radio", choice("a"));
        answerUpdateService.submit(submitBO);
        answerUpdateService.submit(screenedSubmitBO);
        answerUpdateService.submit(otherSubmitBO);
        // 断言：待审核的仍是有效答卷，计入回收数量
        assertEquals(SurveyAnswerAuditStatusEnum.PENDING.getStatus(), getAnswer(submitBO).getAuditStatus());
        assertEquals(SurveyAnswerStatusEnum.VALID.getStatus(), getAnswer(submitBO).getStatus());
        assertEquals(1, surveyMapper.selectById(auditSurvey.getId()).getAnswerCount());
        assertEquals(SurveyAnswerAuditStatusEnum.NONE.getStatus(), getAnswer(screenedSubmitBO).getAuditStatus());
        assertEquals(SurveyAnswerAuditStatusEnum.NONE.getStatus(), getAnswer(otherSubmitBO).getAuditStatus());

        // 调用：后台补录
        Long id = answerUpdateService.createAnswer(buildCreateReqVO(auditSurvey, "q_radio", choice("b")), USER_ID);
        // 断言：无需审核
        assertEquals(SurveyAnswerAuditStatusEnum.NONE.getStatus(), answerMapper.selectById(id).getAuditStatus());
    }

    @Test
    public void testSubmit_checkInCode() {
        // mock 数据
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect().setCheckInEnabled(true)));
        mockWritable(survey);

        // 调用
        SurveySubmitReqBO submitBO = buildSubmitBO(survey, "q_radio", choice("a"));
        SurveySubmitRespVO respVO = answerUpdateService.submit(submitBO);
        // 断言：10 位，不含容易混淆的字符
        assertTrue(respVO.getCheckInCode().matches("CK[2-9A-HJKMNP-Z]{8}"), respVO.getCheckInCode());
        assertEquals(respVO.getCheckInCode(), getAnswer(submitBO).getCheckInCode());
        assertNull(getAnswer(submitBO).getCheckInTime());

        // 调用：甄别淘汰
        SurveySubmitReqBO screenedSubmitBO = buildSubmitBO(survey, "q_radio", choice("c"));
        respVO = answerUpdateService.submit(screenedSubmitBO);
        // 断言：不生成
        assertNull(respVO.getCheckInCode());
        assertNull(getAnswer(screenedSubmitBO).getCheckInCode());

        // 调用：后台补录
        Long id = answerUpdateService.createAnswer(buildCreateReqVO(survey, "q_radio", choice("b")), USER_ID);
        // 断言：同样生成
        assertNotNull(answerMapper.selectById(id).getCheckInCode());
    }

    @Test
    public void testSubmit_checkInCodeAudit() {
        // mock 数据：同时开启审核与签到核销
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect().setCheckInEnabled(true).setAuditEnabled(true)));
        SurveySubmitReqBO submitBO = buildSubmitBO(survey, "q_radio", choice("a"));

        // 调用
        SurveySubmitRespVO respVO = answerUpdateService.submit(submitBO);
        // 断言：审核通过之前不返回核销码
        assertNull(respVO.getCheckInCode());
        assertNotNull(getAnswer(submitBO).getCheckInCode());
        assertEquals(SurveyAnswerAuditStatusEnum.PENDING.getStatus(), getAnswer(submitBO).getAuditStatus());
    }

    @Test
    public void testSubmit_checkInCodeDisabled() {
        // mock 数据：没有开启、匿名问卷残留了开启的设置
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect()));
        SurveyDO anonymousSurvey = createSurvey(buildSurvey(new SurveyDO.Collect().setCheckInEnabled(true)).setAnonymous(true));

        // 调用，并断言：不生成
        for (SurveyDO item : Arrays.asList(survey, anonymousSurvey)) {
            SurveySubmitReqBO submitBO = buildSubmitBO(item, "q_radio", choice("a"));
            assertNull(answerUpdateService.submit(submitBO).getCheckInCode());
            assertNull(getAnswer(submitBO).getCheckInCode());
        }
    }

    @Test
    public void testSubmit_checkInCodeRepeat() {
        // mock 数据：已有答卷使用了 CK22222222，且在回收站中
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect().setCheckInEnabled(true)));
        SurveyAnswerDO recycled = insertAnswer(buildAnswer(survey.getId()).setCheckInCode("CK22222222"));
        answerMapper.deleteById(recycled.getId());

        try (MockedStatic<StrUtils> strUtils = mockStatic(StrUtils.class, CALLS_REAL_METHODS)) {
            // mock 方法：第 1 次重复
            strUtils.when(() -> StrUtils.randomReadableString(8)).thenReturn("22222222", "33333333");

            // 调用，并断言：重新生成
            assertEquals("CK33333333", answerUpdateService.submit(buildSubmitBO(survey, "q_radio", choice("a"))).getCheckInCode());

            // mock 方法：始终重复
            strUtils.when(() -> StrUtils.randomReadableString(8)).thenReturn("22222222");

            // 调用，并断言异常：始终重复
            assertServiceException(() -> answerUpdateService.submit(buildSubmitBO(survey, "q_radio", choice("b"))),
                    ANSWER_CHECK_IN_CODE_GENERATE_FAIL);
            // 断言：本次最多生成 5 次，加上前面的 2 次
            strUtils.verify(() -> StrUtils.randomReadableString(8), times(7));
        }
        // 断言：失败的提交整体回滚
        assertEquals(1, surveyMapper.selectById(survey.getId()).getAnswerCount());
    }

    @Test
    public void testSubmit_autoQuota() {
        // mock 数据：甲只有 1 个名额
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect().setAnswerTimeLimit(1)));
        SurveyOptionQuotaDO quota = createQuota(survey, "a", 1);

        // mock 数据：已到限时
        SurveySubmitReqBO submitBO = buildSubmitBO(survey, "q_radio", choice("a")).setAutoSubmit(true)
                .setDeviceId(IdUtil.fastSimpleUUID());
        mockOpenTime(submitBO, 60);

        // 调用
        answerUpdateService.submit(submitBO);
        // 断言：正常计分并占用名额
        assertEquals(0, BigDecimal.TEN.compareTo(getAnswer(submitBO).getTotalScore()));
        assertEquals(1, optionQuotaMapper.selectById(quota.getId()).getUsedCount());

        // 调用，并断言异常：名额已满时同样拒绝
        assertServiceException(() -> answerUpdateService.submit(
                buildSubmitBO(survey, "q_radio", choice("a")).setAutoSubmit(true)), QUOTA_FULL, "1", "甲");
    }

    @Test
    public void testSubmit_organization() {
        // mock 数据：成员可多选，部门单选
        SurveyDO survey = createOrganizationSurvey(new SurveyDO.Collect());
        SurveySubmitReqBO submitBO = buildSubmitBO(survey, "q_radio", choice("b"),
                "q_user", map("ids", Arrays.asList(2, "1", 2), "names", Arrays.asList("伪造", "伪造", "伪造")),
                "q_dept", map("ids", Collections.singletonList(100))).setUserId(USER_ID);

        // 调用
        answerUpdateService.submit(submitBO);
        // 断言：编号去重，名称以真实数据为准，不信任前端传入的名称
        Map<String, Object> answers = getAnswer(submitBO).getAnswers();
        assertEquals(map("ids", Arrays.asList(2, 1), "names", Arrays.asList("李四", "张三")), answers.get("q_user"));
        assertEquals(map("ids", Collections.singletonList(100), "names", Collections.singletonList("研发部门")),
                answers.get("q_dept"));
    }

    @Test
    public void testSubmit_organizationInvalid() {
        // mock 数据：编号 3 的用户、200 的部门已停用，其它编号不存在
        SurveyDO survey = createOrganizationSurvey(new SurveyDO.Collect());

        // 调用，并断言异常：混入有效成员时同样拒绝
        for (Integer userId : Arrays.asList(3, 999)) {
            assertServiceException(() -> answerUpdateService.submit(buildSubmitBO(survey, "q_radio", choice("b"),
                    "q_user", map("ids", Arrays.asList(1, userId), "names", Arrays.asList("张三", "王五")))
                    .setUserId(USER_ID)), ANSWER_ORGANIZATION_INVALID, 6, "成员");
        }
        for (Integer deptId : Arrays.asList(200, 999)) {
            assertServiceException(() -> answerUpdateService.submit(buildSubmitBO(survey, "q_radio", choice("b"),
                    "q_dept", map("ids", Collections.singletonList(deptId), "names", Collections.singletonList("研发部门")))
                    .setUserId(USER_ID)), ANSWER_ORGANIZATION_INVALID, 7, "部门");
        }
        // 断言
        assertEquals(0L, answerMapper.selectCount());
    }

    @Test
    public void testSubmit_organizationAuto() {
        // mock 数据：限时 1 分钟
        SurveyDO survey = createOrganizationSurvey(new SurveyDO.Collect().setAnswerTimeLimit(1));
        SurveySubmitReqBO submitBO = buildSubmitBO(survey, "q_name", "芋艿",
                "q_user", map("ids", Arrays.asList(1, 3)), "q_dept", map("ids", Collections.singletonList(100)))
                .setUserId(USER_ID).setAutoSubmit(true);
        mockOpenTime(submitBO, 60);

        // 调用
        answerUpdateService.submit(submitBO);
        // 断言：剔除包含已停用成员的答案，其它答案正常保存
        assertEquals(map("q_name", "芋艿", "q_dept", map("ids", Collections.singletonList(100),
                "names", Collections.singletonList("研发部门"))), getAnswer(submitBO).getAnswers());
    }

    @Test
    public void testSubmit_organizationPublic() {
        // mock 数据：发布后改为公开填写
        SurveyDO survey = createOrganizationSurvey(new SurveyDO.Collect())
                .setAccessMode(SurveyAccessModeEnum.PUBLIC.getMode());

        // 调用，并断言异常：没有回答这些题目时同样拒绝，也不查询用户与部门
        assertServiceException(() -> answerUpdateService.submit(buildSubmitBO(survey, "q_radio", choice("b"))),
                SHARE_QUESTION_NOT_SUPPORTED);
        verifyNoInteractions(adminUserApi, deptApi);
    }

    @Test
    public void testSubmit_smsCode() {
        // mock 数据：2 道需要验证的手机号，1 道不需要验证
        SurveyDO survey = createSmsSurvey(new SurveyDO.Collect());
        SurveySubmitReqBO submitBO = buildSubmitBO(survey, "q_radio", choice("b"), "q_mobile", " 138-0013-8000 ",
                "q_mobile2", "13800138000", "q_mobile3", "13900139000")
                .setSmsCodes(newSmsCodes("q_mobile", " 1024 ", "q_mobile2", "1024"));

        // 调用
        answerUpdateService.submit(submitBO);
        // 断言：按标准化后的手机号核销，同一手机号只核销一次
        verify(smsCodeApi).useSmsCode(eq(new SmsCodeUseReqDTO().setMobile("13800138000").setCode("1024")
                .setScene(SmsSceneEnum.ADMIN_SURVEY_MOBILE_VERIFY.getScene()).setUsedIp(submitBO.getUserIp())));
        verifyNoMoreInteractions(smsCodeApi);
        assertEquals("13800138000", getAnswer(submitBO).getAnswers().get("q_mobile"));
    }

    @Test
    public void testSubmit_smsCodeInvalid() {
        // mock 数据
        SurveyDO survey = createSmsSurvey(new SurveyDO.Collect());

        // 调用，并断言异常：没有填写验证码
        for (Map<String, String> smsCodes : Arrays.asList(null, newSmsCodes("q_mobile", " "), newSmsCodes("q_mobile2", "1024"))) {
            assertServiceException(() -> answerUpdateService.submit(buildSubmitBO(survey, "q_radio", choice("b"),
                    "q_mobile", "13800138000").setSmsCodes(smsCodes)), ANSWER_SMS_CODE_REQUIRED, 6);
        }
        verifyNoInteractions(smsCodeApi);

        // mock 方法：验证码不正确
        doThrow(exception(SMS_CODE_NOT_FOUND)).when(smsCodeApi).useSmsCode(any());

        // 调用，并断言异常
        assertServiceException(() -> answerUpdateService.submit(buildSubmitBO(survey, "q_radio", choice("b"),
                "q_mobile", "13800138000").setSmsCodes(newSmsCodes("q_mobile", "0000"))), SMS_CODE_NOT_FOUND);
        // 断言：回滚，没有写入答卷，也没有计入回收数量
        assertEquals(0L, answerMapper.selectCount());
        assertEquals(0, surveyMapper.selectById(survey.getId()).getAnswerCount());
    }

    @Test
    public void testSubmit_smsCodeUnanswered() {
        // mock 数据
        SurveyDO survey = createSmsSurvey(new SurveyDO.Collect());

        // 调用：没有填写手机号
        answerUpdateService.submit(buildSubmitBO(survey, "q_radio", choice("b")));
        // 断言
        verifyNoInteractions(smsCodeApi);
        assertEquals(1L, answerMapper.selectCount());
    }

    @Test
    public void testSubmit_smsCodeAfterNotRepeat() {
        // mock 数据：手机号不可重复，且已有相同手机号的答卷
        SurveyDO survey = createSmsSurvey(new SurveyDO.Collect());
        insertAnswer(buildAnswer(survey.getId(), "q_radio", choice("b"), "q_mobile", "13800138000"));

        // 调用，并断言异常：先校验重复，不浪费验证码
        assertServiceException(() -> answerUpdateService.submit(buildSubmitBO(survey, "q_radio", choice("b"),
                "q_mobile", "13800138000").setSmsCodes(newSmsCodes("q_mobile", "1024"))),
                ANSWER_DUPLICATE_VALUE, 6, "手机号");
        verifyNoInteractions(smsCodeApi);
    }

    @Test
    public void testSubmit_smsCodeAuto() {
        // mock 数据：限时 1 分钟
        SurveyDO survey = createSmsSurvey(new SurveyDO.Collect().setAnswerTimeLimit(1));
        // mock 方法：只有 1024 是正确的验证码
        doThrow(exception(SMS_CODE_NOT_FOUND)).when(smsCodeApi)
                .validateSmsCode(argThat(reqDTO -> !"1024".equals(reqDTO.getCode())));
        SurveySubmitReqBO submitBO = buildSubmitBO(survey, "q_mobile", "13800138000", "q_mobile2", "13900139000")
                .setSmsCodes(newSmsCodes("q_mobile", "0000", "q_mobile2", "1024")).setAutoSubmit(true)
                .setDeviceId(IdUtil.fastSimpleUUID());
        mockOpenTime(submitBO, 60);

        // 调用
        answerUpdateService.submit(submitBO);
        // 断言：剔除没有通过验证的手机号，只核销正确的验证码
        assertEquals(map("q_mobile2", "13900139000"), getAnswer(submitBO).getAnswers());
        verify(smsCodeApi).useSmsCode(argThat(reqDTO -> "13900139000".equals(reqDTO.getMobile())));
    }

    @Test
    public void testSendSmsCode_success() {
        // mock 数据
        SurveyDO survey = createSmsSurvey(new SurveyDO.Collect());

        // 调用
        answerUpdateService.sendSmsCode(survey, "q_mobile", " 138-0013-8000 ", "127.0.0.1");
        // 断言
        verify(smsCodeApi).sendSmsCode(eq(new SmsCodeSendReqDTO().setMobile("13800138000")
                .setScene(SmsSceneEnum.ADMIN_SURVEY_MOBILE_VERIFY.getScene()).setCreateIp("127.0.0.1")));
    }

    @Test
    public void testSendSmsCode_invalid() {
        // mock 数据
        SurveyDO survey = createSmsSurvey(new SurveyDO.Collect());

        // 调用，并断言异常：题目不存在、不是手机号题、没有开启短信验证码
        for (String questionKey : Arrays.asList("q_none", "q_name", "q_mobile3")) {
            assertServiceException(() -> answerUpdateService.sendSmsCode(survey, questionKey, "13800138000", "127.0.0.1"),
                    ANSWER_SMS_QUESTION_INVALID);
        }

        // 调用，并断言异常：手机号格式不正确
        for (String mobile : Arrays.asList("1380013800", "23800138000", "abc", " ")) {
            assertServiceException(() -> answerUpdateService.sendSmsCode(survey, "q_mobile", mobile, "127.0.0.1"),
                    ANSWER_INVALID, "手机号格式不正确");
        }
        verifyNoInteractions(smsCodeApi);
    }

    @Test
    public void testSubmit_randomNumber() {
        // mock 数据：1 道在结果页展示，1 道不展示，1 道被隐藏
        SurveyDO survey = createRandomNumberSurvey();
        Map<String, Object> answers = map("q_radio", choice("b"), "q_name", "芋艿", "q_code", "BM-FAKE", "q_code2", "1");
        SurveySubmitReqBO submitBO = buildSubmitBO(survey).setAnswers(answers);

        // 调用
        SurveySubmitRespVO respVO = answerUpdateService.submit(submitBO);
        // 断言：忽略前端传入的编号，隐藏的题目不生成
        Map<String, Object> dbAnswers = getAnswer(submitBO).getAnswers();
        String code = (String) dbAnswers.get("q_code");
        assertTrue(code.matches("BM-\\d{8}-\\d{6}"), code);
        assertTrue(((String) dbAnswers.get("q_code2")).matches("[0-9A-Z]{8}"));
        assertFalse(dbAnswers.containsKey("q_code3"));
        // 断言：公式题仍按表达式计算，不会被当作编号
        assertEquals(0, new BigDecimal(3).compareTo(new BigDecimal(dbAnswers.get("q_formula").toString())));
        // 断言：只返回需要展示的编号，标题为纯文本
        assertEquals(Collections.singletonList(new SurveySubmitRespVO.GeneratedCode().setQuestionKey("q_code")
                .setTitle("芋艿的编号").setCode(code)), respVO.getGeneratedCodes());
        // 断言：不修改入参
        assertEquals("BM-FAKE", answers.get("q_code"));
    }

    @Test
    public void testSubmit_randomNumberScreened() {
        // mock 数据
        SurveyDO survey = createRandomNumberSurvey();
        SurveySubmitReqBO submitBO = buildSubmitBO(survey, "q_radio", choice("c"), "q_code", "BM-FAKE");

        // 调用
        SurveySubmitRespVO respVO = answerUpdateService.submit(submitBO);
        // 断言：甄别淘汰不生成编号，也不保存前端传入的编号
        assertEquals(SurveySubmitOutcomeEnum.SCREENED_OUT.getOutcome(), respVO.getOutcome());
        assertNull(respVO.getGeneratedCodes());
        assertEquals(map("q_radio", choice("c")), getAnswer(submitBO).getAnswers());
    }

    @Test
    public void testSubmit_randomNumberRepeated() {
        // mock 数据：BM-1 已被有效答卷占用，BM-2 所在的答卷已作废
        SurveyDO survey = createRandomNumberSurvey();
        insertAnswer(buildAnswer(survey.getId(), "q_radio", choice("b"), "q_code", "BM-1"));
        insertAnswer(buildAnswer(survey.getId(), "q_radio", choice("b"), "q_code", "BM-2")
                .setStatus(SurveyAnswerStatusEnum.INVALID.getStatus()));
        SurveySubmitReqBO submitBO = buildSubmitBO(survey, "q_radio", choice("b"));

        try (MockedStatic<SurveyRandomNumberUtils> utils = mockStatic(SurveyRandomNumberUtils.class, CALLS_REAL_METHODS)) {
            // mock 方法：前 2 次重复
            utils.when(() -> SurveyRandomNumberUtils.generate(any(), any())).thenReturn("BM-1", "BM-1", "BM-2");

            // 调用
            answerUpdateService.submit(submitBO);
            // 断言：重新生成，直到不重复
            assertEquals("BM-2", getAnswer(submitBO).getAnswers().get("q_code"));

            // mock 方法：一直重复
            utils.clearInvocations();
            utils.when(() -> SurveyRandomNumberUtils.generate(any(), any())).thenReturn("BM-1");

            // 调用，并断言异常：达到次数上限后提交失败
            utils.clearInvocations();
            assertServiceException(() -> answerUpdateService.submit(buildSubmitBO(survey, "q_radio", choice("b"))),
                    ANSWER_RANDOM_NUMBER_GENERATE_FAIL);
            utils.verify(() -> SurveyRandomNumberUtils.generate(any(), any()), times(5));
            assertEquals(3L, answerMapper.selectCount());
        }
    }

    @Test
    public void testSubmit_ownerMail() {
        // mock 数据：开启了提醒负责人
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect().setOwnerMailEnabled(true)));
        // mock 方法：提醒失败
        doThrow(new IllegalStateException("线程池已满")).when(answerUpdateService).sendOwnerMailAsync(survey.getId());

        // 调用
        SurveySubmitRespVO respVO = answerUpdateService.submit(buildSubmitBO(survey, "q_radio", choice("a")));
        // 断言：不影响提交结果
        assertEquals(SurveySubmitOutcomeEnum.SUBMITTED.getOutcome(), respVO.getOutcome());
        assertEquals(1L, answerMapper.selectCount());
        verify(answerUpdateService).sendOwnerMailAsync(survey.getId());

        // mock 数据：没有开启
        SurveyDO otherSurvey = createSurvey(buildSurvey(new SurveyDO.Collect()));

        // 调用
        answerUpdateService.submit(buildSubmitBO(otherSurvey, "q_radio", choice("a")));
        // 断言
        verify(answerUpdateService, never()).sendOwnerMailAsync(otherSurvey.getId());
    }

    @Test
    public void testSubmit_resultMessage() {
        // mock 数据：富文本感谢语与配图
        String resultMessage = "<p><strong>感谢</strong>参与</p>";
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect()
                .setResultMessage(resultMessage).setResultImageUrl("https://www.iocoder.cn/thanks.png")));

        // 调用
        SurveySubmitRespVO respVO = answerUpdateService.submit(buildSubmitBO(survey, "q_radio", choice("a")));
        // 断言：保留富文本标签
        assertEquals(resultMessage, respVO.getMessage());
        assertEquals("https://www.iocoder.cn/thanks.png", respVO.getResultImageUrl());

        // 调用：甄别淘汰
        respVO = answerUpdateService.submit(buildSubmitBO(survey, "q_radio", choice("c")));
        // 断言：不展示提交成功的配图
        assertEquals(SurveySubmitOutcomeEnum.SCREENED_OUT.getOutcome(), respVO.getOutcome());
        assertNull(respVO.getResultImageUrl());
    }

    @Test
    public void testSubmit_redirectWithAnswerId() {
        // mock 数据
        SurveyDO.Collect collect = new SurveyDO.Collect().setResultType(SurveyResultTypeEnum.REDIRECT.getType())
                .setRedirectUrl("https://www.iocoder.cn/done?a=1#top");
        SurveyDO survey = createSurvey(buildSurvey(collect));

        // 调用，并断言：没有开启时，地址保持不变
        assertEquals("https://www.iocoder.cn/done?a=1#top",
                answerUpdateService.submit(buildSubmitBO(survey, "q_radio", choice("a"))).getRedirectUrl());

        // mock 数据：已开启
        collect.setRedirectWithAnswerId(true);
        SurveyDO enabledSurvey = createSurvey(buildSurvey(collect));
        // 准备参数
        SurveySubmitReqBO submitBO = buildSubmitBO(enabledSurvey, "q_radio", choice("a"));

        // 调用
        SurveySubmitRespVO respVO = answerUpdateService.submit(submitBO);
        // 断言：携带答卷编号
        assertEquals(SurveyResultTypeEnum.REDIRECT.getType(), respVO.getResultType());
        assertEquals("https://www.iocoder.cn/done?a=1&dataId=" + getAnswer(submitBO).getId() + "#top",
                respVO.getRedirectUrl());
    }

    @Test
    public void testSubmit_redirectWithAnswerIdAnonymous() {
        // mock 数据：开启后，问卷改为匿名
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect()
                .setResultType(SurveyResultTypeEnum.REDIRECT.getType()).setRedirectUrl("https://www.iocoder.cn/done")
                .setRedirectWithAnswerId(true)).setAnonymous(true));

        // 调用
        SurveySubmitRespVO respVO = answerUpdateService.submit(buildSubmitBO(survey, "q_radio", choice("a")));
        // 断言：不携带答卷编号
        assertEquals("https://www.iocoder.cn/done", respVO.getRedirectUrl());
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
        SurveySubmitRespVO respVO = answerUpdateService.submit(buildSubmitBO(survey, "q_radio", choice("a")));
        // 断言：只展示可投票的题目
        assertEquals(SurveyResultTypeEnum.VOTE.getType(), respVO.getResultType());
        assertEquals(votes, respVO.getVotes());

        // 调用：匿名问卷
        SurveySubmitRespVO anonymousRespVO = answerUpdateService.submit(
                buildSubmitBO(anonymousSurvey, "q_radio", choice("a")));
        // 断言：不公开投票结果，退回感谢语
        assertEquals(SurveyResultTypeEnum.THANKS.getType(), anonymousRespVO.getResultType());
        assertNull(anonymousRespVO.getVotes());
    }

    @Test
    public void testSubmit_captcha() {
        // mock 数据：开启了人机验证
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect().setCaptchaEnabled(true)));
        // 准备参数
        Runnable captchaValidator = mock(Runnable.class);
        SurveySubmitReqBO submitBO = buildSubmitBO(survey, "q_radio", choice("a")).setCaptchaValidator(captchaValidator);

        // 调用
        answerUpdateService.submit(submitBO);
        // 断言
        verify(captchaValidator).run();

        // 调用：断网后重试
        answerUpdateService.submit(submitBO);
        // 断言：重复提交不再校验，避免误报验证码失效
        verify(captchaValidator).run();
    }

    @Test
    public void testSubmit_captchaAfterCount() {
        // mock 数据：同一 IP 提交 1 次后才需要滑块验证
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect().setCaptchaEnabled(true).setCaptchaAfterCount(1)));
        // 准备参数
        String ip = randomIp();
        Runnable captchaValidator = mock(Runnable.class);

        // 调用
        answerUpdateService.submit(buildSubmitBO(survey, "q_radio", choice("a")).setUserIp(ip).setCaptchaValidator(captchaValidator));
        // 断言：没有达到触发次数
        verify(captchaValidator, never()).run();

        // 调用
        answerUpdateService.submit(buildSubmitBO(survey, "q_radio", choice("a")).setUserIp(ip).setCaptchaValidator(captchaValidator));
        // 断言：达到触发次数
        verify(captchaValidator).run();
    }

    @Test
    public void testSubmit_captchaFail() {
        // mock 数据：开启了人机验证
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect().setCaptchaEnabled(true)));
        // 准备参数
        SurveySubmitReqBO submitBO = buildSubmitBO(survey, "q_radio", choice("a"));

        // 调用，并断言异常：未传入校验逻辑时拒绝提交
        assertServiceException(() -> answerUpdateService.submit(submitBO), SHARE_CAPTCHA_ERROR);

        // 调用，并断言异常：验证不通过
        submitBO.setCaptchaValidator(() -> {
            throw exception(SHARE_CAPTCHA_ERROR);
        });
        assertServiceException(() -> answerUpdateService.submit(submitBO), SHARE_CAPTCHA_ERROR);
        // 断言：没有写入答卷
        assertEquals(0, answerMapper.selectCount(SurveyAnswerDO::getSurveyId, survey.getId()));
    }

    @Test
    public void testSubmit_captchaAfterValidate() {
        // mock 数据：开启了人机验证，已截止
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect().setCaptchaEnabled(true))
                .setEndTime(LocalDateTime.now().minusMinutes(1)));
        // 准备参数
        Runnable captchaValidator = mock(Runnable.class);
        SurveySubmitReqBO submitBO = buildSubmitBO(survey, "q_radio", choice("a")).setCaptchaValidator(captchaValidator);

        // 调用，并断言异常
        assertServiceException(() -> answerUpdateService.submit(submitBO), SHARE_NOT_OPEN, "问卷已结束收集");
        // 断言：没有核销凭证
        verifyNoInteractions(captchaValidator);
    }

    @Test
    public void testSubmit_notOpen() {
        // mock 数据
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect().setClosedMessage("<p>已截止</p>"))
                .setEndTime(LocalDateTime.now().minusMinutes(1)));

        // 调用，并断言异常
        assertServiceException(() -> answerUpdateService.submit(buildSubmitBO(survey, "q_radio", choice("a"))),
                SHARE_NOT_OPEN, "已截止");
    }

    @Test
    public void testSubmit_pausedAfterRead() {
        // mock 数据：读取后、写入前被暂停
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect()));
        surveyMapper.updateById(new SurveyDO().setId(survey.getId())
                .setStatus(SurveyStatusEnum.PAUSED.getStatus()));

        // 调用，并断言异常
        assertServiceException(() -> answerUpdateService.submit(buildSubmitBO(survey, "q_radio", choice("a"))),
                SHARE_NOT_OPEN, "问卷已停止收集");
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
        assertServiceException(() -> answerUpdateService.submit(submitBO), SHARE_NOT_OPEN, "问卷已停止收集");
        // 断言：没有写入
        assertNull(getAnswer(submitBO));
        assertEquals(0, optionQuotaMapper.selectById(quota.getId()).getUsedCount());
        assertEquals(0, surveyMapper.selectById(survey.getId()).getAnswerCount());

        // mock 数据：恢复收集
        surveyMapper.updateById(new SurveyDO().setId(survey.getId())
                .setStatus(SurveyStatusEnum.COLLECTING.getStatus()));

        // 调用，并断言：IP 次数已退回，可以重新提交
        assertEquals(SurveySubmitOutcomeEnum.SUBMITTED.getOutcome(), answerUpdateService.submit(submitBO).getOutcome());
    }

    @Test
    public void testSubmit_versionOutdated() {
        // mock 数据：重新发布时改为匿名
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect()));
        when(versionService.getVersion(any(), any())).thenReturn(buildVersion(survey).setAnonymous(true));

        // 调用，并断言异常
        assertServiceException(() -> answerUpdateService.submit(buildSubmitBO(survey, "q_radio", choice("a"))),
                SHARE_VERSION_OUTDATED);

        // mock 方法：版本不存在
        when(versionService.getVersion(any(), any())).thenReturn(null);

        // 调用，并断言异常
        assertServiceException(() -> answerUpdateService.submit(buildSubmitBO(survey, "q_radio", choice("a"))),
                SHARE_VERSION_OUTDATED);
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

    @Test
    public void testSendOwnerMailAsync_success() {
        // mock 数据
        mockAdminUi();
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect()).setAnswerCount(6));

        // 调用
        answerUpdateService.sendOwnerMailAsync(survey.getId());
        // 断言
        ArgumentCaptor<MailSendSingleToUserReqDTO> captor = ArgumentCaptor.forClass(MailSendSingleToUserReqDTO.class);
        verify(mailSendApi).sendSingleMailToAdmin(captor.capture());
        MailSendSingleToUserReqDTO reqDTO = captor.getValue();
        assertEquals(OWNER_ID, reqDTO.getUserId());
        assertEquals("survey_owner_new_response", reqDTO.getTemplateCode());
        assertEquals("满意度调查", reqDTO.getTemplateParams().get("title"));
        assertEquals(6, reqDTO.getTemplateParams().get("total"));
        assertEquals("https://www.iocoder.cn/survey/survey/detail?id=" + survey.getId() + "&tab=data",
                reqDTO.getTemplateParams().get("url"));
    }

    @Test
    public void testSendOwnerMailAsync_surveyDeleted() {
        // 调用
        answerUpdateService.sendOwnerMailAsync(-1L);
        // 断言：不发送
        verifyNoInteractions(mailSendApi);
    }

    @Test
    public void testSendOwnerMailAsync_failure() {
        // mock 数据
        mockAdminUi();
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect()).setAnswerCount(6));
        // mock 方法
        when(mailSendApi.sendSingleMailToAdmin(any())).thenThrow(new IllegalStateException("提交失败"));

        // 调用，并断言：只记录日志，不抛出异常
        assertDoesNotThrow(() -> answerUpdateService.sendOwnerMailAsync(survey.getId()));
    }

    @Test
    public void testSendOwnerMailAsync_notifyEmails() {
        // mock 数据：额外邮箱中包含负责人
        mockAdminUi();
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect().setNotifyEmails(
                Arrays.asList("a@iocoder.cn", "owner@iocoder.cn", "b@iocoder.cn"))).setAnswerCount(6));
        // mock 方法：负责人与第一个额外邮箱发送失败
        when(adminUserApi.getUser(eq(OWNER_ID))).thenReturn(new AdminUserRespDTO().setId(OWNER_ID).setEmail("Owner@iocoder.cn"));
        when(mailSendApi.sendSingleMailToAdmin(any())).thenThrow(new IllegalStateException("提交失败"))
                .thenThrow(new IllegalStateException("提交失败")).thenReturn(1L);

        // 调用
        answerUpdateService.sendOwnerMailAsync(survey.getId());
        // 断言：负责人只发送 1 次；单封失败不影响后续邮箱
        ArgumentCaptor<MailSendSingleToUserReqDTO> captor = ArgumentCaptor.forClass(MailSendSingleToUserReqDTO.class);
        verify(mailSendApi, times(3)).sendSingleMailToAdmin(captor.capture());
        List<MailSendSingleToUserReqDTO> reqDTOs = captor.getAllValues();
        assertEquals(OWNER_ID, reqDTOs.get(0).getUserId());
        assertNull(reqDTOs.get(0).getToMails());
        assertNull(reqDTOs.get(1).getUserId());
        assertEquals(Collections.singletonList("a@iocoder.cn"), reqDTOs.get(1).getToMails());
        assertEquals(Collections.singletonList("b@iocoder.cn"), reqDTOs.get(2).getToMails());
        // 断言：使用同一模板与参数
        assertEquals("survey_owner_new_response", reqDTOs.get(2).getTemplateCode());
        assertEquals(reqDTOs.get(0).getTemplateParams(), reqDTOs.get(2).getTemplateParams());
    }

    @Test
    public void testDrawQuestionList() {
        // mock 数据
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect()));
        SurveySubmitReqBO openBO = new SurveySubmitReqBO().setSurvey(survey).setDeviceId("d1");

        // 调用，并断言：没有开启
        assertNull(answerUpdateService.drawQuestionList(openBO));

        // mock 方法：姓名、备注与补充说明中抽取 1 题
        mockDrawSchema();

        // 调用，并断言：再次打开时不换题
        List<String> keys = answerUpdateService.drawQuestionList(openBO);
        assertTrue(SurveyRandomDrawUtils.isValid(buildDrawSchema(), keys), keys.toString());
        for (int i = 0; i < 10; i++) {
            assertEquals(keys, answerUpdateService.drawQuestionList(openBO));
        }
        assertEquals(keys, drawPoolRedisDAO.get(survey.getId(), "d:d1").getDrawnQuestionKeys());

        // mock 数据：抽题后重新发布，版本不一致
        drawPoolRedisDAO.save(survey.getId(), "d:d1", new SurveyDrawPoolRedisDAO.DrawData().setVersion(0)
                .setDrawnQuestionKeys(Arrays.asList("q_radio", "q_name")));

        // 调用，并断言：重新抽题并覆盖
        answerUpdateService.drawQuestionList(openBO);
        assertEquals(SurveySubmitTestData.VERSION, drawPoolRedisDAO.get(survey.getId(), "d:d1").getVersion());

        // 调用，并断言：无法识别填写人时仍然返回
        assertEquals(2, answerUpdateService.drawQuestionList(new SurveySubmitReqBO().setSurvey(survey)).size());
    }

    @Test
    public void testDrawQuestionList_draft() {
        // mock 数据：抽题结果已过期，但云端草稿仍保留
        SurveyDO survey = createSurvey(buildDraftSurvey(SurveyAccessModeEnum.PRIVATE));
        mockDrawSchema();
        answerUpdateService.saveAnswerDraft(buildSubmitBO(survey, "q_secret", "备注").setUserId(USER_ID)
                .setDrawnQuestionKeys(Arrays.asList("q_radio", "q_secret")));

        // 调用，并断言：继续使用草稿中的结果，并重新保存
        assertEquals(Arrays.asList("q_radio", "q_secret"), answerUpdateService.drawQuestionList(
                new SurveySubmitReqBO().setSurvey(survey).setUserId(USER_ID)));
        assertEquals(Arrays.asList("q_radio", "q_secret"),
                drawPoolRedisDAO.get(survey.getId(), "u:" + USER_ID).getDrawnQuestionKeys());
    }

    @Test
    public void testSubmit_randomDraw() {
        // mock 数据：抽中姓名；备注、姓名都是必填
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect()));
        mockDrawSchema();
        mockDrawPool(survey, "d1", "q_radio", "q_name");

        // 调用，并断言异常：抽中的题目仍然校验必填
        SurveySubmitReqBO submitBO = buildSubmitBO(survey, "q_radio", choice("a"), "q_secret", "没有抽中").setDeviceId("d1");
        assertServiceException(() -> answerUpdateService.submit(submitBO), ANSWER_INVALID, "第 2 题「姓名」不能为空");

        // 调用：没有抽中的题目不校验必填，也不保存
        submitBO.getAnswers().put("q_name", "芋艿");
        answerUpdateService.submit(submitBO);
        // 断言
        SurveyAnswerDO answer = getAnswer(submitBO);
        assertEquals(map("q_radio", choice("a"), "q_name", "芋艿"), answer.getAnswers());
        assertEquals(0, BigDecimal.TEN.compareTo(answer.getTotalScore()));
        assertEquals(Arrays.asList("q_radio", "q_name"), answer.getDrawnQuestionKeys());
        // 断言：抽题结果已清除
        assertNull(drawPoolRedisDAO.get(survey.getId(), "d:d1"));
    }

    @Test
    public void testSubmit_randomDrawKeys() {
        // mock 数据
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect()));
        mockDrawSchema();
        Object[] answers = {"q_radio", choice("a"), "q_name", "芋艿"};

        // 调用，并断言异常：没有保存结果时，前端传回的结果必须合法
        for (List<String> keys : Arrays.asList(null, Collections.<String>emptyList(), Collections.singletonList("q_radio"),
                Arrays.asList("q_name", "q_secret"), Arrays.asList("q_radio", "q_name", "q_secret"))) {
            assertServiceException(() -> answerUpdateService.submit(buildSubmitBO(survey, answers)
                    .setDrawnQuestionKeys(keys)), ANSWER_RANDOM_DRAW_INVALID);
        }

        // 调用，并断言：合法时可以提交
        SurveySubmitReqBO submitBO = buildSubmitBO(survey, answers).setDrawnQuestionKeys(Arrays.asList("q_name", "q_radio"));
        answerUpdateService.submit(submitBO);
        assertNotNull(getAnswer(submitBO));

        // mock 数据：服务端保存的是另一道题
        mockDrawPool(survey, "d2", "q_radio", "q_secret");

        // 调用，并断言异常：以服务端为准，不能自行换题
        assertServiceException(() -> answerUpdateService.submit(buildSubmitBO(survey, answers).setDeviceId("d2")
                .setDrawnQuestionKeys(Arrays.asList("q_radio", "q_name"))), ANSWER_RANDOM_DRAW_INVALID);
    }

    @Test
    public void testUpdateAnswer_randomDraw() {
        // mock 数据：答卷只回答了姓名，没有抽中备注
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect()));
        mockDrawSchema();
        SurveyAnswerDO answer = SurveySubmitTestData.buildAnswer(survey.getId(), "q_radio", choice("a"), "q_name", "芋艿");
        answerMapper.insert(answer);

        // 调用：不要求填写没有抽中的必填题
        answerUpdateService.updateAnswer(new SurveyAnswerUpdateReqVO().setId(answer.getId())
                .setAnswers(map("q_radio", choice("a"), "q_name", "芋道")), OWNER_ID);
        // 断言
        assertEquals("芋道", answerMapper.selectById(answer.getId()).getAnswers().get("q_name"));

        // 调用，并断言异常：已抽中的必填题不能清空
        assertServiceException(() -> answerUpdateService.updateAnswer(new SurveyAnswerUpdateReqVO().setId(answer.getId())
                .setAnswers(map("q_radio", choice("a"))), OWNER_ID), ANSWER_INVALID, "第 2 题「姓名」不能为空");
    }

    @Test
    public void testUpdateAnswer_randomDrawKeys() {
        // mock 数据：抽中了备注，但自动交卷时没有填写
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect()));
        mockDrawSchema();
        SurveyAnswerDO answer = SurveySubmitTestData.buildAnswer(survey.getId(), "q_radio", choice("a"))
                .setDrawnQuestionKeys(Arrays.asList("q_radio", "q_secret"));
        answerMapper.insert(answer);

        // 调用，并断言异常：不能填写没有抽中的姓名
        assertServiceException(() -> answerUpdateService.updateAnswer(buildUpdateReqVO(answer,
                "q_radio", choice("a"), "q_name", "芋艿", "q_secret", "备注"), OWNER_ID), ANSWER_UPDATE_UNDRAWN, "姓名");

        // 调用，并断言异常：抽中的备注仍然是必填
        assertServiceException(() -> answerUpdateService.updateAnswer(buildUpdateReqVO(answer,
                "q_radio", choice("a")), OWNER_ID), ANSWER_INVALID, "第 2 题「内部备注」不能为空");

        // 调用：补充抽中的备注
        answerUpdateService.updateAnswer(buildUpdateReqVO(answer, "q_radio", choice("a"), "q_name", "", "q_secret", "备注"), OWNER_ID);
        // 断言：抽题结果不变
        SurveyAnswerDO dbAnswer = answerMapper.selectById(answer.getId());
        assertEquals(map("q_radio", choice("a"), "q_secret", "备注"), dbAnswer.getAnswers());
        assertEquals(Arrays.asList("q_radio", "q_secret"), dbAnswer.getDrawnQuestionKeys());
    }

    @Test
    public void testSubmit_randomDrawDisabled() {
        // mock 数据
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect()));
        SurveySubmitReqBO submitBO = buildSubmitBO(survey, "q_radio", choice("a"))
                .setDrawnQuestionKeys(Collections.singletonList("q_radio"));

        // 调用
        answerUpdateService.submit(submitBO);
        // 断言：没有开启随机抽题时不保存
        assertNull(getAnswer(submitBO).getDrawnQuestionKeys());
    }

    /**
     * 构建抽题问卷：固定必出 q_radio，从必填的 q_name、q_secret 中抽取 1 题
     */
    private static SurveySchema buildDrawSchema() {
        SurveySchema schema = buildSchema();
        schema.getQuestions().removeIf(question -> !Arrays.asList("q_radio", "q_name", "q_secret").contains(question.getKey()));
        schema.getQuestions().forEach(question -> question.setRequired(true));
        schema.getLogicRules().clear();
        schema.getStyle().setRandomDrawEnabled(true).setRandomDrawCount(1)
                .setFixedQuestionKeys(Collections.singletonList("q_radio"));
        return schema;
    }

    private void mockDrawSchema() {
        when(versionService.getSchema(any(), any())).thenAnswer(invocation -> buildDrawSchema());
    }

    private void mockDrawPool(SurveyDO survey, String deviceId, String... questionKeys) {
        drawPoolRedisDAO.save(survey.getId(), "d:" + deviceId, new SurveyDrawPoolRedisDAO.DrawData()
                .setVersion(SurveySubmitTestData.VERSION).setDrawnQuestionKeys(Arrays.asList(questionKeys)));
    }

    @Test
    public void testSaveAnswerDraft_internal() {
        // mock 数据：全员问卷，每人 1 次
        SurveyDO survey = createSurvey(buildDraftSurvey(SurveyAccessModeEnum.PRIVATE));
        when(adminUserApi.getUser(eq(USER_ID))).thenReturn(new AdminUserRespDTO().setId(USER_ID).setDeptId(10L));

        // 调用：重复暂存
        answerUpdateService.saveAnswerDraft(buildSubmitBO(survey, "q_name", "张").setUserId(USER_ID));
        answerUpdateService.saveAnswerDraft(buildSubmitBO(survey, "q_name", "张三").setUserId(USER_ID).setDuration(90)
                .setSwitchScreenCount(2));
        // 断言：保留最后一次；不校验必填，不产生答卷，不登记填报对象
        SurveyAnswerDraftRedisDAO.DraftData draft = answerDraftRedisDAO.get(survey.getId(), "u:" + USER_ID);
        assertEquals(SurveySubmitTestData.VERSION, draft.getVersion());
        assertEquals(map("q_name", "张三"), draft.getAnswers());
        assertEquals(90, draft.getDuration());
        assertEquals(2, draft.getSwitchScreenCount());
        assertNotNull(draft.getSavedAt());
        assertEquals(0L, answerMapper.selectCount());
        assertEquals(0L, respondentMapper.selectCount());

        // 调用：提交
        answerUpdateService.submit(buildSubmitBO(survey, "q_radio", choice("a")).setUserId(USER_ID));
        // 断言：自动清除草稿
        assertNull(answerDraftRedisDAO.get(survey.getId(), "u:" + USER_ID));

        // 调用，并断言异常：已达限填次数，不能再暂存
        SurveyRespondentDO respondent = respondentMapper.selectBySurveyIdAndUserId(survey.getId(), USER_ID);
        assertServiceException(() -> answerUpdateService.saveAnswerDraft(buildSubmitBO(survey, "q_name", "张三")
                .setUserId(USER_ID).setRespondent(respondent)), SHARE_LIMIT_EXCEEDED);
    }

    @Test
    public void testSaveAnswerDraft_whitelist() {
        // mock 数据
        SurveyDO survey = createSurvey(buildDraftSurvey(SurveyAccessModeEnum.WHITELIST));
        SurveyRespondentDO respondent = new SurveyRespondentDO().setSurveyId(survey.getId()).setExtKey("1001")
                .setType(SurveyRespondentTypeEnum.EXTERNAL.getType())
                .setSource(SurveyRespondentSourceEnum.ASSIGNED.getSource()).setSubmitCount(0);
        respondentMapper.insert(respondent);
        String identity = "r:" + respondent.getId();

        // 调用
        answerUpdateService.saveAnswerDraft(buildSubmitBO(survey, "q_name", "张三").setRespondent(respondent));
        // 断言
        assertEquals(map("q_name", "张三"), answerDraftRedisDAO.get(survey.getId(), identity).getAnswers());

        // 调用：提交失败
        assertAnswerInvalid(buildSubmitBO(survey, "q_name", "张三").setRespondent(respondent));
        // 断言：草稿保留
        assertNotNull(answerDraftRedisDAO.get(survey.getId(), identity));

        // 调用：提交成功
        answerUpdateService.submit(buildSubmitBO(survey, "q_radio", choice("a")).setRespondent(respondent));
        // 断言：自动清除草稿
        assertNull(answerDraftRedisDAO.get(survey.getId(), identity));
    }

    @Test
    public void testSaveAnswerDraft_wechat() {
        // mock 数据：公开问卷，开启微信授权
        SurveyDO survey = createSurvey(buildWechatDraftSurvey(false));
        String openid = IdUtil.fastSimpleUUID();
        String otherOpenid = IdUtil.fastSimpleUUID();
        String identity = "wx:" + DigestUtil.sha256Hex(openid);
        String otherIdentity = "wx:" + DigestUtil.sha256Hex(otherOpenid);

        // 调用
        answerUpdateService.saveAnswerDraft(buildSubmitBO(survey, "q_name", "张三").setWechatOpenid(openid).setDuration(90));
        answerUpdateService.saveAnswerDraft(buildSubmitBO(survey, "q_name", "李四").setWechatOpenid(otherOpenid));
        // 断言：按微信号分别保存，不登记填写人
        SurveyAnswerDraftRedisDAO.DraftData draft = answerDraftRedisDAO.get(survey.getId(), identity);
        assertEquals(map("q_name", "张三"), draft.getAnswers());
        assertEquals(90, draft.getDuration());
        assertEquals(map("q_name", "李四"), answerDraftRedisDAO.get(survey.getId(), otherIdentity).getAnswers());
        assertEquals(0L, respondentMapper.selectCount());

        // 调用：提交失败
        assertAnswerInvalid(buildSubmitBO(survey, "q_name", "张三").setWechatOpenid(openid));
        // 断言：草稿保留
        assertNotNull(answerDraftRedisDAO.get(survey.getId(), identity));

        // 调用：提交成功
        answerUpdateService.submit(buildSubmitBO(survey, "q_radio", choice("a")).setWechatOpenid(openid));
        // 断言：只清除该微信号的草稿
        assertNull(answerDraftRedisDAO.get(survey.getId(), identity));
        assertNotNull(answerDraftRedisDAO.get(survey.getId(), otherIdentity));

        // 调用：删除草稿
        answerUpdateService.deleteAnswerDraft(survey.getId(), null, null, otherOpenid);
        // 断言
        assertNull(answerDraftRedisDAO.get(survey.getId(), otherIdentity));

        // 调用，并断言异常：没有微信授权
        assertServiceException(() -> answerUpdateService.saveAnswerDraft(buildSubmitBO(survey)), SHARE_DRAFT_DISABLED);
    }

    @Test
    public void testSaveAnswerDraft_wechatAnonymous() {
        // mock 数据：匿名问卷
        SurveyDO survey = createSurvey(buildWechatDraftSurvey(true));
        String openid = IdUtil.fastSimpleUUID();
        String identity = SurveyAnswerDraftRedisDAO.buildWechatIdentity(openid);

        // 调用
        answerUpdateService.saveAnswerDraft(buildSubmitBO(survey, "q_name", "张三").setWechatOpenid(openid));
        // 断言：可以暂存，标识不包含 openid
        assertFalse(identity.contains(openid));
        assertEquals(map("q_name", "张三"), answerDraftRedisDAO.get(survey.getId(), identity).getAnswers());

        // 调用：提交
        answerUpdateService.submit(buildSubmitBO(survey, "q_radio", choice("a")).setWechatOpenid(openid));
        // 断言：清除草稿，不登记填写人
        assertNull(answerDraftRedisDAO.get(survey.getId(), identity));
        assertEquals(0L, respondentMapper.selectCount());
    }

    @Test
    public void testSaveAnswerDraft_notAllowed() {
        // mock 数据
        SurveyDO survey = createSurvey(buildDraftSurvey(SurveyAccessModeEnum.PRIVATE));
        SurveyDO publicSurvey = createSurvey(buildDraftSurvey(SurveyAccessModeEnum.PUBLIC));
        SurveyDO disabledSurvey = createSurvey(buildDraftSurvey(SurveyAccessModeEnum.PRIVATE)
                .setCollect(new SurveyDO.Collect()));
        SurveyDO pausedSurvey = createSurvey(buildDraftSurvey(SurveyAccessModeEnum.PRIVATE)
                .setStatus(SurveyStatusEnum.PAUSED.getStatus()));

        // 调用，并断言异常：无法识别填写人、公开访问、未开启暂存
        assertServiceException(() -> answerUpdateService.saveAnswerDraft(buildSubmitBO(survey)), SHARE_DRAFT_DISABLED);
        assertServiceException(() -> answerUpdateService.saveAnswerDraft(buildSubmitBO(publicSurvey)
                .setUserId(USER_ID)), SHARE_DRAFT_DISABLED);
        assertServiceException(() -> answerUpdateService.saveAnswerDraft(buildSubmitBO(disabledSurvey)
                .setUserId(USER_ID)), SHARE_DRAFT_DISABLED);

        // 调用，并断言异常：已暂停收集、版本不存在
        assertThrows(ServiceException.class, () -> answerUpdateService.saveAnswerDraft(buildSubmitBO(pausedSurvey)
                .setUserId(USER_ID)));
        assertServiceException(() -> answerUpdateService.saveAnswerDraft(buildSubmitBO(survey)
                .setUserId(USER_ID).setVersion(999)), SHARE_VERSION_OUTDATED);
        verify(answerDraftRedisDAO, never()).save(any(), any(), any());
    }

    @Test
    public void testDeleteAnswerDraft() {
        // mock 数据
        SurveyDO survey = createSurvey(buildDraftSurvey(SurveyAccessModeEnum.PRIVATE));
        answerUpdateService.saveAnswerDraft(buildSubmitBO(survey, "q_name", "张三").setUserId(USER_ID));
        answerUpdateService.saveAnswerDraft(buildSubmitBO(survey, "q_name", "李四").setUserId(2L));

        // 调用
        answerUpdateService.deleteAnswerDraft(survey.getId(), null, USER_ID, null);
        // 断言：只清除本人的草稿
        assertNull(answerDraftRedisDAO.get(survey.getId(), "u:" + USER_ID));
        assertNotNull(answerDraftRedisDAO.get(survey.getId(), "u:2"));

        // 调用，并断言：没有稳定身份时不处理
        assertDoesNotThrow(() -> answerUpdateService.deleteAnswerDraft(survey.getId(), null, null, null));
    }

    @Test
    public void testSubmit_clearDraftFailure() {
        // mock 数据
        SurveyDO survey = createSurvey(buildDraftSurvey(SurveyAccessModeEnum.PRIVATE));
        when(adminUserApi.getUser(eq(USER_ID))).thenReturn(new AdminUserRespDTO().setId(USER_ID).setDeptId(10L));
        SurveySubmitReqBO submitBO = buildSubmitBO(survey, "q_radio", choice("a")).setUserId(USER_ID);
        // mock 方法
        doThrow(new IllegalStateException("Redis 异常")).when(answerDraftRedisDAO).delete(any(), any());

        // 调用
        SurveySubmitRespVO respVO = answerUpdateService.submit(submitBO);
        // 断言：答卷已提交成功，不受清除失败影响
        assertEquals(SurveySubmitOutcomeEnum.SUBMITTED.getOutcome(), respVO.getOutcome());
        assertNotNull(getAnswer(submitBO));
    }

    @Test
    public void testUploadFile_success() {
        // mock 数据
        SurveyDO survey = createUploadSurvey();
        // mock 方法：不指定存储目录
        when(fileApi.createFile(any(), any(), isNull(), any()))
                .thenAnswer(invocation -> "https://www.iocoder.cn/" + invocation.getArgument(1));

        // 调用
        SurveyUploadRespVO respVO = answerUpdateService.uploadFile(survey, null, "q_upload", buildFile("简历.PDF", 10));
        // 断言：保留原名，存储名由后端生成
        assertEquals("简历.PDF", respVO.getName());
        assertEquals(10L, respVO.getSize());
        assertTrue(respVO.getUrl().matches("https://www\\.iocoder\\.cn/[0-9a-f]{32}\\.pdf"));
    }

    @Test
    public void testUploadFile_quotaExceeded() {
        // mock 数据：单个问卷的附件总大小上限为 1024 MB，剩余 15 字节
        SurveyDO survey = createUploadSurvey();
        SurveyDO otherSurvey = createUploadSurvey();
        long usedSize = 1024 * 1024 * 1024L - 15;
        uploadSizeRedisDAO.increment(survey.getId(), usedSize);

        // 调用：上传 10 字节
        answerUpdateService.uploadFile(survey, null, "q_upload", buildFile("a.pdf", 10));
        // 断言：累计大小
        assertEquals(usedSize + 10, uploadSizeRedisDAO.get(survey.getId()));

        // 调用，并断言异常：剩余 5 字节，不足以上传
        assertServiceException(() -> answerUpdateService.uploadFile(survey, null, "q_upload", buildFile("a.pdf", 10)),
                SHARE_UPLOAD_QUOTA_EXCEEDED, 1024);
        // 断言：没有存储文件，也没有累计大小
        verify(fileApi).createFile(any(), any(), any(), any());
        assertEquals(usedSize + 10, uploadSizeRedisDAO.get(survey.getId()));

        // 调用，并断言：其它问卷不受影响
        assertDoesNotThrow(() -> answerUpdateService.uploadFile(otherSurvey, null, "q_upload", buildFile("a.pdf", 10)));

        // 调用：清空答卷
        answerUpdateService.deleteAnswerListBySurveyId(survey.getId());
        // 断言：重新累计
        assertEquals(0L, uploadSizeRedisDAO.get(survey.getId()));
    }

    @Test
    public void testUploadFile_anonymous() {
        // mock 数据
        SurveyDO survey = createUploadSurvey().setAnonymous(true);
        // mock 方法
        when(fileApi.createFile(any(), any(), any(), any()))
                .thenAnswer(invocation -> "https://www.iocoder.cn/" + invocation.getArgument(1));

        // 调用
        SurveyUploadRespVO respVO = answerUpdateService.uploadFile(survey, null, "q_upload",
                buildFile("张三的简历.pdf", 10));
        // 断言：抹去原名
        assertTrue(respVO.getName().matches("[0-9a-f]{32}\\.pdf"));
    }

    @Test
    public void testUploadFile_oldVersion() {
        // mock 数据
        SurveyDO survey = createUploadSurvey();
        // mock 方法：题目只存在于打开时的旧版本，当前线上版本已删除
        Integer oldVersion = SurveySubmitTestData.VERSION + 1;
        when(versionService.getSchema(eq(survey.getId()), eq(SurveySubmitTestData.VERSION))).thenReturn(new SurveySchema());
        when(versionService.getVersion(eq(survey.getId()), eq(oldVersion))).thenReturn(buildUploadVersion(survey, oldVersion));

        // 调用：带上旧版本号
        SurveyUploadRespVO respVO = answerUpdateService.uploadFile(survey, oldVersion, "q_upload",
                buildFile("a.pdf", 10));
        // 断言
        assertEquals("a.pdf", respVO.getName());
        verify(fileApi).createFile(any(), any(), any(), any());

        // 调用，并断言异常：不带版本号时，仍按当前线上版本校验
        assertServiceException(() -> answerUpdateService.uploadFile(survey, null, "q_upload", buildFile("a.pdf", 10)),
                SHARE_UPLOAD_INVALID, "题目不支持上传");
    }

    @Test
    public void testUploadFile_versionOutdated() {
        // mock 数据
        SurveyDO survey = createUploadSurvey();
        // 准备参数
        Integer oldVersion = SurveySubmitTestData.VERSION + 1;

        // 调用，并断言异常：版本不存在
        assertVersionOutdated(survey, oldVersion);

        // mock 方法：匿名口径已变化
        when(versionService.getVersion(eq(survey.getId()), eq(oldVersion)))
                .thenReturn(buildUploadVersion(survey, oldVersion).setAnonymous(true));

        // 调用，并断言异常
        assertVersionOutdated(survey, oldVersion);
        // 断言：没有存储文件
        verifyNoInteractions(fileApi);
    }

    @Test
    public void testUploadFile_invalid() {
        // mock 数据
        SurveyDO survey = createUploadSurvey();

        // 调用，并断言异常
        assertServiceException(() -> answerUpdateService.uploadFile(survey, null, "q_name", buildFile("a.pdf", 10)),
                SHARE_UPLOAD_INVALID, "题目不支持上传");
        for (String name : new String[]{"a.html", "a.svg", "a.js", "a.jsp", "a.pdf.htm", "a"}) {
            assertServiceException(() -> answerUpdateService.uploadFile(survey, null, "q_upload", buildFile(name, 10)),
                    SHARE_UPLOAD_INVALID, "不支持该文件类型");
        }
        assertServiceException(() -> answerUpdateService.uploadFile(survey, null, "q_upload", buildFile("a.pdf", 0)),
                SHARE_UPLOAD_INVALID, "文件内容为空");
        assertServiceException(() -> answerUpdateService.uploadFile(survey, null, "q_upload",
                        buildFile("a.pdf", 10 * 1024 * 1024 + 1)),
                SHARE_UPLOAD_INVALID, "单个文件不能超过 10 MB");
        verifyNoInteractions(fileApi);
    }

    @Test
    public void testUploadFile_contentInvalid() {
        // mock 数据
        SurveyDO survey = createUploadSurvey();
        // 准备参数：修改后缀的压缩包、网页
        MockMultipartFile zipFile = new MockMultipartFile("file", "a.pdf", null, new byte[]{'P', 'K', 3, 4});
        MockMultipartFile htmlFile = new MockMultipartFile("file", "a.pdf", null,
                "<html><script>alert(1)</script></html>".getBytes(StandardCharsets.UTF_8));

        // 调用，并断言异常
        assertServiceException(() -> answerUpdateService.uploadFile(survey, null, "q_upload", zipFile),
                SHARE_UPLOAD_INVALID, "文件内容与类型不匹配");
        assertServiceException(() -> answerUpdateService.uploadFile(survey, null, "q_upload", htmlFile),
                SHARE_UPLOAD_INVALID, "不允许上传包含脚本的文件");
        // 断言：没有存储文件
        verifyNoInteractions(fileApi);
    }

    private void mockWritable(SurveyDO survey) {
        when(permissionService.validateSurveyWritable(eq(survey.getId()), eq(USER_ID))).thenReturn(survey);
    }

    private static SurveyAnswerCreateReqVO buildCreateReqVO(SurveyDO survey, Object... answers) {
        return new SurveyAnswerCreateReqVO().setSurveyId(survey.getId()).setAnswers(map(answers));
    }

    private static SurveyAnswerUpdateReqVO buildUpdateReqVO(SurveyAnswerDO answer, Object... answers) {
        return new SurveyAnswerUpdateReqVO().setId(answer.getId()).setAnswers(map(answers));
    }

    private static void assertNoIdentity(SurveyAnswerDO answer) {
        assertNull(answer.getUserId());
        assertNull(answer.getDeptId());
        assertNull(answer.getRespondentId());
        assertNull(answer.getUserIp());
        assertNull(answer.getUserAgent());
        assertNull(answer.getExtValue());
    }

    private static MockMultipartFile buildImportFile(List<List<String>> heads, List<List<Object>> rows) {
        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
        ExcelUtils.write(outputStream, "答卷", heads, rows);
        return new MockMultipartFile("file", "答卷.xlsx", null, outputStream.toByteArray());
    }

    private void assertImportFail(SurveyDO survey, MockMultipartFile file, String message) {
        assertServiceException(() -> answerUpdateService.importAnswerList(survey.getId(), file, USER_ID),
                IMPORT_FILE_INVALID, message);
    }

    /**
     * 统计答卷的行数，包含逻辑删除的
     */
    private Long countAnswerRows(Long id) {
        return new JdbcTemplate(dataSource).queryForObject("SELECT COUNT(*) FROM survey_answer WHERE id = ?", Long.class, id);
    }

    private SurveyAnswerDO insertAnswer(SurveyAnswerDO answer) {
        answerMapper.insert(answer);
        return answer;
    }

    private SurveyAnswerUpdateStatusRespVO updateStatus(SurveyAnswerStatusEnum status, String remark, Long... ids) {
        return answerUpdateService.updateAnswerStatusList(new SurveyAnswerUpdateStatusReqVO().setIds(Arrays.asList(ids))
                .setStatus(status.getStatus()).setRemark(remark), USER_ID);
    }

    /**
     * 准备 1 份选了甲的有效答卷，并占用甲的名额与填报次数
     */
    private void createSubmittedAnswer() {
        submittedSurvey = buildSurvey(new SurveyDO.Collect()).setAnswerCount(1).setMaxAnswerCount(2).setPerRespondentLimit(1);
        surveyMapper.insert(submittedSurvey);
        when(versionService.getVersion(any(), any())).thenReturn(buildVersion(submittedSurvey));
        quotaA = buildQuota(submittedSurvey.getId(), SLOT_A, 1, 1);
        quotaB = buildQuota(submittedSurvey.getId(), SLOT_B, 1, 0);
        optionQuotaMapper.insertBatch(Arrays.asList(quotaA, quotaB));
        submittedRespondent = createRespondent(1);
        submittedAnswer = buildAnswer(submittedSurvey.getId(), "q_radio", choice("a")).setRespondentId(submittedRespondent.getId());
        answerMapper.insert(submittedAnswer);
    }

    private SurveyRespondentDO createRespondent(Integer submitCount) {
        SurveyRespondentDO newRespondent = new SurveyRespondentDO().setSurveyId(submittedSurvey.getId()).setType(1).setSource(1)
                .setUserId(USER_ID).setSubmitCount(submitCount);
        respondentMapper.insert(newRespondent);
        return newRespondent;
    }

    private void removeRespondent() {
        assertEquals(1, respondentMapper.deleteListBySurveyIdAndIdsAndSubmitCountZero(submittedSurvey.getId(),
                Collections.singletonList(submittedRespondent.getId())));
    }

    private SurveyAnswerSubmitReqBO buildAnswerSubmitBO() {
        return buildAnswerSubmitBO("a", SLOT_A);
    }

    private SurveyAnswerSubmitReqBO buildAnswerSubmitBO(String optionKey, SurveySlot slot) {
        return new SurveyAnswerSubmitReqBO().setSurvey(submittedSurvey).setSchema(buildSchema())
                .setAnswer(buildAnswer(submittedSurvey.getId(), "q_radio", choice(optionKey)))
                .setSlots(Collections.singletonList(slot));
    }

    private SurveyAnswerSubmitReqBO buildScreenedSubmitBO() {
        SurveyAnswerSubmitReqBO submitBO = buildAnswerSubmitBO("c", null).setSlots(null);
        submitBO.getAnswer().setStatus(SurveyAnswerStatusEnum.SCREENED.getStatus());
        return submitBO;
    }

    /**
     * 模拟公开查询修改答案：已作废的答卷不允许修改
     */
    private void updateAnswer(String optionKey) {
        answerUpdateService.updateAnswer(submittedSurvey.getId(), submittedAnswer.getId(), dbAnswer -> {
            if (!SurveyAnswerStatusEnum.VALID.getStatus().equals(dbAnswer.getStatus())) {
                throw exception(ANSWER_NOT_EXISTS);
            }
            return new SurveyAnswerDO().setAnswers(map("q_radio", choice(optionKey)));
        });
    }

    private void assertUsed(int usedA, int usedB, int submitCount, int answerCount) {
        assertEquals(usedA, optionQuotaMapper.selectById(quotaA.getId()).getUsedCount());
        assertEquals(usedB, optionQuotaMapper.selectById(quotaB.getId()).getUsedCount());
        assertEquals(submitCount, respondentMapper.selectById(submittedRespondent.getId()).getSubmitCount());
        assertEquals(answerCount, surveyMapper.selectById(submittedSurvey.getId()).getAnswerCount());
    }

    /**
     * 模拟填写人在指定秒数之前首次打开表单
     */
    private void mockOpenTime(SurveySubmitReqBO submitBO, int seconds) {
        answerOpenTimeRedisDAO.setIfAbsent(submitBO.getSurvey().getId(), SurveyAnswerOpenTimeRedisDAO.buildIdentity(
                submitBO.getSurvey().getId(), submitBO.getUserId(), submitBO.getRespondent(),
                submitBO.getWechatOpenid(), submitBO.getDeviceId()),
                LocalDateTime.now().minusSeconds(seconds), Duration.ofDays(1));
    }

    private void assertAnswerInvalid(SurveySubmitReqBO submitBO) {
        ServiceException exception = assertThrows(ServiceException.class, () -> answerUpdateService.submit(submitBO));
        assertEquals(ANSWER_INVALID.getCode(), exception.getCode());
    }

    private SurveyDO createSurvey(SurveyDO survey) {
        surveyMapper.insert(survey);
        when(versionService.getVersion(survey.getId(), SurveySubmitTestData.VERSION)).thenReturn(buildVersion(survey));
        return survey;
    }

    /**
     * 准备姓名、邮箱、工号不可重复的问卷；邮箱、工号排在最后
     */
    /**
     * 创建包含字典题 q_dict 的问卷；0、1 已启用，9 已停用
     */
    private SurveyDO createDictSurvey() {
        when(dictDataApi.getDictDataList(eq("survey_level"))).thenReturn(Arrays.asList(buildDictData("0", "否", true),
                buildDictData("1", "是", true), buildDictData("9", "停用", false)));
        mockExtraQuestions(question("q_dict", "checkbox", "字典").setOptionSource("dict").setOptionDictType("survey_level"));
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect()));
        mockWritable(survey);
        return survey;
    }

    /**
     * 构建动态选项题的答案，包含文案快照
     *
     * @param values 键值交替的选项 Key 与文案
     */
    private static Map<String, Object> choiceWithLabels(String... values) {
        Map<String, Object> labels = map((Object[]) values);
        return map("keys", new ArrayList<>(labels.keySet()), "labels", labels);
    }

    /**
     * 在默认题目之后追加题目
     */
    private void mockExtraQuestions(SurveyQuestion... questions) {
        when(versionService.getSchema(any(), any())).thenAnswer(invocation -> {
            SurveySchema schema = buildSchema();
            schema.getQuestions().addAll(Arrays.asList(questions));
            return schema;
        });
    }

    /**
     * 创建包含成员、部门选择题的内部问卷；用户 1、2 与部门 100 已启用，用户 3 与部门 200 已停用
     */
    private SurveyDO createOrganizationSurvey(SurveyDO.Collect collect) {
        Integer enable = CommonStatusEnum.ENABLE.getStatus();
        Integer disable = CommonStatusEnum.DISABLE.getStatus();
        when(adminUserApi.getUserMap(any())).thenReturn(convertMap(Arrays.asList(
                new AdminUserRespDTO().setId(1L).setNickname("张三").setStatus(enable),
                new AdminUserRespDTO().setId(2L).setNickname("李四").setStatus(enable),
                new AdminUserRespDTO().setId(3L).setNickname("王五").setStatus(disable)), AdminUserRespDTO::getId));
        when(deptApi.getDeptMap(any())).thenReturn(convertMap(Arrays.asList(
                new DeptRespDTO().setId(100L).setName("研发部门").setStatus(enable),
                new DeptRespDTO().setId(200L).setName("市场部门").setStatus(disable)), DeptRespDTO::getId));
        mockExtraQuestions(question("q_user", "user_select", "负责人").setProps(map("multiple", true)),
                question("q_dept", "dept_select", "归口部门"));
        return createSurvey(buildInternalSurvey(SurveyRespondentScopeEnum.ALL, null).setCollect(collect));
    }

    /**
     * 创建手机号需要短信验证码的问卷：q_mobile（不可重复）、q_mobile2 需要验证，q_mobile3 不需要
     */
    private SurveyDO createSmsSurvey(SurveyDO.Collect collect) {
        mockExtraQuestions(question("q_mobile", "input_mobile", "手机号").setProps(map("verifySms", true, "notRepeat", true)),
                question("q_mobile2", "input_mobile", "备用手机号").setProps(map("verifySms", true)),
                question("q_mobile3", "input_mobile", "紧急联系人"));
        return createSurvey(buildSurvey(collect));
    }

    private static Map<String, String> newSmsCodes(String... values) {
        Map<String, String> smsCodes = new HashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            smsCodes.put(values[i], values[i + 1]);
        }
        return smsCodes;
    }

    /**
     * 创建包含随机编号题的问卷：q_code 在结果页展示，q_code2 不展示，q_code3 仅选「甲」时显示
     */
    private SurveyDO createRandomNumberSurvey() {
        when(versionService.getSchema(any(), any())).thenAnswer(invocation -> {
            SurveySchema schema = buildSchema();
            schema.getQuestions().add(question("q_code", "random_number", "<b>{{q_name}}</b>的编号")
                    .setProps(map("prefix", "BM-")));
            schema.getQuestions().add(question("q_code2", "random_number", "内部编号")
                    .setProps(map("ruleType", "random_alnum", "length", 8, "showOnResult", false)));
            schema.getQuestions().add(question("q_code3", "random_number", "隐藏的编号"));
            schema.getQuestions().add(question("q_formula", "formula", "合计").setProps(map("expression", "1+2")));
            schema.getLogicRules().get(0).setTargets(Arrays.asList("q_extra", "q_code3"));
            return schema;
        });
        return createSurvey(buildSurvey(new SurveyDO.Collect()));
    }

    private SurveyDO createNotRepeatSurvey() {
        when(versionService.getSchema(any(), any())).thenAnswer(invocation -> {
            SurveySchema schema = buildSchema();
            schema.getQuestions().add(question("q_email", "input_email", "邮箱"));
            schema.getQuestions().add(question("q_number", "input_number", "<b>工号</b>"));
            schema.getQuestions().stream()
                    .filter(question -> Arrays.asList("q_name", "q_email", "q_number").contains(question.getKey()))
                    .forEach(question -> question.setProps(map("notRepeat", true)));
            return schema;
        });
        return createSurvey(buildSurvey(new SurveyDO.Collect()));
    }

    /**
     * 构建开启云端暂存的问卷，每人限填 1 次
     */
    private static SurveyDO buildDraftSurvey(SurveyAccessModeEnum accessMode) {
        return buildInternalSurvey(SurveyRespondentScopeEnum.ALL, null).setAccessMode(accessMode.getMode())
                .setCollect(new SurveyDO.Collect().setTempSaveEnabled(true));
    }

    private static SurveyDO buildWechatDraftSurvey(boolean anonymous) {
        return buildSurvey(new SurveyDO.Collect().setWechatAuthEnabled(true).setTempSaveEnabled(true)).setAnonymous(anonymous);
    }

    private SurveyOptionQuotaDO createQuota(SurveyDO survey, String optionKey, int limitCount) {
        SurveyOptionQuotaDO quota = buildQuota(survey.getId(), SurveySlotKeyUtils.option("q_radio", optionKey),
                limitCount, 0);
        optionQuotaMapper.insert(quota);
        return quota;
    }

    private static SurveyDO.Collect buildWechatLimitCollect(SurveyIpLimitPeriodEnum period) {
        return new SurveyDO.Collect().setWechatOnly(true).setWechatAuthEnabled(true)
                .setWechatLimitPeriod(period.getPeriod()).setWechatLimitCount(1);
    }

    private SurveyAnswerDO getAnswer(SurveySubmitReqBO submitBO) {
        return answerMapper.selectOne(SurveyAnswerDO::getClientAnswerId, submitBO.getClientAnswerId());
    }

    private void mockAdminUi() {
        WebProperties.Ui ui = new WebProperties.Ui();
        ui.setUrl("https://www.iocoder.cn");
        when(webProperties.getAdminUi()).thenReturn(ui);
    }

    /**
     * 创建可上传附件的问卷，并设置登录用户
     */
    private SurveyDO createUploadSurvey() {
        setLoginUser(OWNER_ID);
        return createSurvey(buildSurvey(new SurveyDO.Collect()));
    }

    private void assertVersionOutdated(SurveyDO survey, Integer version) {
        assertServiceException(() -> answerUpdateService.uploadFile(survey, version, "q_upload",
                        buildFile("a.pdf", 10)),
                SHARE_VERSION_OUTDATED);
    }

    private SurveyVersionDO buildUploadVersion(SurveyDO survey, Integer version) {
        return new SurveyVersionDO().setSurveyId(survey.getId()).setVersion(version).setAnonymous(false);
    }

    /**
     * 构建指定大小的文件，内容以 PDF 文件头开始，其余补空字节
     */
    private static MockMultipartFile buildFile(String name, int size) {
        byte[] content = Arrays.copyOf("%PDF-1.7".getBytes(StandardCharsets.US_ASCII), size);
        return new MockMultipartFile("file", name, "application/octet-stream", content);
    }

}
