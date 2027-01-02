package cn.iocoder.yudao.module.survey.service.webhook;

import cn.hutool.core.io.IoUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.SecureUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.http.HttpUtils;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.survey.controller.admin.webhook.vo.SurveyWebhookLogPageReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.webhook.vo.SurveyWebhookTestReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.webhook.vo.SurveyWebhookTestRespVO;
import cn.iocoder.yudao.module.survey.dal.dataobject.answer.SurveyAnswerDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.webhook.SurveyWebhookLogDO;
import cn.iocoder.yudao.module.survey.dal.mysql.survey.SurveyMapper;
import cn.iocoder.yudao.module.survey.dal.mysql.webhook.SurveyWebhookLogMapper;
import cn.iocoder.yudao.module.survey.enums.answer.SurveyAnswerStatusEnum;
import cn.iocoder.yudao.module.survey.enums.webhook.SurveyWebhookEventEnum;
import cn.iocoder.yudao.module.survey.enums.webhook.SurveyWebhookLogStatusEnum;
import cn.iocoder.yudao.module.survey.enums.webhook.SurveyWebhookMethodEnum;
import cn.iocoder.yudao.module.survey.enums.webhook.SurveyWebhookPresetEnum;
import cn.iocoder.yudao.module.survey.framework.config.SurveyProperties;
import cn.iocoder.yudao.module.survey.service.survey.SurveyPermissionService;
import cn.iocoder.yudao.module.survey.service.survey.SurveyService;
import cn.iocoder.yudao.module.survey.service.survey.SurveyTestData;
import cn.iocoder.yudao.module.survey.service.webhook.bo.SurveyWebhookSendRespBO;
import cn.iocoder.yudao.module.survey.util.SurveyNetworkUtils;
import cn.iocoder.yudao.module.survey.util.SurveyWebhookUtils;
import com.sun.net.httpserver.HttpServer;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.springframework.context.annotation.Import;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import javax.sql.DataSource;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.randomLongId;
import static cn.iocoder.yudao.module.survey.enums.ErrorCodeConstants.*;
import static cn.iocoder.yudao.module.survey.service.survey.SurveyTestData.TENANT_ID;
import static cn.iocoder.yudao.module.survey.service.survey.SurveyTestData.mockActiveSurvey;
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
@Import({SurveyWebhookLogServiceImpl.class, SurveyProperties.class, SurveyTestData.TenantConfiguration.class})
public class SurveyWebhookLogServiceImplTest extends BaseDbUnitTest {

    private static final Long USER_ID = 1L;
    private static final LocalDateTime EXACT_TIME = LocalDateTime.of(2026, 12, 1, 10, 20, 35);
    private static final LocalDateTime DAY_TIME = LocalDateTime.of(2026, 12, 1, 0, 0);

    @MockitoSpyBean
    private SurveyWebhookLogServiceImpl webhookLogService;

    @Resource
    private SurveyWebhookLogMapper webhookLogMapper;
    @Resource
    private SurveyMapper surveyMapper;
    @Resource
    private DataSource dataSource;
    @Resource
    private SurveyProperties surveyProperties;

    @MockitoBean
    private SurveyPermissionService permissionService;
    @MockitoBean
    private SurveyService surveyService;

    /**
     * 当前用例的问卷，订阅了全部事件
     */
    private SurveyDO survey;

    private HttpServer server;
    /**
     * 放行本地服务的地址；只对当前线程生效
     */
    private MockedStatic<SurveyNetworkUtils> networkUtilsMock;
    /**
     * 桩收到的签名
     */
    private final List<String> signatures = new CopyOnWriteArrayList<>();
    /**
     * 桩收到的签名时间戳
     */
    private final List<String> timestamps = new CopyOnWriteArrayList<>();
    /**
     * 桩收到的请求方式
     */
    private final List<String> requestMethods = new CopyOnWriteArrayList<>();
    /**
     * 桩收到的请求体
     */
    private final List<String> requestBodies = new CopyOnWriteArrayList<>();
    /**
     * 桩收到的查询串，未解码
     */
    private final List<String> requestQueries = new CopyOnWriteArrayList<>();
    /**
     * 桩收到的请求体类型
     */
    private final List<String> contentTypes = new CopyOnWriteArrayList<>();
    private volatile int answerStatus = 200;
    private volatile String responseBody = "ok";
    /**
     * 桩收到请求后、响应前执行的动作，用于构造发送途中的并发
     */
    private volatile Runnable beforeAnswer = () -> {};

    @BeforeEach
    public void setUp() {
        TenantContextHolder.setTenantId(TENANT_ID);
        survey = SurveyTestData.buildSurvey().setId(randomLongId())
                .setWebhooks(Collections.singletonList(buildWebhook("w_1", SurveyWebhookPresetEnum.GENERIC)));
        when(permissionService.validateSurveyWritable(eq(survey.getId()), eq(USER_ID)))
                .thenReturn(survey);
        // 异步发送由 testSendWebhook_* 单独验证，此处只确认已提交
        doNothing().when(webhookLogService).sendWebhookAsync(anyLong());
        mockActiveSurvey(surveyService, surveyMapper);
    }

    @AfterEach
    public void tearDown() {
        if (server != null) {
            server.stop(0);
            networkUtilsMock.close();
        }
        surveyProperties.setWebhookAllowPrivateAddress(false);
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
        logs.forEach(item -> verify(webhookLogService).sendWebhookAsync(eq(item.getId())));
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
    public void testCreateWebhookLogList_delete() {
        // mock 数据：同一答卷已有提交事件的日志
        survey.getWebhooks().get(0).setEvents(Arrays.asList(SurveyWebhookEventEnum.ANSWER_SUBMIT.getType(),
                SurveyWebhookEventEnum.ANSWER_DELETE.getType()));
        SurveyAnswerDO answer = buildAnswer(false);
        webhookLogService.createWebhookLogList(survey, answer, SurveyWebhookEventEnum.ANSWER_SUBMIT, "create");

        // 调用：先清空，再写入删除事件
        webhookLogService.clearRequestBodyByAnswerId(answer.getId());
        webhookLogService.createWebhookLogList(survey, answer, SurveyWebhookEventEnum.ANSWER_DELETE, "delete");
        // 断言：提交事件已清空；删除事件等待发送，且不含渠道与外部参数
        List<SurveyWebhookLogDO> logs = getLogList();
        assertEquals(2, logs.size());
        assertEquals("{}", logs.get(0).getRequestBody());
        assertEquals(SurveyWebhookLogStatusEnum.FAILED.getStatus(), logs.get(0).getStatus());
        SurveyWebhookLogDO deleteLog = logs.get(1);
        assertEquals(SurveyWebhookEventEnum.ANSWER_DELETE.getType(), deleteLog.getEventType());
        assertEquals(SurveyWebhookLogStatusEnum.PENDING.getStatus(), deleteLog.getStatus());
        assertTrue(deleteLog.getRequestBody().contains("deletedAt"));
        assertFalse(deleteLog.getRequestBody().contains("team01"));
        assertFalse(deleteLog.getRequestBody().contains("ext-1"));
    }

    @Test
    public void testCreateWebhookLogList_rejected() {
        // mock 方法：线程池已满
        doThrow(new TaskRejectedException("已满")).when(webhookLogService).sendWebhookAsync(anyLong());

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
    public void testDeleteWebhookLogListByAnswerId() {
        // mock 数据：答卷 1 的日志，其中 1 条已被逻辑删除；其它答卷与其它租户的日志
        insertLog(1L, SurveyWebhookLogStatusEnum.SUCCESS);
        SurveyWebhookLogDO deletedLog = insertLog(1L, SurveyWebhookLogStatusEnum.FAILED);
        webhookLogMapper.deleteById(deletedLog.getId());
        SurveyWebhookLogDO otherLog = insertLog(2L, SurveyWebhookLogStatusEnum.SUCCESS);
        SurveyWebhookLogDO otherTenantLog = TenantUtils.execute(SurveyTestData.OTHER_TENANT_ID,
                () -> insertLog(1L, SurveyWebhookLogStatusEnum.SUCCESS));

        // 调用
        webhookLogService.deleteWebhookLogListByAnswerId(1L);
        // 断言：物理删除，只剩其它答卷与其它租户的日志
        assertEquals(Arrays.asList(otherLog.getId(), otherTenantLog.getId()), new JdbcTemplate(dataSource)
                .queryForList("SELECT id FROM survey_webhook_log ORDER BY id", Long.class));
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
        // 断言：按编号倒序，包含请求体，保留实际时间
        assertEquals(2, pageResult.getTotal());
        assertEquals(Arrays.asList(second.getId(), first.getId()),
                convertList(pageResult.getList(), SurveyWebhookLogDO::getId));
        assertEquals(second.getRequestBody(), pageResult.getList().get(0).getRequestBody());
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
        verify(webhookLogService).sendWebhookAsync(eq(webhookLog.getId()));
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
        verify(webhookLogService, never()).sendWebhookAsync(anyLong());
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
        verify(webhookLogService, never()).sendWebhookAsync(anyLong());
    }

    @Test
    public void testTestWebhook_savedConfig() {
        // mock 数据
        survey.getWebhooks().get(0).setMethod(SurveyWebhookMethodEnum.GET.getMethod());
        // 准备参数：请求方式、地址、密钥都不填
        SurveyWebhookTestReqVO reqVO = new SurveyWebhookTestReqVO().setSurveyId(survey.getId()).setWebhookId("w_1")
                .setPreset(SurveyWebhookPresetEnum.GENERIC.getPreset());
        // mock 方法
        doReturn(new SurveyWebhookSendRespBO().setHttpStatus(500).setErrorMessage("HTTP 状态码 500").setResponseBody("error"))
                .when(webhookLogService).sendRequest(any(), any(), any(), any(), any(), any(), any());

        // 调用
        SurveyWebhookTestRespVO respVO = webhookLogService.testWebhook(reqVO, USER_ID);
        // 断言：取已保存的请求方式、地址与密钥，且不写入投递日志
        assertFalse(respVO.getSuccess());
        assertEquals(500, respVO.getHttpStatus());
        assertEquals("HTTP 状态码 500；error", respVO.getMessage());
        verify(webhookLogService).sendRequest(eq(SurveyWebhookPresetEnum.GENERIC.getPreset()),
                eq("GET"), eq("https://1.1.1.1/hook"), eq("SEC123"), anyString(), anyString(), anyString());
        assertTrue(getLogList().isEmpty());

        // 调用：填写了请求方式
        webhookLogService.testWebhook(reqVO.setMethod(SurveyWebhookMethodEnum.POST.getMethod()), USER_ID);
        // 断言：使用填写的值
        verify(webhookLogService).sendRequest(eq(SurveyWebhookPresetEnum.GENERIC.getPreset()),
                eq("POST"), eq("https://1.1.1.1/hook"), eq("SEC123"), anyString(), anyString(), anyString());
    }

    @Test
    public void testTestWebhook_responseTruncated() {
        // 准备参数
        SurveyWebhookTestReqVO reqVO = new SurveyWebhookTestReqVO().setSurveyId(survey.getId()).setWebhookId("w_1")
                .setPreset(SurveyWebhookPresetEnum.GENERIC.getPreset());
        String body = StrUtil.repeat('a', 5000);

        // mock 方法：推送成功
        doReturn(new SurveyWebhookSendRespBO().setSuccess(true).setHttpStatus(200).setResponseBody(body))
                .when(webhookLogService).sendRequest(any(), any(), any(), any(), any(), any(), any());

        // 调用，并断言：只返回摘要
        assertEquals(StrUtil.repeat('a', 200), webhookLogService.testWebhook(reqVO, USER_ID).getMessage());

        // mock 方法：推送失败
        doReturn(new SurveyWebhookSendRespBO().setHttpStatus(500).setErrorMessage("HTTP 状态码 500").setResponseBody(body))
                .when(webhookLogService).sendRequest(any(), any(), any(), any(), any(), any(), any());

        // 调用，并断言：错误信息与摘要
        assertEquals("HTTP 状态码 500；" + StrUtil.repeat('a', 200),
                webhookLogService.testWebhook(reqVO, USER_ID).getMessage());
    }

    @Test
    public void testTestWebhook_private() {
        // 准备参数
        SurveyWebhookTestReqVO reqVO = new SurveyWebhookTestReqVO().setSurveyId(survey.getId())
                .setPreset(SurveyWebhookPresetEnum.GENERIC.getPreset()).setUrl("http://10.0.0.1/hook");
        // mock 方法
        doReturn(new SurveyWebhookSendRespBO().setHttpStatus(404).setErrorMessage("HTTP 状态码 404").setResponseBody("nginx"))
                .when(webhookLogService).sendRequest(any(), any(), any(), any(), any(), any(), any());

        // 调用，并断言异常：默认不允许推送到私网
        assertServiceException(() -> webhookLogService.testWebhook(reqVO, USER_ID),
                WEBHOOK_URL_INVALID, "不能指向内网或本机地址");
        verify(webhookLogService, never()).sendRequest(any(), any(), any(), any(), any(), any(), any());

        // mock 方法：允许推送到私网
        surveyProperties.setWebhookAllowPrivateAddress(true);

        // 调用
        SurveyWebhookTestRespVO respVO = webhookLogService.testWebhook(reqVO, USER_ID);
        // 断言：失败时不带响应内容
        assertEquals(404, respVO.getHttpStatus());
        assertEquals("HTTP 状态码 404", respVO.getMessage());

        // 调用，并断言异常：回环地址与云主机元数据仍然禁止
        for (String url : Arrays.asList("http://127.0.0.1/hook", "http://169.254.169.254/latest/meta-data")) {
            assertServiceException(() -> webhookLogService.testWebhook(reqVO.setUrl(url), USER_ID),
                    WEBHOOK_URL_INVALID, "不能指向内网或本机地址");
        }
    }

    @Test
    public void testSendRequest_intranet() {
        // 准备参数：保存后才禁止的地址，发送前同样校验
        surveyProperties.setWebhookAllowPrivateAddress(true);

        // 调用
        SurveyWebhookSendRespBO result = webhookLogService.sendRequest(SurveyWebhookPresetEnum.GENERIC.getPreset(),
                SurveyWebhookMethodEnum.POST.getMethod(), "http://127.0.0.1/hook", null, "1", "TEST", "{}");
        // 断言
        assertFalse(result.getSuccess());
        assertNull(result.getHttpStatus());
        assertEquals("推送地址不合法：不能指向内网或本机地址", result.getErrorMessage());
    }

    @Test
    public void testSendRequest_responseLimit() throws IOException {
        // mock 方法
        startServer();
        // mock 数据：响应超过读取上限
        responseBody = StrUtil.repeat('a', 100 * 1024);

        // 调用
        SurveyWebhookSendRespBO result = webhookLogService.sendRequest(SurveyWebhookPresetEnum.GENERIC.getPreset(),
                SurveyWebhookMethodEnum.POST.getMethod(), buildServerWebhook(SurveyWebhookPresetEnum.GENERIC).getUrl(),
                null, "1", "TEST", "{}");
        // 断言：只读取 8 KB
        assertTrue(result.getSuccess());
        assertEquals(8 * 1024, result.getResponseBody().length());
    }

    @Test
    public void testSendWebhook_success() throws IOException {
        // mock 方法
        startServer();
        // mock 数据
        SurveyWebhookLogDO webhookLog = createLog(SurveyWebhookPresetEnum.GENERIC, SurveyWebhookLogStatusEnum.PENDING, 0);

        // 调用
        webhookLogService.sendWebhook(webhookLog.getId());
        // 断言
        SurveyWebhookLogDO dbLog = webhookLogMapper.selectById(webhookLog.getId());
        assertEquals(SurveyWebhookLogStatusEnum.SUCCESS.getStatus(), dbLog.getStatus());
        assertEquals(1, dbLog.getSendCount());
        assertEquals(200, dbLog.getHttpStatus());
        assertEquals("ok", dbLog.getResponseBody());
        assertNull(dbLog.getErrorMessage());
        assertNull(dbLog.getNextRetryTime());
        assertNotNull(dbLog.getLastSendTime());
        assertEquals(Collections.singletonList("{\"a\":1}"), requestBodies);
        assertEquals(Collections.singletonList("POST"), requestMethods);
        assertTrue(signatures.get(0).startsWith("sha256="));
    }

    @Test
    public void testSendWebhook_put() throws IOException {
        // mock 方法
        startServer();
        // mock 数据
        SurveyWebhookLogDO webhookLog = createLog(SurveyWebhookPresetEnum.GENERIC, SurveyWebhookLogStatusEnum.PENDING, 0);
        updateWebhooks(webhookLog, Collections.singletonList(buildServerWebhook(SurveyWebhookPresetEnum.GENERIC)
                .setMethod(SurveyWebhookMethodEnum.PUT.getMethod())));

        // 调用
        webhookLogService.sendWebhook(webhookLog.getId());
        // 断言：以 PUT 发送，请求体与签名同 POST
        assertEquals(SurveyWebhookLogStatusEnum.SUCCESS.getStatus(),
                webhookLogMapper.selectById(webhookLog.getId()).getStatus());
        assertEquals(Collections.singletonList("PUT"), requestMethods);
        assertEquals(Collections.singletonList("{\"a\":1}"), requestBodies);
        assertEquals("sha256=" + SecureUtil.hmacSha256("SEC123").digestHex(timestamps.get(0) + ".{\"a\":1}"),
                signatures.get(0));
    }

    @Test
    public void testSendWebhook_get() throws IOException {
        // mock 方法
        startServer();
        // mock 数据：载荷含空格、加号、百分号与中文等需要编码的字符
        String payload = "{\"action\":\"create\",\"answers\":{\"q_1\":\"a+b & c=d %25 100% #中文/?\"}}";
        SurveyWebhookLogDO webhookLog = createLog(SurveyWebhookPresetEnum.GENERIC, SurveyWebhookLogStatusEnum.PENDING, 0);
        webhookLogMapper.updateById(new SurveyWebhookLogDO().setId(webhookLog.getId()).setRequestBody(payload));
        SurveyDO.Webhook webhook = buildServerWebhook(SurveyWebhookPresetEnum.GENERIC)
                .setMethod(SurveyWebhookMethodEnum.GET.getMethod());
        updateWebhooks(webhookLog, Collections.singletonList(webhook.setUrl(webhook.getUrl() + "?token=x%2By")));

        // 调用
        webhookLogService.sendWebhook(webhookLog.getId());
        // 断言：以 GET 发送，没有请求体，原有参数不变
        assertEquals(SurveyWebhookLogStatusEnum.SUCCESS.getStatus(),
                webhookLogMapper.selectById(webhookLog.getId()).getStatus());
        assertEquals(Collections.singletonList("GET"), requestMethods);
        assertEquals(Collections.singletonList(""), requestBodies);
        assertEquals("x+y", getQueryParam("token"));
        assertEquals(String.valueOf(webhookLog.getId()), getQueryParam("deliveryId"));
        assertEquals("create", getQueryParam("action"));
        // 断言：接收方解码后的载荷与原文一致，可以验签
        assertEquals(payload, getQueryParam("payload"));
        assertEquals("sha256=" + SecureUtil.hmacSha256("SEC123").digestHex(timestamps.get(0) + "." + payload),
                signatures.get(0));
    }

    @Test
    public void testSendWebhook_getTooLong() throws IOException {
        // mock 方法
        startServer();
        // mock 数据：拼接载荷后超过 2048 个字符
        SurveyWebhookLogDO webhookLog = createLog(SurveyWebhookPresetEnum.GENERIC, SurveyWebhookLogStatusEnum.PENDING, 0);
        webhookLogMapper.updateById(new SurveyWebhookLogDO().setId(webhookLog.getId())
                .setRequestBody("{\"answerId\":2048,\"answers\":{\"q_1\":\"" + StrUtil.repeat('a', 2048) + "\"}}"));
        updateWebhooks(webhookLog, Collections.singletonList(buildServerWebhook(SurveyWebhookPresetEnum.GENERIC)
                .setMethod(SurveyWebhookMethodEnum.GET.getMethod())));

        // 调用
        webhookLogService.sendWebhook(webhookLog.getId());
        // 断言：省略载荷，只保留核心字段
        assertEquals("2048", getQueryParam("answerId"));
        assertNull(getQueryParam("payload"));
    }

    @Test
    public void testSendWebhook_failure() throws IOException {
        // mock 方法
        startServer();
        // mock 数据
        answerStatus = 500;
        SurveyWebhookLogDO webhookLog = createLog(SurveyWebhookPresetEnum.GENERIC, SurveyWebhookLogStatusEnum.PENDING, 0);

        // 调用，并断言：第 1 次失败，30 秒后重试
        webhookLogService.sendWebhook(webhookLog.getId());
        assertRetry(webhookLog.getId(), 1, 30);

        // 调用，并断言：第 2 次失败，120 秒后重试
        webhookLogService.sendWebhook(webhookLog.getId());
        assertRetry(webhookLog.getId(), 2, 120);

        // 调用：第 3 次失败
        webhookLogService.sendWebhook(webhookLog.getId());
        // 断言：不再重试
        SurveyWebhookLogDO dbLog = webhookLogMapper.selectById(webhookLog.getId());
        assertEquals(SurveyWebhookLogStatusEnum.FAILED.getStatus(), dbLog.getStatus());
        assertEquals(3, dbLog.getSendCount());
        assertEquals("HTTP 状态码 500", dbLog.getErrorMessage());
        assertNull(dbLog.getNextRetryTime());
        assertEquals(3, requestBodies.size());
    }

    @Test
    public void testSendWebhook_redirect() throws IOException {
        // mock 方法
        startServer();
        // mock 数据
        answerStatus = 302;
        SurveyWebhookLogDO webhookLog = createLog(SurveyWebhookPresetEnum.GENERIC, SurveyWebhookLogStatusEnum.PENDING, 0);

        // 调用
        webhookLogService.sendWebhook(webhookLog.getId());
        // 断言：不跟随重定向
        assertEquals(302, webhookLogMapper.selectById(webhookLog.getId()).getHttpStatus());
        assertEquals(1, requestBodies.size());
    }

    @Test
    public void testSendWebhook_urlInvalid() throws IOException {
        // mock 方法
        startServer();
        // mock 数据：地址中带有账号密码
        SurveyWebhookLogDO webhookLog = createLog(SurveyWebhookPresetEnum.GENERIC, SurveyWebhookLogStatusEnum.PENDING, 0);
        SurveyDO.Webhook webhook = buildServerWebhook(SurveyWebhookPresetEnum.GENERIC);
        updateWebhooks(webhookLog, Collections.singletonList(
                webhook.setUrl(webhook.getUrl().replace("http://", "http://user:pwd@"))));

        // 调用
        webhookLogService.sendWebhook(webhookLog.getId());
        // 断言：没有请求对方，并记录原因
        assertEquals("推送地址不合法：不能包含账号密码", webhookLogMapper.selectById(webhookLog.getId()).getErrorMessage());
        assertTrue(requestBodies.isEmpty());
    }

    @Test
    public void testSendWebhook_robotError() throws IOException {
        // mock 方法
        startServer();
        // mock 数据：平台出错时 HTTP 状态码仍为 200
        responseBody = "{\"errcode\":93000}";
        SurveyWebhookLogDO webhookLog = createLog(SurveyWebhookPresetEnum.WECOM, SurveyWebhookLogStatusEnum.PENDING, 0);

        // 调用
        webhookLogService.sendWebhook(webhookLog.getId());
        // 断言
        SurveyWebhookLogDO dbLog = webhookLogMapper.selectById(webhookLog.getId());
        assertEquals(SurveyWebhookLogStatusEnum.PENDING.getStatus(), dbLog.getStatus());
        assertEquals("平台返回码 93000", dbLog.getErrorMessage());
    }

    @Test
    public void testSendRequest_urlEncoded() throws IOException {
        // mock 方法
        startServer();
        // 准备参数：地址中带有已编码的 +、/、=，与钉钉签名一致
        String query = "access_token=1&sign=a%2Bb%2Fc%3D";
        String url = "http://127.0.0.1:" + server.getAddress().getPort() + "/hook?" + query;

        // 调用
        webhookLogService.sendRequest(SurveyWebhookPresetEnum.DINGTALK.getPreset(),
                SurveyWebhookMethodEnum.POST.getMethod(), url, null, "1", "TEST", "{}");
        // 断言：参数解码后不变，且请求体类型为 JSON
        assertEquals(HttpUtils.decodeUtf8(query), HttpUtils.decodeUtf8(requestQueries.get(0)));
        assertTrue(contentTypes.get(0).startsWith("application/json"));
    }

    @Test
    public void testSendWebhook_longResponse() throws IOException {
        // mock 方法
        startServer();
        // mock 数据：响应超过字段长度
        responseBody = StrUtil.repeat('a', 5000);
        SurveyWebhookLogDO webhookLog = createLog(SurveyWebhookPresetEnum.GENERIC, SurveyWebhookLogStatusEnum.PENDING, 0);

        // 调用
        webhookLogService.sendWebhook(webhookLog.getId());
        // 断言：截断后正常回写
        SurveyWebhookLogDO dbLog = webhookLogMapper.selectById(webhookLog.getId());
        assertEquals(SurveyWebhookLogStatusEnum.SUCCESS.getStatus(), dbLog.getStatus());
        assertTrue(dbLog.getResponseBody().length() <= 1000);
    }

    @Test
    public void testSendWebhook_webhookChanged() throws IOException {
        // mock 方法
        startServer();
        // mock 数据：订阅已停用、渠道预设已变更、订阅已删除
        SurveyWebhookLogDO disabledLog = createLog(SurveyWebhookPresetEnum.GENERIC, SurveyWebhookLogStatusEnum.PENDING, 0);
        updateWebhooks(disabledLog, Collections.singletonList(
                buildServerWebhook(SurveyWebhookPresetEnum.GENERIC).setEnabled(false)));
        SurveyWebhookLogDO presetLog = createLog(SurveyWebhookPresetEnum.GENERIC, SurveyWebhookLogStatusEnum.PENDING, 0);
        updateWebhooks(presetLog, Collections.singletonList(buildServerWebhook(SurveyWebhookPresetEnum.WECOM)));
        SurveyWebhookLogDO deletedLog = createLog(SurveyWebhookPresetEnum.GENERIC, SurveyWebhookLogStatusEnum.PENDING, 0);
        updateWebhooks(deletedLog, Collections.emptyList());

        // 调用
        webhookLogService.sendWebhook(disabledLog.getId());
        webhookLogService.sendWebhook(presetLog.getId());
        webhookLogService.sendWebhook(deletedLog.getId());
        // 断言：直接置为失败，没有请求对方
        assertFailed(disabledLog.getId(), "订阅已删除或停用");
        assertFailed(presetLog.getId(), "订阅的渠道预设已变更");
        assertFailed(deletedLog.getId(), "订阅已删除或停用");
        assertTrue(requestBodies.isEmpty());
    }

    @Test
    public void testSendWebhook_answerDeleted() throws IOException {
        // mock 方法
        startServer();
        // mock 数据：请求体已清空
        SurveyWebhookLogDO webhookLog = createLog(SurveyWebhookPresetEnum.GENERIC, SurveyWebhookLogStatusEnum.PENDING, 0);
        clearRequestBody();

        // 调用
        webhookLogService.sendWebhook(webhookLog.getId());
        webhookLogService.sendWebhook(-1L);
        // 断言
        assertFailed(webhookLog.getId(), "答卷已删除");
        assertTrue(requestBodies.isEmpty());
    }

    @Test
    public void testSendWebhook_answerDeletedWhileSending() throws IOException {
        // mock 方法
        startServer();
        for (int status : new int[]{200, 500}) {
            // mock 数据：发送途中答卷被删除
            requestBodies.clear();
            answerStatus = status;
            SurveyWebhookLogDO webhookLog = createLog(SurveyWebhookPresetEnum.GENERIC,
                    SurveyWebhookLogStatusEnum.PENDING, 0);
            beforeAnswer = () -> TenantUtils.execute(TENANT_ID, this::clearRequestBody);

            // 调用
            webhookLogService.sendWebhook(webhookLog.getId());
            // 断言：成功、失败的结果都不覆盖终止状态
            assertFailed(webhookLog.getId(), "答卷已删除");
            assertEquals(1, requestBodies.size());

            // 调用，并断言：补偿任务不再发送
            assertEquals(0, webhookLogService.retryWebhookList());
            assertEquals(1, requestBodies.size());
        }
    }

    @Test
    public void testSendWebhook_staleResult() throws IOException {
        // mock 方法
        startServer();
        // mock 数据：响应过慢，途中已被补偿任务重新抢占，发送次数变为 2
        SurveyWebhookLogDO webhookLog = createLog(SurveyWebhookPresetEnum.GENERIC, SurveyWebhookLogStatusEnum.PENDING, 0);
        beforeAnswer = () -> TenantUtils.execute(TENANT_ID, () -> {
            webhookLogMapper.updateById(new SurveyWebhookLogDO().setId(webhookLog.getId()).setSendCount(2));
        });

        // 调用
        webhookLogService.sendWebhook(webhookLog.getId());
        // 断言：旧的结果不覆盖
        SurveyWebhookLogDO dbLog = webhookLogMapper.selectById(webhookLog.getId());
        assertEquals(SurveyWebhookLogStatusEnum.SENDING.getStatus(), dbLog.getStatus());
        assertEquals(2, dbLog.getSendCount());
        assertNull(dbLog.getHttpStatus());
    }

    @Test
    public void testRetryWebhookList() throws IOException {
        // mock 方法
        startServer();
        // mock 数据
        LocalDateTime now = LocalDateTime.now();
        SurveyWebhookLogDO dueLog = createLog(SurveyWebhookPresetEnum.GENERIC, SurveyWebhookLogStatusEnum.PENDING, 1);
        updateTime(dueLog, now.minusSeconds(1), now.minusMinutes(1)); // 到达重试时间
        SurveyWebhookLogDO waitingLog = createLog(SurveyWebhookPresetEnum.GENERIC, SurveyWebhookLogStatusEnum.PENDING, 1);
        updateTime(waitingLog, now.plusMinutes(1), now.minusMinutes(1)); // 未到重试时间
        SurveyWebhookLogDO sendingLog = createLog(SurveyWebhookPresetEnum.GENERIC, SurveyWebhookLogStatusEnum.SENDING, 1);
        updateTime(sendingLog, null, now.minusSeconds(10)); // 发送中，未超时
        SurveyWebhookLogDO timeoutLog = createLog(SurveyWebhookPresetEnum.GENERIC, SurveyWebhookLogStatusEnum.SENDING, 1);
        updateTime(timeoutLog, null, now.minusMinutes(2)); // 发送中，已超时
        SurveyWebhookLogDO crashedLog = createLog(SurveyWebhookPresetEnum.GENERIC, SurveyWebhookLogStatusEnum.SENDING, 3);
        updateTime(crashedLog, null, now.minusMinutes(2)); // 第 3 次发送时宕机
        createLog(SurveyWebhookPresetEnum.GENERIC, SurveyWebhookLogStatusEnum.FAILED, 3); // 已失败

        // 调用
        int count = webhookLogService.retryWebhookList();
        // 断言：发送到期与超时的
        assertEquals(3, count);
        assertEquals(2, requestBodies.size());
        for (SurveyWebhookLogDO webhookLog : Arrays.asList(dueLog, timeoutLog)) {
            SurveyWebhookLogDO dbLog = webhookLogMapper.selectById(webhookLog.getId());
            assertEquals(SurveyWebhookLogStatusEnum.SUCCESS.getStatus(), dbLog.getStatus());
            assertEquals(2, dbLog.getSendCount());
        }
        // 断言：次数已用完的置为失败，其余保持不变
        assertFailed(crashedLog.getId(), "发送过程中断");
        assertEquals(1, webhookLogMapper.selectById(waitingLog.getId()).getSendCount());
        assertEquals(1, webhookLogMapper.selectById(sendingLog.getId()).getSendCount());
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
        webhookLog.setCreateTime(EXACT_TIME);
        webhookLogMapper.insert(webhookLog);
        return webhookLog;
    }

    /**
     * 启动接收推送的本地服务
     */
    private void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/", exchange -> {
            String signature = exchange.getRequestHeaders().getFirst("X-Survey-Signature");
            signatures.add(signature != null ? signature : "");
            timestamps.add(String.valueOf(exchange.getRequestHeaders().getFirst("X-Survey-Timestamp")));
            requestMethods.add(exchange.getRequestMethod());
            requestBodies.add(IoUtil.readUtf8(exchange.getRequestBody()));
            requestQueries.add(String.valueOf(exchange.getRequestURI().getRawQuery()));
            contentTypes.add(String.valueOf(exchange.getRequestHeaders().getFirst("Content-Type")));
            beforeAnswer.run();
            byte[] body = responseBody.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Location", "/redirect");
            exchange.sendResponseHeaders(answerStatus, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
        // 单测没有公网服务，将本地服务视为公网地址
        networkUtilsMock = mockStatic(SurveyNetworkUtils.class, CALLS_REAL_METHODS);
        networkUtilsMock.when(() -> SurveyNetworkUtils.isPublicAddress(any())).thenReturn(true);
    }

    /**
     * 获得桩收到的第一个请求的查询参数，已解码；没有该参数时返回 null
     */
    private String getQueryParam(String name) {
        for (String param : requestQueries.get(0).split("&")) {
            if (param.startsWith(name + "=")) {
                return HttpUtils.decodeUtf8(param.substring(name.length() + 1));
            }
        }
        return null;
    }

    private void assertRetry(Long id, int sendCount, int delaySeconds) {
        SurveyWebhookLogDO dbLog = webhookLogMapper.selectById(id);
        assertEquals(SurveyWebhookLogStatusEnum.PENDING.getStatus(), dbLog.getStatus());
        assertEquals(sendCount, dbLog.getSendCount());
        assertEquals("HTTP 状态码 500", dbLog.getErrorMessage());
        LocalDateTime now = LocalDateTime.now();
        assertTrue(dbLog.getNextRetryTime().isAfter(now));
        assertFalse(dbLog.getNextRetryTime().isAfter(now.plusSeconds(delaySeconds + 1)));
    }

    private void assertFailed(Long id, String errorMessage) {
        SurveyWebhookLogDO dbLog = webhookLogMapper.selectById(id);
        assertEquals(SurveyWebhookLogStatusEnum.FAILED.getStatus(), dbLog.getStatus());
        assertEquals(errorMessage, dbLog.getErrorMessage());
        assertNull(dbLog.getNextRetryTime());
    }

    /**
     * 模拟删除答卷时对投递日志的处理
     */
    private void clearRequestBody() {
        webhookLogMapper.updateRequestBodyByAnswerId(1L, SurveyWebhookUtils.EMPTY_PAYLOAD);
        webhookLogMapper.updateFailedByAnswerId(1L, SurveyWebhookUtils.ANSWER_DELETED_MESSAGE);
    }

    private void updateTime(SurveyWebhookLogDO webhookLog, LocalDateTime nextRetryTime, LocalDateTime lastSendTime) {
        webhookLogMapper.updateById(new SurveyWebhookLogDO().setId(webhookLog.getId())
                .setNextRetryTime(nextRetryTime).setLastSendTime(lastSendTime));
    }

    private void updateWebhooks(SurveyWebhookLogDO webhookLog, List<SurveyDO.Webhook> webhooks) {
        surveyMapper.updateById(new SurveyDO().setId(webhookLog.getSurveyId()).setWebhooks(webhooks));
    }

    private SurveyWebhookLogDO createLog(SurveyWebhookPresetEnum preset, SurveyWebhookLogStatusEnum status,
                                         int sendCount) {
        SurveyDO survey = SurveyTestData.buildSurvey().setWebhooks(Collections.singletonList(buildServerWebhook(preset)));
        surveyMapper.insert(survey);
        SurveyWebhookLogDO webhookLog = new SurveyWebhookLogDO().setSurveyId(survey.getId()).setWebhookId("w_1")
                .setPreset(preset.getPreset()).setEventType(SurveyWebhookEventEnum.ANSWER_SUBMIT.getType()).setAnswerId(1L)
                .setRequestUrl("http://127.0.0.1/***").setRequestBody("{\"a\":1}")
                .setStatus(status.getStatus()).setSendCount(sendCount);
        webhookLogMapper.insert(webhookLog);
        return webhookLog;
    }

    private SurveyDO.Webhook buildServerWebhook(SurveyWebhookPresetEnum preset) {
        return new SurveyDO.Webhook().setId("w_1").setName("推送").setPreset(preset.getPreset()).setEnabled(true)
                .setEvents(Collections.singletonList(SurveyWebhookEventEnum.ANSWER_SUBMIT.getType()))
                .setUrl("http://127.0.0.1:" + server.getAddress().getPort() + "/hook").setSecret("SEC123");
    }

}
