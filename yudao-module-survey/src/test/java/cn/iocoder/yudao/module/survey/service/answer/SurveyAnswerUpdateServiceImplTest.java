package cn.iocoder.yudao.module.survey.service.answer;

import cn.hutool.core.util.IdUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbAndRedisUnitTest;
import cn.iocoder.yudao.framework.web.config.WebProperties;
import cn.iocoder.yudao.module.infra.api.file.FileApi;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyAnswerUpdateStatusReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyAnswerUpdateStatusRespVO;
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
import cn.iocoder.yudao.module.survey.dal.redis.answer.SurveyIpLimitRedisDAO;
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
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyQuestion;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveySchema;
import cn.iocoder.yudao.module.survey.framework.engine.core.score.SurveyScoreEngine;
import cn.iocoder.yudao.module.survey.framework.engine.core.score.SurveyScoreResult;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveyRandomNumberUtils;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveySlot;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveySlotKeyUtils;
import cn.iocoder.yudao.module.survey.service.answer.bo.SurveyAnswerSubmitReqBO;
import cn.iocoder.yudao.module.survey.service.answer.bo.SurveySubmitReqBO;
import cn.iocoder.yudao.module.survey.service.group.SurveyGroupService;
import cn.iocoder.yudao.module.survey.service.sensitiveword.SurveySensitiveWordService;
import cn.iocoder.yudao.module.survey.service.statistics.SurveyStatisticsService;
import cn.iocoder.yudao.module.survey.service.survey.SurveyOptionQuotaServiceImpl;
import cn.iocoder.yudao.module.survey.service.survey.SurveyPermissionService;
import cn.iocoder.yudao.module.survey.service.survey.SurveyRespondentServiceImpl;
import cn.iocoder.yudao.module.survey.service.survey.SurveyServiceImpl;
import cn.iocoder.yudao.module.survey.service.survey.SurveyTestData;
import cn.iocoder.yudao.module.survey.service.survey.SurveyVersionService;
import cn.iocoder.yudao.module.survey.service.template.SurveyTemplateService;
import cn.iocoder.yudao.module.survey.service.webhook.SurveyWebhookLogService;
import cn.iocoder.yudao.module.survey.util.SurveyPrivacyUtils;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO;
import cn.iocoder.yudao.module.system.api.mail.MailSendApi;
import cn.iocoder.yudao.module.system.api.mail.dto.MailSendSingleToUserReqDTO;
import cn.iocoder.yudao.module.system.api.notify.NotifyMessageSendApi;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import cn.iocoder.yudao.module.system.api.sms.SmsCodeApi;
import cn.iocoder.yudao.module.system.api.sms.dto.code.SmsCodeSendReqDTO;
import cn.iocoder.yudao.module.system.api.sms.dto.code.SmsCodeUseReqDTO;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import cn.iocoder.yudao.module.system.enums.sms.SmsSceneEnum;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.MockedStatic;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.*;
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
        SurveyIpLimitRedisDAO.class, SurveyProperties.class, SurveyTestData.TenantConfiguration.class})
@MockitoBean(types = {SurveyGroupService.class, SurveyTemplateService.class, SurveySensitiveWordService.class,
        SurveyAiClient.class, NotifyMessageSendApi.class, PermissionApi.class})
public class SurveyAnswerUpdateServiceImplTest extends BaseDbAndRedisUnitTest {

    private static final Long USER_ID = 1L;
    private static final SurveySlot SLOT_A = SurveySlotKeyUtils.option("q_radio", "a");
    private static final SurveySlot SLOT_B = SurveySlotKeyUtils.option("q_radio", "b");

    @MockitoSpyBean
    private SurveyAnswerUpdateServiceImpl answerUpdateService;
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
    @MockitoSpyBean
    private SurveyAnswerDraftRedisDAO answerDraftRedisDAO;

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
    public void testUpdateAnswerStatusList_invalid() {
        // mock 数据
        SurveyAnswerDO success = insertAnswer(buildAnswer(VERSION));
        SurveyAnswerDO skipped = insertAnswer(buildAnswer(VERSION));
        SurveyAnswerDO rejected = insertAnswer(buildAnswer(VERSION));
        SurveyAnswerDO error = insertAnswer(buildAnswer(VERSION));
        // mock 方法
        doReturn(true).when(answerUpdateService).invalidAnswer(eq(success.getId()), eq("重复"));
        doReturn(false).when(answerUpdateService).invalidAnswer(eq(skipped.getId()), eq("重复"));
        doThrow(exception(ANSWER_NOT_EXISTS)).when(answerUpdateService).invalidAnswer(eq(rejected.getId()), eq("重复"));
        doThrow(new IllegalStateException("数据库异常")).when(answerUpdateService)
                .invalidAnswer(eq(error.getId()), eq("重复"));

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
        doReturn(true).when(answerUpdateService).invalidAnswer(anyLong(), eq("重复"));

        // 调用：编号乱序且有重复
        SurveyAnswerUpdateStatusRespVO respVO = updateStatus(SurveyAnswerStatusEnum.INVALID, "重复",
                third.getId(), first.getId(), second.getId(), third.getId());
        // 断言：每份只处理一次，按编号升序
        assertEquals(3, respVO.getSuccess());
        InOrder inOrder = inOrder(answerUpdateService);
        inOrder.verify(answerUpdateService).invalidAnswer(eq(first.getId()), eq("重复"));
        inOrder.verify(answerUpdateService).invalidAnswer(eq(second.getId()), eq("重复"));
        inOrder.verify(answerUpdateService).invalidAnswer(eq(third.getId()), eq("重复"));
        verify(answerUpdateService, times(3)).invalidAnswer(anyLong(), any());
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
                .restoreAnswer(eq(screened.getId()), any());
        doReturn(true).when(answerUpdateService).restoreAnswer(eq(invalid.getId()), any());

        // 调用
        SurveyAnswerUpdateStatusRespVO respVO = updateStatus(SurveyAnswerStatusEnum.VALID, null,
                screened.getId(), invalid.getId());
        // 断言
        assertEquals(1, respVO.getSuccess());
        assertEquals(1, respVO.getFailures().size());
        assertEquals(ANSWER_SCREENED_CANNOT_RESTORE.getMsg(), respVO.getFailures().get(0).getMessage());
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
        verify(answerUpdateService, never()).invalidAnswer(anyLong(), any());
    }

    @Test
    public void testDeleteAnswer_success() {
        // mock 数据
        SurveyAnswerDO answer = insertAnswer(buildAnswer(VERSION));

        // mock 方法
        doNothing().when(answerUpdateService).deleteAnswerAndRelease(eq(answer.getId()));

        // 调用
        answerUpdateService.deleteAnswer(answer.getId(), USER_ID);
        // 断言
        verify(permissionService).validateSurveyOwner(eq(SURVEY_ID), eq(USER_ID));
        verify(answerUpdateService).deleteAnswerAndRelease(eq(answer.getId()));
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
        verify(answerUpdateService, never()).deleteAnswerAndRelease(anyLong());
    }

    @Test
    public void testDeleteAnswer_notExists() {
        // 调用，并断言异常
        assertServiceException(() -> answerUpdateService.deleteAnswer(1L, USER_ID), ANSWER_NOT_EXISTS);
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
        assertTrue(answerUpdateService.invalidAnswer(submittedAnswer.getId(), "重复"));
        // 断言
        SurveyAnswerDO dbAnswer = answerMapper.selectById(submittedAnswer.getId());
        assertEquals(SurveyAnswerStatusEnum.INVALID.getStatus(), dbAnswer.getStatus());
        assertEquals("重复", dbAnswer.getReviewRemark());
        assertUsed(0, 0, 0, 0);
        verify(webhookLogService).createWebhookLogList(any(), any(),
                eq(SurveyWebhookEventEnum.ANSWER_STATUS_CHANGE), eq("invalid"));

        // 调用，并断言：重复作废不再扣减
        assertFalse(answerUpdateService.invalidAnswer(submittedAnswer.getId(), "重复"));
        assertUsed(0, 0, 0, 0);

        // 调用：恢复
        assertTrue(answerUpdateService.restoreAnswer(submittedAnswer.getId(), null));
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
        answerUpdateService.invalidAnswer(submittedAnswer.getId(), "重复");
        optionQuotaMapper.updateById(new SurveyOptionQuotaDO().setId(quotaA.getId()).setUsedCount(1));

        // 调用，并断言异常：名额不足时整体回滚
        assertServiceException(() -> answerUpdateService.restoreAnswer(submittedAnswer.getId(), null),
                QUOTA_FULL, "1", "甲");
        // 断言：占用与状态都没有变化
        assertUsed(1, 0, 0, 0);
        assertEquals(SurveyAnswerStatusEnum.INVALID.getStatus(),
                answerMapper.selectById(submittedAnswer.getId()).getStatus());

        // mock 数据：总量已满
        optionQuotaMapper.updateById(new SurveyOptionQuotaDO().setId(quotaA.getId()).setUsedCount(0));
        surveyMapper.updateById(new SurveyDO().setId(submittedSurvey.getId()).setAnswerCount(2));

        // 调用，并断言异常
        assertServiceException(() -> answerUpdateService.restoreAnswer(submittedAnswer.getId(), null),
                ANSWER_RESTORE_TOTAL_FULL);
        // 断言：占用没有变化
        assertUsed(0, 0, 0, 2);

        // mock 数据：填报次数已用完
        surveyMapper.updateById(new SurveyDO().setId(submittedSurvey.getId()).setAnswerCount(0));
        respondentMapper.updateById(new SurveyRespondentDO().setId(submittedRespondent.getId()).setSubmitCount(1));

        // 调用，并断言异常
        assertServiceException(() -> answerUpdateService.restoreAnswer(submittedAnswer.getId(), null),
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
        answerUpdateService.invalidAnswer(submittedAnswer.getId(), "重复");
        removeRespondent();
        submittedRespondent = createRespondent(1);

        // 调用，并断言异常：新对象已达到限次
        assertServiceException(() -> answerUpdateService.restoreAnswer(submittedAnswer.getId(), null),
                RESPONDENT_RESTORE_LIMIT_EXCEEDED);
        // 断言：占用与状态都没有变化
        assertUsed(0, 0, 1, 0);
        assertEquals(SurveyAnswerStatusEnum.INVALID.getStatus(),
                answerMapper.selectById(submittedAnswer.getId()).getStatus());

        // mock 数据：新对象还没有提交
        respondentMapper.updateById(new SurveyRespondentDO().setId(submittedRespondent.getId()).setSubmitCount(0));

        // 调用：恢复
        assertTrue(answerUpdateService.restoreAnswer(submittedAnswer.getId(), null));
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
        answerUpdateService.invalidAnswer(submittedAnswer.getId(), "重复");
        removeRespondent();

        // 调用，并断言异常
        assertServiceException(() -> answerUpdateService.restoreAnswer(submittedAnswer.getId(), null),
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
        assertServiceException(() -> answerUpdateService.restoreAnswer(screened.getId(), null),
                ANSWER_SCREENED_CANNOT_RESTORE);
    }

    @Test
    public void testDeleteAnswerAndRelease_success() {
        // mock 数据：已有 1 份选了甲的有效答卷
        createSubmittedAnswer();

        // 调用
        answerUpdateService.deleteAnswerAndRelease(submittedAnswer.getId());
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
    public void testDeleteAnswerAndRelease_invalid() {
        // mock 数据：已有 1 份选了甲的有效答卷
        createSubmittedAnswer();
        // mock 数据：作废时已释放过
        answerUpdateService.invalidAnswer(submittedAnswer.getId(), "重复");
        optionQuotaMapper.updateById(new SurveyOptionQuotaDO().setId(quotaA.getId()).setUsedCount(1));

        // 调用
        answerUpdateService.deleteAnswerAndRelease(submittedAnswer.getId());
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
            if (answerUpdateService.invalidAnswer(submittedAnswer.getId(), "重复")) {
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
        errors = runConcurrently(5, index -> answerUpdateService.deleteAnswerAndRelease(submittedAnswer.getId()));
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
        assertEquals("提交成功，感谢您的参与", respVO.getMessage());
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
        assertEquals("感谢参与，您不符合本次调查的条件", respVO.getMessage());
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
    public void testSubmit_auto() {
        // mock 数据：限时 1 分钟，至少作答 30 秒
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect().setAnswerTimeLimit(1).setMinAnswerDuration(30)));
        // 准备参数：必填的 q_radio 未填，预约与附件的格式不正确；时长不足
        Map<String, Object> answers = map("q_name", "芋艿", "q_booking", map("date", "2026", "slot", "上午"), "q_upload", "a.pdf");
        SurveySubmitReqBO submitBO = buildSubmitBO(survey).setAnswers(answers).setDuration(1);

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
    public void testSubmit_autoQuota() {
        // mock 数据：甲只有 1 个名额
        SurveyDO survey = createSurvey(buildSurvey(new SurveyDO.Collect().setAnswerTimeLimit(1)));
        SurveyOptionQuotaDO quota = createQuota(survey, "a", 1);

        // 调用
        SurveySubmitReqBO submitBO = buildSubmitBO(survey, "q_radio", choice("a")).setAutoSubmit(true);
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
                .setSmsCodes(newSmsCodes("q_mobile", "0000", "q_mobile2", "1024")).setAutoSubmit(true);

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
    public void testSaveAnswerDraft_internal() {
        // mock 数据：全员问卷，每人 1 次
        SurveyDO survey = createSurvey(buildDraftSurvey(SurveyAccessModeEnum.PRIVATE));
        when(adminUserApi.getUser(eq(USER_ID))).thenReturn(new AdminUserRespDTO().setId(USER_ID).setDeptId(10L));

        // 调用：重复暂存
        answerUpdateService.saveAnswerDraft(buildSubmitBO(survey, "q_name", "张").setUserId(USER_ID));
        answerUpdateService.saveAnswerDraft(buildSubmitBO(survey, "q_name", "张三").setUserId(USER_ID).setDuration(90));
        // 断言：保留最后一次；不校验必填，不产生答卷，不登记填报对象
        SurveyAnswerDraftRedisDAO.DraftData draft = answerDraftRedisDAO.get(survey.getId(), "u:" + USER_ID);
        assertEquals(SurveySubmitTestData.VERSION, draft.getVersion());
        assertEquals(map("q_name", "张三"), draft.getAnswers());
        assertEquals(90, draft.getDuration());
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
        answerUpdateService.deleteAnswerDraft(survey.getId(), null, USER_ID);
        // 断言：只清除本人的草稿
        assertNull(answerDraftRedisDAO.get(survey.getId(), "u:" + USER_ID));
        assertNotNull(answerDraftRedisDAO.get(survey.getId(), "u:2"));

        // 调用，并断言：没有稳定身份时不处理
        assertDoesNotThrow(() -> answerUpdateService.deleteAnswerDraft(survey.getId(), null, null));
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

    private SurveyOptionQuotaDO createQuota(SurveyDO survey, String optionKey, int limitCount) {
        SurveyOptionQuotaDO quota = buildQuota(survey.getId(), SurveySlotKeyUtils.option("q_radio", optionKey),
                limitCount, 0);
        optionQuotaMapper.insert(quota);
        return quota;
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
