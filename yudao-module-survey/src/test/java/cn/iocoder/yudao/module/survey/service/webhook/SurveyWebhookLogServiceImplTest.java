package cn.iocoder.yudao.module.survey.service.webhook;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.survey.controller.admin.webhook.vo.SurveyWebhookLogPageReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.webhook.vo.SurveyWebhookTestReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.webhook.vo.SurveyWebhookTestRespVO;
import cn.iocoder.yudao.module.survey.dal.dataobject.answer.SurveyAnswerDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.webhook.SurveyWebhookLogDO;
import cn.iocoder.yudao.module.survey.dal.mysql.webhook.SurveyWebhookLogMapper;
import cn.iocoder.yudao.module.survey.enums.answer.SurveyAnswerStatusEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyPermissionLevelEnum;
import cn.iocoder.yudao.module.survey.enums.webhook.SurveyWebhookEventEnum;
import cn.iocoder.yudao.module.survey.enums.webhook.SurveyWebhookLogStatusEnum;
import cn.iocoder.yudao.module.survey.enums.webhook.SurveyWebhookPresetEnum;
import cn.iocoder.yudao.module.survey.service.survey.SurveyPermissionService;
import cn.iocoder.yudao.module.survey.service.survey.SurveyTestData;
import cn.iocoder.yudao.module.survey.service.webhook.bo.SurveyWebhookSendResultBO;
import cn.iocoder.yudao.module.survey.util.SurveyWebhookUtils;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import javax.sql.DataSource;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.randomLongId;
import static cn.iocoder.yudao.module.survey.enums.ErrorCodeConstants.*;
import static cn.iocoder.yudao.module.survey.service.survey.SurveyTestData.TENANT_ID;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * {@link SurveyWebhookLogServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import({SurveyWebhookLogServiceImpl.class, SurveyTestData.TenantConfiguration.class})
public class SurveyWebhookLogServiceImplTest extends BaseDbUnitTest {

    private static final Long USER_ID = 1L;
    private static final LocalDateTime EXACT_TIME = LocalDateTime.of(2026, 12, 1, 10, 20, 35);
    private static final LocalDateTime DAY_TIME = LocalDateTime.of(2026, 12, 1, 0, 0);

    @Resource
    private SurveyWebhookLogServiceImpl webhookLogService;

    @Resource
    private SurveyWebhookLogMapper webhookLogMapper;
    @Resource
    private DataSource dataSource;

    @MockitoBean
    private SurveyPermissionService permissionService;
    @MockitoBean
    private SurveyWebhookSendService webhookSendService;

    /**
     * 当前用例的问卷，订阅了全部事件
     */
    private SurveyDO survey;

    @BeforeEach
    public void setUp() {
        TenantContextHolder.setTenantId(TENANT_ID);
        survey = SurveyTestData.buildSurvey().setId(randomLongId())
                .setWebhooks(Collections.singletonList(buildWebhook("w_1", SurveyWebhookPresetEnum.GENERIC)));
        when(permissionService.validatePermission(eq(survey.getId()), eq(USER_ID), eq(SurveyPermissionLevelEnum.ADMIN)))
                .thenReturn(survey);
    }

    @AfterEach
    public void tearDown() {
        TenantContextHolder.clear();
    }

    @Test
    public void testCreateWebhookLogList_success() {
        // 准备参数：另有停用的、未订阅该事件的
        SurveyDO.Webhook wecom = buildWebhook("w_2", SurveyWebhookPresetEnum.WECOM)
                .setUrl("https://qyapi.weixin.qq.com/cgi-bin/webhook/send?key=wecom-token");
        survey.setWebhooks(Arrays.asList(survey.getWebhooks().get(0), wecom,
                buildWebhook("w_3", SurveyWebhookPresetEnum.GENERIC).setEnabled(false),
                buildWebhook("w_4", SurveyWebhookPresetEnum.GENERIC).setEvents(Collections.singletonList(
                        SurveyWebhookEventEnum.ANSWER_STATUS_CHANGE.getType()))));
        SurveyAnswerDO answer = buildAnswer(false);
        LocalDateTime startTime = LocalDateTime.now();

        // 调用
        webhookLogService.createWebhookLogList(survey, answer, SurveyWebhookEventEnum.ANSWER_SUBMIT, "create");
        // 断言：只为启用且订阅了该事件的写入，60 秒后由补偿任务兜底
        List<SurveyWebhookLogDO> logs = getLogList();
        assertEquals(Arrays.asList("w_1", "w_2"), convertList(logs, SurveyWebhookLogDO::getWebhookId));
        SurveyWebhookLogDO webhookLog = logs.get(0);
        assertEquals(SurveyWebhookPresetEnum.GENERIC.getPreset(), webhookLog.getPreset());
        assertEquals(SurveyWebhookEventEnum.ANSWER_SUBMIT.getType(), webhookLog.getEventType());
        assertEquals(answer.getId(), webhookLog.getAnswerId());
        assertEquals(SurveyWebhookLogStatusEnum.PENDING.getStatus(), webhookLog.getStatus());
        assertEquals(0, webhookLog.getSendCount());
        assertFalse(webhookLog.getNextRetryTime().isBefore(startTime.plusSeconds(59)));
        assertFalse(webhookLog.getNextRetryTime().isAfter(LocalDateTime.now().plusSeconds(61)));
        assertTrue(webhookLog.getRequestBody().contains("team01"));
        // 断言：地址里的令牌脱敏后落库
        assertFalse(logs.get(1).getRequestUrl().contains("wecom-token"));
        // 断言：逐条异步发送
        logs.forEach(item -> verify(webhookSendService).sendWebhookAsync(eq(item.getId())));
    }

    @Test
    public void testCreateWebhookLogList_anonymous() {
        // 调用
        webhookLogService.createWebhookLogList(survey, buildAnswer(true),
                SurveyWebhookEventEnum.ANSWER_SUBMIT, "create");
        // 断言：请求体不含渠道与外部参数
        String requestBody = getLogList().get(0).getRequestBody();
        assertFalse(requestBody.contains("team01"));
        assertFalse(requestBody.contains("ext-1"));
    }

    @Test
    public void testCreateWebhookLogList_rejected() {
        // mock 方法：线程池已满
        doThrow(new TaskRejectedException("已满")).when(webhookSendService).sendWebhookAsync(anyLong());

        // 调用
        webhookLogService.createWebhookLogList(survey, buildAnswer(false),
                SurveyWebhookEventEnum.ANSWER_SUBMIT, "create");
        // 断言：日志保留，等待补偿任务发送
        assertEquals(1, getLogList().size());
    }

    @Test
    public void testClearRequestBodyByAnswerId_success() {
        // mock 数据：同一答卷下待发送、发送中、已成功的日志，以及另一份答卷的日志
        SurveyWebhookLogDO pendingLog = insertLog(1L, SurveyWebhookLogStatusEnum.PENDING);
        SurveyWebhookLogDO sendingLog = insertLog(1L, SurveyWebhookLogStatusEnum.SENDING);
        SurveyWebhookLogDO successLog = insertLog(1L, SurveyWebhookLogStatusEnum.SUCCESS);
        SurveyWebhookLogDO otherLog = insertLog(2L, SurveyWebhookLogStatusEnum.SENDING);

        // 调用
        webhookLogService.clearRequestBodyByAnswerId(1L);
        // 断言：未完成的终止，且不再重试
        for (SurveyWebhookLogDO webhookLog : Arrays.asList(pendingLog, sendingLog)) {
            SurveyWebhookLogDO dbLog = webhookLogMapper.selectById(webhookLog.getId());
            assertEquals(SurveyWebhookLogStatusEnum.FAILED.getStatus(), dbLog.getStatus());
            assertEquals("{}", dbLog.getRequestBody());
            assertEquals("答卷已删除", dbLog.getErrorMessage());
            assertNull(dbLog.getNextRetryTime());
        }
        // 断言：已成功的只清空请求体
        SurveyWebhookLogDO dbSuccessLog = webhookLogMapper.selectById(successLog.getId());
        assertEquals(SurveyWebhookLogStatusEnum.SUCCESS.getStatus(), dbSuccessLog.getStatus());
        assertEquals("{}", dbSuccessLog.getRequestBody());
        assertNull(dbSuccessLog.getErrorMessage());
        // 断言：其它答卷不受影响
        SurveyWebhookLogDO dbOtherLog = webhookLogMapper.selectById(otherLog.getId());
        assertEquals(SurveyWebhookLogStatusEnum.SENDING.getStatus(), dbOtherLog.getStatus());
        assertEquals("{\"a\":1}", dbOtherLog.getRequestBody());
    }

    @Test
    public void testClearRequestBodyByAnswerId_deleted() {
        // mock 数据：日志已被逻辑删除
        SurveyWebhookLogDO webhookLog = insertLog(1L, SurveyWebhookLogStatusEnum.PENDING);
        webhookLogMapper.deleteById(webhookLog.getId());

        // 调用
        webhookLogService.clearRequestBodyByAnswerId(1L);
        // 断言：已删除的行保持不变；Mapper 查询会过滤逻辑删除的记录，因此直接查表
        assertEquals("{\"a\":1}", new JdbcTemplate(dataSource).queryForObject(
                "SELECT request_body FROM survey_webhook_log WHERE id = ?", String.class, webhookLog.getId()));
    }

    @Test
    public void testGetWebhookLogPage_success() {
        // mock 数据
        SurveyWebhookLogDO first = insertLog(1L, SurveyWebhookLogStatusEnum.PENDING);
        SurveyWebhookLogDO second = insertLog(2L, SurveyWebhookLogStatusEnum.PENDING);
        insertLog(3L, SurveyWebhookLogStatusEnum.SUCCESS);
        // 准备参数
        SurveyWebhookLogPageReqVO pageReqVO = new SurveyWebhookLogPageReqVO();
        pageReqVO.setSurveyId(survey.getId()).setStatus(SurveyWebhookLogStatusEnum.PENDING.getStatus());

        // 调用
        PageResult<SurveyWebhookLogDO> pageResult = webhookLogService.getWebhookLogPage(pageReqVO, USER_ID);
        // 断言：按编号倒序，不返回请求体，保留实际时间
        assertEquals(2, pageResult.getTotal());
        assertEquals(Arrays.asList(second.getId(), first.getId()),
                convertList(pageResult.getList(), SurveyWebhookLogDO::getId));
        assertNull(pageResult.getList().get(0).getRequestBody());
        assertEquals(EXACT_TIME, pageResult.getList().get(0).getCreateTime());
        assertEquals(EXACT_TIME, pageResult.getList().get(0).getLastSendTime());
        assertEquals(EXACT_TIME, pageResult.getList().get(0).getNextRetryTime());
    }

    @Test
    public void testGetWebhookLog_anonymous() {
        // mock 数据
        SurveyWebhookLogDO webhookLog = insertLog(1L, SurveyWebhookLogStatusEnum.PENDING);
        survey.setAnonymous(true);
        // 准备参数
        SurveyWebhookLogPageReqVO pageReqVO = new SurveyWebhookLogPageReqVO();
        pageReqVO.setSurveyId(survey.getId());

        // 调用，并断言：列表与详情的时间都只保留到日期
        assertAnonymousTime(webhookLogService.getWebhookLogPage(pageReqVO, USER_ID).getList().get(0));
        assertAnonymousTime(webhookLogService.getWebhookLog(webhookLog.getId(), USER_ID));

        // 调用，并断言：不存在时返回空
        assertNull(webhookLogService.getWebhookLog(-1L, USER_ID));
    }

    @Test
    public void testResendWebhookLog_success() {
        // mock 数据
        SurveyWebhookLogDO webhookLog = insertLog(1L, SurveyWebhookLogStatusEnum.FAILED);
        LocalDateTime startTime = LocalDateTime.now();

        // 调用
        webhookLogService.resendWebhookLog(webhookLog.getId(), USER_ID);
        // 断言：重新计算发送次数，地址取当前配置
        SurveyWebhookLogDO dbLog = webhookLogMapper.selectById(webhookLog.getId());
        assertEquals(SurveyWebhookLogStatusEnum.PENDING.getStatus(), dbLog.getStatus());
        assertEquals(0, dbLog.getSendCount());
        assertEquals(SurveyWebhookUtils.maskUrl(survey.getWebhooks().get(0).getUrl()), dbLog.getRequestUrl());
        assertFalse(dbLog.getNextRetryTime().isBefore(startTime.plusSeconds(59)));
        verify(webhookSendService).sendWebhookAsync(eq(webhookLog.getId()));
    }

    @Test
    public void testResendWebhookLog_statusNotAllowed() {
        // mock 数据
        SurveyWebhookLogDO successLog = insertLog(1L, SurveyWebhookLogStatusEnum.SUCCESS);
        SurveyWebhookLogDO pendingLog = insertLog(1L, SurveyWebhookLogStatusEnum.PENDING);
        SurveyWebhookLogDO sendingLog = insertLog(1L, SurveyWebhookLogStatusEnum.SENDING);

        // 调用，并断言异常
        assertServiceException(() -> webhookLogService.resendWebhookLog(-1L, USER_ID), WEBHOOK_LOG_NOT_EXISTS);
        assertServiceException(() -> webhookLogService.resendWebhookLog(successLog.getId(), USER_ID),
                WEBHOOK_LOG_SUCCESS);
        assertServiceException(() -> webhookLogService.resendWebhookLog(pendingLog.getId(), USER_ID),
                WEBHOOK_LOG_SENDING);
        assertServiceException(() -> webhookLogService.resendWebhookLog(sendingLog.getId(), USER_ID),
                WEBHOOK_LOG_SENDING);
        // 断言：没有提交发送
        verify(webhookSendService, never()).sendWebhookAsync(anyLong());
    }

    @Test
    public void testResendWebhookLog_webhookChanged() {
        // mock 数据
        SurveyWebhookLogDO webhookLog = insertLog(1L, SurveyWebhookLogStatusEnum.FAILED);
        SurveyWebhookLogDO deletedLog = insertLog(2L, SurveyWebhookLogStatusEnum.FAILED);
        webhookLogService.clearRequestBodyByAnswerId(2L);

        // 调用，并断言异常：答卷已删除
        assertServiceException(() -> webhookLogService.resendWebhookLog(deletedLog.getId(), USER_ID),
                WEBHOOK_LOG_ANSWER_DELETED);

        // 调用，并断言异常：同一订阅编号改为企业微信
        survey.setWebhooks(Collections.singletonList(buildWebhook("w_1", SurveyWebhookPresetEnum.WECOM)));
        assertServiceException(() -> webhookLogService.resendWebhookLog(webhookLog.getId(), USER_ID),
                WEBHOOK_LOG_PRESET_CHANGED);

        // 调用，并断言异常：订阅已删除
        survey.setWebhooks(Collections.emptyList());
        assertServiceException(() -> webhookLogService.resendWebhookLog(webhookLog.getId(), USER_ID),
                WEBHOOK_NOT_EXISTS);
        // 断言：没有提交发送
        verify(webhookSendService, never()).sendWebhookAsync(anyLong());
    }

    @Test
    public void testTestWebhook_savedConfig() {
        // 准备参数：地址、密钥都不填
        SurveyWebhookTestReqVO reqVO = new SurveyWebhookTestReqVO().setSurveyId(survey.getId()).setWebhookId("w_1")
                .setPreset(SurveyWebhookPresetEnum.GENERIC.getPreset());
        // mock 方法
        when(webhookSendService.sendRequest(any(), any(), any(), any(), any(), any())).thenReturn(
                new SurveyWebhookSendResultBO().setHttpStatus(500).setErrorMessage("HTTP 状态码 500").setResponseBody("error"));

        // 调用
        SurveyWebhookTestRespVO respVO = webhookLogService.testWebhook(reqVO, USER_ID);
        // 断言：取已保存的地址与密钥，且不写入投递日志
        assertFalse(respVO.getSuccess());
        assertEquals(500, respVO.getHttpStatus());
        assertEquals("HTTP 状态码 500；error", respVO.getMessage());
        verify(webhookSendService).sendRequest(eq(SurveyWebhookPresetEnum.GENERIC.getPreset()),
                eq("https://1.1.1.1/hook"), eq("SEC123"), anyString(), anyString(), anyString());
        assertTrue(getLogList().isEmpty());
    }

    private static void assertAnonymousTime(SurveyWebhookLogDO webhookLog) {
        assertEquals(DAY_TIME, webhookLog.getCreateTime());
        assertEquals(DAY_TIME, webhookLog.getLastSendTime());
        assertNull(webhookLog.getNextRetryTime());
    }

    private List<SurveyWebhookLogDO> getLogList() {
        return webhookLogMapper.selectList(new LambdaQueryWrapperX<SurveyWebhookLogDO>()
                .eq(SurveyWebhookLogDO::getSurveyId, survey.getId()).orderByAsc(SurveyWebhookLogDO::getId));
    }

    private static SurveyDO.Webhook buildWebhook(String id, SurveyWebhookPresetEnum preset) {
        return new SurveyDO.Webhook().setId(id).setName("推送").setPreset(preset.getPreset()).setEnabled(true)
                .setEvents(Arrays.asList(SurveyWebhookEventEnum.ANSWER_SUBMIT.getType(),
                        SurveyWebhookEventEnum.ANSWER_STATUS_CHANGE.getType()))
                .setUrl("https://1.1.1.1/hook").setSecret("SEC123");
    }

    private SurveyAnswerDO buildAnswer(boolean anonymous) {
        return SurveyTestData.buildAnswer(survey.getId(), SurveyAnswerStatusEnum.VALID).setId(randomLongId())
                .setChannelCode("team01").setExtValue("ext-1").setEndTime(EXACT_TIME).setAnonymous(anonymous);
    }

    private SurveyWebhookLogDO insertLog(Long answerId, SurveyWebhookLogStatusEnum status) {
        SurveyWebhookLogDO webhookLog = new SurveyWebhookLogDO().setSurveyId(survey.getId()).setWebhookId("w_1")
                .setPreset(SurveyWebhookPresetEnum.GENERIC.getPreset())
                .setEventType(SurveyWebhookEventEnum.ANSWER_SUBMIT.getType()).setAnswerId(answerId)
                .setRequestUrl("http://127.0.0.1/old").setRequestBody("{\"a\":1}")
                .setStatus(status.getStatus()).setSendCount(3)
                .setNextRetryTime(EXACT_TIME).setLastSendTime(EXACT_TIME);
        webhookLog.setCreator("");
        webhookLog.setCreateTime(EXACT_TIME);
        webhookLogMapper.insert(webhookLog);
        return webhookLog;
    }

}
