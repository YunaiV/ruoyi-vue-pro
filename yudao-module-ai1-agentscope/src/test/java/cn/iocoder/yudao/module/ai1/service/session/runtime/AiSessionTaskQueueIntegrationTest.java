package cn.iocoder.yudao.module.ai1.service.session.runtime;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.ai1.dal.dataobject.session.AiSessionMessageDO;
import cn.iocoder.yudao.module.ai1.enums.session.AiSessionMessageRoleEnum;
import cn.iocoder.yudao.module.ai1.enums.session.AiSessionMessageStatusEnum;
import cn.iocoder.yudao.module.ai1.framework.ai.config.YudaoAiProperties;
import cn.iocoder.yudao.module.ai1.service.session.AiSessionMessageService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.mockito.Mock;
import org.redisson.Redisson;
import org.redisson.api.RStream;
import org.redisson.api.RedissonClient;
import org.redisson.api.stream.StreamCreateGroupArgs;
import org.redisson.api.stream.StreamMessageId;
import org.redisson.api.stream.StreamReadGroupArgs;
import org.redisson.client.codec.StringCodec;
import org.redisson.config.Config;
import org.redisson.config.NameMapper;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

import static cn.iocoder.yudao.module.ai1.dal.redis.RedisKeyConstants.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * 会话任务排队识别的 Redis 集成测试：worker 繁忙、任务仍在消费组游标之后排队时，不按丢失、孤儿收尾；
 * 已投递给 worker、已被裁剪的任务仍按原有判定收尾；积压超过一批时延后判定
 *
 * 默认禁用，使用 -Dai.integration.redis=true 启用；ai.integration.redis.address 可指定独立 Redis，默认 redis://127.0.0.1:6379
 * 数据库使用 mock；Key 使用本用例独立前缀，不会访问业务队列
 *
 * @author 芋道源码
 */
@EnabledIfSystemProperty(named = "ai.integration.redis", matches = "true")
@Timeout(60)
public class AiSessionTaskQueueIntegrationTest extends BaseMockitoUnitTest {

    private static final Long TENANT_ID = 1L;
    private static final Long MESSAGE_ID = 1024L;
    private static final Long AGENT_ID = 1L;
    private static final Long SESSION_ID = 10L;
    /**
     * 与运行时的排队检查批量一致
     */
    private static final int QUEUED_CHECK_BATCH_SIZE = 50;

    @Mock
    private AiSessionMessageService sessionMessageService;

    private RedissonClient client;
    private AiSessionStreamRuntime runtime;
    private YudaoAiProperties aiProperties;
    private RStream<String, String> taskStream;
    private final String keyPrefix = "ai1:task-queue-test:" + UUID.randomUUID() + ":";

    @BeforeEach
    public void before() {
        client = createClient();
        aiProperties = new YudaoAiProperties();
        runtime = new AiSessionStreamRuntime();
        ReflectionTestUtils.setField(runtime, "redissonClient", client);
        ReflectionTestUtils.setField(runtime, "aiProperties", aiProperties);
        ReflectionTestUtils.setField(runtime, "sessionMessageService", sessionMessageService);
        taskStream = client.getStream(SESSION_TASK_STREAM, StringCodec.INSTANCE);
        taskStream.createGroup(StreamCreateGroupArgs.name(SESSION_TASK_GROUP).makeStream());
    }

    @AfterEach
    public void after() {
        taskStream.delete();
        client.getStream(String.format(SESSION_RESULT_STREAM, MESSAGE_ID), StringCodec.INSTANCE).delete();
        client.getLock(String.format(SESSION_TASK_LOCK, MESSAGE_ID)).forceUnlock();
        client.shutdown();
    }

    @Test
    public void testStreamResult_queuedTaskNotLost() {
        // 准备参数：4 个 worker 各持有一条任务不结束，本条任务仍在排队；缩短连接超时，尽快走到丢失检查
        submitBusyTasks(4);
        runtime.submit(MESSAGE_ID, AGENT_ID, SESSION_ID, "你好", null);
        aiProperties.getSession().getStream().setTimeoutMs(11_000L);

        // 调用：转发到连接超时
        long startTime = System.currentTimeMillis();
        Boolean terminal = ReflectionTestUtils.invokeMethod(runtime, "streamResult",
                new SseEmitter(), MESSAGE_ID, null, TENANT_ID, true, new AtomicBoolean(false));

        // 断言：经过了丢失检查，仍按超时结束（没有下发丢失终态），不回写失败、不占用执行锁
        assertTrue(System.currentTimeMillis() - startTime >= 11_000L);
        assertEquals(Boolean.FALSE, terminal);
        verify(sessionMessageService, never()).failGeneratingAssistantMessage(any());
        assertFalse(client.getLock(String.format(SESSION_TASK_LOCK, MESSAGE_ID)).isLocked());
        // 断言：worker 空闲后仍能取到本条任务
        assertEquals(MESSAGE_ID, readTaskMessageId("worker-5"));
    }

    @Test
    public void testFailLostMessage_queuedThenDelivered() {
        // 准备参数：所有 worker 繁忙，本条任务仍在排队
        submitBusyTasks(4);
        runtime.submit(MESSAGE_ID, AGENT_ID, SESSION_ID, "你好", null);

        // 调用并断言：不是丢失，不回写失败
        assertFalse(runtime.failLostMessage(MESSAGE_ID, TENANT_ID));
        verify(sessionMessageService, never()).failGeneratingAssistantMessage(any());

        // 调用：worker 取走后异常退出（已投递、无执行锁、无结果流），恢复原有的丢失判定
        assertEquals(MESSAGE_ID, readTaskMessageId("worker-5"));
        assertTrue(runtime.failLostMessage(MESSAGE_ID, TENANT_ID));
        verify(sessionMessageService).failGeneratingAssistantMessage(MESSAGE_ID);
    }

    @Test
    public void testFailLostMessage_trimmedTaskLost() {
        // 准备参数：本条任务入队后被裁剪，worker 无法再取到
        runtime.submit(MESSAGE_ID, AGENT_ID, SESSION_ID, "你好", null);
        assertEquals(1, taskStream.remove(lastTaskId()));

        // 调用并断言：按丢失收尾
        assertTrue(runtime.failLostMessage(MESSAGE_ID, TENANT_ID));
        verify(sessionMessageService).failGeneratingAssistantMessage(MESSAGE_ID);
    }

    @Test
    public void testFailLostMessage_backlogOverflowDeferred() {
        // 准备参数：所有 worker 繁忙，之后积压一整批其它任务，本条排在批量之外
        submitBusyTasks(4);
        for (long messageId = 100; messageId < 100 + QUEUED_CHECK_BATCH_SIZE; messageId++) {
            runtime.submit(messageId, AGENT_ID, SESSION_ID, "积压", null);
        }
        runtime.submit(MESSAGE_ID, AGENT_ID, SESSION_ID, "你好", null);

        // 调用并断言：读不到本条，但积压超过一批，延后判定
        assertFalse(runtime.failLostMessage(MESSAGE_ID, TENANT_ID));

        // 准备参数：本条任务被裁剪，真正丢失；积压仍满一批时继续延后
        assertEquals(1, taskStream.remove(lastTaskId()));
        assertFalse(runtime.failLostMessage(MESSAGE_ID, TENANT_ID));
        verify(sessionMessageService, never()).failGeneratingAssistantMessage(any());

        // 调用并断言：worker 消化一条积压后不足一批，本条确实不在队列中，按丢失收尾
        assertEquals(Long.valueOf(100), readTaskMessageId("worker-5"));
        assertTrue(runtime.failLostMessage(MESSAGE_ID, TENANT_ID));
        verify(sessionMessageService).failGeneratingAssistantMessage(MESSAGE_ID);
    }

    @Test
    public void testFailLostMessage_cursorTrimmed() {
        // 准备参数：worker 取走一条后，该条（消费组游标所在条目）被裁剪；本条任务仍在排队
        submitBusyTasks(1);
        runtime.submit(MESSAGE_ID, AGENT_ID, SESSION_ID, "你好", null);
        assertEquals(1, taskStream.remove(taskIds().get(0)));

        // 调用并断言：从游标之后读取，仍识别为排队
        assertFalse(runtime.failLostMessage(MESSAGE_ID, TENANT_ID));
        verify(sessionMessageService, never()).failGeneratingAssistantMessage(any());
    }

    @Test
    public void testFailLostMessage_groupMissing() {
        // 准备参数：本条任务在队列中，消费组被删除（worker 会重建消费组并从头消费）
        runtime.submit(MESSAGE_ID, AGENT_ID, SESSION_ID, "你好", null);
        taskStream.removeGroup(SESSION_TASK_GROUP);

        // 调用并断言：从队列开头读取，识别为排队
        assertFalse(runtime.failLostMessage(MESSAGE_ID, TENANT_ID));
        verify(sessionMessageService, never()).failGeneratingAssistantMessage(any());
    }

    @Test
    public void testFailLostMessage_queueMissing() {
        // 准备参数：任务队列不存在
        taskStream.delete();

        // 调用并断言：按丢失收尾
        assertTrue(runtime.failLostMessage(MESSAGE_ID, TENANT_ID));
        verify(sessionMessageService).failGeneratingAssistantMessage(MESSAGE_ID);
    }

    @Test
    public void testFailLostMessage_duplicateSubmit() {
        // 准备参数：同一消息重复投递，第一条已被 worker 取走后异常退出，第二条仍在排队
        runtime.submit(MESSAGE_ID, AGENT_ID, SESSION_ID, "你好", null);
        runtime.submit(MESSAGE_ID, AGENT_ID, SESSION_ID, "你好", null);
        assertEquals(MESSAGE_ID, readTaskMessageId("worker-1"));

        // 调用并断言：第二条仍在排队，不是丢失
        assertFalse(runtime.failLostMessage(MESSAGE_ID, TENANT_ID));

        // 调用并断言：第二条也被取走后，恢复原有的丢失判定
        assertEquals(MESSAGE_ID, readTaskMessageId("worker-2"));
        assertTrue(runtime.failLostMessage(MESSAGE_ID, TENANT_ID));
    }

    @Test
    public void testFailStaleMessage_queuedTaskKept() {
        // 准备参数：所有 worker 繁忙，本条任务排队已超过「流超时 + 认领缓冲」
        submitBusyTasks(4);
        runtime.submit(MESSAGE_ID, AGENT_ID, SESSION_ID, "你好", null);
        AiSessionMessageDO staleMessage = buildMessage(AiSessionMessageStatusEnum.GENERATING);
        staleMessage.setCreateTime(LocalDateTime.now().minusMinutes(10));

        // 调用并断言：仍在排队，不是孤儿，不读取、不改动消息，不占用执行锁
        assertFalse(runtime.failStaleMessage(staleMessage));
        verify(sessionMessageService, never()).getSessionMessage(any());
        assertFalse(client.getLock(String.format(SESSION_TASK_LOCK, MESSAGE_ID)).isLocked());

        // 调用并断言：worker 取走后异常退出，恢复原有的孤儿判定：抢执行锁并在锁内重读消息（此处已被其它节点收尾）
        assertEquals(MESSAGE_ID, readTaskMessageId("worker-5"));
        when(sessionMessageService.getSessionMessage(MESSAGE_ID)).thenReturn(buildMessage(AiSessionMessageStatusEnum.FAILED));
        assertTrue(runtime.failStaleMessage(staleMessage));
        verify(sessionMessageService).getSessionMessage(MESSAGE_ID);
        assertFalse(client.getLock(String.format(SESSION_TASK_LOCK, MESSAGE_ID)).isLocked());
    }

    // ========== 测试数据 ==========

    /**
     * 投递并取走若干条其它消息的任务，模拟 worker 繁忙（持有不结束）
     */
    private void submitBusyTasks(int count) {
        for (long messageId = 1; messageId <= count; messageId++) {
            runtime.submit(messageId, AGENT_ID, SESSION_ID, "占用", null);
        }
        for (long messageId = 1; messageId <= count; messageId++) {
            assertEquals(Long.valueOf(messageId), readTaskMessageId("worker-" + messageId));
        }
    }

    /**
     * 模拟 worker 取走一条从未投递的任务，返回其助手消息编号
     */
    private Long readTaskMessageId(String consumerName) {
        Map<StreamMessageId, Map<String, String>> records = taskStream.readGroup(SESSION_TASK_GROUP, consumerName,
                StreamReadGroupArgs.neverDelivered().count(1));
        assertEquals(1, records.size());
        return Long.valueOf(records.values().iterator().next().get("messageId"));
    }

    /**
     * 获得队列中全部任务的编号，按入队顺序
     */
    private List<StreamMessageId> taskIds() {
        return new ArrayList<StreamMessageId>(taskStream.range(StreamMessageId.MIN, StreamMessageId.MAX).keySet());
    }

    /**
     * 获得队列中最新一条任务的编号
     */
    private StreamMessageId lastTaskId() {
        List<StreamMessageId> ids = taskIds();
        return ids.get(ids.size() - 1);
    }

    private RedissonClient createClient() {
        Config config = new Config();
        // 本用例独立的 Key 前缀，测试及清理不会访问业务队列
        config.setNameMapper(new NameMapper() {
            @Override
            public String map(String name) {
                return name == null ? null : keyPrefix + name;
            }

            @Override
            public String unmap(String name) {
                return name != null && name.startsWith(keyPrefix) ? name.substring(keyPrefix.length()) : name;
            }
        });
        config.useSingleServer().setAddress(System.getProperty("ai.integration.redis.address", "redis://127.0.0.1:6379"));
        return Redisson.create(config);
    }

    private static AiSessionMessageDO buildMessage(AiSessionMessageStatusEnum status) {
        AiSessionMessageDO message = new AiSessionMessageDO().setId(MESSAGE_ID).setSessionId(SESSION_ID)
                .setRole(AiSessionMessageRoleEnum.ASSISTANT.getRole()).setStatus(status.getStatus());
        message.setCreateTime(LocalDateTime.now());
        return message;
    }

}
