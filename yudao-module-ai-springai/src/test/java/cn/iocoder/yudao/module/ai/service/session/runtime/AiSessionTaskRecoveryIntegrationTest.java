package cn.iocoder.yudao.module.ai.service.session.runtime;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.ai.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.model.AiModelDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.session.AiSessionDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.session.AiSessionMessageDO;
import cn.iocoder.yudao.module.ai.enums.model.AiModelTypeEnum;
import cn.iocoder.yudao.module.ai.enums.model.AiPlatformEnum;
import cn.iocoder.yudao.module.ai.enums.session.AiSessionMessageRoleEnum;
import cn.iocoder.yudao.module.ai.enums.session.AiSessionMessageStatusEnum;
import cn.iocoder.yudao.module.ai.framework.ai.config.YudaoAiProperties;
import cn.iocoder.yudao.module.ai.hook.AiAgentHookChain;
import cn.iocoder.yudao.module.ai.service.agent.AiAgentService;
import cn.iocoder.yudao.module.ai.service.hook.AiHookService;
import cn.iocoder.yudao.module.ai.service.memory.AiMemoryTool;
import cn.iocoder.yudao.module.ai.service.model.AiModelService;
import cn.iocoder.yudao.module.ai.service.requestlog.AiRequestLogService;
import cn.iocoder.yudao.module.ai.service.requestlog.dto.AiRequestLogCreateReqDTO;
import cn.iocoder.yudao.module.ai.service.safety.AiSensitiveWordConfigService;
import cn.iocoder.yudao.module.ai.service.session.AiSessionMessageService;
import cn.iocoder.yudao.module.ai.service.session.AiSessionService;
import cn.iocoder.yudao.module.ai.service.session.bo.AiSessionSubAgentChainRespBO;
import cn.iocoder.yudao.module.ai.tool.AiToolProvider;
import cn.iocoder.yudao.module.ai.util.AiSessionUtils;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.mockito.Mock;
import org.redisson.Redisson;
import org.redisson.api.RBucket;
import org.redisson.api.RScript;
import org.redisson.api.RStream;
import org.redisson.api.RTopic;
import org.redisson.api.RedissonClient;
import org.redisson.api.stream.StreamAddArgs;
import org.redisson.api.stream.StreamCreateGroupArgs;
import org.redisson.api.stream.StreamMessageId;
import org.redisson.api.stream.StreamRangeArgs;
import org.redisson.api.stream.StreamReadGroupArgs;
import org.redisson.client.codec.StringCodec;
import org.redisson.config.Config;
import org.redisson.config.NameMapper;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.test.util.ReflectionTestUtils;
import reactor.core.publisher.Flux;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.ai.dal.redis.RedisKeyConstants.*;
import static cn.iocoder.yudao.module.ai.enums.ErrorCodeConstants.SESSION_MESSAGE_COMPACTING;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * 会话任务认领、执行锁与跨节点停止的 Redis 集成测试
 *
 * 默认禁用，使用 -Dai.integration.redis=true 启用；ai.integration.redis.address 可指定独立 Redis，默认 redis://127.0.0.1:6379
 * 模型与数据库使用 mock；Key 使用本用例独立前缀，不会访问业务队列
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
    @Mock
    private ChatModel chatModel;

    private RedissonClient firstClient;
    private RedissonClient secondClient;
    private AiSessionStreamRuntime firstWorker;
    private AiSessionStreamRuntime secondWorker;
    private RStream<String, String> taskStream;
    private RStream<String, String> resultStream;
    private ExecutorService executor;
    private final CountDownLatch generated = new CountDownLatch(1);
    private final CountDownLatch release = new CountDownLatch(1);
    private final AtomicReference<AiSessionMessageDO> message = new AtomicReference<>();
    private final String keyPrefix = "ai:task-recovery-test:" + UUID.randomUUID() + ":";

    @BeforeEach
    public void before() {
        // 准备两个节点与消息
        firstClient = createClient();
        secondClient = createClient();
        firstWorker = createWorker(firstClient);
        secondWorker = createWorker(secondClient);
        taskStream = secondClient.getStream(SESSION_TASK_STREAM, StringCodec.INSTANCE);
        resultStream = secondClient.getStream(String.format(SESSION_RESULT_STREAM, MESSAGE_ID), StringCodec.INSTANCE);
        taskStream.createGroup(StreamCreateGroupArgs.name(SESSION_TASK_GROUP).makeStream());
        executor = Executors.newSingleThreadExecutor();
        message.set(new AiSessionMessageDO().setId(MESSAGE_ID).setRole(AiSessionMessageRoleEnum.ASSISTANT.getRole())
                .setStatus(AiSessionMessageStatusEnum.GENERATING.getStatus()));

        // mock 业务方法（排队中停止的用例不调用模型）
        when(sessionMessageService.getSessionMessage(MESSAGE_ID)).thenAnswer(invocation -> message.get());
        lenient().when(sessionMessageService.getGeneratingAssistantMessageIdList(SESSION_ID)).thenAnswer(invocation ->
                AiSessionMessageStatusEnum.isGenerating(message.get().getStatus()) ? ImmutableList.of(MESSAGE_ID) : ImmutableList.of());
        lenient().doAnswer(invocation -> {
            message.set(invocation.getArgument(0));
            return true;
        }).when(sessionMessageService).updateGeneratingAssistantMessage(any());
        lenient().when(sessionService.getSession(SESSION_ID)).thenReturn(new AiSessionDO().setId(SESSION_ID).setUserId(USER_ID));
        // 顶层会话，没有待读取的子 Agent 通知
        lenient().when(sessionService.getSubAgentChain(any())).thenReturn(new AiSessionSubAgentChainRespBO().setDepth(0).setRootSessionId(SESSION_ID));
        lenient().when(sessionService.consumeSubAgentNoticeList(any(), any())).thenReturn(Collections.emptyList());
        // 开关与库表一样非空（运行时直接拆箱）：不启用工具、记忆、子 Agent，开启上下文压缩
        AiAgentDO agent = new AiAgentDO().setId(1L).setName("客服").setProviderId(1L).setModelId(2L)
                .setSkillEnabled(false).setMcpEnabled(false).setToolEnabled(false)
                .setWorkflowEnabled(false).setKnowledgeEnabled(false).setWebSearchEnabled(false)
                .setMemoryEnabled(false).setSubAgentEnabled(false).setSensitiveFilterEnabled(false)
                .setCompactionEnabled(true);
        lenient().when(agentService.validateAgentUsable(1L, USER_ID)).thenReturn(agent);
        lenient().when(modelService.validateChatModel(1L, 2L)).thenReturn(new AiModelDO().setId(2L).setProviderId(1L)
                .setModel("gpt-4o").setPlatform(AiPlatformEnum.OPENAI.getPlatform()).setType(AiModelTypeEnum.CHAT.getType()));
        // Agent 没有选用 Hook、没有开启敏感词过滤：Hook 链与实现一致返回空链，敏感词指令为空（mock 默认 null）
        lenient().when(hookService.buildAgentHookChain(any(), any(), any(), any())).thenReturn(AiAgentHookChain.EMPTY);
        lenient().when(modelService.getChatModel(eq(2L), eq(SESSION_ID))).thenReturn(chatModel);
        lenient().when(chatModel.getOptions()).thenReturn(ToolCallingChatOptions.builder().build());
        lenient().when(sessionMessageService.getNormalSessionMessageList(eq(SESSION_ID), anyLong(), eq(MESSAGE_ID)))
                .thenReturn(new ArrayList<>());
        lenient().when(requestLogService.buildCreateReqDTO(anyString(), any(), any(), any(), any()))
                .thenAnswer(invocation -> new AiRequestLogCreateReqDTO());
        // 输出第一段，第二段交给 worker 前阻塞，直到释放：请求日志在 ChatClient 内按原生 chunk 采集（Reactor 线程），
        // 收到第二段时先等待 worker 把第一段写入结果流，再阻塞上游；worker 停在等待第二段，停止时被中断
        lenient().when(chatModel.stream(any(Prompt.class))).thenAnswer(invocation ->
                Flux.just(chunk("第一段"), chunk("第二段")));
        AtomicInteger chunkCount = new AtomicInteger();
        lenient().doAnswer(invocation -> {
            if (chunkCount.incrementAndGet() == 2) {
                long deadline = System.currentTimeMillis() + 5000;
                while (!resultTypes().contains("delta") && System.currentTimeMillis() < deadline) {
                    Thread.sleep(20);
                }
                generated.countDown();
                assertTrue(release.await(15, TimeUnit.SECONDS));
            }
            return null;
        }).when(requestLogService).setCreateReqDTO(any(), any(ChatResponse.class), any());
    }

    @AfterEach
    public void after() throws InterruptedException {
        release.countDown();
        executor.shutdown();
        assertTrue(executor.awaitTermination(5, TimeUnit.SECONDS));
        taskStream.delete();
        resultStream.delete();
        secondClient.getBucket(String.format(SESSION_STOP, MESSAGE_ID)).delete();
        secondClient.getLock(String.format(SESSION_TASK_LOCK, MESSAGE_ID)).forceUnlock();
        firstClient.shutdown();
        secondClient.shutdown();
    }

    @Test
    public void testReclaim_activeWorkerIsNotRegenerated() throws Exception {
        // mock 数据：任务，交给第一个节点生成
        StreamMessageId recordId = addTask();
        Map<String, String> fields = taskStream.readGroup(SESSION_TASK_GROUP, "first",
                StreamReadGroupArgs.neverDelivered().count(1)).get(recordId);
        Future<?> generation = executor.submit(() -> firstWorker.handleTask(recordId, fields));
        assertTrue(generated.await(5, TimeUnit.SECONDS));

        // 准备参数：等待超过两次看门狗租期，再模拟 PEL 空闲超过认领阈值
        Thread.sleep(3200);
        assertTrue(secondClient.getLock(String.format(SESSION_TASK_LOCK, MESSAGE_ID)).isLocked());
        Map<StreamMessageId, Map<String, String>> reclaimed = reclaimTask(recordId);
        assertTrue(reclaimed.containsKey(recordId));

        // 调用：第二个节点接管
        secondWorker.handleTask(recordId, reclaimed.get(recordId), true);
        // 断言：第二个节点没有生成或确认在途任务
        assertEquals(1, taskStream.getPendingInfo(SESSION_TASK_GROUP).getTotal());
        assertEquals(ImmutableList.of("ping", "delta"), resultTypes());
        verify(chatModel, times(1)).stream(any(Prompt.class));

        // 调用：第一个节点继续完成
        release.countDown();
        generation.get(5, TimeUnit.SECONDS);
        // 断言：只有一份输出
        assertEquals("第一段第二段", AiSessionMessageDOTexts.text(message.get()));
        assertEquals(AiSessionMessageStatusEnum.SUCCESS.getStatus(), message.get().getStatus());
        List<String> types = resultTypes();
        assertEquals("ping", types.get(0));
        assertEquals("done", types.get(types.size() - 1));
        assertEquals(0, taskStream.getPendingInfo(SESSION_TASK_GROUP).getTotal());
    }

    @Test
    public void testFailUnclaimedMessage_acceptedTaskKeepsWorkerResult() throws Exception {
        // 投递超时、实际已入队：worker 已取到任务，持有执行锁并写出第一段
        StreamMessageId recordId = addTask();
        Map<String, String> fields = taskStream.readGroup(SESSION_TASK_GROUP, "first",
                StreamReadGroupArgs.neverDelivered().count(1)).get(recordId);
        Future<?> generation = executor.submit(() -> firstWorker.handleTask(recordId, fields));
        assertTrue(generated.await(5, TimeUnit.SECONDS));

        // 投递方的补偿：已被接管，不改动消息
        assertFalse(secondWorker.failUnclaimedMessage(MESSAGE_ID));
        verify(sessionMessageService, never()).failGeneratingAssistantMessage(any());
        assertEquals(AiSessionMessageStatusEnum.GENERATING.getStatus(), message.get().getStatus());

        // worker 照常完成：同一消息保留完整输出
        release.countDown();
        generation.get(5, TimeUnit.SECONDS);
        assertEquals("第一段第二段", AiSessionMessageDOTexts.text(message.get()));
        assertEquals(AiSessionMessageStatusEnum.SUCCESS.getStatus(), message.get().getStatus());
        assertEquals(0, taskStream.getPendingInfo(SESSION_TASK_GROUP).getTotal());
    }

    @Test
    public void testFailUnclaimedMessage_unclaimedTaskFailed() {
        // 投递超时、实际已入队，但还没有 worker 取到：补偿抢到执行锁、结果流不存在，标记为失败
        StreamMessageId recordId = addTask();
        doAnswer(invocation -> {
            message.set(new AiSessionMessageDO().setId(MESSAGE_ID).setRole(AiSessionMessageRoleEnum.ASSISTANT.getRole())
                    .setStatus(AiSessionMessageStatusEnum.FAILED.getStatus()));
            return true;
        }).when(sessionMessageService).failGeneratingAssistantMessage(MESSAGE_ID);

        assertTrue(secondWorker.failUnclaimedMessage(MESSAGE_ID));
        assertFalse(secondClient.getLock(String.format(SESSION_TASK_LOCK, MESSAGE_ID)).isLocked());

        // 之后 worker 取到任务：已有终态，不再生成，确认任务
        Map<String, String> fields = taskStream.readGroup(SESSION_TASK_GROUP, "first",
                StreamReadGroupArgs.neverDelivered().count(1)).get(recordId);
        firstWorker.handleTask(recordId, fields);
        assertEquals(AiSessionMessageStatusEnum.FAILED.getStatus(), message.get().getStatus());
        verify(chatModel, never()).stream(any(Prompt.class));
        assertEquals(0, taskStream.getPendingInfo(SESSION_TASK_GROUP).getTotal());
    }

    @Test
    public void testReclaim_stoppedWorkerKeepsPartialResult() throws Exception {
        // mock 数据：任务，交给第一个节点生成
        StreamMessageId recordId = addTask();
        Map<String, String> fields = taskStream.readGroup(SESSION_TASK_GROUP, "first",
                StreamReadGroupArgs.neverDelivered().count(1)).get(recordId);
        Future<?> generation = executor.submit(() -> firstWorker.handleTask(recordId, fields));
        assertTrue(generated.await(5, TimeUnit.SECONDS));

        // 准备参数：停止节点 Redis 客户端，模拟节点退出导致看门狗停止续期
        firstClient.shutdown();
        Thread.sleep(2000);
        assertFalse(secondClient.getLock(String.format(SESSION_TASK_LOCK, MESSAGE_ID)).isLocked());
        Map<StreamMessageId, Map<String, String>> reclaimed = reclaimTask(recordId);

        // 调用：第二个节点接管
        secondWorker.handleTask(recordId, reclaimed.get(recordId), true);
        // 断言：接管只保留部分内容并标记失败，不再次调用模型
        assertEquals("第一段", AiSessionMessageDOTexts.text(message.get()));
        assertEquals(AiSessionMessageStatusEnum.FAILED.getStatus(), message.get().getStatus());
        assertEquals(ImmutableList.of("ping", "delta", "error", "done"), resultTypes());
        assertEquals(0, taskStream.getPendingInfo(SESSION_TASK_GROUP).getTotal());
        verify(chatModel, times(1)).stream(any(Prompt.class));

        // 调用：旧节点恢复
        release.countDown();
        generation.get(5, TimeUnit.SECONDS);
        // 断言：不追加旧增量或覆盖回填结果
        assertEquals("第一段", AiSessionMessageDOTexts.text(message.get()));
        assertEquals(ImmutableList.of("ping", "delta", "error", "done"), resultTypes());
    }

    @Test
    public void testStop_crossNode() throws Exception {
        // mock 数据：任务，交给第一个节点生成；第一个节点订阅停止通知
        startWithoutWorker(firstWorker);
        StreamMessageId recordId = addTask();
        Map<String, String> fields = taskStream.readGroup(SESSION_TASK_GROUP, "first",
                StreamReadGroupArgs.neverDelivered().count(1)).get(recordId);
        Future<?> generation = executor.submit(() -> firstWorker.handleTask(recordId, fields));
        assertTrue(generated.await(5, TimeUnit.SECONDS));

        try {
            // 调用：请求落在第二个节点
            secondWorker.cancel(SESSION_ID, true);
            generation.get(5, TimeUnit.SECONDS);
            // 断言：保留已生成内容，人工停止为「已停止」，只写 done，并确认任务
            assertEquals("第一段", AiSessionMessageDOTexts.text(message.get()));
            assertEquals(AiSessionMessageStatusEnum.STOPPED.getStatus(), message.get().getStatus());
            assertEquals(ImmutableList.of("ping", "delta", "done"), resultTypes());
            assertEquals(0, taskStream.getPendingInfo(SESSION_TASK_GROUP).getTotal());
            // 断言：worker 线程的中断标志已清除，不影响下一轮
            assertFalse(executor.submit(() -> Thread.currentThread().isInterrupted()).get(5, TimeUnit.SECONDS));
        } finally {
            firstWorker.stop();
        }
    }

    @Test
    public void testStop_deferredDuringCompaction() throws Exception {
        // mock 方法：两轮历史达到压缩阈值；摘要模型调用阻塞，直到释放
        YudaoAiProperties compactorProperties = (YudaoAiProperties) ReflectionTestUtils.getField(
                ReflectionTestUtils.getField(firstWorker, "sessionCompactor"), "aiProperties");
        compactorProperties.getSession().getCompaction().setTriggerTokens(1);
        compactorProperties.getSession().getCompaction().setKeepTokens(1);
        when(sessionMessageService.getNormalSessionMessageList(eq(SESSION_ID), eq(0L), eq(MESSAGE_ID)))
                .thenReturn(ImmutableList.of(historyMessage(1L, AiSessionMessageRoleEnum.USER, "第一轮的提问，内容比较长"),
                        historyMessage(2L, AiSessionMessageRoleEnum.ASSISTANT, "第一轮的回复，内容比较长"),
                        historyMessage(3L, AiSessionMessageRoleEnum.USER, "二问"),
                        historyMessage(4L, AiSessionMessageRoleEnum.ASSISTANT, "二答"),
                        historyMessage(5L, AiSessionMessageRoleEnum.USER, "你好")));
        CountDownLatch summarizing = new CountDownLatch(1);
        when(chatModel.stream(any(Prompt.class))).thenAnswer(invocation -> Flux.defer(() -> {
            summarizing.countDown();
            try {
                assertTrue(release.await(15, TimeUnit.SECONDS));
            } catch (InterruptedException e) {
                // 摘要不应该被用户的停止打断
                return Flux.error(e);
            }
            return Flux.just(chunk("这是摘要"));
        }));
        when(sessionMessageService.createCompactSummaryMessage(eq(MESSAGE_ID), any(), any())).thenAnswer(invocation -> {
            invocation.<Runnable>getArgument(2).run();
            return invocation.<AiSessionMessageDO>getArgument(1).setId(900L);
        });
        // 记录回填终态时结果流里是否已经有 done：必须先落终态、再发 done
        AtomicBoolean doneBeforeTerminal = new AtomicBoolean();
        doAnswer(invocation -> {
            doneBeforeTerminal.set(resultTypes().contains("done"));
            message.set(invocation.getArgument(0));
            return true;
        }).when(sessionMessageService).updateGeneratingAssistantMessage(any());
        RBucket<String> stopBucket = secondClient.getBucket(String.format(SESSION_STOP, MESSAGE_ID), StringCodec.INSTANCE);

        // 第一个节点执行任务，进入压缩阶段并停在摘要调用上
        StreamMessageId recordId = addTask();
        Map<String, String> fields = taskStream.readGroup(SESSION_TASK_GROUP, "first",
                StreamReadGroupArgs.neverDelivered().count(1)).get(recordId);
        Future<?> generation = executor.submit(() -> firstWorker.handleTask(recordId, fields));
        assertTrue(summarizing.await(5, TimeUnit.SECONDS));
        String phaseValue = stopBucket.get();
        assertTrue(phaseValue.startsWith("compacting:"), phaseValue);
        long enterTtl = stopBucket.remainTimeToLive();
        assertTrue(enterTtl > 0 && enterTtl <= 90_000, "enterTtl=" + enterTtl);

        // 调用：用户的停止落在第二个节点
        secondWorker.cancel(SESSION_ID, true);
        // 断言：停止记在压缩阶段标记上，过期时间原子改写为停止意图的（比压缩阶段标记的 90 秒长，压缩结束前不会过期）；
        // 摘要没有被打断，旧轮还在执行
        assertEquals(phaseValue + ":stop", stopBucket.get());
        long phaseTtl = stopBucket.remainTimeToLive();
        assertTrue(phaseTtl > 90_000 && phaseTtl <= 3_600_000, "phaseTtl=" + phaseTtl);
        assertFalse(generation.isDone());
        assertEquals(ImmutableList.of("ping", "compaction"), resultTypes());
        // 重复停止不改写标记；删除会话的取消在压缩中仍被拒绝，也不改写标记
        secondWorker.cancel(SESSION_ID, true);
        assertServiceException(() -> secondWorker.cancel(SESSION_ID, false), SESSION_MESSAGE_COMPACTING);
        assertEquals(phaseValue + ":stop", stopBucket.get());

        // 释放摘要调用
        release.countDown();
        generation.get(10, TimeUnit.SECONDS);

        // 断言：摘要落库，先 finished、再按已停止收尾；先落终态再发 done；没有正文，也没有发起对话请求
        verify(sessionMessageService).createCompactSummaryMessage(eq(MESSAGE_ID), any(), any());
        verify(chatModel, times(1)).stream(any(Prompt.class));
        assertEquals(ImmutableList.of("ping", "compaction", "compaction", "done"), resultTypes());
        assertEquals(AiSessionMessageStatusEnum.STOPPED.getStatus(), message.get().getStatus());
        assertEquals("", AiSessionMessageDOTexts.text(message.get()));
        assertFalse(doneBeforeTerminal.get());
        // 断言：标记改写为普通的停止意图，带停止意图的过期时间；任务已确认
        assertEquals("1", stopBucket.get());
        long stopTtl = stopBucket.remainTimeToLive();
        assertTrue(stopTtl > 90_000 && stopTtl <= 3_600_000, "stopTtl=" + stopTtl);
        assertEquals(0, taskStream.getPendingInfo(SESSION_TASK_GROUP).getTotal());
        // 断言：worker 线程的中断标志已清除，不影响下一轮
        assertFalse(executor.submit(() -> Thread.currentThread().isInterrupted()).get(5, TimeUnit.SECONDS));
    }

    @Test
    public void testStop_intentWithoutSubscription() throws Exception {
        // mock 数据：任务，交给第一个节点生成；模拟停止通知的订阅已断开
        startWithoutWorker(firstWorker);
        RTopic stopTopic = firstClient.getTopic(SESSION_STOP_TOPIC, StringCodec.INSTANCE);
        stopTopic.removeListener((Integer) ReflectionTestUtils.getField(firstWorker, "stopListenerId"));
        StreamMessageId recordId = addTask();
        Map<String, String> fields = taskStream.readGroup(SESSION_TASK_GROUP, "first",
                StreamReadGroupArgs.neverDelivered().count(1)).get(recordId);
        Future<?> generation = executor.submit(() -> firstWorker.handleTask(recordId, fields));
        assertTrue(generated.await(5, TimeUnit.SECONDS));

        try {
            // 调用：停止通知丢失，由定时检查停止意图兜底
            secondWorker.cancel(SESSION_ID, true);
            generation.get(5, TimeUnit.SECONDS);
            // 断言
            assertEquals("第一段", AiSessionMessageDOTexts.text(message.get()));
            assertEquals(AiSessionMessageStatusEnum.STOPPED.getStatus(), message.get().getStatus());
            assertEquals(ImmutableList.of("ping", "delta", "done"), resultTypes());
        } finally {
            firstWorker.stop();
        }
    }

    @Test
    public void testStop_queued() {
        // mock 数据：任务，尚未被任何 worker 读取
        StreamMessageId recordId = addTask();

        // 调用：无人执行时由请求节点直接收尾
        secondWorker.cancel(SESSION_ID, true);
        // 断言
        assertEquals(AiSessionMessageStatusEnum.STOPPED.getStatus(), message.get().getStatus());
        assertEquals(ImmutableList.of("done"), resultTypes());

        // 调用：worker 之后读到该任务
        Map<String, String> fields = taskStream.readGroup(SESSION_TASK_GROUP, "first",
                StreamReadGroupArgs.neverDelivered().count(1)).get(recordId);
        firstWorker.handleTask(recordId, fields);
        // 断言：不调用模型，补齐终态后确认
        verifyNoInteractions(chatModel);
        assertEquals(ImmutableList.of("done"), resultTypes());
        assertEquals(0, taskStream.getPendingInfo(SESSION_TASK_GROUP).getTotal());
    }

    @Test
    public void testConsume_missingGroupRecovered() throws Exception {
        // 准备参数：启动一个 worker 后删除任务队列，消费组随之丢失
        YudaoAiProperties properties = (YudaoAiProperties) ReflectionTestUtils.getField(secondWorker, "aiProperties");
        properties.getSession().getWorker().setCount(1);
        secondWorker.start();
        try {
            taskStream.delete();
            // 调用：投递任务并放行生成
            addTask();
            release.countDown();

            // 断言：worker 重建消费组后继续消费
            long deadline = System.currentTimeMillis() + 20_000;
            while (AiSessionMessageStatusEnum.isGenerating(message.get().getStatus()) && System.currentTimeMillis() < deadline) {
                Thread.sleep(200);
            }
            assertEquals(AiSessionMessageStatusEnum.SUCCESS.getStatus(), message.get().getStatus());
            assertEquals("第一段第二段", AiSessionMessageDOTexts.text(message.get()));
        } finally {
            secondWorker.stop();
        }
    }

    private RedissonClient createClient() {
        Config config = new Config().setLockWatchdogTimeout(1500);
        // 两个节点共享本用例的独立 Key 前缀，测试及清理不会访问业务队列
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
        // 直接调用 handleTask 的用例按运行中处理，与 start 之后一致
        ReflectionTestUtils.setField(worker, "running", true);
        return worker;
    }

    /**
     * 启动节点但不拉起消费线程，只订阅停止通知、检查停止意图
     */
    private static void startWithoutWorker(AiSessionStreamRuntime worker) {
        YudaoAiProperties properties = (YudaoAiProperties) ReflectionTestUtils.getField(worker, "aiProperties");
        properties.getSession().getWorker().setCount(0);
        worker.start();
    }

    private StreamMessageId addTask() {
        return taskStream.add(StreamAddArgs.entries(ImmutableMap.of("messageId", String.valueOf(MESSAGE_ID),
                "agentId", "1", "sessionId", String.valueOf(SESSION_ID), "content", "你好")));
    }

    private Map<StreamMessageId, Map<String, String>> reclaimTask(StreamMessageId recordId) {
        // 只调整本用例独立前缀下的任务，复用生产的查询与认领逻辑
        secondClient.getScript(StringCodec.INSTANCE).eval(RScript.Mode.READ_WRITE,
                "return #redis.call('XCLAIM', KEYS[1], ARGV[1], 'first', 0, ARGV[2], 'IDLE', 300000, 'JUSTID')",
                RScript.ReturnType.LONG, ImmutableList.of(SESSION_TASK_STREAM), SESSION_TASK_GROUP, recordId.toString());
        return ReflectionTestUtils.invokeMethod(secondWorker, "reclaimTasks", "second");
    }

    private List<String> resultTypes() {
        return resultStream.range(StreamRangeArgs.startId(StreamMessageId.MIN).endId(StreamMessageId.MAX)).values().stream()
                .map(fields -> fields.get("type")).collect(Collectors.toList());
    }

    private static AiSessionMessageDO historyMessage(Long id, AiSessionMessageRoleEnum role, String text) {
        return new AiSessionMessageDO().setId(id).setSessionId(SESSION_ID).setRole(role.getRole())
                .setParts(AiSessionUtils.buildTextParts(text))
                .setStatus(AiSessionMessageStatusEnum.SUCCESS.getStatus());
    }

    private static ChatResponse chunk(String text) {
        return new ChatResponse(ImmutableList.of(new Generation(new AssistantMessage(text))));
    }

    /**
     * 取消息的正文分块文本
     */
    private static final class AiSessionMessageDOTexts {

        static String text(AiSessionMessageDO message) {
            return AiSessionUtils.getText(message.getParts());
        }

    }

}
