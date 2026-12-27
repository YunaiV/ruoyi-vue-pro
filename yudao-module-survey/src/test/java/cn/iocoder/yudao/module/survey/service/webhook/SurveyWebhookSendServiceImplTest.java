package cn.iocoder.yudao.module.survey.service.webhook;

import cn.hutool.core.io.IoUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.http.HttpUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.webhook.SurveyWebhookLogDO;
import cn.iocoder.yudao.module.survey.dal.mysql.survey.SurveyMapper;
import cn.iocoder.yudao.module.survey.dal.mysql.webhook.SurveyWebhookLogMapper;
import cn.iocoder.yudao.module.survey.enums.webhook.SurveyWebhookEventEnum;
import cn.iocoder.yudao.module.survey.enums.webhook.SurveyWebhookLogStatusEnum;
import cn.iocoder.yudao.module.survey.enums.webhook.SurveyWebhookPresetEnum;
import cn.iocoder.yudao.module.survey.service.survey.SurveyTestData;
import cn.iocoder.yudao.module.survey.util.SurveyWebhookUtils;
import com.sun.net.httpserver.HttpServer;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.mockito.Mockito;
import org.springframework.context.annotation.Import;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static cn.iocoder.yudao.module.survey.service.survey.SurveyTestData.TENANT_ID;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;

/**
 * {@link SurveyWebhookSendServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import({SurveyWebhookSendServiceImpl.class, SurveyTestData.TenantConfiguration.class})
public class SurveyWebhookSendServiceImplTest extends BaseDbUnitTest {

    @Resource
    private SurveyWebhookSendServiceImpl webhookSendService;

    @Resource
    private SurveyWebhookLogMapper webhookLogMapper;
    @Resource
    private SurveyMapper surveyMapper;

    private HttpServer server;
    private MockedStatic<SurveyWebhookUtils> webhookUtilsMock;
    /**
     * 桩收到的签名
     */
    private final List<String> signatures = new CopyOnWriteArrayList<>();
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
    public void setUp() throws IOException {
        TenantContextHolder.setTenantId(TENANT_ID);
        // 桩监听在回环地址，放开内网限制
        webhookUtilsMock = Mockito.mockStatic(SurveyWebhookUtils.class, Mockito.CALLS_REAL_METHODS);
        webhookUtilsMock.when(() -> SurveyWebhookUtils.isForbiddenAddress(any())).thenReturn(false);
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/", exchange -> {
            String signature = exchange.getRequestHeaders().getFirst("X-Survey-Signature");
            signatures.add(signature != null ? signature : "");
            requestBodies.add(IoUtil.readUtf8(exchange.getRequestBody()));
            requestQueries.add(String.valueOf(exchange.getRequestURI().getRawQuery()));
            contentTypes.add(exchange.getRequestHeaders().getFirst("Content-Type"));
            beforeAnswer.run();
            byte[] body = responseBody.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Location", "/redirect");
            exchange.sendResponseHeaders(answerStatus, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
    }

    @AfterEach
    public void tearDown() {
        server.stop(0);
        webhookUtilsMock.close();
        TenantContextHolder.clear();
    }

    @Test
    public void testSendWebhook_success() {
        // mock 数据
        SurveyWebhookLogDO webhookLog = createLog(SurveyWebhookPresetEnum.GENERIC, SurveyWebhookLogStatusEnum.PENDING, 0);

        // 调用
        webhookSendService.sendWebhook(webhookLog.getId());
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
        assertTrue(signatures.get(0).startsWith("sha256="));
    }

    @Test
    public void testSendWebhook_failure() {
        // mock 数据
        answerStatus = 500;
        SurveyWebhookLogDO webhookLog = createLog(SurveyWebhookPresetEnum.GENERIC, SurveyWebhookLogStatusEnum.PENDING, 0);

        // 调用，并断言：第 1 次失败，30 秒后重试
        webhookSendService.sendWebhook(webhookLog.getId());
        assertRetry(webhookLog.getId(), 1, 30);

        // 调用，并断言：第 2 次失败，120 秒后重试
        webhookSendService.sendWebhook(webhookLog.getId());
        assertRetry(webhookLog.getId(), 2, 120);

        // 调用：第 3 次失败
        webhookSendService.sendWebhook(webhookLog.getId());
        // 断言：不再重试
        SurveyWebhookLogDO dbLog = webhookLogMapper.selectById(webhookLog.getId());
        assertEquals(SurveyWebhookLogStatusEnum.FAILED.getStatus(), dbLog.getStatus());
        assertEquals(3, dbLog.getSendCount());
        assertEquals("HTTP 状态码 500", dbLog.getErrorMessage());
        assertNull(dbLog.getNextRetryTime());
        assertEquals(3, requestBodies.size());
    }

    @Test
    public void testSendWebhook_redirect() {
        // mock 数据
        answerStatus = 302;
        SurveyWebhookLogDO webhookLog = createLog(SurveyWebhookPresetEnum.GENERIC, SurveyWebhookLogStatusEnum.PENDING, 0);

        // 调用
        webhookSendService.sendWebhook(webhookLog.getId());
        // 断言：不跟随重定向
        assertEquals(302, webhookLogMapper.selectById(webhookLog.getId()).getHttpStatus());
        assertEquals(1, requestBodies.size());
    }

    @Test
    public void testSendWebhook_forbidden() {
        // mock 方法：恢复内网限制
        webhookUtilsMock.when(() -> SurveyWebhookUtils.isForbiddenAddress(any())).thenCallRealMethod();
        // mock 数据
        SurveyWebhookLogDO webhookLog = createLog(SurveyWebhookPresetEnum.GENERIC, SurveyWebhookLogStatusEnum.PENDING, 0);

        // 调用
        webhookSendService.sendWebhook(webhookLog.getId());
        // 断言：没有请求对方，并记录原因
        assertEquals("不允许访问内网或保留地址", webhookLogMapper.selectById(webhookLog.getId()).getErrorMessage());
        assertTrue(requestBodies.isEmpty());
    }

    @Test
    public void testSendWebhook_robotError() {
        // mock 数据：平台出错时 HTTP 状态码仍为 200
        responseBody = "{\"errcode\":93000}";
        SurveyWebhookLogDO webhookLog = createLog(SurveyWebhookPresetEnum.WECOM, SurveyWebhookLogStatusEnum.PENDING, 0);

        // 调用
        webhookSendService.sendWebhook(webhookLog.getId());
        // 断言
        SurveyWebhookLogDO dbLog = webhookLogMapper.selectById(webhookLog.getId());
        assertEquals(SurveyWebhookLogStatusEnum.PENDING.getStatus(), dbLog.getStatus());
        assertEquals("平台返回码 93000", dbLog.getErrorMessage());
    }

    @Test
    public void testSendRequest_urlEncoded() {
        // 准备参数：地址中带有已编码的 +、/、=，与钉钉签名一致
        String query = "access_token=1&sign=a%2Bb%2Fc%3D";
        String url = "http://127.0.0.1:" + server.getAddress().getPort() + "/hook?" + query;

        // 调用
        webhookSendService.sendRequest(SurveyWebhookPresetEnum.DINGTALK.getPreset(), url, null, "1", "TEST", "{}");
        // 断言：参数解码后不变，且请求体类型为 JSON
        assertEquals(HttpUtils.decodeUtf8(query), HttpUtils.decodeUtf8(requestQueries.get(0)));
        assertTrue(contentTypes.get(0).startsWith("application/json"));
    }

    @Test
    public void testSendWebhook_longResponse() {
        // mock 数据：响应超过字段长度
        responseBody = StrUtil.repeat('a', 5000);
        SurveyWebhookLogDO webhookLog = createLog(SurveyWebhookPresetEnum.GENERIC, SurveyWebhookLogStatusEnum.PENDING, 0);

        // 调用
        webhookSendService.sendWebhook(webhookLog.getId());
        // 断言：截断后正常回写
        SurveyWebhookLogDO dbLog = webhookLogMapper.selectById(webhookLog.getId());
        assertEquals(SurveyWebhookLogStatusEnum.SUCCESS.getStatus(), dbLog.getStatus());
        assertTrue(dbLog.getResponseBody().length() <= 1000);
    }

    @Test
    public void testSendWebhook_webhookChanged() {
        // mock 数据：订阅已停用、渠道预设已变更、订阅已删除
        SurveyWebhookLogDO disabledLog = createLog(SurveyWebhookPresetEnum.GENERIC, SurveyWebhookLogStatusEnum.PENDING, 0);
        updateWebhooks(disabledLog, Collections.singletonList(
                buildWebhook(SurveyWebhookPresetEnum.GENERIC).setEnabled(false)));
        SurveyWebhookLogDO presetLog = createLog(SurveyWebhookPresetEnum.GENERIC, SurveyWebhookLogStatusEnum.PENDING, 0);
        updateWebhooks(presetLog, Collections.singletonList(buildWebhook(SurveyWebhookPresetEnum.WECOM)));
        SurveyWebhookLogDO deletedLog = createLog(SurveyWebhookPresetEnum.GENERIC, SurveyWebhookLogStatusEnum.PENDING, 0);
        updateWebhooks(deletedLog, Collections.emptyList());

        // 调用
        webhookSendService.sendWebhook(disabledLog.getId());
        webhookSendService.sendWebhook(presetLog.getId());
        webhookSendService.sendWebhook(deletedLog.getId());
        // 断言：直接置为失败，没有请求对方
        assertFailed(disabledLog.getId(), "订阅已删除或停用");
        assertFailed(presetLog.getId(), "订阅的渠道预设已变更");
        assertFailed(deletedLog.getId(), "订阅已删除或停用");
        assertTrue(requestBodies.isEmpty());
    }

    @Test
    public void testSendWebhook_answerDeleted() {
        // mock 数据：请求体已清空
        SurveyWebhookLogDO webhookLog = createLog(SurveyWebhookPresetEnum.GENERIC, SurveyWebhookLogStatusEnum.PENDING, 0);
        clearRequestBody();

        // 调用
        webhookSendService.sendWebhook(webhookLog.getId());
        webhookSendService.sendWebhook(-1L);
        // 断言
        assertFailed(webhookLog.getId(), "答卷已删除");
        assertTrue(requestBodies.isEmpty());
    }

    @Test
    public void testSendWebhook_answerDeletedWhileSending() {
        for (int status : new int[]{200, 500}) {
            // mock 数据：发送途中答卷被删除
            requestBodies.clear();
            answerStatus = status;
            SurveyWebhookLogDO webhookLog = createLog(SurveyWebhookPresetEnum.GENERIC,
                    SurveyWebhookLogStatusEnum.PENDING, 0);
            beforeAnswer = () -> TenantUtils.execute(TENANT_ID, this::clearRequestBody);

            // 调用
            webhookSendService.sendWebhook(webhookLog.getId());
            // 断言：成功、失败的结果都不覆盖终止状态
            assertFailed(webhookLog.getId(), "答卷已删除");
            assertEquals(1, requestBodies.size());

            // 调用，并断言：补偿任务不再发送
            assertEquals(0, webhookSendService.retryWebhookList());
            assertEquals(1, requestBodies.size());
        }
    }

    @Test
    public void testSendWebhook_staleResult() {
        // mock 数据：响应过慢，途中已被补偿任务重新抢占，发送次数变为 2
        SurveyWebhookLogDO webhookLog = createLog(SurveyWebhookPresetEnum.GENERIC, SurveyWebhookLogStatusEnum.PENDING, 0);
        beforeAnswer = () -> TenantUtils.execute(TENANT_ID, () -> {
            webhookLogMapper.updateById(new SurveyWebhookLogDO().setId(webhookLog.getId()).setSendCount(2));
        });

        // 调用
        webhookSendService.sendWebhook(webhookLog.getId());
        // 断言：旧的结果不覆盖
        SurveyWebhookLogDO dbLog = webhookLogMapper.selectById(webhookLog.getId());
        assertEquals(SurveyWebhookLogStatusEnum.SENDING.getStatus(), dbLog.getStatus());
        assertEquals(2, dbLog.getSendCount());
        assertNull(dbLog.getHttpStatus());
    }

    @Test
    public void testRetryWebhookList() {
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
        int count = webhookSendService.retryWebhookList();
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
        SurveyDO survey = SurveyTestData.buildSurvey().setWebhooks(Collections.singletonList(buildWebhook(preset)));
        survey.setCreator("");
        surveyMapper.insert(survey);
        SurveyWebhookLogDO webhookLog = new SurveyWebhookLogDO().setSurveyId(survey.getId()).setWebhookId("w_1")
                .setPreset(preset.getPreset()).setEventType(SurveyWebhookEventEnum.ANSWER_SUBMIT.getType()).setAnswerId(1L)
                .setRequestUrl("http://127.0.0.1/***").setRequestBody("{\"a\":1}")
                .setStatus(status.getStatus()).setSendCount(sendCount);
        webhookLog.setCreator("");
        webhookLogMapper.insert(webhookLog);
        return webhookLog;
    }

    private SurveyDO.Webhook buildWebhook(SurveyWebhookPresetEnum preset) {
        return new SurveyDO.Webhook().setId("w_1").setName("推送").setPreset(preset.getPreset()).setEnabled(true)
                .setEvents(Collections.singletonList(SurveyWebhookEventEnum.ANSWER_SUBMIT.getType()))
                .setUrl("http://127.0.0.1:" + server.getAddress().getPort() + "/hook").setSecret("SEC123");
    }

}
