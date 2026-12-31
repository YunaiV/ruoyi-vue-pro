package cn.iocoder.yudao.module.ai.service.session.runtime;

import cn.hutool.core.map.MapUtil;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.ai.dal.dataobject.session.AiSessionDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.session.AiSessionMessageDO;
import cn.iocoder.yudao.module.ai.enums.session.AiSessionMessageRoleEnum;
import cn.iocoder.yudao.module.ai.enums.session.AiSessionMessageStatusEnum;
import cn.iocoder.yudao.module.ai.framework.ai.config.YudaoAiProperties;
import cn.iocoder.yudao.module.ai.service.agent.AiAgentService;
import cn.iocoder.yudao.module.ai.service.hook.AiHookService;
import cn.iocoder.yudao.module.ai.service.memory.AiMemoryTool;
import cn.iocoder.yudao.module.ai.service.model.AiModelService;
import cn.iocoder.yudao.module.ai.service.requestlog.AiRequestLogService;
import cn.iocoder.yudao.module.ai.service.safety.AiSensitiveWordConfigService;
import cn.iocoder.yudao.module.ai.service.session.AiSessionMessageService;
import cn.iocoder.yudao.module.ai.service.session.AiSessionService;
import cn.iocoder.yudao.module.ai.tool.AiToolProvider;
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
import org.redisson.api.stream.StreamAddArgs;
import org.redisson.client.codec.StringCodec;
import org.redisson.config.Config;
import org.redisson.config.NameMapper;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Collections;
import java.util.Map;
import java.util.UUID;

import static cn.iocoder.yudao.module.ai.dal.redis.RedisKeyConstants.SESSION_RESULT_STREAM;
import static cn.iocoder.yudao.module.ai.dal.redis.RedisKeyConstants.SESSION_STOP;
import static cn.iocoder.yudao.module.ai.dal.redis.RedisKeyConstants.SESSION_TASK_GROUP;
import static cn.iocoder.yudao.module.ai.dal.redis.RedisKeyConstants.SESSION_TASK_LOCK;
import static cn.iocoder.yudao.module.ai.dal.redis.RedisKeyConstants.SESSION_TASK_STREAM;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/**
 * 会话任务认领、排队停止与失败补偿的 Redis 集成测试。
 *
 * 默认禁用，使用 -Dai.integration.redis=true 启用；ai.integration.redis.address 可指定独立 Redis。
 * 本测试只验证跨实现线共用的任务队列语义，不绑定 Spring AI、AgentScope 或 LangChain4j 的模型类型。
 *
 * @author 芋道源码
 */
@EnabledIfSystemProperty(named = "ai.integration.redis", matches = "true")
@Timeout(30)
public class AiSessionTaskRecoveryIntegrationTest extends BaseMockitoUnitTest {

    private static final Long MESSAGE_ID = 1024L;
    private static final Long SESSION_ID = 10L;
    private static final Long USER_ID = 100L;

    @Mock
    private AiSessionMessageService sessionMessageService;
    @Mock
    private AiSessionService sessionService;
    @Mock
    private AiAgentService agentService;
    @Mock
    private AiModelService modelService;
    @Mock
    private AiRequestLogService requestLogService;
    @Mock
    private AiMemoryTool memoryTool;
    @Mock
    private AiSensitiveWordConfigService sensitiveWordConfigService;
    @Mock
    private AiHookService hookService;

    private RedissonClient firstClient;
    private RedissonClient secondClient;
    private AiSessionStreamRuntime firstWorker;
    private AiSessionStreamRuntime secondWorker;
    private RStream<String, String> taskStream;
    private RStream<String, String> resultStream;
    private AiSessionMessageDO message;
    private final String keyPrefix = "ai:task-recovery-test:" + UUID.randomUUID() + ":";

    @BeforeEach
    public void before() {
        firstClient = createClient();
        secondClient = createClient();
        firstWorker = createWorker(firstClient);
        secondWorker = createWorker(secondClient);
        taskStream = secondClient.getStream(SESSION_TASK_STREAM, StringCodec.INSTANCE);
        resultStream = secondClient.getStream(String.format(SESSION_RESULT_STREAM, MESSAGE_ID), StringCodec.INSTANCE);
        taskStream.createGroup(StreamCreateGroupArgs.name(SESSION_TASK_GROUP).makeStream());
        message = new AiSessionMessageDO().setId(MESSAGE_ID).setSessionId(SESSION_ID)
                .setRole(AiSessionMessageRoleEnum.ASSISTANT.getRole())
                .setStatus(AiSessionMessageStatusEnum.GENERATING.getStatus());
        lenient().when(sessionMessageService.getSessionMessage(MESSAGE_ID)).thenReturn(message);
        lenient().when(sessionMessageService.getGeneratingAssistantMessageIdList(SESSION_ID))
                .thenReturn(Collections.singletonList(MESSAGE_ID));
        lenient().when(sessionService.getSession(SESSION_ID))
                .thenReturn(new AiSessionDO().setId(SESSION_ID).setUserId(USER_ID));
        lenient().when(sessionMessageService.updateGeneratingAssistantMessage(any())).thenAnswer(invocation -> {
            message = invocation.getArgument(0);
            return true;
        });
    }

    @AfterEach
    public void after() {
        if (taskStream != null) taskStream.delete();
        if (resultStream != null) resultStream.delete();
        if (secondClient != null) {
            secondClient.getBucket(String.format(SESSION_STOP, MESSAGE_ID)).delete();
            secondClient.getLock(String.format(SESSION_TASK_LOCK, MESSAGE_ID)).forceUnlock();
        }
        if (firstClient != null) firstClient.shutdown();
        if (secondClient != null) secondClient.shutdown();
    }

    @Test
    public void testFailUnclaimedMessage_unclaimedTaskFailed() {
        StreamMessageId recordId = addTask();
        doAnswer(invocation -> {
            message.setStatus(AiSessionMessageStatusEnum.FAILED.getStatus());
            return true;
        }).when(sessionMessageService).failGeneratingAssistantMessage(MESSAGE_ID);

        assertTrue(secondWorker.failUnclaimedMessage(MESSAGE_ID));
        assertFalse(secondClient.getLock(String.format(SESSION_TASK_LOCK, MESSAGE_ID)).isLocked());

        Map<String, String> fields = taskStream.readGroup(SESSION_TASK_GROUP, "first",
                StreamReadGroupArgs.neverDelivered().count(1)).get(recordId);
        firstWorker.handleTask(recordId, fields);
        assertEquals(AiSessionMessageStatusEnum.FAILED.getStatus(), message.getStatus());
        verify(modelService, never()).getChatModel(any(), any());
        assertEquals(0, taskStream.getPendingInfo(SESSION_TASK_GROUP).getTotal());
    }

    @Test
    public void testStop_queued() {
        StreamMessageId recordId = addTask();
        secondWorker.cancel(SESSION_ID, true);
        assertEquals(AiSessionMessageStatusEnum.STOPPED.getStatus(), message.getStatus());

        Map<String, String> fields = taskStream.readGroup(SESSION_TASK_GROUP, "first",
                StreamReadGroupArgs.neverDelivered().count(1)).get(recordId);
        firstWorker.handleTask(recordId, fields);
        assertEquals(0, taskStream.getPendingInfo(SESSION_TASK_GROUP).getTotal());
        verify(modelService, never()).getChatModel(any(), any());
    }


    private RedissonClient createClient() {
        Config config = new Config().setLockWatchdogTimeout(1500);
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

    private AiSessionStreamRuntime createWorker(RedissonClient client) {
        AiSessionStreamRuntime worker = new AiSessionStreamRuntime();
        ReflectionTestUtils.setField(worker, "redissonClient", client);
        ReflectionTestUtils.setField(worker, "aiProperties", new YudaoAiProperties());
        ReflectionTestUtils.setField(worker, "sessionMessageService", sessionMessageService);
        ReflectionTestUtils.setField(worker, "sessionService", sessionService);
        ReflectionTestUtils.setField(worker, "agentService", agentService);
        ReflectionTestUtils.setField(worker, "modelService", modelService);
        ReflectionTestUtils.setField(worker, "requestLogService", requestLogService);
        ReflectionTestUtils.setField(worker, "memoryTool", memoryTool);
        ReflectionTestUtils.setField(worker, "sensitiveWordConfigService", sensitiveWordConfigService);
        ReflectionTestUtils.setField(worker, "hookService", hookService);
        AiSessionCompactor sessionCompactor = new AiSessionCompactor();
        ReflectionTestUtils.setField(sessionCompactor, "aiProperties", new YudaoAiProperties());
        ReflectionTestUtils.setField(sessionCompactor, "sessionMessageService", sessionMessageService);
        ReflectionTestUtils.setField(sessionCompactor, "modelService", modelService);
        ReflectionTestUtils.setField(sessionCompactor, "requestLogService", requestLogService);
        ReflectionTestUtils.setField(worker, "sessionCompactor", sessionCompactor);
        ReflectionTestUtils.setField(worker, "toolProviders", Collections.<AiToolProvider>emptyList());
        ReflectionTestUtils.setField(worker, "running", true);
        return worker;
    }

    private StreamMessageId addTask() {
        return taskStream.add(StreamAddArgs.entries(MapUtil.builder("messageId", String.valueOf(MESSAGE_ID))
                .put("agentId", "1").put("sessionId", String.valueOf(SESSION_ID)).put("content", "你好").build()));
    }
}
