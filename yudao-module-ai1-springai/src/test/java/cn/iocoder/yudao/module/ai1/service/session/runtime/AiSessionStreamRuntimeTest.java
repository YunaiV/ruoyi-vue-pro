package cn.iocoder.yudao.module.ai1.service.session.runtime;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.io.IoUtil;
import cn.hutool.core.thread.ThreadUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.http.HttpUtil;
import cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.ai1.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.model.AiModelDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.session.AiSessionDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.session.AiSessionMessageDO;
import cn.iocoder.yudao.module.ai1.enums.model.AiModelTypeEnum;
import cn.iocoder.yudao.module.ai1.enums.model.AiPlatformEnum;
import cn.iocoder.yudao.module.ai1.enums.requestlog.AiRequestLogBizTypeEnum;
import cn.iocoder.yudao.module.ai1.enums.requestlog.AiRequestLogStatusEnum;
import cn.iocoder.yudao.module.ai1.enums.session.AiSessionMessagePartTypeEnum;
import cn.iocoder.yudao.module.ai1.enums.session.AiSessionMessageRoleEnum;
import cn.iocoder.yudao.module.ai1.enums.session.AiSessionMessageStatusEnum;
import cn.iocoder.yudao.module.ai1.enums.session.AiSessionMessageToolConfirmStatusEnum;
import cn.iocoder.yudao.module.ai1.enums.session.AiSessionMessageToolStatusEnum;
import cn.iocoder.yudao.module.ai1.framework.ai.config.YudaoAiProperties;
import cn.iocoder.yudao.module.ai1.framework.ai.core.model.openai.OpenAiDelegateChatModel;
import cn.iocoder.yudao.module.ai1.framework.ai.core.model.openai.OpenAiResponsesDelegateChatModel;
import cn.iocoder.yudao.module.ai1.framework.ai.core.model.openai.OpenAiResponsesSseFixture;
import cn.iocoder.yudao.module.ai1.service.agent.AiAgentService;
import cn.iocoder.yudao.module.ai1.service.memory.AiMemoryTool;
import cn.iocoder.yudao.module.ai1.service.model.AiModelService;
import cn.iocoder.yudao.module.ai1.service.requestlog.AiRequestLogService;
import cn.iocoder.yudao.module.ai1.service.requestlog.AiRequestLogServiceImpl;
import cn.iocoder.yudao.module.ai1.service.requestlog.dto.AiRequestLogCreateReqDTO;
import cn.iocoder.yudao.module.ai1.hook.AiAgentHook;
import cn.iocoder.yudao.module.ai1.hook.AiAgentHookChain;
import cn.iocoder.yudao.module.ai1.hook.AiHookContext;
import cn.iocoder.yudao.module.ai1.service.hook.AiHookService;
import cn.iocoder.yudao.module.ai1.service.safety.AiSensitiveWordConfigService;
import cn.iocoder.yudao.module.ai1.service.sandbox.AiSandboxInstanceService;
import cn.iocoder.yudao.module.ai1.service.sandbox.bo.AiSandboxRuntimeBO;
import cn.iocoder.yudao.module.ai1.service.session.AiSessionMessageService;
import cn.iocoder.yudao.module.ai1.service.session.AiSessionService;
import cn.iocoder.yudao.module.ai1.service.session.bo.AiSessionSubAgentChainBO;
import cn.iocoder.yudao.module.ai1.tool.AiToolContext;
import cn.iocoder.yudao.module.ai1.tool.AiToolProvider;
import cn.iocoder.yudao.module.ai1.tool.ask.AiAskQuestionToolProvider;
import cn.iocoder.yudao.module.ai1.tool.mcp.AiMcpToolSearchAdvisor;
import cn.iocoder.yudao.module.ai1.util.AiAskQuestionUtils;
import cn.iocoder.yudao.module.ai1.util.AiDocumentUtils;
import cn.iocoder.yudao.module.ai1.util.AiSessionUtils;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedConstruction;
import org.mockito.MockedStatic;
import org.mockito.Spy;
import org.redisson.api.RBucket;
import org.redisson.api.RLock;
import org.redisson.api.RScript;
import org.redisson.api.RStream;
import org.redisson.api.RTopic;
import org.redisson.api.RedissonClient;
import org.redisson.api.stream.StreamAddArgs;
import org.redisson.api.stream.StreamCreateGroupArgs;
import org.redisson.api.stream.StreamGroup;
import org.redisson.api.stream.StreamMessageId;
import org.redisson.api.stream.StreamRangeArgs;
import org.redisson.api.stream.StreamReadArgs;
import org.redisson.api.stream.StreamReadGroupArgs;
import org.redisson.client.RedisException;
import org.redisson.client.codec.Codec;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.model.tool.DefaultToolCallingManager;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.openai.responses.OpenAiResponsesChatModel;
import org.springframework.ai.openai.responses.OpenAiResponsesChatOptions;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.DefaultToolDefinition;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.ai.tool.function.FunctionToolCallback;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Sinks;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.SANDBOX_CONFIG_NOT_EXISTS;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.SANDBOX_UNAVAILABLE;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.SESSION_MESSAGE_COMPACTING;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * {@link AiSessionStreamRuntime} 的单元测试：覆盖结果流转发、任务消费与恢复、停止、认领收尾，以及一次生成的编排、
 * 内容分块、请求日志、会话模型、校验、上下文预算
 *
 * @author 芋道源码
 */
public class AiSessionStreamRuntimeTest extends BaseMockitoUnitTest {

    private static final Long TENANT_ID = 1L;
    private static final Long MESSAGE_ID = 1024L;
    private static final Long AGENT_ID = 1L;
    private static final Long SESSION_ID = 10L;
    private static final Long USER_ID = 100L;
    private static final StreamMessageId RECORD_ID = new StreamMessageId(1, 0);

    @InjectMocks
    private AiSessionStreamRuntime runtime;

    @Mock
    private RedissonClient redissonClient;
    @Mock
    private RStream<String, String> taskStream;
    @Mock
    private RStream<String, String> resultStream;
    @Mock
    private RLock taskLock;
    @Mock
    private RBucket<String> stopBucket;
    @Mock
    private RTopic stopTopic;
    @Mock
    private RScript stopScript;
    @Spy
    private YudaoAiProperties aiProperties = new YudaoAiProperties();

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
    private ChatModel chatModel;
    @Mock
    private AiSessionEventManager sessionEventManager;
    @Mock
    private AiSandboxInstanceService sandboxInstanceService;
    @Mock
    private AiSensitiveWordConfigService sensitiveWordConfigService;
    @Mock
    private AiHookService hookService;

    private AiSessionCompactor sessionCompactor;

    @BeforeEach
    public void before() {
        // 直接调用 handleTask 的用例按运行中处理，与 start 之后一致
        ReflectionTestUtils.setField(runtime, "running", true);
        // 默认：Agent 没有选用 Hook
        lenient().when(hookService.buildAgentHookChain(any(), any(), any(), any())).thenReturn(AiAgentHookChain.EMPTY);
        ReflectionTestUtils.setField(runtime, "toolProviders", Collections.<AiToolProvider>emptyList());
        lenient().doReturn(taskStream).when(redissonClient).getStream(eq("ai1:session:tasks"), any(Codec.class));
        lenient().doReturn(resultStream).when(redissonClient).getStream(eq("ai1:session:result:" + MESSAGE_ID), any(Codec.class));
        lenient().when(redissonClient.getLock("ai1:session:task-lock:" + MESSAGE_ID)).thenReturn(taskLock);
        lenient().when(taskLock.tryLock()).thenReturn(true);
        lenient().when(taskLock.isHeldByThread(anyLong())).thenReturn(true);
        lenient().doReturn(stopBucket).when(redissonClient).getBucket(eq("ai1:session:stop:" + MESSAGE_ID), any(Codec.class));
        lenient().when(redissonClient.getTopic(eq("ai1:session:stop"), any(Codec.class))).thenReturn(stopTopic);
        // 停止标记的“比较并替换 + 过期时间”脚本：默认没有改写（返回 null）
        lenient().when(redissonClient.getScript(any(Codec.class))).thenReturn(stopScript);
        // 离开压缩阶段：默认标记没有被改动，正常释放
        lenient().when(stopBucket.compareAndSet(startsWith("compacting:"), isNull())).thenReturn(true);
        // ChatClient 会读取模型默认选项
        lenient().when(chatModel.getOptions()).thenReturn(ToolCallingChatOptions.builder().build());
        lenient().when(sessionMessageService.getSessionMessage(MESSAGE_ID)).thenReturn(new AiSessionMessageDO()
                .setId(MESSAGE_ID).setRole(AiSessionMessageRoleEnum.ASSISTANT.getRole())
                .setStatus(AiSessionMessageStatusEnum.GENERATING.getStatus()));
        // 回填默认成功：消息仍在生成中
        lenient().when(sessionMessageService.updateGeneratingAssistantMessage(any())).thenReturn(true);
        // 默认是顶层会话，没有待注入的子 Agent 通知
        lenient().when(sessionService.getSubAgentChain(any())).thenReturn(new AiSessionSubAgentChainBO().setDepth(0).setRootSessionId(SESSION_ID));
        lenient().when(sessionService.consumeSubAgentNoticeList(any(), any())).thenReturn(Collections.emptyList());
        // 上下文压缩使用真实组件，依赖与运行时共用同一组 mock
        sessionCompactor = new AiSessionCompactor();
        ReflectionTestUtils.setField(sessionCompactor, "aiProperties", aiProperties);
        ReflectionTestUtils.setField(sessionCompactor, "sessionMessageService", sessionMessageService);
        ReflectionTestUtils.setField(sessionCompactor, "modelService", modelService);
        ReflectionTestUtils.setField(sessionCompactor, "requestLogService", requestLogService);
        ReflectionTestUtils.setField(runtime, "sessionCompactor", sessionCompactor);
    }

    // ========== SSE 转发 ==========

    @Test
    public void testStreamResult_disconnectedMustNotComplete() throws Exception {
        SseEmitter emitter = mock(SseEmitter.class);
        // mock 连接断开
        doThrow(new IOException("client disconnected")).when(emitter).send(any(SseEmitter.SseEventBuilder.class));

        Boolean shouldComplete = ReflectionTestUtils.invokeMethod(runtime, "streamResult", emitter, MESSAGE_ID, null, TENANT_ID, true);

        assertEquals(Boolean.FALSE, shouldComplete);
        verifyNoInteractions(resultStream);
        verify(emitter, never()).complete();
    }

    @Test
    public void testStreamResult_terminalMustComplete() {
        SseEmitter emitter = mock(SseEmitter.class);
        when(resultStream.read(any(StreamReadArgs.class)))
                .thenReturn(ImmutableMap.of(RECORD_ID, ImmutableMap.of("type", "done", "data", "")));

        Boolean shouldComplete = ReflectionTestUtils.invokeMethod(runtime, "streamResult", emitter, MESSAGE_ID, null, TENANT_ID, true);

        assertEquals(Boolean.TRUE, shouldComplete);
    }

    @Test
    public void testStreamResult_resumeFromLastEventId() {
        SseEmitter emitter = mock(SseEmitter.class);
        ArgumentCaptor<StreamReadArgs> captor = ArgumentCaptor.forClass(StreamReadArgs.class);
        when(resultStream.read(captor.capture()))
                .thenReturn(ImmutableMap.of(new StreamMessageId(5, 1), ImmutableMap.of("type", "done", "data", "")));

        // 携带 lastEventId：从断点之后读取，不重新生成
        Boolean shouldComplete = ReflectionTestUtils.invokeMethod(runtime, "streamResult", emitter, MESSAGE_ID, "5-0", TENANT_ID, true);

        assertEquals(Boolean.TRUE, shouldComplete);
        verify(resultStream, times(1)).read(any(StreamReadArgs.class));
        verifyNoInteractions(taskStream, agentService);
    }

    @Test
    public void testSendErrorAndComplete_disconnectedMustNotComplete() throws Exception {
        SseEmitter emitter = mock(SseEmitter.class);
        doThrow(new IOException("client disconnected")).when(emitter).send(any(SseEmitter.SseEventBuilder.class));

        ReflectionTestUtils.invokeMethod(AiSessionStreamRuntime.class, "sendErrorAndComplete", emitter, "error");

        verify(emitter, never()).complete();
    }

    @Test
    public void testFailUnclaimedMessage() {
        when(taskLock.isHeldByCurrentThread()).thenReturn(true);
        // 没有 worker 执行、结果流不存在：标记为失败
        when(sessionMessageService.failGeneratingAssistantMessage(MESSAGE_ID)).thenReturn(true);
        assertTrue(runtime.failUnclaimedMessage(MESSAGE_ID));
        // 已有终态（例如停止已收尾）：不改动
        when(sessionMessageService.failGeneratingAssistantMessage(MESSAGE_ID)).thenReturn(false);
        assertFalse(runtime.failUnclaimedMessage(MESSAGE_ID));
        verify(taskLock, times(2)).unlock();
    }

    @Test
    public void testFailUnclaimedMessage_claimed() {
        // worker 持有执行锁：不改动，也不释放别人的锁
        when(taskLock.tryLock()).thenReturn(false);
        assertFalse(runtime.failUnclaimedMessage(MESSAGE_ID));
        verify(taskLock, never()).unlock();
        // 结果流已出现：worker 已执行过，不改动
        when(taskLock.tryLock()).thenReturn(true);
        when(taskLock.isHeldByCurrentThread()).thenReturn(true);
        when(resultStream.isExists()).thenReturn(true);
        assertFalse(runtime.failUnclaimedMessage(MESSAGE_ID));
        verify(sessionMessageService, never()).failGeneratingAssistantMessage(any());
        verify(taskLock).unlock();
    }

    @Test
    public void testStreamResult_lostCheck() {
        // 连接很快临近超时、结果流始终不存在
        aiProperties.getSession().getStream().setTimeoutMs(50L);
        when(taskLock.isHeldByCurrentThread()).thenReturn(true);
        when(sessionMessageService.failGeneratingAssistantMessage(MESSAGE_ID)).thenReturn(true);

        // 查看子 Agent 会话（不检查丢失）：可能仍在排队等待 worker，只按超时结束连接，不改动消息
        ReflectionTestUtils.invokeMethod(runtime, "streamResult", mock(SseEmitter.class), MESSAGE_ID, null, TENANT_ID, false);
        verify(resultStream, never()).isExists();
        verify(sessionMessageService, never()).failGeneratingAssistantMessage(any());

        // 根会话（检查丢失）：判定任务丢失，回写失败
        ReflectionTestUtils.invokeMethod(runtime, "streamResult", mock(SseEmitter.class), MESSAGE_ID, null, TENANT_ID, true);
        verify(sessionMessageService).failGeneratingAssistantMessage(MESSAGE_ID);
    }

    // ========== 跟随会话 ==========

    @Test
    public void testOpenFollow_waitThenNewReply() throws Exception {
        Long wakeMessageId = MESSAGE_ID + 1;
        RStream<String, String> wakeStream = mockResultStream(wakeMessageId);
        AtomicReference<Runnable> trigger = mockFollowRuntime();
        // 本轮回复之后先没有回复；之后出现自动续轮，它之后不再有
        when(sessionMessageService.getNextAssistantMessage(SESSION_ID, MESSAGE_ID))
                .thenReturn(null, buildAssistantMessage(wakeMessageId, AiSessionMessageStatusEnum.GENERATING));
        // 本轮结束时仍有后台子 Agent；续轮结束后没有
        when(sessionService.hasPendingSubAgent(SESSION_ID)).thenReturn(true, false);
        when(resultStream.read(any(StreamReadArgs.class))).thenReturn(ImmutableMap.of(RECORD_ID, ImmutableMap.of("type", "done", "data", "")));
        when(wakeStream.read(any(StreamReadArgs.class))).thenReturn(ImmutableMap.of(RECORD_ID, ImmutableMap.of("type", "done", "data", "")));

        try (MockedConstruction<SseEmitter> mocked = mockConstruction(SseEmitter.class)) {
            // 调用：发送消息并跟随
            runtime.openFollow(SESSION_ID, MESSAGE_ID, null);
            SseEmitter emitter = mocked.constructed().get(0);
            // 断言：本轮转发到终态后不关闭，等待触发
            verify(sessionEventManager).addSubscriber(eq(SESSION_ID), same(emitter), any());
            verify(emitter).send(sseEvent("stream", "\"" + MESSAGE_ID + "\""));
            verify(emitter).send(sseEvent("done", null));
            verify(emitter, never()).complete();

            // 调用：子 Agent 结束、续轮已创建后触发
            trigger.get().run();
            // 断言：同一连接下发新的消息编号与续轮的正文，没有后续后下发 idle 并关闭
            InOrder inOrder = inOrder(emitter);
            inOrder.verify(emitter).send(sseEvent("stream", "\"" + wakeMessageId + "\""));
            inOrder.verify(emitter).send(sseEvent("done", null));
            inOrder.verify(emitter).send(sseEvent("idle", null));
            inOrder.verify(emitter).complete();
        }
    }

    @Test
    public void testOpenFollow_fastWakeFinishedBeforeCheck() throws Exception {
        Long wakeMessageId = MESSAGE_ID + 1;
        RStream<String, String> wakeStream = mockResultStream(wakeMessageId);
        mockFollowRuntime();
        // 本轮之后第一次读取没有回复；随后自动续轮创建、读取了最后一条通知并很快结束，判断等待时已不再等待
        when(sessionMessageService.getNextAssistantMessage(SESSION_ID, MESSAGE_ID))
                .thenReturn(null, buildAssistantMessage(wakeMessageId, AiSessionMessageStatusEnum.SUCCESS));
        when(sessionService.hasPendingSubAgent(SESSION_ID)).thenReturn(false);
        when(resultStream.read(any(StreamReadArgs.class))).thenReturn(ImmutableMap.of(RECORD_ID, ImmutableMap.of("type", "done", "data", "")));
        when(wakeStream.isExists()).thenReturn(true);
        when(wakeStream.read(any(StreamReadArgs.class))).thenReturn(ImmutableMap.of(RECORD_ID, ImmutableMap.of("type", "done", "data", "")));

        try (MockedConstruction<SseEmitter> mocked = mockConstruction(SseEmitter.class)) {
            runtime.openFollow(SESSION_ID, MESSAGE_ID, null);
            SseEmitter emitter = mocked.constructed().get(0);

            // 断言：关闭前再找一次，已结束的续轮照常从头转发，不发 idle 漏掉它
            InOrder inOrder = inOrder(emitter);
            inOrder.verify(emitter).send(sseEvent("stream", "\"" + MESSAGE_ID + "\""));
            inOrder.verify(emitter).send(sseEvent("done", null));
            inOrder.verify(emitter).send(sseEvent("stream", "\"" + wakeMessageId + "\""));
            inOrder.verify(emitter).send(sseEvent("done", null));
            inOrder.verify(emitter).send(sseEvent("idle", null));
            inOrder.verify(emitter).complete();
            verify(wakeStream).read(any(StreamReadArgs.class));
        }
    }

    @Test
    public void testOpenFollow_skipFinishedWithoutStream() throws Exception {
        Long failedMessageId = MESSAGE_ID + 1;
        RStream<String, String> failedStream = mockResultStream(failedMessageId);
        mockFollowRuntime();
        // 起点（重新进入会话时最近一条助手消息）已结束、结果流已过期；之后一条投递失败，结果流也不存在
        when(sessionMessageService.getSessionMessage(MESSAGE_ID))
                .thenReturn(buildAssistantMessage(MESSAGE_ID, AiSessionMessageStatusEnum.SUCCESS));
        when(sessionMessageService.getNextAssistantMessage(SESSION_ID, MESSAGE_ID))
                .thenReturn(buildAssistantMessage(failedMessageId, AiSessionMessageStatusEnum.FAILED));
        when(sessionService.hasPendingSubAgent(SESSION_ID)).thenReturn(false);

        try (MockedConstruction<SseEmitter> mocked = mockConstruction(SseEmitter.class)) {
            runtime.openFollow(SESSION_ID, MESSAGE_ID, null);
            SseEmitter emitter = mocked.constructed().get(0);

            // 断言：不转发正文、不卡在读取不存在的结果流上；逐条下发 stream 与库里终态的 done，前端据此结束并回读；没有后续后下发 idle
            InOrder inOrder = inOrder(emitter);
            inOrder.verify(emitter).send(sseEvent("stream", "\"" + MESSAGE_ID + "\""));
            inOrder.verify(emitter).send(sseEvent("done", "{\"status\":" + AiSessionMessageStatusEnum.SUCCESS.getStatus() + "}"));
            inOrder.verify(emitter).send(sseEvent("stream", "\"" + failedMessageId + "\""));
            inOrder.verify(emitter).send(sseEvent("done", "{\"status\":" + AiSessionMessageStatusEnum.FAILED.getStatus() + "}"));
            inOrder.verify(emitter).send(sseEvent("idle", null));
            inOrder.verify(emitter).complete();
            verify(resultStream, never()).read(any(StreamReadArgs.class));
            verify(failedStream, never()).read(any(StreamReadArgs.class));
            verify(sessionMessageService, times(2)).getNextAssistantMessage(SESSION_ID, failedMessageId);
        }
    }

    @Test
    public void testOpenFollow_terminalCursorThenNextReply() throws Exception {
        Long wakeMessageId = MESSAGE_ID + 1;
        RStream<String, String> wakeStream = mockResultStream(wakeMessageId);
        mockFollowRuntime();
        // 起点已结束、结果流仍在，续传位置正是已收到的 done（终帧）；之后的续轮已在库里
        when(sessionMessageService.getSessionMessage(MESSAGE_ID))
                .thenReturn(buildAssistantMessage(MESSAGE_ID, AiSessionMessageStatusEnum.SUCCESS));
        when(resultStream.rangeReversed(any(StreamRangeArgs.class)))
                .thenReturn(ImmutableMap.of(new StreamMessageId(3, 0), ImmutableMap.of("type", "done", "data", "")));
        when(sessionMessageService.getNextAssistantMessage(SESSION_ID, MESSAGE_ID))
                .thenReturn(buildAssistantMessage(wakeMessageId, AiSessionMessageStatusEnum.GENERATING));
        when(wakeStream.read(any(StreamReadArgs.class))).thenReturn(ImmutableMap.of(RECORD_ID, ImmutableMap.of("type", "done", "data", "")));
        when(sessionService.hasPendingSubAgent(SESSION_ID)).thenReturn(false);

        try (MockedConstruction<SseEmitter> mocked = mockConstruction(SseEmitter.class)) {
            runtime.openFollow(SESSION_ID, MESSAGE_ID, "3-0");
            SseEmitter emitter = mocked.constructed().get(0);

            // 断言：不再阻塞读取终帧之后的条目（直到超时），直接转发之后的续轮
            verify(resultStream, never()).read(any(StreamReadArgs.class));
            verify(emitter, never()).send(sseEvent("stream", "\"" + MESSAGE_ID + "\""));
            InOrder inOrder = inOrder(emitter);
            inOrder.verify(emitter).send(sseEvent("stream", "\"" + wakeMessageId + "\""));
            inOrder.verify(emitter).send(sseEvent("done", null));
            inOrder.verify(emitter).send(sseEvent("idle", null));
            inOrder.verify(emitter).complete();
        }
    }

    @Test
    public void testOpenFollow_triggeredWhileChecking() throws Exception {
        AtomicReference<Runnable> trigger = mockFollowRuntime();
        when(sessionMessageService.getSessionMessage(MESSAGE_ID))
                .thenReturn(buildAssistantMessage(MESSAGE_ID, AiSessionMessageStatusEnum.SUCCESS));
        // 复查期间被触发（例如最后一个子 Agent 正好结束）：这次判断仍要等待，但触发不能丢，结束后再复查一次
        AtomicInteger checks = new AtomicInteger();
        when(sessionService.hasPendingSubAgent(SESSION_ID)).thenAnswer(invocation -> {
            if (checks.incrementAndGet() == 1) {
                trigger.get().run();
                return true;
            }
            return false;
        });

        try (MockedConstruction<SseEmitter> mocked = mockConstruction(SseEmitter.class)) {
            runtime.openFollow(SESSION_ID, MESSAGE_ID, null);
            SseEmitter emitter = mocked.constructed().get(0);

            // 断言：复查两次后下发 idle 并关闭；复查期间的触发没有另起转发
            InOrder inOrder = inOrder(emitter);
            inOrder.verify(emitter).send(sseEvent("idle", null));
            inOrder.verify(emitter).complete();
            assertEquals(2, checks.get());
            // 起点已结束、结果流不存在：只下发一次 stream 与 done，不转发正文
            verify(emitter, times(1)).send(sseEvent("stream", null));
            verify(resultStream, never()).read(any(StreamReadArgs.class));
        }
    }

    @Test
    public void testOpenFollow_notTerminalCompletes() throws Exception {
        mockFollowRuntime();
        // 单连接超过最长时长仍未到终态：结束连接，由前端续传；不下发 idle，也不再复查
        aiProperties.getSession().getStream().setTimeoutMs(50L);
        when(resultStream.read(any(StreamReadArgs.class))).thenReturn(Collections.emptyMap());
        when(resultStream.isExists()).thenReturn(true);

        try (MockedConstruction<SseEmitter> mocked = mockConstruction(SseEmitter.class)) {
            runtime.openFollow(SESSION_ID, MESSAGE_ID, "5-0");
            SseEmitter emitter = mocked.constructed().get(0);

            verify(emitter).complete();
            verify(emitter, never()).send(sseEvent("idle", null));
            verify(sessionService, never()).hasPendingSubAgent(any());
            verify(sessionMessageService, never()).getNextAssistantMessage(any(), any());
        }
    }

    @Test
    public void testOpenFollow_cancelled() throws Exception {
        AtomicReference<Runnable> trigger = mockFollowRuntime();
        when(sessionMessageService.getSessionMessage(MESSAGE_ID))
                .thenReturn(buildAssistantMessage(MESSAGE_ID, AiSessionMessageStatusEnum.SUCCESS));
        when(sessionService.hasPendingSubAgent(SESSION_ID)).thenReturn(true);

        try (MockedConstruction<SseEmitter> mocked = mockConstruction(SseEmitter.class)) {
            runtime.openFollow(SESSION_ID, MESSAGE_ID, null);
            SseEmitter emitter = mocked.constructed().get(0);

            // 调用：客户端断开（连接结束回调只注册一次）
            ArgumentCaptor<Runnable> completion = ArgumentCaptor.forClass(Runnable.class);
            verify(emitter, times(1)).onCompletion(completion.capture());
            completion.getValue().run();
            // 断言：移除登记；之后的触发不再复查
            verify(sessionEventManager).removeSubscriber(SESSION_ID, emitter);
            trigger.get().run();
            verify(sessionService, times(1)).hasPendingSubAgent(SESSION_ID);
            verify(emitter, never()).complete();
        }
    }

    private static AiSessionMessageDO buildAssistantMessage(Long id, AiSessionMessageStatusEnum status) {
        return new AiSessionMessageDO().setId(id).setSessionId(SESSION_ID)
                .setRole(AiSessionMessageRoleEnum.ASSISTANT.getRole()).setStatus(status.getStatus());
    }

    /**
     * 跟随会话：转发线程改为同步执行，并记下登记的复查
     */
    private AtomicReference<Runnable> mockFollowRuntime() {
        ExecutorService executor = mock(ExecutorService.class);
        doAnswer(invocation -> {
            ((Runnable) invocation.getArgument(0)).run();
            return null;
        }).when(executor).execute(any());
        ReflectionTestUtils.setField(runtime, "sseExecutor", executor);
        AtomicReference<Runnable> trigger = new AtomicReference<>();
        doAnswer(invocation -> {
            trigger.set(invocation.getArgument(2));
            return null;
        }).when(sessionEventManager).addSubscriber(eq(SESSION_ID), any(), any());
        return trigger;
    }

    @SuppressWarnings("unchecked")
    private RStream<String, String> mockResultStream(Long messageId) {
        RStream<String, String> stream = mock(RStream.class);
        doReturn(stream).when(redissonClient).getStream(eq("ai1:session:result:" + messageId), any(Codec.class));
        return stream;
    }

    /**
     * 匹配 SSE 事件：按事件名，data 不为空时同时匹配 data
     */
    private static SseEmitter.SseEventBuilder sseEvent(String name, String data) {
        return argThat(builder -> {
            if (builder == null) {
                return false;
            }
            String text = builder.build().stream().map(item -> String.valueOf(item.getData())).collect(Collectors.joining());
            return text.contains("event:" + name + "\n") && (data == null || text.contains("data:" + data + "\n"));
        });
    }

    @Test
    public void testFailLostMessage_generating() {
        AtomicReference<Long> tenantRef = new AtomicReference<>();
        when(taskLock.isHeldByCurrentThread()).thenReturn(true);
        when(sessionMessageService.failGeneratingAssistantMessage(MESSAGE_ID)).thenAnswer(invocation -> {
            tenantRef.set(TenantContextHolder.getTenantId());
            return true;
        });

        // 没有 worker 执行、结果流不存在：判定丢失，按任务的租户只更新仍在生成中的助手消息
        assertTrue(runtime.failLostMessage(MESSAGE_ID, TENANT_ID));

        assertEquals(TENANT_ID, tenantRef.get());
        verify(sessionMessageService, never()).updateGeneratingAssistantMessage(any());
        verify(taskLock).unlock();
    }

    @Test
    public void testFailLostMessage_updateFailedStillLost() {
        when(taskLock.isHeldByCurrentThread()).thenReturn(true);
        when(sessionMessageService.failGeneratingAssistantMessage(MESSAGE_ID)).thenThrow(new IllegalStateException("数据库超时"));

        // 回写失败不抛出，仍按丢失结束连接；执行锁释放
        assertTrue(runtime.failLostMessage(MESSAGE_ID, TENANT_ID));
        verify(taskLock).unlock();
    }

    @Test
    public void testFailLostMessage_workerExecuting() {
        // worker 持有执行锁（刚开始生成，结果流尚未出现）：不是丢失，不改动消息
        when(taskLock.tryLock()).thenReturn(false);

        assertFalse(runtime.failLostMessage(MESSAGE_ID, TENANT_ID));

        verify(sessionMessageService, never()).failGeneratingAssistantMessage(any());
        verify(taskLock, never()).unlock();
    }

    @Test
    public void testFailLostMessage_resultStreamAppeared() {
        // 判定之后、拿到执行锁之前 worker 已执行过：结果流已出现，不是丢失
        when(taskLock.isHeldByCurrentThread()).thenReturn(true);
        when(resultStream.isExists()).thenReturn(true);

        assertFalse(runtime.failLostMessage(MESSAGE_ID, TENANT_ID));

        verify(sessionMessageService, never()).failGeneratingAssistantMessage(any());
        verify(taskLock).unlock();
    }

    // ========== 任务消费：生成 ==========

    @Test
    public void testHandleTask_withoutTenant() {
        // 任务没有租户时，在无租户上下文中生成
        AtomicReference<Long> tenantIdInGenerate = new AtomicReference<>(-1L);
        mockGenerate(newAgent().setId(AGENT_ID).setName("客服").setProviderId(1L).setModelId(2L), "您好");
        when(agentService.validateAgentUsable(AGENT_ID, USER_ID)).thenAnswer(invocation -> {
            tenantIdInGenerate.set(TenantContextHolder.getTenantId());
            return newAgent().setId(AGENT_ID).setName("客服").setProviderId(1L).setModelId(2L);
        });
        Map<String, String> fields = buildTaskFields();
        fields.remove("tenantId");

        runtime.handleTask(RECORD_ID, fields);

        assertNull(tenantIdInGenerate.get());
        verify(sessionMessageService).updateGeneratingAssistantMessage(argThat(message ->
                AiSessionMessageStatusEnum.SUCCESS.getStatus().equals(message.getStatus())));
        verify(taskStream).ack("ai1-session-workers", RECORD_ID);
    }

    @Test
    public void testHandleTask_generateInTaskTenant() {
        AtomicReference<Long> tenantIdInGenerate = new AtomicReference<>();
        mockGenerate(newAgent().setId(AGENT_ID).setName("客服").setProviderId(1L).setModelId(2L), "您", "好");
        when(agentService.validateAgentUsable(AGENT_ID, USER_ID)).thenAnswer(invocation -> {
            tenantIdInGenerate.set(TenantContextHolder.getTenantId());
            return newAgent().setId(AGENT_ID).setName("客服").setProviderId(1L).setModelId(2L);
        });

        runtime.handleTask(RECORD_ID, buildTaskFields());

        // 任务租户内生成，结束后清理
        assertEquals(TENANT_ID, tenantIdInGenerate.get());
        assertNull(TenantContextHolder.getTenantId());
        // 回填：正文分块、实际模型、状态；刷新会话活跃时间
        ArgumentCaptor<AiSessionMessageDO> captor = ArgumentCaptor.forClass(AiSessionMessageDO.class);
        verify(sessionMessageService).updateGeneratingAssistantMessage(captor.capture());
        AiSessionMessageDO saved = captor.getValue();
        assertEquals(MESSAGE_ID, saved.getId());
        assertEquals(AiSessionMessageStatusEnum.SUCCESS.getStatus(), saved.getStatus());
        assertEquals(2L, saved.getModelId());
        assertEquals("gpt-4o", saved.getModel());
        assertNotNull(saved.getRequestId());
        assertEquals(1, saved.getParts().size());
        assertEquals("text", saved.getParts().get(0).getType());
        assertEquals("您好", saved.getParts().get(0).getText());
        verify(sessionService).touchSession(SESSION_ID);
        // 结果流：ping 开始，delta 增量，usage，done
        List<String> types = captureResultTypes();
        assertEquals("ping", types.get(0));
        assertTrue(types.contains("delta"));
        assertEquals("usage", types.get(types.size() - 2));
        assertEquals("done", types.get(types.size() - 1));
    }

    @Test
    public void testHandleTask_whitespaceChunks() {
        // 空格、换行也是有效增量，只跳过空串
        mockGenerate(newAgent().setId(AGENT_ID).setName("客服").setProviderId(1L).setModelId(2L),
                "你好", " ", "\n", "世界", "");

        runtime.handleTask(RECORD_ID, buildTaskFields());

        verify(sessionMessageService).updateGeneratingAssistantMessage(argThat(message ->
                message.getParts().size() == 1 && "你好 \n世界".equals(message.getParts().get(0).getText())));
    }

    @Test
    public void testHandleTask_requestLogCarriesAgentAndSession() {
        mockGenerate(newAgent().setId(AGENT_ID).setName("客服").setProviderId(1L).setModelId(2L), "您好");
        AiRequestLogCreateReqDTO requestLog = new AiRequestLogCreateReqDTO();
        when(requestLogService.buildCreateReqDTO(anyString(), eq(USER_ID), eq(AiRequestLogBizTypeEnum.CHAT), eq(MESSAGE_ID), any()))
                .thenReturn(requestLog);

        runtime.handleTask(RECORD_ID, buildTaskFields());

        // 一次生成一行请求日志：biz_id 指向助手消息，带 Agent、会话维度
        assertEquals(AGENT_ID, requestLog.getAgentId());
        assertEquals(SESSION_ID, requestLog.getSessionId());
        verify(requestLogService).createRequestLogAsync(same(requestLog));
        assertEquals(AiRequestLogStatusEnum.SUCCESS.getStatus(), requestLog.getStatus(), requestLog.getErrorMessage());
    }

    @Test
    public void testHandleTask_mcpToolSearchSingleRequestLog() {
        // 准备参数：MCP 工具较多，两个都延迟加载；模型先检索、再调用检索到的工具、最后回答
        mockGenerate(newAgent().setId(AGENT_ID).setName("客服").setProviderId(1L).setModelId(2L));
        AtomicInteger orderCalls = new AtomicInteger();
        ToolCallback orderTool = FunctionToolCallback.builder("mcp_order_query",
                        (Map<String, Object> arguments) -> "已发货 " + orderCalls.incrementAndGet())
                .description("Query order status").inputType(Map.class).inputSchema("{\"type\":\"object\",\"properties\":{}}").build();
        ToolCallback weatherTool = FunctionToolCallback.builder("mcp_weather", (Map<String, Object> arguments) -> "晴")
                .description("Query weather").inputType(Map.class).inputSchema("{\"type\":\"object\",\"properties\":{}}").build();
        AiToolProvider provider = mock(AiToolProvider.class);
        when(provider.getToolCallbacks(any())).thenAnswer(invocation -> {
            AiToolContext toolContext = invocation.getArgument(0);
            toolContext.getDeferredToolNames().addAll(ImmutableList.of("mcp_order_query", "mcp_weather"));
            return ImmutableList.of(orderTool, weatherTool);
        });
        ReflectionTestUtils.setField(runtime, "toolProviders", ImmutableList.of(provider));
        List<Prompt> prompts = new CopyOnWriteArrayList<>();
        List<AssistantMessage> script = ImmutableList.of(
                AssistantMessage.builder().content("").toolCalls(ImmutableList.of(new AssistantMessage.ToolCall("call_1", "function",
                        AiMcpToolSearchAdvisor.TOOL_SEARCH_NAME, "{\"query\":\"order\"}"))).build(),
                AssistantMessage.builder().content("").toolCalls(ImmutableList.of(new AssistantMessage.ToolCall("call_2", "function",
                        "mcp_order_query", "{}"))).build(),
                new AssistantMessage("订单已发货"));
        when(chatModel.stream(any(Prompt.class))).thenAnswer(invocation -> {
            prompts.add(invocation.getArgument(0));
            return Flux.just(new ChatResponse(ImmutableList.of(new Generation(script.get(prompts.size() - 1)))));
        });
        AiRequestLogCreateReqDTO requestLog = new AiRequestLogCreateReqDTO();
        when(requestLogService.buildCreateReqDTO(anyString(), eq(USER_ID), eq(AiRequestLogBizTypeEnum.CHAT), eq(MESSAGE_ID), any()))
                .thenReturn(requestLog);

        // 调用
        runtime.handleTask(RECORD_ID, buildTaskFields());

        // 断言：第一次请求只发检索工具，检索后加入订单工具；订单工具只执行一次
        assertEquals(3, prompts.size());
        assertEquals(ImmutableList.of(AiMcpToolSearchAdvisor.TOOL_SEARCH_NAME), getToolNames(prompts.get(0)));
        assertEquals(ImmutableList.of(AiMcpToolSearchAdvisor.TOOL_SEARCH_NAME, "mcp_order_query"), getToolNames(prompts.get(1)));
        assertEquals(1, orderCalls.get());
        // 断言：计费不变。三次模型调用记在同一行请求日志（每轮登记一次用量），整个回复只写一行，按成功收尾
        verify(requestLogService, times(1)).buildCreateReqDTO(anyString(), any(), eq(AiRequestLogBizTypeEnum.CHAT), any(), any());
        verify(requestLogService, times(3)).setCreateReqDTO(same(requestLog), isNull(), anyString());
        verify(requestLogService).createRequestLogAsync(same(requestLog));
        assertEquals(AiRequestLogStatusEnum.SUCCESS.getStatus(), requestLog.getStatus(), requestLog.getErrorMessage());
        // 断言：检索与调用都登记为工具分块，回复成功
        ArgumentCaptor<AiSessionMessageDO> captor = ArgumentCaptor.forClass(AiSessionMessageDO.class);
        verify(sessionMessageService, atLeastOnce()).updateGeneratingAssistantMessage(captor.capture());
        AiSessionMessageDO saved = captor.getValue();
        assertEquals(AiSessionMessageStatusEnum.SUCCESS.getStatus(), saved.getStatus());
        List<String> toolNames = saved.getParts().stream().filter(part -> part.getToolCall() != null)
                .map(part -> part.getToolCall().getName()).collect(Collectors.toList());
        assertEquals(ImmutableList.of(AiMcpToolSearchAdvisor.TOOL_SEARCH_NAME, "mcp_order_query"), toolNames);
    }

    private static List<String> getToolNames(Prompt prompt) {
        return ((ToolCallingChatOptions) prompt.getOptions()).getToolCallbacks().stream()
                .map(callback -> callback.getToolDefinition().name()).collect(Collectors.toList());
    }

    @Test
    public void testHandleTask_sessionModelOverridesAgentModel() {
        // 会话改选了模型：按所选模型运行，不按 Agent 默认模型
        AiAgentDO agent = newAgent().setId(AGENT_ID).setName("客服").setProviderId(1L).setModelId(2L);
        mockGenerate(agent, "您好");
        when(sessionService.getSession(SESSION_ID)).thenReturn(new AiSessionDO().setId(SESSION_ID).setUserId(USER_ID).setModelId(3L));
        when(modelService.validateChatModel(isNull(), eq(3L))).thenReturn(buildModel(3L, "deepseek-chat"));
        when(modelService.getChatModel(eq(3L), eq(SESSION_ID))).thenReturn(chatModel);

        runtime.handleTask(RECORD_ID, buildTaskFields());

        verify(modelService, never()).validateChatModel(eq(1L), eq(2L));
        verify(sessionMessageService).updateGeneratingAssistantMessage(argThat(message -> Long.valueOf(3L).equals(message.getModelId())
                && "deepseek-chat".equals(message.getModel())));
    }

    @Test
    public void testHandleTask_revalidateAgentUsable() {
        // P3：生成可能发生在其他节点，Agent 对会话用户不再可用时失败，不调用模型
        when(sessionService.getSession(SESSION_ID)).thenReturn(new AiSessionDO().setId(SESSION_ID).setUserId(USER_ID));
        when(agentService.validateAgentUsable(AGENT_ID, USER_ID)).thenThrow(new IllegalStateException("Agent 不可用"));

        runtime.handleTask(RECORD_ID, buildTaskFields());

        verifyNoInteractions(chatModel);
        verify(sessionMessageService).updateGeneratingAssistantMessage(argThat(message ->
                AiSessionMessageStatusEnum.FAILED.getStatus().equals(message.getStatus())));
        assertEquals(ImmutableList.of("ping", "error", "done"), captureResultTypes());
        assertEquals(ImmutableList.of("\"\"", "\"本条回复生成失败\"", "{\"status\":2}"), captureResultData());
        verify(taskStream).ack("ai1-session-workers", RECORD_ID);
    }

    @Test
    public void testHandleTask_generateFailed() {
        // 会话不存在：失败，回填固定失败提示，不拼接原始异常
        when(sessionService.getSession(SESSION_ID)).thenReturn(null);

        runtime.handleTask(RECORD_ID, buildTaskFields());

        verify(sessionMessageService).updateGeneratingAssistantMessage(argThat(message ->
                AiSessionMessageStatusEnum.FAILED.getStatus().equals(message.getStatus())));
        assertEquals(ImmutableList.of("ping", "error", "done"), captureResultTypes());
        verify(taskStream).ack("ai1-session-workers", RECORD_ID);
    }

    @Test
    public void testHandleTask_historyKeepsWholeViewAndCurrentQuestionOnce() {
        // 不做 F7：历史不丢弃旧轮；当前提问只加一次，生成中的占位被忽略
        mockGenerate(newAgent().setId(AGENT_ID).setName("客服").setProviderId(1L).setModelId(2L), "您好");
        List<AiSessionMessageDO> history = new ArrayList<>();
        history.add(buildMessage(1L, AiSessionMessageRoleEnum.USER, "一问", AiSessionMessageStatusEnum.SUCCESS));
        history.add(buildMessage(2L, AiSessionMessageRoleEnum.ASSISTANT, "一答", AiSessionMessageStatusEnum.SUCCESS));
        history.add(buildMessage(3L, AiSessionMessageRoleEnum.USER, "二问", AiSessionMessageStatusEnum.SUCCESS));
        history.add(buildMessage(4L, AiSessionMessageRoleEnum.ASSISTANT, "二答", AiSessionMessageStatusEnum.SUCCESS));
        // 当前提问已落库，应被移除；生成中的占位应被忽略
        history.add(buildMessage(5L, AiSessionMessageRoleEnum.USER, "你好", AiSessionMessageStatusEnum.SUCCESS));
        history.add(buildMessage(6L, AiSessionMessageRoleEnum.ASSISTANT, "", AiSessionMessageStatusEnum.GENERATING));
        mockHistory(0L, history);

        runtime.handleTask(RECORD_ID, buildTaskFields());

        ArgumentCaptor<Prompt> captor = ArgumentCaptor.forClass(Prompt.class);
        verify(chatModel).stream(captor.capture());
        List<Message> messages = captor.getValue().getInstructions();
        assertInstanceOf(SystemMessage.class, messages.get(0));
        // 一问、一答、二问、二答、当前提问
        assertEquals(6, messages.size());
        assertEquals("一问", messages.get(1).getText());
        assertInstanceOf(AssistantMessage.class, messages.get(4));
        assertEquals("你好", messages.get(5).getText());
    }

    // ========== 上下文压缩 ==========

    @Test
    public void testHandleTask_compactBeforeRequest() {
        // 达到阈值：首个对话请求之前同步压缩；started、finished 各一次，finished 带摘要编号；发给模型的是摘要 + 保留的原文 + 当前提问
        mockGenerate(newAgent().setId(AGENT_ID).setName("客服").setProviderId(1L).setModelId(2L));
        mockCompactionThreshold();
        List<AiSessionMessageDO> history = buildTwoTurns();
        mockHistory(0L, history);
        when(stopBucket.setIfAbsent(startsWith("compacting:"), any(Duration.class))).thenReturn(true);
        when(chatModel.stream(any(Prompt.class))).thenReturn(Flux.just(buildChunk("这是摘要")), Flux.just(buildChunk("回复")));
        AiSessionMessageDO summary = mockSummarySaved(2L, 0L);

        runtime.handleTask(RECORD_ID, buildTaskFields());

        // 摘要消息：角色为 summary，覆盖到第一轮末尾
        ArgumentCaptor<AiSessionMessageDO> summaryCaptor = ArgumentCaptor.forClass(AiSessionMessageDO.class);
        verify(sessionMessageService).createCompactSummaryMessage(eq(MESSAGE_ID), summaryCaptor.capture(), any());
        assertEquals(AiSessionMessageRoleEnum.SUMMARY.getRole(), summaryCaptor.getValue().getRole());
        assertEquals(AiSessionMessageStatusEnum.SUCCESS.getStatus(), summaryCaptor.getValue().getStatus());
        assertEquals("这是摘要", summaryCaptor.getValue().getParts().get(0).getText());
        assertEquals(2L, summaryCaptor.getValue().getParts().get(1).getCompaction().getCoveredThroughMessageId());
        assertEquals("auto", summaryCaptor.getValue().getParts().get(1).getCompaction().getTrigger());
        // 事件：只有 started、finished；finished 带摘要编号，不带覆盖边界和正文
        assertEquals(ImmutableList.of("ping", "compaction", "compaction", "delta", "usage", "done"), captureResultTypes());
        List<String> compactions = captureResultDataList("compaction");
        assertEquals("{\"status\":\"started\"}", compactions.get(0));
        assertEquals("{\"status\":\"finished\",\"summaryMessageId\":\"" + summary.getId() + "\"}", compactions.get(1));
        // 压缩阶段标记：取值带本次压缩的唯一标识，退出时只释放自己写入的那一个
        ArgumentCaptor<String> phaseCaptor = ArgumentCaptor.forClass(String.class);
        verify(stopBucket).setIfAbsent(phaseCaptor.capture(), eq(Duration.ofMillis(90_000)));
        assertTrue(phaseCaptor.getValue().length() > "compacting:".length());
        verify(stopBucket).compareAndSet(phaseCaptor.getValue(), null);
        // 对话请求：系统指令、摘要、第二轮、当前提问
        ArgumentCaptor<Prompt> captor = ArgumentCaptor.forClass(Prompt.class);
        verify(chatModel, times(2)).stream(captor.capture());
        List<Message> messages = captor.getAllValues().get(1).getInstructions();
        assertEquals(5, messages.size());
        assertTrue(messages.get(1).getText().endsWith("这是摘要"));
        assertEquals("二问", messages.get(2).getText());
        assertEquals("你好", messages.get(4).getText());
        // 两行请求日志：会话摘要、聊天
        verify(requestLogService).buildCreateReqDTO(anyString(), eq(USER_ID), eq(AiRequestLogBizTypeEnum.SESSION_SUMMARY), eq(SESSION_ID), any());
        verify(requestLogService).buildCreateReqDTO(anyString(), eq(USER_ID), eq(AiRequestLogBizTypeEnum.CHAT), eq(MESSAGE_ID), any());
    }

    @Test
    public void testHandleTask_compactFailedContinues() {
        // 摘要没成功、完整视图仍装得下：finished 不带摘要编号，照常回复，不丢轮
        mockGenerate(newAgent().setId(AGENT_ID).setName("客服").setProviderId(1L).setModelId(2L));
        mockCompactionThreshold();
        mockHistory(0L, buildTwoTurns());
        when(stopBucket.setIfAbsent(startsWith("compacting:"), any(Duration.class))).thenReturn(true);
        when(chatModel.stream(any(Prompt.class))).thenReturn(Flux.error(new IllegalStateException("摘要模型不可用")),
                Flux.just(buildChunk("回复")));

        runtime.handleTask(RECORD_ID, buildTaskFields());

        verify(sessionMessageService, never()).createCompactSummaryMessage(any(), any(), any());
        assertEquals(ImmutableList.of("ping", "compaction", "compaction", "delta", "usage", "done"), captureResultTypes());
        assertEquals("{\"status\":\"finished\"}", captureResultDataList("compaction").get(1));
        ArgumentCaptor<Prompt> captor = ArgumentCaptor.forClass(Prompt.class);
        verify(chatModel, times(2)).stream(captor.capture());
        assertEquals(6, captor.getAllValues().get(1).getInstructions().size());
        verify(sessionMessageService).updateGeneratingAssistantMessage(argThat(message ->
                AiSessionMessageStatusEnum.SUCCESS.getStatus().equals(message.getStatus())));
    }

    @Test
    public void testHandleTask_compactStopRequestedFirst() {
        // 停止意图先到：不压缩，按已停止收尾，不发 compaction 事件
        mockGenerate(newAgent().setId(AGENT_ID).setName("客服").setProviderId(1L).setModelId(2L));
        mockCompactionThreshold();
        mockHistory(0L, buildTwoTurns());
        // 开始生成时还没有停止意图；进入压缩阶段时停止意图已先写入
        when(stopBucket.get()).thenReturn(null, "1");
        when(stopBucket.setIfAbsent(startsWith("compacting:"), any(Duration.class))).thenReturn(false);

        runtime.handleTask(RECORD_ID, buildTaskFields());

        verify(chatModel, never()).stream(any(Prompt.class));
        verify(sessionMessageService).updateGeneratingAssistantMessage(argThat(message ->
                AiSessionMessageStatusEnum.STOPPED.getStatus().equals(message.getStatus())));
        assertEquals(ImmutableList.of("ping", "done"), captureResultTypes());
        verify(stopBucket, never()).compareAndSet(any(), any());
    }

    @Test
    public void testHandleTask_overflowRemedy() {
        // 首个对话请求被明确拒为输入超窗、尚无输出：补救压缩一次，在同一占位上重发一次
        mockGenerate(newAgent().setId(AGENT_ID).setName("客服").setProviderId(1L).setModelId(2L));
        // 没有达到主动压缩的阈值；保留预算调小，使第一轮成为可压缩的完整前缀
        aiProperties.getSession().getCompaction().setKeepTokens(1);
        mockHistory(0L, buildTwoTurns());
        when(stopBucket.setIfAbsent(startsWith("compacting:"), any(Duration.class))).thenReturn(true);
        when(chatModel.stream(any(Prompt.class))).thenReturn(Flux.error(buildOverflowException("context_length_exceeded")),
                Flux.just(buildChunk("这是摘要")), Flux.just(buildChunk("回复")));
        mockSummarySaved(2L, 0L);

        runtime.handleTask(RECORD_ID, buildTaskFields());

        ArgumentCaptor<AiSessionMessageDO> summaryCaptor = ArgumentCaptor.forClass(AiSessionMessageDO.class);
        verify(sessionMessageService).createCompactSummaryMessage(eq(MESSAGE_ID), summaryCaptor.capture(), any());
        assertEquals("reactive", summaryCaptor.getValue().getParts().get(1).getCompaction().getTrigger());
        assertEquals(ImmutableList.of("ping", "compaction", "compaction", "delta", "usage", "done"), captureResultTypes());
        // 三次模型调用：被拒的对话请求、摘要、重发的对话请求；重发的是摘要 + 第二轮 + 当前提问
        ArgumentCaptor<Prompt> captor = ArgumentCaptor.forClass(Prompt.class);
        verify(chatModel, times(3)).stream(captor.capture());
        assertEquals(6, captor.getAllValues().get(0).getInstructions().size());
        assertEquals(5, captor.getAllValues().get(2).getInstructions().size());
        verify(sessionMessageService).updateGeneratingAssistantMessage(argThat(message ->
                AiSessionMessageStatusEnum.SUCCESS.getStatus().equals(message.getStatus())));
        // 被拒的请求、重发的请求各记一行聊天日志
        verify(requestLogService, times(2)).buildCreateReqDTO(anyString(), eq(USER_ID), eq(AiRequestLogBizTypeEnum.CHAT), eq(MESSAGE_ID), any());
    }

    @Test
    public void testHandleTask_overflowAfterCompactionNoSecondSummary() {
        // 主动压缩已经用过本轮的摘要机会（即使失败）：首个请求再被拒为超窗时不再摘要、不重发
        mockGenerate(newAgent().setId(AGENT_ID).setName("客服").setProviderId(1L).setModelId(2L));
        mockCompactionThreshold();
        mockHistory(0L, buildTwoTurns());
        when(stopBucket.setIfAbsent(startsWith("compacting:"), any(Duration.class))).thenReturn(true);
        when(chatModel.stream(any(Prompt.class))).thenReturn(Flux.error(new IllegalStateException("摘要模型不可用")),
                Flux.error(buildOverflowException("context_length_exceeded")));

        runtime.handleTask(RECORD_ID, buildTaskFields());

        verify(chatModel, times(2)).stream(any(Prompt.class));
        verify(sessionMessageService, never()).createCompactSummaryMessage(any(), any(), any());
        assertEquals(ImmutableList.of("ping", "compaction", "compaction", "error", "done"), captureResultTypes());
        assertTrue(captureResultData("error").contains(AiSessionStreamRuntime.CONTEXT_TOO_LONG_MESSAGE));
    }

    @Test
    public void testHandleTask_overflowRemedyAfterPhaseNotEntered() {
        // 主动压缩没有进入压缩阶段（键上是其他执行方残留的标记）：没有调用摘要模型，不算用掉本轮的摘要机会；
        // 首个请求被拒为超窗时仍可补救一次，整轮只有一次摘要调用
        mockGenerate(newAgent().setId(AGENT_ID).setName("客服").setProviderId(1L).setModelId(2L));
        mockCompactionThreshold();
        mockHistory(0L, buildTwoTurns());
        when(stopBucket.setIfAbsent(startsWith("compacting:"), any(Duration.class))).thenReturn(false, true);
        when(stopBucket.get()).thenReturn(null, "compacting:other");
        when(chatModel.stream(any(Prompt.class))).thenReturn(Flux.error(buildOverflowException("context_length_exceeded")),
                Flux.just(buildChunk("这是摘要")), Flux.just(buildChunk("回复")));
        mockSummarySaved(2L, 0L);

        runtime.handleTask(RECORD_ID, buildTaskFields());

        ArgumentCaptor<AiSessionMessageDO> summaryCaptor = ArgumentCaptor.forClass(AiSessionMessageDO.class);
        verify(sessionMessageService).createCompactSummaryMessage(eq(MESSAGE_ID), summaryCaptor.capture(), any());
        assertEquals("reactive", summaryCaptor.getValue().getParts().get(1).getCompaction().getTrigger());
        verify(stopBucket, times(2)).setIfAbsent(startsWith("compacting:"), any(Duration.class));
        // 三次模型调用：被拒的对话请求、摘要、重发的对话请求
        verify(chatModel, times(3)).stream(any(Prompt.class));
        verify(requestLogService).buildCreateReqDTO(anyString(), eq(USER_ID), eq(AiRequestLogBizTypeEnum.SESSION_SUMMARY), eq(SESSION_ID), any());
        assertEquals(ImmutableList.of("ping", "compaction", "compaction", "delta", "usage", "done"), captureResultTypes());
        verify(sessionMessageService).updateGeneratingAssistantMessage(argThat(message ->
                AiSessionMessageStatusEnum.SUCCESS.getStatus().equals(message.getStatus())));
    }

    @Test
    public void testHandleTask_overflowRemedyAfterSummaryPreparationFailed() {
        // 主动压缩进入了压缩阶段，但取模型客户端就失败：没有调用摘要模型，不算用掉本轮的摘要机会；
        // 之后对话的首个请求被拒为超窗时仍可补救一次，整轮只有一次摘要调用
        mockGenerate(newAgent().setId(AGENT_ID).setName("客服").setProviderId(1L).setModelId(2L));
        mockCompactionThreshold();
        mockHistory(0L, buildTwoTurns());
        when(stopBucket.setIfAbsent(startsWith("compacting:"), any(Duration.class))).thenReturn(true);
        // 取模型客户端的顺序：主动压缩（失败）、对话、补救压缩
        when(modelService.getChatModel(eq(2L), eq(SESSION_ID)))
                .thenThrow(new IllegalStateException("模型客户端创建失败")).thenReturn(chatModel);
        when(chatModel.stream(any(Prompt.class))).thenReturn(Flux.error(buildOverflowException("context_length_exceeded")),
                Flux.just(buildChunk("这是摘要")), Flux.just(buildChunk("回复")));
        AiSessionMessageDO summary = mockSummarySaved(2L, 0L);

        runtime.handleTask(RECORD_ID, buildTaskFields());

        // 三次模型调用：被拒的对话请求、摘要、重发的对话请求；摘要调用、摘要消息都只有一次，来自补救
        verify(chatModel, times(3)).stream(any(Prompt.class));
        verify(requestLogService).buildCreateReqDTO(anyString(), eq(USER_ID), eq(AiRequestLogBizTypeEnum.SESSION_SUMMARY), eq(SESSION_ID), any());
        ArgumentCaptor<AiSessionMessageDO> summaryCaptor = ArgumentCaptor.forClass(AiSessionMessageDO.class);
        verify(sessionMessageService).createCompactSummaryMessage(eq(MESSAGE_ID), summaryCaptor.capture(), any());
        assertEquals("reactive", summaryCaptor.getValue().getParts().get(1).getCompaction().getTrigger());
        // 两次压缩各有一对 started、finished：第一次没有摘要，第二次带摘要编号
        assertEquals(ImmutableList.of("ping", "compaction", "compaction", "compaction", "compaction", "delta", "usage", "done"),
                captureResultTypes());
        assertEquals(ImmutableList.of("{\"status\":\"started\"}", "{\"status\":\"finished\"}", "{\"status\":\"started\"}",
                "{\"status\":\"finished\",\"summaryMessageId\":\"" + summary.getId() + "\"}"), captureResultDataList("compaction"));
        verify(sessionMessageService).updateGeneratingAssistantMessage(argThat(message ->
                AiSessionMessageStatusEnum.SUCCESS.getStatus().equals(message.getStatus())));
    }

    @Test
    public void testHandleTask_overflowRemedyStillOverflow() {
        // 补救压缩成功并重发，仍被明确拒为输入超窗：不再压缩、不再重发，以“上下文过长”结束
        mockGenerate(newAgent().setId(AGENT_ID).setName("客服").setProviderId(1L).setModelId(2L));
        aiProperties.getSession().getCompaction().setKeepTokens(1);
        mockHistory(0L, buildTwoTurns());
        when(stopBucket.setIfAbsent(startsWith("compacting:"), any(Duration.class))).thenReturn(true);
        when(chatModel.stream(any(Prompt.class))).thenReturn(Flux.error(buildOverflowException("context_length_exceeded")),
                Flux.just(buildChunk("这是摘要")), Flux.error(buildOverflowException("context_length_exceeded")));
        mockSummarySaved(2L, 0L);

        runtime.handleTask(RECORD_ID, buildTaskFields());

        // 三次模型调用：被拒的对话请求、摘要、重发后再次被拒的对话请求；摘要只有一次
        verify(chatModel, times(3)).stream(any(Prompt.class));
        verify(sessionMessageService).createCompactSummaryMessage(eq(MESSAGE_ID), any(), any());
        verify(stopBucket).setIfAbsent(startsWith("compacting:"), any(Duration.class));
        assertEquals(ImmutableList.of("ping", "compaction", "compaction", "error", "done"), captureResultTypes());
        assertTrue(captureResultData("error").contains(AiSessionStreamRuntime.CONTEXT_TOO_LONG_MESSAGE));
        verify(sessionMessageService).updateGeneratingAssistantMessage(argThat(message ->
                AiSessionMessageStatusEnum.FAILED.getStatus().equals(message.getStatus())));
    }

    @Test
    public void testHandleTask_overflowRemedyRetryOtherError() {
        // 补救压缩后重发，报的不是输入超窗：按原失败收尾，不改成“上下文过长”
        mockGenerate(newAgent().setId(AGENT_ID).setName("客服").setProviderId(1L).setModelId(2L));
        aiProperties.getSession().getCompaction().setKeepTokens(1);
        mockHistory(0L, buildTwoTurns());
        when(stopBucket.setIfAbsent(startsWith("compacting:"), any(Duration.class))).thenReturn(true);
        when(chatModel.stream(any(Prompt.class))).thenReturn(Flux.error(buildOverflowException("context_length_exceeded")),
                Flux.just(buildChunk("这是摘要")), Flux.error(buildOverflowException("invalid_request_error")));
        mockSummarySaved(2L, 0L);

        runtime.handleTask(RECORD_ID, buildTaskFields());

        assertEquals(ImmutableList.of("ping", "compaction", "compaction", "error", "done"), captureResultTypes());
        assertTrue(captureResultData("error").contains(AiSessionStreamRuntime.FAILED_NOTICE));
    }

    @Test
    public void testHandleTask_compactStartedWriteFailed() {
        // started 写入结果流失败：不调用摘要模型，不发 finished，释放自己的压缩标记，本轮按结果流写入失败收尾
        mockGenerate(newAgent().setId(AGENT_ID).setName("客服").setProviderId(1L).setModelId(2L));
        mockCompactionThreshold();
        mockHistory(0L, buildTwoTurns());
        when(stopBucket.setIfAbsent(startsWith("compacting:"), any(Duration.class))).thenReturn(true);
        doAnswer(invocation -> {
            StreamAddArgs<String, String> args = invocation.getArgument(0);
            if ("compaction".equals(readEntries(args).get("type"))) {
                throw new RedisException("结果流写入失败");
            }
            return null;
        }).when(resultStream).add(any());

        runtime.handleTask(RECORD_ID, buildTaskFields());

        verify(chatModel, never()).stream(any(Prompt.class));
        verify(sessionMessageService, never()).createCompactSummaryMessage(any(), any(), any());
        // 只尝试写过一次 started，没有 finished
        assertEquals(ImmutableList.of("ping", "compaction", "error", "done"), captureResultTypes());
        assertEquals(ImmutableList.of("{\"status\":\"started\"}"), captureResultDataList("compaction"));
        ArgumentCaptor<String> phaseCaptor = ArgumentCaptor.forClass(String.class);
        verify(stopBucket).setIfAbsent(phaseCaptor.capture(), any(Duration.class));
        verify(stopBucket).compareAndSet(phaseCaptor.getValue(), null);
        verify(sessionMessageService).updateGeneratingAssistantMessage(argThat(message ->
                AiSessionMessageStatusEnum.FAILED.getStatus().equals(message.getStatus())));
        assertTrue(captureResultData("error").contains(AiSessionStreamRuntime.FAILED_NOTICE));
    }

    @Test
    @Timeout(30)
    public void testHandleTask_stopRightAfterCompactionKeepsFinished() {
        // 压缩标记一释放，停止请求立即被接受并发起取消：取消排在 finished 之后，finished 不会被吞掉，之后按已停止收尾
        mockGenerate(newAgent().setId(AGENT_ID).setName("客服").setProviderId(1L).setModelId(2L));
        mockCompactionThreshold();
        mockHistory(0L, buildTwoTurns());
        when(stopBucket.setIfAbsent(startsWith("compacting:"), any(Duration.class))).thenReturn(true);
        when(chatModel.stream(any(Prompt.class))).thenReturn(Flux.just(buildChunk("这是摘要")));
        AtomicReference<AiSessionMessageDO> saved = new AtomicReference<>();
        when(sessionMessageService.createCompactSummaryMessage(eq(MESSAGE_ID), any(), any())).thenAnswer(invocation -> {
            saved.set(invocation.<AiSessionMessageDO>getArgument(1).setId(900L));
            return saved.get();
        });
        // 释放标记时，另一个线程（相当于停止通知的处理线程）发起取消，并等它开始争用运行上下文锁
        AtomicReference<Thread> canceller = new AtomicReference<>();
        when(stopBucket.compareAndSet(startsWith("compacting:"), isNull())).thenAnswer(invocation -> {
            Thread thread = new Thread(() -> ReflectionTestUtils.invokeMethod(runtime, "cancelRunContext", MESSAGE_ID));
            canceller.set(thread);
            thread.start();
            while (thread.getState() != Thread.State.BLOCKED && thread.getState() != Thread.State.TERMINATED) {
                Thread.yield();
            }
            return true;
        });
        // finished 写入之后会重新读取视图：在这里等取消生效，保证之后的步骤都能看到停止
        when(sessionMessageService.getLatestCompactSummaryMessage(SESSION_ID)).thenAnswer(invocation -> {
            Thread thread = canceller.get();
            if (thread != null) {
                try {
                    thread.join();
                } catch (InterruptedException e) {
                    // 取消会中断 worker 线程：被中断时停止提示已经写入
                    Thread.currentThread().interrupt();
                }
            }
            return saved.get();
        });

        runtime.handleTask(RECORD_ID, buildTaskFields());

        // started、finished 成对，finished 带摘要编号；之后不再发起对话请求，按已停止收尾
        assertEquals(ImmutableList.of("ping", "compaction", "compaction", "done"), captureResultTypes());
        List<String> compactions = captureResultDataList("compaction");
        assertEquals("{\"status\":\"started\"}", compactions.get(0));
        assertEquals("{\"status\":\"finished\",\"summaryMessageId\":\"900\"}", compactions.get(1));
        verify(chatModel).stream(any(Prompt.class));
        verify(sessionMessageService).updateGeneratingAssistantMessage(argThat(message ->
                AiSessionMessageStatusEnum.STOPPED.getStatus().equals(message.getStatus())));
        assertFalse(Thread.currentThread().isInterrupted());
    }

    @Test
    public void testHandleTask_compactLockLostInTransaction() {
        // 进落库事务时还持有执行权，等行锁期间被接管：事务内的校验抛出异常，旧 worker 不落摘要、不发 finished、不改消息
        mockGenerate(newAgent().setId(AGENT_ID).setName("客服").setProviderId(1L).setModelId(2L));
        mockCompactionThreshold();
        mockHistory(0L, buildTwoTurns());
        when(stopBucket.setIfAbsent(startsWith("compacting:"), any(Duration.class))).thenReturn(true);
        AtomicBoolean held = new AtomicBoolean(true);
        when(taskLock.isHeldByThread(anyLong())).thenAnswer(invocation -> held.get());
        when(chatModel.stream(any(Prompt.class))).thenReturn(Flux.just(buildChunk("这是摘要")));
        AtomicBoolean saved = new AtomicBoolean();
        when(sessionMessageService.createCompactSummaryMessage(eq(MESSAGE_ID), any(), any())).thenAnswer(invocation -> {
            held.set(false);
            invocation.<Runnable>getArgument(2).run();
            saved.set(true);
            return invocation.getArgument(1);
        });

        runtime.handleTask(RECORD_ID, buildTaskFields());

        verify(sessionMessageService).createCompactSummaryMessage(eq(MESSAGE_ID), any(), any());
        assertFalse(saved.get());
        verify(sessionMessageService, never()).getCompactSummaryMessageByRequestId(any(), any());
        verify(sessionMessageService, never()).updateGeneratingAssistantMessage(any());
        assertEquals(ImmutableList.of("ping", "compaction"), captureResultTypes());
        verify(stopBucket).compareAndSet(startsWith("compacting:"), isNull());
        verify(taskStream, never()).ack(any(), any());
    }

    @Test
    public void testHandleTask_overflowNotRecognized() {
        // 不是识别范围内的精确错误码：不补救、不重发，按原失败收尾
        mockGenerate(newAgent().setId(AGENT_ID).setName("客服").setProviderId(1L).setModelId(2L));
        mockHistory(0L, buildTwoTurns());
        when(chatModel.stream(any(Prompt.class))).thenReturn(Flux.error(buildOverflowException("invalid_request_error")));

        runtime.handleTask(RECORD_ID, buildTaskFields());

        verify(chatModel).stream(any(Prompt.class));
        verify(stopBucket, never()).setIfAbsent(startsWith("compacting:"), any(Duration.class));
        assertEquals(ImmutableList.of("ping", "error", "done"), captureResultTypes());
        assertTrue(captureResultData("error").contains(AiSessionStreamRuntime.FAILED_NOTICE));
    }

    @Test
    public void testHandleTask_continuationImageUrlNotSupported() {
        // mock 方法：本轮原提问（修复前写入的历史提问）带图片附件，模型是 Ollama
        when(sessionService.getSession(SESSION_ID)).thenReturn(new AiSessionDO().setId(SESSION_ID).setUserId(USER_ID));
        when(agentService.validateAgentUsable(AGENT_ID, USER_ID)).thenReturn(newAgent().setId(AGENT_ID)
                .setName("客服").setProviderId(1L).setModelId(2L));
        when(modelService.validateChatModel(1L, 2L)).thenReturn(new AiModelDO().setId(2L).setProviderId(1L)
                .setModel("qwen2.5vl").setName("qwen2.5vl").setPlatform(AiPlatformEnum.OLLAMA.getPlatform())
                .setType(AiModelTypeEnum.CHAT.getType()));
        when(sessionMessageService.getLastUserSessionMessage(SESSION_ID, MESSAGE_ID)).thenReturn(new AiSessionMessageDO()
                .setId(MESSAGE_ID - 2).setSessionId(SESSION_ID).setRole(AiSessionMessageRoleEnum.USER.getRole())
                .setParts(AiSessionUtils.buildTextParts("看看这张图"))
                .setAttachmentUrls(Collections.singletonList("http://127.0.0.1:48421/img/legacy.png?token=secret")));
        // 准备参数：回答提问后的续接
        Map<String, String> fields = buildTaskFields();
        fields.put("content", "");
        fields.put("continuation", "true");

        // 调用
        runtime.handleTask(RECORD_ID, fields);
        // 断言：不调用模型，按失败收尾；error 是平台不支持图片链接的明确原因，不带附件地址
        verify(modelService, never()).getChatModel(any(), any());
        ArgumentCaptor<AiSessionMessageDO> captor = ArgumentCaptor.forClass(AiSessionMessageDO.class);
        verify(sessionMessageService).updateGeneratingAssistantMessage(captor.capture());
        assertEquals(AiSessionMessageStatusEnum.FAILED.getStatus(), captor.getValue().getStatus());
        String error = captureResultData("error");
        assertEquals(JsonUtils.toJsonString("平台(Ollama)暂不支持图片链接输入，请去掉图片附件后重试"), error);
        assertFalse(error.contains("48421"));
    }

    @Test
    @Timeout(30)
    public void testHandleTask_overflowAfterOutput() {
        // 已有正文增量后才报超窗：不补救、不重发，以“上下文过长”结束，保留已生成内容
        mockGenerate(newAgent().setId(AGENT_ID).setName("客服").setProviderId(1L).setModelId(2L));
        mockHistory(0L, buildTwoTurns());
        // 超窗错误在「半句」的增量写入结果流之后才发出：toIterable 收到错误会立即抛出，不再交付还在缓冲里的分块，
        // 两者紧挨着发出时，worker 可能还没消费到「半句」
        Sinks.Many<ChatResponse> sink = Sinks.many().unicast().onBackpressureBuffer();
        sink.tryEmitNext(buildChunk("半句"));
        doAnswer(invocation -> {
            StreamAddArgs<String, String> args = invocation.getArgument(0);
            if ("delta".equals(readEntries(args).get("type"))) {
                sink.tryEmitError(buildOverflowException("context_length_exceeded"));
            }
            return null;
        }).when(resultStream).add(any());
        when(chatModel.stream(any(Prompt.class))).thenReturn(sink.asFlux());

        runtime.handleTask(RECORD_ID, buildTaskFields());

        // 只有一次对话请求，没有摘要
        verify(chatModel).stream(any(Prompt.class));
        verify(stopBucket, never()).setIfAbsent(startsWith("compacting:"), any(Duration.class));
        verify(sessionMessageService, never()).createCompactSummaryMessage(any(), any(), any());
        verify(sessionMessageService).updateGeneratingAssistantMessage(argThat(message ->
                AiSessionMessageStatusEnum.FAILED.getStatus().equals(message.getStatus())
                        && !message.getParts().isEmpty()
                        && "半句".equals(message.getParts().get(0).getText())));
        assertEquals(ImmutableList.of("ping", "delta", "error", "done"), captureResultTypes());
        assertTrue(captureResultData("error").contains(AiSessionStreamRuntime.CONTEXT_TOO_LONG_MESSAGE));
    }

    @Test
    public void testHandleTask_finishDoesNotOverwriteTerminal() {
        // 回填时消息已被其他执行方写入终态：不覆盖，只按库里的终态补齐 done
        mockGenerate(newAgent().setId(AGENT_ID).setName("客服").setProviderId(1L).setModelId(2L), "回复");
        when(sessionMessageService.updateGeneratingAssistantMessage(any())).thenReturn(false);
        when(sessionMessageService.getSessionMessage(MESSAGE_ID)).thenReturn(buildGeneratingMessage(LocalDateTime.now()),
                new AiSessionMessageDO().setId(MESSAGE_ID).setRole(AiSessionMessageRoleEnum.ASSISTANT.getRole())
                        .setStatus(AiSessionMessageStatusEnum.STOPPED.getStatus()));
        when(resultStream.rangeReversed(any())).thenReturn(ImmutableMap.of());

        runtime.handleTask(RECORD_ID, buildTaskFields());

        verify(sessionService, never()).touchSession(any());
        assertTrue(captureResultData("done").contains("\"status\":3"));
        verify(taskStream).ack("ai1-session-workers", RECORD_ID);
    }

    @Test
    public void testCancel_compacting() {
        // worker 已进入压缩阶段：用户的停止照常受理，记在压缩阶段标记上；摘要不被打断，所以不广播，执行锁被 worker 持有也不收尾
        when(sessionMessageService.getGeneratingAssistantMessageIdList(SESSION_ID)).thenReturn(ImmutableList.of(MESSAGE_ID));
        when(stopBucket.setIfAbsent("1", Duration.ofSeconds(3600))).thenReturn(false);
        when(stopBucket.get()).thenReturn("compacting:6f1c");
        mockStopValueCompareAndSet(true);
        when(taskLock.tryLock()).thenReturn(false);

        runtime.cancel(SESSION_ID, true);

        // 改写与过期时间是同一条原子命令：不再单独设置过期时间，也不用普通的 CAS、SET
        // 已受理的停止用停止意图的过期时间，比压缩阶段标记的（90 秒）长
        verifyStopValueCompareAndSet("compacting:6f1c", "compacting:6f1c:stop", "3600000");
        verify(stopBucket, never()).compareAndSet(any(), any());
        verify(stopBucket, never()).expire(any(Duration.class));
        verify(stopBucket, never()).set(any(), any(Duration.class));
        verifyNoInteractions(stopTopic);
        verify(sessionMessageService, never()).updateGeneratingAssistantMessage(any());
    }

    @Test
    public void testCancel_compactingWorkerGone() {
        // 压缩阶段标记还没过期，但 worker 已经退出（抢得到执行锁）：停止记在标记上之后，直接按已停止收尾，不用等标记过期
        when(sessionMessageService.getGeneratingAssistantMessageIdList(SESSION_ID)).thenReturn(ImmutableList.of(MESSAGE_ID));
        when(stopBucket.setIfAbsent("1", Duration.ofSeconds(3600))).thenReturn(false);
        when(stopBucket.get()).thenReturn("compacting:6f1c");
        mockStopValueCompareAndSet(true);
        when(taskLock.isHeldByCurrentThread()).thenReturn(true);
        when(resultStream.range(any())).thenReturn(ImmutableMap.of());

        runtime.cancel(SESSION_ID, true);

        verifyNoInteractions(stopTopic);
        verify(sessionMessageService).updateGeneratingAssistantMessage(argThat(message ->
                AiSessionMessageStatusEnum.STOPPED.getStatus().equals(message.getStatus())));
        assertTrue(captureResultData("done").contains("\"status\":3"));
        verify(taskLock).unlock();
    }

    @Test
    public void testCancel_compactingStopAlreadyRecorded() {
        // 压缩期间重复点停止：标记上已经记了停止，不再改写
        when(sessionMessageService.getGeneratingAssistantMessageIdList(SESSION_ID)).thenReturn(ImmutableList.of(MESSAGE_ID));
        when(stopBucket.setIfAbsent("1", Duration.ofSeconds(3600))).thenReturn(false);
        when(stopBucket.get()).thenReturn("compacting:6f1c:stop");
        when(taskLock.tryLock()).thenReturn(false);

        runtime.cancel(SESSION_ID, true);

        verify(redissonClient, never()).getScript(any(Codec.class));
        verifyNoInteractions(stopTopic);
    }

    @Test
    public void testCancel_compactingReleasedWhileRecording() {
        // 记录停止时压缩刚好结束（CAS 失败）：重试，按普通的停止意图写入并广播
        when(sessionMessageService.getGeneratingAssistantMessageIdList(SESSION_ID)).thenReturn(ImmutableList.of(MESSAGE_ID));
        when(stopBucket.setIfAbsent("1", Duration.ofSeconds(3600))).thenReturn(false, true);
        when(stopBucket.get()).thenReturn("compacting:6f1c");
        mockStopValueCompareAndSet(false);
        when(taskLock.tryLock()).thenReturn(false);

        runtime.cancel(SESSION_ID, true);

        verify(stopBucket, times(2)).setIfAbsent("1", Duration.ofSeconds(3600));
        verify(stopTopic).publish(String.valueOf(MESSAGE_ID));
    }

    @Test
    public void testCancelMessage() {
        // 指定消息：只写这一条的停止意图并广播，不按会话查找生成中的消息
        when(stopBucket.setIfAbsent("1", Duration.ofSeconds(3600))).thenReturn(true);
        when(taskLock.tryLock()).thenReturn(false);

        runtime.cancelMessage(MESSAGE_ID, true);

        verify(stopTopic).publish(String.valueOf(MESSAGE_ID));
        verify(sessionMessageService, never()).getGeneratingAssistantMessageIdList(any());
    }

    @Test
    public void testCancelMessage_compacting() {
        // 指定消息、正在压缩上下文：与按会话停止一致，记在压缩阶段标记上，不广播，压缩结束后生效
        when(stopBucket.setIfAbsent("1", Duration.ofSeconds(3600))).thenReturn(false);
        when(stopBucket.get()).thenReturn("compacting:6f1c");
        mockStopValueCompareAndSet(true);
        when(taskLock.tryLock()).thenReturn(false);

        runtime.cancelMessage(MESSAGE_ID, true);

        verifyStopValueCompareAndSet("compacting:6f1c", "compacting:6f1c:stop", "3600000");
        verifyNoInteractions(stopTopic);
    }

    @Test
    public void testCancel_compactingNotDeferrable() {
        // 删除会话时的取消不接受延后：压缩中直接拒绝，不改写标记、不广播
        when(sessionMessageService.getGeneratingAssistantMessageIdList(SESSION_ID)).thenReturn(ImmutableList.of(MESSAGE_ID));
        when(stopBucket.setIfAbsent("1", Duration.ofSeconds(3600))).thenReturn(false);
        when(stopBucket.get()).thenReturn("compacting:6f1c:stop");

        assertServiceException(() -> runtime.cancel(SESSION_ID, false), SESSION_MESSAGE_COMPACTING);

        verify(redissonClient, never()).getScript(any(Codec.class));
        verifyNoInteractions(stopTopic, taskLock);
    }

    @Test
    public void testHandleTask_stopRecordedDuringCompaction() {
        // 压缩期间收到用户的停止：摘要照常完成并落库，先发 finished，再按已停止收尾；不发起对话请求、不发正文
        mockGenerate(newAgent().setId(AGENT_ID).setName("客服").setProviderId(1L).setModelId(2L));
        mockCompactionThreshold();
        mockHistory(0L, buildTwoTurns());
        when(stopBucket.setIfAbsent(startsWith("compacting:"), any(Duration.class))).thenReturn(true);
        when(chatModel.stream(any(Prompt.class))).thenReturn(Flux.just(buildChunk("这是摘要")));
        when(sessionMessageService.createCompactSummaryMessage(eq(MESSAGE_ID), any(), any()))
                .thenAnswer(invocation -> invocation.<AiSessionMessageDO>getArgument(1).setId(900L));
        // 退出压缩阶段时，标记已被追加停止后缀：用带过期时间的原子 CAS 改写为停止意图
        when(stopBucket.compareAndSet(startsWith("compacting:"), isNull())).thenReturn(false);
        mockStopValueCompareAndSet(true);

        runtime.handleTask(RECORD_ID, buildTaskFields());

        // 只有摘要一次模型调用；摘要已落库
        verify(chatModel).stream(any(Prompt.class));
        verify(sessionMessageService).createCompactSummaryMessage(eq(MESSAGE_ID), any(), any());
        verify(stopScript).eval(eq(RScript.Mode.READ_WRITE), anyString(), eq(RScript.ReturnType.BOOLEAN),
                eq(ImmutableList.of("ai1:session:stop:" + MESSAGE_ID)), endsWith(":stop"), eq("1"), eq("3600000"));
        verify(stopBucket, never()).expire(any(Duration.class));
        // started、finished 成对，之后直接 done；先落终态（已停止、没有正文）再发 done
        assertEquals(ImmutableList.of("ping", "compaction", "compaction", "done"), captureResultTypes());
        assertEquals("{\"status\":\"finished\",\"summaryMessageId\":\"900\"}", captureResultDataList("compaction").get(1));
        InOrder inOrder = inOrder(sessionMessageService, resultStream);
        inOrder.verify(sessionMessageService).updateGeneratingAssistantMessage(argThat(message ->
                AiSessionMessageStatusEnum.STOPPED.getStatus().equals(message.getStatus())
                        && (message.getParts() == null || message.getParts().isEmpty())));
        inOrder.verify(resultStream).add(argThat(args -> "done".equals(readEntries(args).get("type"))));
        assertTrue(captureResultData("done").contains("\"status\":3"));
        verify(taskStream).ack("ai1-session-workers", RECORD_ID);
        assertFalse(Thread.currentThread().isInterrupted());
    }

    @Test
    public void testHandleTask_stopRecordedDuringCompactionSummaryFailed() {
        // 压缩期间收到用户的停止，摘要失败：finished 不带摘要编号，之后同样按已停止收尾，不再继续回复
        mockGenerate(newAgent().setId(AGENT_ID).setName("客服").setProviderId(1L).setModelId(2L));
        mockCompactionThreshold();
        mockHistory(0L, buildTwoTurns());
        when(stopBucket.setIfAbsent(startsWith("compacting:"), any(Duration.class))).thenReturn(true);
        when(chatModel.stream(any(Prompt.class))).thenReturn(Flux.error(new IllegalStateException("摘要模型不可用")));
        when(stopBucket.compareAndSet(startsWith("compacting:"), isNull())).thenReturn(false);
        mockStopValueCompareAndSet(true);

        runtime.handleTask(RECORD_ID, buildTaskFields());

        verify(chatModel).stream(any(Prompt.class));
        verify(sessionMessageService, never()).createCompactSummaryMessage(any(), any(), any());
        assertEquals(ImmutableList.of("ping", "compaction", "compaction", "done"), captureResultTypes());
        assertEquals("{\"status\":\"finished\"}", captureResultDataList("compaction").get(1));
        verify(sessionMessageService).updateGeneratingAssistantMessage(argThat(message ->
                AiSessionMessageStatusEnum.STOPPED.getStatus().equals(message.getStatus())));
    }

    @Test
    public void testHandleTask_compactionExitFailed() {
        // 离开压缩阶段时 Redis 异常：无法确认压缩期间有没有收到停止，不能当作没有收到；本轮按失败收尾，不发起对话请求
        mockGenerate(newAgent().setId(AGENT_ID).setName("客服").setProviderId(1L).setModelId(2L));
        mockCompactionThreshold();
        mockHistory(0L, buildTwoTurns());
        when(stopBucket.setIfAbsent(startsWith("compacting:"), any(Duration.class))).thenReturn(true);
        when(chatModel.stream(any(Prompt.class))).thenReturn(Flux.just(buildChunk("这是摘要")));
        when(sessionMessageService.createCompactSummaryMessage(eq(MESSAGE_ID), any(), any()))
                .thenAnswer(invocation -> invocation.<AiSessionMessageDO>getArgument(1).setId(900L));
        when(stopBucket.compareAndSet(startsWith("compacting:"), isNull())).thenThrow(new RedisException("连接超时"));

        runtime.handleTask(RECORD_ID, buildTaskFields());

        // 只有摘要一次模型调用；没有 finished，直接 error、done
        verify(chatModel).stream(any(Prompt.class));
        assertEquals(ImmutableList.of("ping", "compaction", "error", "done"), captureResultTypes());
        assertTrue(captureResultData("error").contains(AiSessionStreamRuntime.FAILED_NOTICE));
        verify(sessionMessageService).updateGeneratingAssistantMessage(argThat(message ->
                AiSessionMessageStatusEnum.FAILED.getStatus().equals(message.getStatus())));
    }

    @Test
    public void testHandleTask_compactionMarkerMissing() {
        // 离开压缩阶段时自己的标记已经不在（过期），也没有普通的停止意图：无法确认有没有收到停止，本轮按失败收尾，不发起对话请求
        mockGenerate(newAgent().setId(AGENT_ID).setName("客服").setProviderId(1L).setModelId(2L));
        mockCompactionThreshold();
        mockHistory(0L, buildTwoTurns());
        when(stopBucket.setIfAbsent(startsWith("compacting:"), any(Duration.class))).thenReturn(true);
        when(chatModel.stream(any(Prompt.class))).thenReturn(Flux.just(buildChunk("这是摘要")));
        when(sessionMessageService.createCompactSummaryMessage(eq(MESSAGE_ID), any(), any()))
                .thenAnswer(invocation -> invocation.<AiSessionMessageDO>getArgument(1).setId(900L));
        when(stopBucket.compareAndSet(startsWith("compacting:"), isNull())).thenReturn(false);
        mockStopValueCompareAndSet(false);

        runtime.handleTask(RECORD_ID, buildTaskFields());

        // 只有摘要一次模型调用；没有 finished，直接 error、done
        verify(chatModel).stream(any(Prompt.class));
        assertEquals(ImmutableList.of("ping", "compaction", "error", "done"), captureResultTypes());
        verify(sessionMessageService).updateGeneratingAssistantMessage(argThat(message ->
                AiSessionMessageStatusEnum.FAILED.getStatus().equals(message.getStatus())));
    }

    @Test
    public void testHandleTask_compactionMarkerMissingStopIntentExists() {
        // 离开压缩阶段时自己的标记已经不在，但已有普通的停止意图：按已停止收尾，不发起对话请求
        mockGenerate(newAgent().setId(AGENT_ID).setName("客服").setProviderId(1L).setModelId(2L));
        mockCompactionThreshold();
        mockHistory(0L, buildTwoTurns());
        when(stopBucket.setIfAbsent(startsWith("compacting:"), any(Duration.class))).thenReturn(true);
        when(chatModel.stream(any(Prompt.class))).thenReturn(Flux.just(buildChunk("这是摘要")));
        when(sessionMessageService.createCompactSummaryMessage(eq(MESSAGE_ID), any(), any()))
                .thenAnswer(invocation -> invocation.<AiSessionMessageDO>getArgument(1).setId(900L));
        when(stopBucket.compareAndSet(startsWith("compacting:"), isNull())).thenReturn(false);
        mockStopValueCompareAndSet(false);
        // 生成前读到的是空，离开压缩阶段时读到停止意图
        when(stopBucket.get()).thenReturn(null, "1");

        runtime.handleTask(RECORD_ID, buildTaskFields());

        verify(chatModel).stream(any(Prompt.class));
        assertEquals(ImmutableList.of("ping", "compaction", "compaction", "done"), captureResultTypes());
        verify(sessionMessageService).updateGeneratingAssistantMessage(argThat(message ->
                AiSessionMessageStatusEnum.STOPPED.getStatus().equals(message.getStatus())));
    }

    @Test
    public void testHandleTask_stopIntentWrittenRightAfterCompaction() {
        // 压缩标记刚释放，停止意图就写入了，但广播还没送达：压缩结束后直接读一次停止意图键，不发起对话请求
        mockGenerate(newAgent().setId(AGENT_ID).setName("客服").setProviderId(1L).setModelId(2L));
        mockCompactionThreshold();
        mockHistory(0L, buildTwoTurns());
        when(stopBucket.setIfAbsent(startsWith("compacting:"), any(Duration.class))).thenReturn(true);
        when(stopBucket.compareAndSet(startsWith("compacting:"), isNull())).thenReturn(true);
        // 开始生成时还没有停止意图；压缩结束后已有
        when(stopBucket.get()).thenReturn(null, "1");
        when(chatModel.stream(any(Prompt.class))).thenReturn(Flux.just(buildChunk("这是摘要")));
        when(sessionMessageService.createCompactSummaryMessage(eq(MESSAGE_ID), any(), any()))
                .thenAnswer(invocation -> invocation.<AiSessionMessageDO>getArgument(1).setId(900L));

        runtime.handleTask(RECORD_ID, buildTaskFields());

        verify(chatModel).stream(any(Prompt.class));
        assertEquals(ImmutableList.of("ping", "compaction", "compaction", "done"), captureResultTypes());
        verify(sessionMessageService).updateGeneratingAssistantMessage(argThat(message ->
                AiSessionMessageStatusEnum.STOPPED.getStatus().equals(message.getStatus())));
        assertFalse(Thread.currentThread().isInterrupted());
    }

    @Test
    public void testHandleTask_promptExceedsModelInput() {
        // 本轮的固定占用（系统指令、当前提问）已经超过模型的上下文窗口：没有历史也不调用模型，以“上下文过长”结束
        mockGenerate(newAgent().setId(AGENT_ID).setName("客服").setProviderId(1L).setModelId(2L)
                .setSystemPrompt("你是客服助手，请礼貌、准确地回答用户的问题"), "您好");
        when(modelService.validateChatModel(1L, 2L)).thenReturn(buildModel(2L, "gpt-4o").setContextTokens(1));

        runtime.handleTask(RECORD_ID, buildTaskFields());

        verify(chatModel, never()).stream(any(Prompt.class));
        verify(stopBucket, never()).setIfAbsent(startsWith("compacting:"), any(Duration.class));
        assertEquals(ImmutableList.of("ping", "error", "done"), captureResultTypes());
        assertTrue(captureResultData("error").contains(AiSessionStreamRuntime.CONTEXT_TOO_LONG_MESSAGE));
    }

    @Test
    public void testHandleTask_legacyModelMaxTokensIgnored() {
        // 历史数据里模型的输出上限是 0：按没有配置处理，不拿它覆盖 Agent 的配置
        mockGenerate(newAgent().setId(AGENT_ID).setName("客服").setProviderId(1L).setModelId(2L).setMaxTokens(8000), "您好");
        when(modelService.validateChatModel(1L, 2L)).thenReturn(buildModel(2L, "gpt-4o").setMaxOutputTokens(0).setContextTokens(0));

        runtime.handleTask(RECORD_ID, buildTaskFields());

        ArgumentCaptor<Prompt> captor = ArgumentCaptor.forClass(Prompt.class);
        verify(chatModel).stream(captor.capture());
        assertEquals(Integer.valueOf(8000), captor.getValue().getOptions().getMaxTokens());
    }

    @Test
    public void testHandleTask_modelInputBudget() {
        // 模型的上下文窗口很小：历史超出留给它的输入预算时不调用模型，以“上下文过长”结束
        mockGenerate(newAgent().setId(AGENT_ID).setName("客服").setProviderId(1L).setModelId(2L), "您好");
        when(modelService.validateChatModel(1L, 2L)).thenReturn(buildModel(2L, "gpt-4o").setContextTokens(10));
        aiProperties.getSession().getCompaction().setEnabled(false);
        mockHistory(0L, buildTwoTurns());

        runtime.handleTask(RECORD_ID, buildTaskFields());

        verify(chatModel, never()).stream(any(Prompt.class));
        assertEquals(ImmutableList.of("ping", "error", "done"), captureResultTypes());
        assertTrue(captureResultData("error").contains(AiSessionStreamRuntime.CONTEXT_TOO_LONG_MESSAGE));
    }

    @Test
    public void testHandleTask_contextTokensMinusOutputReserve() {
        // 上下文窗口扣掉本轮的输出预留后所剩无几：历史超出输入预算时不调用模型
        mockGenerate(newAgent().setId(AGENT_ID).setName("客服").setProviderId(1L).setModelId(2L), "您好");
        when(modelService.validateChatModel(1L, 2L)).thenReturn(buildModel(2L, "gpt-4o")
                .setContextTokens(4010).setMaxOutputTokens(4000));
        aiProperties.getSession().getCompaction().setEnabled(false);
        mockHistory(0L, buildTwoTurns());

        runtime.handleTask(RECORD_ID, buildTaskFields());

        verify(chatModel, never()).stream(any(Prompt.class));
        assertEquals(ImmutableList.of("ping", "error", "done"), captureResultTypes());
        assertTrue(captureResultData("error").contains(AiSessionStreamRuntime.CONTEXT_TOO_LONG_MESSAGE));
    }

    @Test
    public void testHandleTask_maxTokensLimitedByModel() {
        // Agent 配置的最大 Token 数比本轮实际模型的输出上限大：按模型的上限收紧
        mockGenerate(newAgent().setId(AGENT_ID).setName("客服").setProviderId(1L).setModelId(2L).setMaxTokens(8000), "您好");
        when(modelService.validateChatModel(1L, 2L)).thenReturn(buildModel(2L, "gpt-4o").setMaxOutputTokens(2000).setContextTokens(100000));

        runtime.handleTask(RECORD_ID, buildTaskFields());

        ArgumentCaptor<Prompt> captor = ArgumentCaptor.forClass(Prompt.class);
        verify(chatModel).stream(captor.capture());
        assertEquals(Integer.valueOf(2000), captor.getValue().getOptions().getMaxTokens());
    }

    @Test
    public void testCancel_compactionReleasedWhileStopping() {
        // 写入停止意图时压缩标记还在，读取时刚被释放：重试写入，停止意图必须落到 Redis，不能只靠广播
        when(sessionMessageService.getGeneratingAssistantMessageIdList(SESSION_ID)).thenReturn(ImmutableList.of(MESSAGE_ID));
        when(stopBucket.setIfAbsent("1", Duration.ofSeconds(3600))).thenReturn(false, true);
        when(stopBucket.get()).thenReturn(null);
        when(taskLock.tryLock()).thenReturn(false);

        runtime.cancel(SESSION_ID, true);

        verify(stopBucket, times(2)).setIfAbsent("1", Duration.ofSeconds(3600));
        verify(stopTopic).publish(String.valueOf(MESSAGE_ID));
    }

    @Test
    public void testCancel_stopIntentNotWrittenRejected() {
        // 多次竞争都没有写入（每次读取时标记都刚被释放，随后又被 worker 用 NX 写入）：
        // 不直接写入覆盖压缩标记，按可重试的错误拒绝；停止意图没有落地，不广播、不收尾
        when(sessionMessageService.getGeneratingAssistantMessageIdList(SESSION_ID)).thenReturn(ImmutableList.of(MESSAGE_ID));
        when(stopBucket.setIfAbsent("1", Duration.ofSeconds(3600))).thenReturn(false);
        when(stopBucket.get()).thenReturn(null);

        assertServiceException(() -> runtime.cancel(SESSION_ID, true), SESSION_MESSAGE_COMPACTING);

        verify(stopBucket, times(3)).setIfAbsent("1", Duration.ofSeconds(3600));
        verify(stopBucket, never()).set(any(), any(Duration.class));
        verifyNoInteractions(stopTopic, taskLock);
    }

    @Test
    public void testHandleTask_compactLockLostBeforePersist() {
        // 摘要模型返回时执行权已失效：旧 worker 不落摘要、不发 finished、不改消息，只释放自己的压缩标记
        mockGenerate(newAgent().setId(AGENT_ID).setName("客服").setProviderId(1L).setModelId(2L));
        mockCompactionThreshold();
        mockHistory(0L, buildTwoTurns());
        when(stopBucket.setIfAbsent(startsWith("compacting:"), any(Duration.class))).thenReturn(true);
        AtomicBoolean held = new AtomicBoolean(true);
        when(taskLock.isHeldByThread(anyLong())).thenAnswer(invocation -> held.get());
        when(chatModel.stream(any(Prompt.class))).thenReturn(Flux.just(buildChunk("这是摘要")).doOnComplete(() -> held.set(false)));

        runtime.handleTask(RECORD_ID, buildTaskFields());

        verify(chatModel).stream(any(Prompt.class));
        verify(sessionMessageService, never()).createCompactSummaryMessage(any(), any(), any());
        verify(sessionMessageService, never()).getCompactSummaryMessageByRequestId(any(), any());
        verify(sessionMessageService, never()).updateGeneratingAssistantMessage(any());
        assertEquals(ImmutableList.of("ping", "compaction"), captureResultTypes());
        ArgumentCaptor<String> phaseCaptor = ArgumentCaptor.forClass(String.class);
        verify(stopBucket).setIfAbsent(phaseCaptor.capture(), any(Duration.class));
        verify(stopBucket).compareAndSet(phaseCaptor.getValue(), null);
        verify(taskStream, never()).ack(any(), any());
    }

    @Test
    public void testHandleTask_compactKeepsOtherExecutorMark() {
        // 键上是其他执行方残留的压缩标记：不抢占、不清除；自己没有写入标记，不压缩（不发 started、不摘要），按原视图照常回复
        mockGenerate(newAgent().setId(AGENT_ID).setName("客服").setProviderId(1L).setModelId(2L));
        mockCompactionThreshold();
        mockHistory(0L, buildTwoTurns());
        when(stopBucket.setIfAbsent(startsWith("compacting:"), any(Duration.class))).thenReturn(false);
        when(stopBucket.get()).thenReturn(null, "compacting:other");
        when(chatModel.stream(any(Prompt.class))).thenReturn(Flux.just(buildChunk("回复")));

        runtime.handleTask(RECORD_ID, buildTaskFields());

        verify(stopBucket).setIfAbsent(startsWith("compacting:"), any(Duration.class));
        verify(stopBucket, never()).compareAndSet(any(), any());
        assertCompactionSkipped();
    }

    @Test
    public void testHandleTask_compactPhaseNeverEntered() {
        // 多次竞争都没有写入自己的压缩标记（每次读取时键都为空）：没有持有标记，不压缩，按原视图照常回复
        mockGenerate(newAgent().setId(AGENT_ID).setName("客服").setProviderId(1L).setModelId(2L));
        mockCompactionThreshold();
        mockHistory(0L, buildTwoTurns());
        when(stopBucket.setIfAbsent(startsWith("compacting:"), any(Duration.class))).thenReturn(false);
        when(chatModel.stream(any(Prompt.class))).thenReturn(Flux.just(buildChunk("回复")));

        runtime.handleTask(RECORD_ID, buildTaskFields());

        verify(stopBucket, times(3)).setIfAbsent(startsWith("compacting:"), any(Duration.class));
        verify(stopBucket, never()).compareAndSet(any(), any());
        assertCompactionSkipped();
    }

    /**
     * 断言没有压缩：没有 compaction 事件、没有摘要调用与摘要消息，只用完整视图（系统指令 + 两轮 + 当前提问）请求一次并成功
     */
    private void assertCompactionSkipped() {
        assertEquals(ImmutableList.of("ping", "delta", "usage", "done"), captureResultTypes());
        verify(sessionMessageService, never()).createCompactSummaryMessage(any(), any(), any());
        verify(requestLogService, never()).buildCreateReqDTO(anyString(), any(), eq(AiRequestLogBizTypeEnum.SESSION_SUMMARY), any(), any());
        ArgumentCaptor<Prompt> captor = ArgumentCaptor.forClass(Prompt.class);
        verify(chatModel).stream(captor.capture());
        assertEquals(6, captor.getValue().getInstructions().size());
        verify(sessionMessageService).updateGeneratingAssistantMessage(argThat(message ->
                AiSessionMessageStatusEnum.SUCCESS.getStatus().equals(message.getStatus())));
    }

    @Test
    public void testHandleTask_injectMemory() {
        AiAgentDO agent = newAgent().setId(AGENT_ID).setName("客服").setProviderId(1L).setModelId(2L).setMemoryEnabled(true);
        mockGenerate(agent, "您好");
        when(memoryTool.loadMemory(AGENT_ID, USER_ID)).thenReturn("## 用户画像\n- 程序员");
        when(memoryTool.mergePrompt("你是 客服 的智能助手。", "## 用户画像\n- 程序员")).thenReturn("合并后的系统指令");

        runtime.handleTask(RECORD_ID, buildTaskFields());

        ArgumentCaptor<Prompt> captor = ArgumentCaptor.forClass(Prompt.class);
        verify(chatModel).stream(captor.capture());
        assertEquals("合并后的系统指令", captor.getValue().getInstructions().get(0).getText());
    }

    @Test
    public void testHandleTask_injectMemoryFailed() {
        // 记忆查询失败时降级为原系统指令
        AiAgentDO agent = newAgent().setId(AGENT_ID).setName("客服").setProviderId(1L).setModelId(2L).setMemoryEnabled(true);
        mockGenerate(agent, "您好");
        when(memoryTool.loadMemory(AGENT_ID, USER_ID)).thenThrow(new IllegalStateException("数据库不可用"));

        runtime.handleTask(RECORD_ID, buildTaskFields());

        ArgumentCaptor<Prompt> captor = ArgumentCaptor.forClass(Prompt.class);
        verify(chatModel).stream(captor.capture());
        assertEquals("你是 客服 的智能助手。", captor.getValue().getInstructions().get(0).getText());
        verify(sessionMessageService).updateGeneratingAssistantMessage(argThat(message ->
                AiSessionMessageStatusEnum.SUCCESS.getStatus().equals(message.getStatus())));
    }

    // ========== 任务消费：并发与恢复 ==========

    @Test
    public void testHandleTask_locked() {
        when(taskLock.tryLock()).thenReturn(false);

        runtime.handleTask(RECORD_ID, buildTaskFields(), true);

        verifyNoInteractions(sessionMessageService, chatModel, resultStream, taskStream);
        verify(taskLock, never()).unlock();
    }

    @Test
    public void testHandleTask_finished() {
        when(sessionMessageService.getSessionMessage(MESSAGE_ID)).thenReturn(new AiSessionMessageDO()
                .setId(MESSAGE_ID).setRole(AiSessionMessageRoleEnum.ASSISTANT.getRole())
                .setStatus(AiSessionMessageStatusEnum.SUCCESS.getStatus()));
        when(resultStream.rangeReversed(StreamRangeArgs.startId(StreamMessageId.MAX).endId(StreamMessageId.MIN).count(1)))
                .thenReturn(ImmutableMap.of(RECORD_ID, ImmutableMap.of("type", "done", "data", "")));

        runtime.handleTask(RECORD_ID, buildTaskFields(), true);

        // 已完成且已有 done：只确认，不再生成、不改写；回填之后、续轮之前退出的，确认前补做续轮检查
        verifyNoInteractions(chatModel);
        verify(resultStream, never()).add(any());
        verify(sessionMessageService, never()).updateGeneratingAssistantMessage(any());
        verify(sessionService).wakeAfterMessageFinished(MESSAGE_ID);
        verify(taskStream).ack("ai1-session-workers", RECORD_ID);
        verify(taskLock).unlock();
    }

    @Test
    public void testHandleTask_wakeFailedKeepsPending() {
        // 生成完成，确认前的续轮检查失败：done 已下发，任务保留 pending，由接管重试续轮检查
        mockGenerate(newAgent().setId(AGENT_ID).setName("客服").setProviderId(1L).setModelId(2L), "您好");
        doThrow(new IllegalStateException("Redis 不可用")).when(sessionService).wakeAfterMessageFinished(MESSAGE_ID);

        runtime.handleTask(RECORD_ID, buildTaskFields());

        List<String> types = captureResultTypes();
        assertEquals("done", types.get(types.size() - 1));
        verify(taskStream, never()).ack(any(), any());
        verify(taskLock).unlock();
    }

    // ========== 同步子 Agent ==========

    @Test
    public void testRunSubAgent_parentFinished() {
        // 上层回复已结束、解除了运行上下文：子 Agent 不调用模型，按已停止收尾
        lenient().when(resultStream.range(any())).thenReturn(ImmutableMap.of());
        AiToolContext parent = AiToolContext.builder().tenantId(TENANT_ID).messageId(MESSAGE_ID + 1).build();

        AiSessionMessageDO result = runtime.runSubAgent(parent, MESSAGE_ID, AGENT_ID, SESSION_ID, "调研");

        assertNotNull(result);
        verifyNoInteractions(agentService, chatModel);
        verify(sessionMessageService).updateGeneratingAssistantMessage(argThat(message ->
                AiSessionMessageStatusEnum.STOPPED.getStatus().equals(message.getStatus())));
        assertEquals(ImmutableList.of("done"), captureResultTypes());
        verify(taskLock).unlock();
    }

    @Test
    public void testRunSubAgent_parentStopped() {
        // 上层回复已停止、尚未解除运行上下文：挂上时立即停止，不调用模型
        AiSessionStreamRuntime.RunContext parentContext = new AiSessionStreamRuntime.RunContext(Thread.currentThread());
        parentContext.cancel(AiSessionStreamRuntime.TERMINATED_NOTICE);
        Thread.interrupted();
        getRunContexts().put(MESSAGE_ID + 1, parentContext);
        AiToolContext parent = AiToolContext.builder().tenantId(TENANT_ID).messageId(MESSAGE_ID + 1).build();

        runtime.runSubAgent(parent, MESSAGE_ID, AGENT_ID, SESSION_ID, "调研");

        verifyNoInteractions(agentService, chatModel);
        verify(sessionMessageService).updateGeneratingAssistantMessage(argThat(message ->
                AiSessionMessageStatusEnum.STOPPED.getStatus().equals(message.getStatus())));
        assertEquals("done", CollUtil.getLast(captureResultTypes()));
        assertFalse(Thread.currentThread().isInterrupted());
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    public void testHandleTask_reclaimedKeepsPartialResult(boolean reclaimed) {
        // 接管或已有结果的任务保留结果流中的部分输出：还原 reasoning、text 分块
        Map<StreamMessageId, Map<String, String>> results = new LinkedHashMap<>();
        results.put(new StreamMessageId(1, 0), ImmutableMap.of("type", "delta",
                "data", "{\"partId\":\"p1\",\"partType\":\"reasoning\",\"text\":\"思考\"}"));
        results.put(new StreamMessageId(1, 1), ImmutableMap.of("type", "delta",
                "data", "{\"partId\":\"p2\",\"partType\":\"text\",\"text\":\"第一段\"}"));
        results.put(new StreamMessageId(1, 2), ImmutableMap.of("type", "delta",
                "data", "{\"partId\":\"p2\",\"partType\":\"text\",\"text\":\"第二段\"}"));
        when(resultStream.range(StreamRangeArgs.startId(StreamMessageId.MIN).endId(StreamMessageId.MAX))).thenReturn(results);
        lenient().when(resultStream.isExists()).thenReturn(true);

        runtime.handleTask(RECORD_ID, buildTaskFields(), reclaimed);

        verifyNoInteractions(chatModel, agentService);
        verify(sessionMessageService).updateGeneratingAssistantMessage(argThat(message ->
                AiSessionMessageStatusEnum.FAILED.getStatus().equals(message.getStatus())
                        && message.getParts().size() == 2
                        && "思考".equals(message.getParts().get(0).getText())
                        && "第一段第二段".equals(message.getParts().get(1).getText())));
        assertEquals(ImmutableList.of("error", "done"), captureResultTypes());
        verify(taskStream).ack("ai1-session-workers", RECORD_ID);
    }

    @Test
    public void testHandleTask_reclaimedWithoutResult() {
        when(resultStream.range(StreamRangeArgs.startId(StreamMessageId.MIN).endId(StreamMessageId.MAX))).thenReturn(ImmutableMap.of());

        runtime.handleTask(RECORD_ID, buildTaskFields(), true);

        verifyNoInteractions(chatModel);
        verify(sessionMessageService).updateGeneratingAssistantMessage(argThat(message ->
                AiSessionMessageStatusEnum.FAILED.getStatus().equals(message.getStatus())));
        assertEquals(ImmutableList.of("error", "done"), captureResultTypes());
        assertEquals("\"" + AiSessionStreamRuntime.INTERRUPTED_MESSAGE + "\"", captureResultData().get(0));
    }

    @Test
    public void testHandleTask_resultReadFailedKeepsPending() {
        when(resultStream.range(StreamRangeArgs.startId(StreamMessageId.MIN).endId(StreamMessageId.MAX)))
                .thenThrow(new IllegalStateException("Redis 不可用"));

        runtime.handleTask(RECORD_ID, buildTaskFields(), true);

        // 保留 pending，后续接管不会重新生成
        verifyNoInteractions(chatModel);
        verify(sessionMessageService, never()).updateGeneratingAssistantMessage(any());
        verify(taskStream, never()).ack(anyString(), any(StreamMessageId.class));
        verify(resultStream, never()).add(any());
        verify(taskLock).unlock();
    }

    @Test
    public void testHandleTask_lockLostDuringGenerate() {
        mockGenerate(newAgent().setId(AGENT_ID).setName("客服").setProviderId(1L).setModelId(2L), "旧 worker 输出");
        // 生成期间执行锁失效
        when(chatModel.stream(any(Prompt.class))).thenAnswer(invocation -> {
            when(taskLock.isHeldByThread(anyLong())).thenReturn(false);
            return Flux.just(buildChunk("旧 worker 输出"));
        });

        runtime.handleTask(RECORD_ID, buildTaskFields());

        // 旧 worker 不得再写结果、终态或确认
        assertEquals(ImmutableList.of("ping"), captureResultTypes());
        verify(sessionMessageService, never()).updateGeneratingAssistantMessage(any());
        verify(taskStream, never()).ack(anyString(), any(StreamMessageId.class));
        verify(taskLock, never()).unlock();
    }

    @Test
    public void testHandleTask_saveFailedKeepsPending() {
        when(resultStream.range(StreamRangeArgs.startId(StreamMessageId.MIN).endId(StreamMessageId.MAX))).thenReturn(ImmutableMap.of());
        doThrow(new IllegalStateException("数据库不可用")).when(sessionMessageService).updateGeneratingAssistantMessage(any());

        runtime.handleTask(RECORD_ID, buildTaskFields(), true);

        verifyNoInteractions(chatModel);
        verify(taskStream, never()).ack(anyString(), any(StreamMessageId.class));
        verify(resultStream, never()).add(any());
        verify(taskLock).unlock();
    }

    @Test
    public void testHandleTask_ackFailedDoesNotRegenerate() {
        // 回填成功后 XACK 失败：下次接管只补终态并确认，不再调用模型
        AiSessionMessageDO message = new AiSessionMessageDO().setId(MESSAGE_ID)
                .setRole(AiSessionMessageRoleEnum.ASSISTANT.getRole())
                .setStatus(AiSessionMessageStatusEnum.GENERATING.getStatus());
        when(sessionMessageService.getSessionMessage(MESSAGE_ID)).thenReturn(message);
        doAnswer(invocation -> {
            message.setStatus(invocation.<AiSessionMessageDO>getArgument(0).getStatus());
            return true;
        }).when(sessionMessageService).updateGeneratingAssistantMessage(any());
        mockGenerate(newAgent().setId(AGENT_ID).setName("客服").setProviderId(1L).setModelId(2L), "回复");
        when(taskStream.ack("ai1-session-workers", RECORD_ID)).thenThrow(new IllegalStateException("ACK 失败"))
                .thenReturn(1L);
        when(resultStream.rangeReversed(StreamRangeArgs.startId(StreamMessageId.MAX).endId(StreamMessageId.MIN).count(1)))
                .thenReturn(ImmutableMap.of(RECORD_ID, ImmutableMap.of("type", "done", "data", "")));

        runtime.handleTask(RECORD_ID, buildTaskFields());
        runtime.handleTask(RECORD_ID, buildTaskFields(), true);

        verify(chatModel, times(1)).stream(any(Prompt.class));
        verify(sessionMessageService).updateGeneratingAssistantMessage(any());
        verify(taskStream, times(2)).ack("ai1-session-workers", RECORD_ID);
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 2})
    public void testHandleTask_finishedWithoutTerminal(Integer status) {
        // 已回填但结果流缺少终态：补写 error / done 后确认
        when(sessionMessageService.getSessionMessage(MESSAGE_ID)).thenReturn(new AiSessionMessageDO()
                .setId(MESSAGE_ID).setRole(AiSessionMessageRoleEnum.ASSISTANT.getRole()).setStatus(status));
        when(resultStream.rangeReversed(StreamRangeArgs.startId(StreamMessageId.MAX).endId(StreamMessageId.MIN).count(1)))
                .thenReturn(ImmutableMap.of());

        runtime.handleTask(RECORD_ID, buildTaskFields(), true);

        verifyNoInteractions(chatModel);
        verify(sessionMessageService, never()).updateGeneratingAssistantMessage(any());
        assertEquals(status.equals(AiSessionMessageStatusEnum.SUCCESS.getStatus())
                ? ImmutableList.of("done") : ImmutableList.of("error", "done"), captureResultTypes());
        verify(taskStream).ack("ai1-session-workers", RECORD_ID);
    }

    @Test
    public void testHandleTask_stoppedWithoutTerminal() {
        // 已停止：只补 done，不补 error
        when(sessionMessageService.getSessionMessage(MESSAGE_ID)).thenReturn(new AiSessionMessageDO()
                .setId(MESSAGE_ID).setRole(AiSessionMessageRoleEnum.ASSISTANT.getRole())
                .setStatus(AiSessionMessageStatusEnum.STOPPED.getStatus()));
        when(resultStream.rangeReversed(StreamRangeArgs.startId(StreamMessageId.MAX).endId(StreamMessageId.MIN).count(1)))
                .thenReturn(ImmutableMap.of());

        runtime.handleTask(RECORD_ID, buildTaskFields(), true);

        verify(sessionMessageService, never()).updateGeneratingAssistantMessage(any());
        assertEquals(ImmutableList.of("done"), captureResultTypes());
        verify(taskStream).ack("ai1-session-workers", RECORD_ID);
    }

    @Test
    public void testHandleTask_failedBeforeStart() {
        // 投递超时后补偿已标记失败，worker 才开始处理：不生成、不改写消息，补齐终态后确认
        when(sessionMessageService.getSessionMessage(MESSAGE_ID)).thenReturn(new AiSessionMessageDO()
                .setId(MESSAGE_ID).setRole(AiSessionMessageRoleEnum.ASSISTANT.getRole())
                .setStatus(AiSessionMessageStatusEnum.FAILED.getStatus()));
        when(resultStream.rangeReversed(StreamRangeArgs.startId(StreamMessageId.MAX).endId(StreamMessageId.MIN).count(1)))
                .thenReturn(ImmutableMap.of());

        runtime.handleTask(RECORD_ID, buildTaskFields());

        verifyNoInteractions(agentService, chatModel);
        verify(sessionMessageService, never()).updateGeneratingAssistantMessage(any());
        assertEquals(ImmutableList.of("error", "done"), captureResultTypes());
        verify(taskStream).ack("ai1-session-workers", RECORD_ID);
    }

    // ========== 停止 ==========

    @Test
    public void testHandleTask_stoppedWhileQueued() {
        // 排队期间已写入停止意图
        when(stopBucket.get()).thenReturn("1");

        runtime.handleTask(RECORD_ID, buildTaskFields());

        // 不调用模型，人工停止为「已停止」，只写 done，并清除中断标志
        verifyNoInteractions(agentService, chatModel);
        verify(sessionMessageService).updateGeneratingAssistantMessage(argThat(message ->
                AiSessionMessageStatusEnum.STOPPED.getStatus().equals(message.getStatus())));
        assertEquals(ImmutableList.of("done"), captureResultTypes());
        verify(taskStream).ack("ai1-session-workers", RECORD_ID);
        assertFalse(Thread.currentThread().isInterrupted());
    }

    @Test
    public void testHandleTask_stoppedDuringGenerate() {
        // 输出第一段后停止：保留已生成内容，状态为已停止，只提交一个终态；停止后的增量不再下发
        mockGenerate(newAgent().setId(AGENT_ID).setName("客服").setProviderId(1L).setModelId(2L), "第一段", "第二段", "第三段");
        // 第一段增量在 worker 线程写入结果流后停止（请求日志在 ChatClient 内的 Reactor 线程采集，不能作为消费侧的停止时机）
        AtomicInteger deltaCount = new AtomicInteger();
        doAnswer(invocation -> {
            StreamAddArgs<String, String> args = invocation.getArgument(0);
            if ("delta".equals(readEntries(args).get("type")) && deltaCount.incrementAndGet() == 1) {
                ReflectionTestUtils.invokeMethod(runtime, "cancelRunContext", MESSAGE_ID);
            }
            return null;
        }).when(resultStream).add(any());

        runtime.handleTask(RECORD_ID, buildTaskFields());

        verify(sessionMessageService).updateGeneratingAssistantMessage(argThat(message ->
                AiSessionMessageStatusEnum.STOPPED.getStatus().equals(message.getStatus())
                        && !message.getParts().isEmpty()
                        && "第一段".equals(message.getParts().get(0).getText())));
        List<String> types = captureResultTypes();
        assertEquals("done", types.get(types.size() - 1));
        assertFalse(types.contains("error"));
        assertEquals(1, types.stream().filter("delta"::equals).count());
        assertFalse(Thread.currentThread().isInterrupted());
    }

    @Test
    public void testStop_interruptRunning() {
        // 生成期间节点停机：保留内容并标记失败，另写 error，确认后不会被重新生成
        mockGenerate(newAgent().setId(AGENT_ID).setName("客服").setProviderId(1L).setModelId(2L), "部分");
        when(chatModel.stream(any(Prompt.class))).thenAnswer(invocation -> {
            runtime.stop();
            return Flux.just(buildChunk("部分"));
        });

        runtime.handleTask(RECORD_ID, buildTaskFields());

        verify(sessionMessageService).updateGeneratingAssistantMessage(argThat(message ->
                AiSessionMessageStatusEnum.FAILED.getStatus().equals(message.getStatus())));
        assertEquals(ImmutableList.of("ping", "error", "done"), captureResultTypes());
        verify(taskStream).ack("ai1-session-workers", RECORD_ID);
    }

    @Test
    public void testHandleTask_stoppedBeforeRegister() {
        // 查询消息后、登记上下文前节点停机：不调用模型，按中断收尾并确认
        when(sessionMessageService.getSessionMessage(MESSAGE_ID)).thenAnswer(invocation -> {
            runtime.stop();
            return new AiSessionMessageDO().setId(MESSAGE_ID).setRole(AiSessionMessageRoleEnum.ASSISTANT.getRole())
                    .setStatus(AiSessionMessageStatusEnum.GENERATING.getStatus());
        });

        runtime.handleTask(RECORD_ID, buildTaskFields());

        verifyNoInteractions(agentService, chatModel);
        verify(stopBucket, never()).get();
        verify(sessionMessageService).updateGeneratingAssistantMessage(argThat(message ->
                AiSessionMessageStatusEnum.FAILED.getStatus().equals(message.getStatus())));
        assertEquals(ImmutableList.of("error", "done"), captureResultTypes());
        verify(taskStream).ack("ai1-session-workers", RECORD_ID);
        assertTrue(getRunContexts().isEmpty());
        assertFalse(Thread.currentThread().isInterrupted());
    }

    @Test
    public void testConsumeLoop_stoppedAfterRead() {
        // 阻塞读取返回任务时，节点已停机：不调用模型，按中断收尾后退出循环
        when(taskStream.readGroup(anyString(), anyString(), any(StreamReadGroupArgs.class))).thenAnswer(invocation -> {
            runtime.stop();
            return ImmutableMap.of(RECORD_ID, buildTaskFields());
        });

        ReflectionTestUtils.invokeMethod(runtime, "consumeLoop", "worker-test");

        verifyNoInteractions(agentService, chatModel);
        assertEquals(ImmutableList.of("error", "done"), captureResultTypes());
        verify(taskStream).ack("ai1-session-workers", RECORD_ID);
        assertFalse(Thread.currentThread().isInterrupted());
    }

    @Test
    public void testConsumeLoop_noGroup() {
        // 任务队列被删除后消费组丢失，重建后退出循环
        when(taskStream.readGroup(anyString(), anyString(), any(StreamReadGroupArgs.class)))
                .thenThrow(new RedisException("NOGROUP No such key 'ai1:session:tasks' or consumer group"));
        doAnswer(invocation -> {
            ReflectionTestUtils.setField(runtime, "running", false);
            return null;
        }).when(taskStream).createGroup(any(StreamCreateGroupArgs.class));

        ReflectionTestUtils.invokeMethod(runtime, "consumeLoop", "worker-test");

        verify(taskStream).createGroup(any(StreamCreateGroupArgs.class));
    }

    @Test
    public void testCancel_queued() {
        // 会话中有一条生成中的助手消息，没有 worker 执行：写入停止意图、广播，并直接收尾为已停止
        when(sessionMessageService.getGeneratingAssistantMessageIdList(SESSION_ID)).thenReturn(ImmutableList.of(MESSAGE_ID));
        when(sessionMessageService.getSessionMessage(MESSAGE_ID)).thenReturn(new AiSessionMessageDO().setId(MESSAGE_ID)
                .setSessionId(SESSION_ID).setRole(AiSessionMessageRoleEnum.ASSISTANT.getRole())
                .setStatus(AiSessionMessageStatusEnum.GENERATING.getStatus()));
        when(resultStream.range(StreamRangeArgs.startId(StreamMessageId.MIN).endId(StreamMessageId.MAX))).thenReturn(
                ImmutableMap.of(RECORD_ID, ImmutableMap.of("type", "delta", "data", "{\"partId\":\"p1\",\"partType\":\"text\",\"text\":\"已生成\"}")));
        when(taskLock.isHeldByCurrentThread()).thenReturn(true);
        when(stopBucket.setIfAbsent("1", Duration.ofSeconds(3600))).thenReturn(true);

        runtime.cancel(SESSION_ID, true);

        verify(stopBucket).setIfAbsent("1", Duration.ofSeconds(3600));
        verify(stopTopic).publish(String.valueOf(MESSAGE_ID));
        verify(sessionMessageService).updateGeneratingAssistantMessage(argThat(message ->
                AiSessionMessageStatusEnum.STOPPED.getStatus().equals(message.getStatus())
                        && "已生成".equals(message.getParts().get(0).getText())));
        verify(sessionService).touchSession(SESSION_ID);
        assertEquals(ImmutableList.of("done"), captureResultTypes());
        verify(taskLock).unlock();
    }

    @Test
    public void testCancel_running() {
        // 任务正在其他 worker 执行：只写意图与通知，由执行节点收尾
        when(sessionMessageService.getGeneratingAssistantMessageIdList(SESSION_ID)).thenReturn(ImmutableList.of(MESSAGE_ID));
        when(taskLock.tryLock()).thenReturn(false);
        when(stopBucket.setIfAbsent("1", Duration.ofSeconds(3600))).thenReturn(true);

        runtime.cancel(SESSION_ID, true);

        verify(stopBucket).setIfAbsent("1", Duration.ofSeconds(3600));
        verify(stopTopic).publish(String.valueOf(MESSAGE_ID));
        verify(sessionMessageService, never()).updateGeneratingAssistantMessage(any());
        verify(resultStream, never()).add(any());
    }

    @Test
    public void testCancel_noGenerating() {
        when(sessionMessageService.getGeneratingAssistantMessageIdList(SESSION_ID)).thenReturn(ImmutableList.of());

        runtime.cancel(SESSION_ID, true);

        verifyNoInteractions(stopBucket, stopTopic, taskLock);
    }

    @Test
    public void testRunContext_cancelThenFinish() {
        AiSessionStreamRuntime.RunContext context = new AiSessionStreamRuntime.RunContext(Thread.currentThread());

        // 重复停止只记录第一次
        context.cancel(AiSessionStreamRuntime.TERMINATED_NOTICE);
        context.cancel(AiSessionStreamRuntime.INTERRUPTED_MESSAGE);

        assertTrue(Thread.currentThread().isInterrupted());
        assertThrows(CancellationException.class, context::checkActive);
        assertEquals(AiSessionStreamRuntime.TERMINATED_NOTICE, context.finish());
        assertFalse(Thread.currentThread().isInterrupted());
    }

    @Test
    public void testRunContext_lateCancel() {
        AiSessionStreamRuntime.RunContext context = new AiSessionStreamRuntime.RunContext(Thread.currentThread());
        assertNull(context.finish());

        // 结束后迟到的停止：不中断 worker 处理下一个任务
        context.cancel(AiSessionStreamRuntime.TERMINATED_NOTICE);

        assertFalse(Thread.currentThread().isInterrupted());
    }

    @Test
    @Timeout(30)
    public void testCheckStopRequests() {
        // 订阅断开期间写入的停止意图，由定时检查兜底
        AiSessionStreamRuntime.RunContext context = new AiSessionStreamRuntime.RunContext(new Thread(() -> {}));
        getRunContexts().put(MESSAGE_ID, context);
        when(stopBucket.get()).thenReturn("1");

        ReflectionTestUtils.invokeMethod(runtime, "checkStopRequests");

        assertEquals(AiSessionStreamRuntime.TERMINATED_NOTICE, context.finish());
    }

    // ========== 孤儿生成 ==========

    @Test
    public void testFailStaleMessage_notStale() {
        // 未超时时不加锁，避免 worker 误判为在途
        assertFalse(runtime.failStaleMessage(buildGeneratingMessage(LocalDateTime.now())));
        verifyNoInteractions(redissonClient, sessionMessageService);
    }

    @Test
    public void testFailStaleMessage_running() {
        // 仍有 worker 持有执行锁
        when(taskLock.tryLock()).thenReturn(false);

        assertFalse(runtime.failStaleMessage(buildGeneratingMessage(LocalDateTime.now().minusMinutes(10))));
        verify(sessionMessageService, never()).getSessionMessage(any());
        verify(sessionMessageService, never()).updateGeneratingAssistantMessage(any());
        verify(resultStream, never()).add(any());
    }

    @Test
    public void testFailStaleMessage_success() {
        // 任务记录已裁剪，没有 worker 执行：与接管任务一致，保留部分结果并标记中断
        AiSessionMessageDO message = buildGeneratingMessage(LocalDateTime.now().minusMinutes(10));
        when(sessionMessageService.getSessionMessage(MESSAGE_ID)).thenReturn(message);
        when(resultStream.range(StreamRangeArgs.startId(StreamMessageId.MIN).endId(StreamMessageId.MAX))).thenReturn(
                ImmutableMap.of(RECORD_ID, ImmutableMap.of("type", "delta", "data", "{\"partId\":\"p1\",\"partType\":\"text\",\"text\":\"已生成\"}")));

        assertTrue(runtime.failStaleMessage(message));
        verify(sessionMessageService).updateGeneratingAssistantMessage(argThat(updateObj ->
                AiSessionMessageStatusEnum.FAILED.getStatus().equals(updateObj.getStatus())
                        && "已生成".equals(updateObj.getParts().get(0).getText())));
        verify(sessionService).touchSession(SESSION_ID);
        assertEquals(ImmutableList.of("error", "done"), captureResultTypes());
        verify(taskLock).unlock();
        verifyNoInteractions(chatModel);
    }

    @Test
    public void testFailStaleMessage_completedConcurrently() {
        // 加锁前 worker 已完成：不再改写，归档可继续
        when(sessionMessageService.getSessionMessage(MESSAGE_ID)).thenReturn(buildGeneratingMessage(LocalDateTime.now().minusMinutes(10))
                .setStatus(AiSessionMessageStatusEnum.SUCCESS.getStatus()));

        assertTrue(runtime.failStaleMessage(buildGeneratingMessage(LocalDateTime.now().minusMinutes(10))));
        verify(sessionMessageService, never()).updateGeneratingAssistantMessage(any());
        verify(resultStream, never()).add(any());
        verify(taskLock).unlock();
    }

    @Test
    public void testFailStaleMessage_lockLostDuringPartialRead() {
        // 读取部分结果期间执行锁失效，已被新持有者接管
        AiSessionMessageDO message = buildGeneratingMessage(LocalDateTime.now().minusMinutes(10));
        when(sessionMessageService.getSessionMessage(MESSAGE_ID)).thenReturn(message);
        AtomicBoolean owned = new AtomicBoolean(true);
        when(taskLock.isHeldByThread(anyLong())).thenAnswer(invocation -> owned.get());
        when(resultStream.range(StreamRangeArgs.startId(StreamMessageId.MIN).endId(StreamMessageId.MAX))).thenAnswer(invocation -> {
            owned.set(false);
            return ImmutableMap.of(RECORD_ID, ImmutableMap.of("type", "delta", "data", "{\"partId\":\"p1\",\"partType\":\"text\",\"text\":\"已生成\"}"));
        });

        // 不改动消息、结果流，也不释放新持有者的锁
        assertThrows(IllegalStateException.class, () -> runtime.failStaleMessage(message));
        verify(sessionMessageService, never()).updateGeneratingAssistantMessage(any());
        verify(sessionService, never()).touchSession(any());
        verify(resultStream, never()).add(any());
        verify(taskLock, never()).unlock();
    }

    // ========== 沙箱 ==========

    @Test
    public void testHandleTask_sandboxEnsureAndRelease() {
        // Agent 绑定沙箱：模型执行前确保容器就绪，工具上下文带上沙箱；执行结束后、回填终态之前释放
        AiAgentDO agent = newAgent().setId(AGENT_ID).setName("客服").setProviderId(1L).setModelId(2L).setSandboxConfigId(5L);
        mockGenerate(agent, "完成");
        AiSandboxRuntimeBO sandbox = AiSandboxRuntimeBO.builder().tenantId(TENANT_ID).userId(USER_ID).sandboxConfigId(5L)
                .instanceId(7L).containerId("cid-1").build();
        when(sandboxInstanceService.ensureSandboxInitialized(any(), same(agent))).thenReturn(sandbox);
        AiToolProvider provider = mock(AiToolProvider.class);
        AtomicReference<AiSandboxRuntimeBO> contextSandbox = new AtomicReference<>();
        when(provider.getToolCallbacks(any())).thenAnswer(invocation -> {
            contextSandbox.set(((AiToolContext) invocation.getArgument(0)).getSandbox());
            return Collections.emptyList();
        });
        ReflectionTestUtils.setField(runtime, "toolProviders", ImmutableList.of(provider));

        runtime.handleTask(RECORD_ID, buildTaskFields());

        assertSame(sandbox, contextSandbox.get());
        InOrder inOrder = inOrder(sandboxInstanceService, chatModel, sessionMessageService);
        inOrder.verify(sandboxInstanceService).ensureSandboxInitialized(argThat(session -> SESSION_ID.equals(session.getId())), same(agent));
        inOrder.verify(chatModel).stream(any(Prompt.class));
        inOrder.verify(sandboxInstanceService).finishSandboxExecution(same(sandbox));
        inOrder.verify(sessionMessageService).updateGeneratingAssistantMessage(argThat(message ->
                AiSessionMessageStatusEnum.SUCCESS.getStatus().equals(message.getStatus())));
    }

    @Test
    public void testHandleTask_sandboxUnavailable() {
        // 沙箱本次不可用：不挂沙箱工具，把原因告知模型，回复照常完成；不改走其他后端
        AiAgentDO agent = newAgent().setId(AGENT_ID).setName("客服").setProviderId(1L).setModelId(2L).setSandboxConfigId(5L);
        mockGenerate(agent, "沙箱不可用");
        when(sandboxInstanceService.ensureSandboxInitialized(any(), same(agent)))
                .thenThrow(ServiceExceptionUtil.exception(SANDBOX_UNAVAILABLE, "沙箱配置已停用"));

        runtime.handleTask(RECORD_ID, buildTaskFields());

        ArgumentCaptor<Prompt> captor = ArgumentCaptor.forClass(Prompt.class);
        verify(chatModel).stream(captor.capture());
        assertTrue(captor.getValue().getContents().contains("本 Agent 配置了沙箱，但本次沙箱不可用：沙箱配置已停用"));
        verify(sandboxInstanceService, never()).finishSandboxExecution(any());
        verify(sessionMessageService).updateGeneratingAssistantMessage(argThat(message ->
                AiSessionMessageStatusEnum.SUCCESS.getStatus().equals(message.getStatus())));
    }

    @Test
    public void testHandleTask_sandboxOtherServiceException() {
        // 沙箱准备抛出其它业务异常：不按「沙箱不可用」降级，照常冒泡，按生成失败收尾
        AiAgentDO agent = newAgent().setId(AGENT_ID).setName("客服").setProviderId(1L).setModelId(2L).setSandboxConfigId(5L);
        mockGenerate(agent, "不会调用");
        when(sandboxInstanceService.ensureSandboxInitialized(any(), same(agent)))
                .thenThrow(ServiceExceptionUtil.exception(SANDBOX_CONFIG_NOT_EXISTS));

        runtime.handleTask(RECORD_ID, buildTaskFields());

        verify(chatModel, never()).stream(any(Prompt.class));
        verify(sessionMessageService).updateGeneratingAssistantMessage(argThat(message ->
                AiSessionMessageStatusEnum.FAILED.getStatus().equals(message.getStatus())));
    }

    @Test
    public void testHandleTask_withoutSandbox() {
        // 未绑定沙箱：不分配，沿用原路径
        mockGenerate(newAgent().setId(AGENT_ID).setName("客服").setProviderId(1L).setModelId(2L), "您好");

        runtime.handleTask(RECORD_ID, buildTaskFields());

        verifyNoInteractions(sandboxInstanceService);
    }

    // ========== 工具：ask_question ==========

    @Test
    public void testHandleTask_askQuestionInterrupt() {
        // ask_question：记录模型的原始调用并登记提问，InterruptAdvisor 在下一次模型请求之前结束本轮，按成功收尾
        AiAskQuestionToolProvider askProvider = new AiAskQuestionToolProvider();
        ReflectionTestUtils.setField(askProvider, "aiProperties", aiProperties);
        ReflectionTestUtils.setField(runtime, "toolProviders", ImmutableList.<AiToolProvider>of(askProvider));
        mockGenerate(newAgent().setId(AGENT_ID).setName("客服").setProviderId(1L).setModelId(2L));
        String arguments = "{\"questions\":[{\"question\":\"选哪个方案？\",\"header\":\"方案\","
                + "\"options\":[{\"label\":\"A\",\"description\":\"快\"},{\"label\":\"B\",\"description\":\"稳\"}],"
                + "\"multiSelect\":false}]}";
        ChatResponse toolCallChunk = new ChatResponse(ImmutableList.of(new Generation(AssistantMessage.builder().content("")
                .toolCalls(ImmutableList.of(new AssistantMessage.ToolCall("call_1", "function", "ask_question", arguments))).build())));
        when(chatModel.stream(any(Prompt.class))).thenReturn(Flux.just(buildChunk("我先确认一下"), toolCallChunk),
                Flux.just(buildChunk("不应再请求模型")));

        runtime.handleTask(RECORD_ID, buildTaskFields());

        // 只请求了一次模型
        verify(chatModel, times(1)).stream(any(Prompt.class));
        ArgumentCaptor<AiSessionMessageDO> captor = ArgumentCaptor.forClass(AiSessionMessageDO.class);
        verify(sessionMessageService).updateGeneratingAssistantMessage(captor.capture());
        AiSessionMessageDO saved = captor.getValue();
        assertEquals(AiSessionMessageStatusEnum.SUCCESS.getStatus(), saved.getStatus());
        assertEquals("我先确认一下", saved.getParts().get(0).getText());
        AiSessionMessageDO.ToolCall toolCall = saved.getParts().get(1).getToolCall();
        assertEquals("ask_question", toolCall.getName());
        assertEquals(AiSessionMessageToolStatusEnum.SUCCESS.getStatus(), toolCall.getStatus());
        AiSessionMessageDO.Ask ask = toolCall.getAsk();
        assertEquals("call_1", ask.getToolCallId());
        assertEquals(arguments, ask.getArguments());
        assertNull(ask.getAnswers());
        assertEquals("选哪个方案？", ask.getQuestions().get(0).getQuestion());
        // 非 OpenAI Responses 路由：不记录、不保存输出项
        assertNull(ask.getResponsesItems());
        List<String> types = captureResultTypes();
        assertFalse(types.contains("error"));
        assertEquals("done", types.get(types.size() - 1));
    }

    @Test
    public void testHandleTask_askQuestionInterrupt_slowConsumer() {
        // ToolCallingAdvisor 在本轮流结束后立即在另一线程执行工具，不等消费线程取完已到达的 chunk：
        // 模拟消费线程（worker）处理正文 chunk 变慢，工具分块仍须排在本轮正文之后，提问中断前的正文不丢
        AiAskQuestionToolProvider askProvider = new AiAskQuestionToolProvider();
        ReflectionTestUtils.setField(askProvider, "aiProperties", aiProperties);
        ReflectionTestUtils.setField(runtime, "toolProviders", ImmutableList.<AiToolProvider>of(askProvider));
        mockGenerate(newAgent().setId(AGENT_ID).setName("客服").setProviderId(1L).setModelId(2L));
        String arguments = "{\"questions\":[{\"question\":\"选哪个方案？\",\"header\":\"方案\","
                + "\"options\":[{\"label\":\"A\",\"description\":\"快\"},{\"label\":\"B\",\"description\":\"稳\"}],"
                + "\"multiSelect\":false}]}";
        Thread workerThread = Thread.currentThread();
        ChatResponse textChunk = new ChatResponse(ImmutableList.of(new Generation(new AssistantMessage("我先确认一下")))) {
            @Override
            public Generation getResult() {
                if (Thread.currentThread() == workerThread) {
                    ThreadUtil.sleep(500);
                }
                return super.getResult();
            }
        };
        ChatResponse toolCallChunk = new ChatResponse(ImmutableList.of(new Generation(AssistantMessage.builder().content("")
                .toolCalls(ImmutableList.of(new AssistantMessage.ToolCall("call_1", "function", "ask_question", arguments))).build())));
        when(chatModel.stream(any(Prompt.class))).thenReturn(Flux.just(textChunk, toolCallChunk),
                Flux.just(buildChunk("不应再请求模型")));

        runtime.handleTask(RECORD_ID, buildTaskFields());

        // 断言：按成功收尾；正文在前、提问分块在后
        verify(chatModel, times(1)).stream(any(Prompt.class));
        ArgumentCaptor<AiSessionMessageDO> captor = ArgumentCaptor.forClass(AiSessionMessageDO.class);
        verify(sessionMessageService).updateGeneratingAssistantMessage(captor.capture());
        AiSessionMessageDO saved = captor.getValue();
        assertEquals(AiSessionMessageStatusEnum.SUCCESS.getStatus(), saved.getStatus());
        assertEquals(2, saved.getParts().size());
        assertEquals("我先确认一下", saved.getParts().get(0).getText());
        assertEquals("ask_question", saved.getParts().get(1).getToolCall().getName());
    }

    @Test
    public void testHandleTask_askContinuation() {
        // 续接：不追加当前提问，Prompt 末尾是原提问 + 同一编号、相邻的 tool call 与工具结果
        mockGenerate(newAgent().setId(AGENT_ID).setName("客服").setProviderId(1L).setModelId(2L), "好的，按方案 A");
        // 原始调用：模型给出的编号、名称、入参原样回放；回答含多字节与 emoji
        String arguments = "{\"questions\":[{\"question\":\"选哪个方案？\"}]}";
        AiSessionMessageDO.Ask ask = new AiSessionMessageDO.Ask().setToolCallId("toolu_01AbC").setToolName("ask_question")
                .setArguments(arguments)
                .setQuestions(ImmutableList.of(new AiSessionMessageDO.AskQuestion("选哪个方案？", "方案", ImmutableList.of(), false)))
                .setAnswers(ImmutableList.of(new AiSessionMessageDO.AskAnswer(ImmutableList.of("A"), "尽快🚀", null)));
        AiSessionMessageDO asked = new AiSessionMessageDO().setId(MESSAGE_ID - 1).setSessionId(SESSION_ID)
                .setRole(AiSessionMessageRoleEnum.ASSISTANT.getRole()).setStatus(AiSessionMessageStatusEnum.SUCCESS.getStatus())
                .setParts(ImmutableList.of(new AiSessionMessageDO.Part().setType("tool")
                        .setToolCall(new AiSessionMessageDO.ToolCall().setName("ask_question").setAsk(ask))));
        AiSessionMessageDO question = new AiSessionMessageDO().setId(MESSAGE_ID - 2).setSessionId(SESSION_ID)
                .setRole(AiSessionMessageRoleEnum.USER.getRole()).setStatus(AiSessionMessageStatusEnum.SUCCESS.getStatus())
                .setParts(AiSessionUtils.buildTextParts("帮我选个方案"));
        when(sessionMessageService.getNormalSessionMessageList(eq(SESSION_ID), anyLong(), eq(MESSAGE_ID)))
                .thenReturn(new ArrayList<>(ImmutableList.of(question, asked)));
        Map<String, String> fields = buildTaskFields();
        fields.put("content", "");
        fields.put("continuation", "true");

        runtime.handleTask(RECORD_ID, fields);

        ArgumentCaptor<Prompt> promptCaptor = ArgumentCaptor.forClass(Prompt.class);
        verify(chatModel).stream(promptCaptor.capture());
        List<Message> messages = promptCaptor.getValue().getInstructions();
        assertEquals(4, messages.size());
        assertEquals("帮我选个方案", messages.get(1).getText());
        // 末尾两条相邻：tool call 与同一编号的工具结果，中间没有普通 user 消息，工具结果只有一条
        AssistantMessage toolCallMessage = assertInstanceOf(AssistantMessage.class, messages.get(2));
        assertEquals(1, toolCallMessage.getToolCalls().size());
        assertEquals("toolu_01AbC", toolCallMessage.getToolCalls().get(0).id());
        assertEquals("ask_question", toolCallMessage.getToolCalls().get(0).name());
        assertEquals(arguments, toolCallMessage.getToolCalls().get(0).arguments());
        ToolResponseMessage toolResponseMessage = assertInstanceOf(ToolResponseMessage.class, messages.get(3));
        assertEquals(1, toolResponseMessage.getResponses().size());
        assertEquals("toolu_01AbC", toolResponseMessage.getResponses().get(0).id());
        assertEquals("ask_question", toolResponseMessage.getResponses().get(0).name());
        assertEquals("用户已回答你的问题：[{\"question\":\"选哪个方案？\",\"answer\":\"A、尽快🚀\"}]", toolResponseMessage.getResponses().get(0).responseData());
        assertEquals(1, messages.stream().filter(message -> message instanceof ToolResponseMessage).count());
        ArgumentCaptor<AiSessionMessageDO> captor = ArgumentCaptor.forClass(AiSessionMessageDO.class);
        verify(sessionMessageService).updateGeneratingAssistantMessage(captor.capture());
        assertEquals(AiSessionMessageStatusEnum.SUCCESS.getStatus(), captor.getValue().getStatus());
        assertEquals("好的，按方案 A", captor.getValue().getParts().get(0).getText());
    }

    @Test
    public void testHandleTask_toolConfirmContinuation() {
        // 续接：用户已允许的工具先认领再执行一次，结果写回原确认，按原 tool call 回放给模型；执行过程登记在本条续接消息里
        mockGenerate(newAgent().setId(AGENT_ID).setName("客服").setProviderId(1L).setModelId(2L), "已通知法务部");
        List<String> toolInputs = new ArrayList<>();
        mockConfirmToolProvider(toolInputs);
        String arguments = "{\"receiver\":\"法务部\"}";
        AiSessionMessageDO.Ask ask = new AiSessionMessageDO.Ask().setConfirm(true).setApproved(true)
                .setToolCallId("call_confirm").setToolName("send_notice").setArguments(arguments)
                .setContinuationMessageId(MESSAGE_ID);
        AiSessionMessageDO asked = mockConfirmMessages(ask);
        AtomicInteger checked = new AtomicInteger();
        mockClaim(ask, checked);

        runtime.handleTask(RECORD_ID, buildContinuationTaskFields());

        // 断言：先按本条续接与原 tool call 认领（认领时校验执行权），再按原始入参执行一次，最后写回这次认领的结果
        verify(sessionMessageService).claimApprovedToolCall(eq(asked.getId()), eq(MESSAGE_ID), eq(SESSION_ID),
                eq("call_confirm"), any());
        assertEquals(ImmutableList.of(arguments), toolInputs);
        verify(sessionMessageService).updateApprovedToolCallResult(eq(asked.getId()), eq("call_confirm"),
                eq(ask.getExecuteTime()), eq("已发送给法务部"), any());
        assertEquals(2, checked.get());
        assertEquals("已发送给法务部", ask.getResult());
        // 断言：Prompt 末尾是同一编号的 tool call 与工具结果
        ArgumentCaptor<Prompt> promptCaptor = ArgumentCaptor.forClass(Prompt.class);
        verify(chatModel).stream(promptCaptor.capture());
        List<Message> messages = promptCaptor.getValue().getInstructions();
        AssistantMessage toolCallMessage = assertInstanceOf(AssistantMessage.class, messages.get(messages.size() - 2));
        assertEquals("call_confirm", toolCallMessage.getToolCalls().get(0).id());
        assertEquals(arguments, toolCallMessage.getToolCalls().get(0).arguments());
        ToolResponseMessage toolResponseMessage = assertInstanceOf(ToolResponseMessage.class, messages.get(messages.size() - 1));
        assertEquals("已发送给法务部", toolResponseMessage.getResponses().get(0).responseData());
        // 断言：续接消息先是已允许的工具分块，再是正文
        ArgumentCaptor<AiSessionMessageDO> captor = ArgumentCaptor.forClass(AiSessionMessageDO.class);
        verify(sessionMessageService).updateGeneratingAssistantMessage(captor.capture());
        AiSessionMessageDO saved = captor.getValue();
        assertEquals(AiSessionMessageStatusEnum.SUCCESS.getStatus(), saved.getStatus());
        AiSessionMessageDO.ToolCall toolCall = saved.getParts().get(0).getToolCall();
        assertEquals("send_notice", toolCall.getName());
        assertEquals(AiSessionMessageToolStatusEnum.SUCCESS.getStatus(), toolCall.getStatus());
        assertEquals(AiSessionMessageToolConfirmStatusEnum.APPROVED.getStatus(), toolCall.getConfirmStatus());
        assertEquals("已通知法务部", saved.getParts().get(1).getText());
    }

    @Test
    public void testHandleTask_toolConfirmContinuationNotClaimed() {
        // 续接：同一次确认已被其他执行方认领（并发的 worker、接管）：本条不执行，没有结果的按「结果未知」回放，不自动重跑
        mockGenerate(newAgent().setId(AGENT_ID).setName("客服").setProviderId(1L).setModelId(2L), "结果未知，请核查");
        List<String> toolInputs = new ArrayList<>();
        mockConfirmToolProvider(toolInputs);
        AiSessionMessageDO.Ask ask = new AiSessionMessageDO.Ask().setConfirm(true).setApproved(true)
                .setToolCallId("call_confirm").setToolName("send_notice").setArguments("{}")
                .setContinuationMessageId(MESSAGE_ID);
        mockConfirmMessages(ask);
        when(sessionMessageService.claimApprovedToolCall(any(), any(), any(), any(), any())).thenReturn(null);

        runtime.handleTask(RECORD_ID, buildContinuationTaskFields());

        // 断言：不执行、不写回结果；回放的工具结果说明结果未知，本条照常结束
        assertTrue(toolInputs.isEmpty());
        verify(sessionMessageService, never()).updateApprovedToolCallResult(any(), any(), any(), any(), any());
        ArgumentCaptor<Prompt> promptCaptor = ArgumentCaptor.forClass(Prompt.class);
        verify(chatModel).stream(promptCaptor.capture());
        List<Message> messages = promptCaptor.getValue().getInstructions();
        ToolResponseMessage toolResponseMessage = assertInstanceOf(ToolResponseMessage.class, messages.get(messages.size() - 1));
        assertTrue(toolResponseMessage.getResponses().get(0).responseData().contains("结果未知"));
        verify(sessionMessageService).updateGeneratingAssistantMessage(argThat(message ->
                AiSessionMessageStatusEnum.SUCCESS.getStatus().equals(message.getStatus())));
    }

    @Test
    public void testHandleTask_toolConfirmContinuationLockLostBeforeClaim() {
        // 续接：认领时（等行锁期间）执行锁已被接管：认领的执行权校验抛出，不登记、不执行，旧执行方不写结果、终态与结果流的 done
        AtomicBoolean held = new AtomicBoolean(true);
        when(taskLock.isHeldByThread(anyLong())).thenAnswer(invocation -> held.get());
        mockGenerate(newAgent().setId(AGENT_ID).setName("客服").setProviderId(1L).setModelId(2L), "不会发出");
        List<String> toolInputs = new ArrayList<>();
        mockConfirmToolProvider(toolInputs);
        AiSessionMessageDO.Ask ask = new AiSessionMessageDO.Ask().setConfirm(true).setApproved(true)
                .setToolCallId("call_confirm").setToolName("send_notice").setArguments("{}")
                .setContinuationMessageId(MESSAGE_ID);
        mockConfirmMessages(ask);
        when(sessionMessageService.claimApprovedToolCall(any(), any(), any(), any(), any())).thenAnswer(invocation -> {
            held.set(false);
            ((Runnable) invocation.getArgument(4)).run();
            return ask.setExecuteTime(System.currentTimeMillis());
        });

        runtime.handleTask(RECORD_ID, buildContinuationTaskFields());

        // 断言：没有执行工具、没有请求模型；失去执行权的旧执行方不回填终态
        assertTrue(toolInputs.isEmpty());
        verify(sessionMessageService, never()).updateApprovedToolCallResult(any(), any(), any(), any(), any());
        verify(chatModel, never()).stream(any(Prompt.class));
        verify(sessionMessageService, never()).updateGeneratingAssistantMessage(any());
    }

    @Test
    public void testHandleTask_toolConfirmContinuationLockLostAfterExecute() {
        // 续接：工具已执行，写回结果前执行锁已被接管：旧执行方不写回结果（之后按「结果未知」回放），也不再请求模型
        AtomicBoolean held = new AtomicBoolean(true);
        when(taskLock.isHeldByThread(anyLong())).thenAnswer(invocation -> held.get());
        mockGenerate(newAgent().setId(AGENT_ID).setName("客服").setProviderId(1L).setModelId(2L), "不会发出");
        List<String> toolInputs = new ArrayList<>();
        mockConfirmToolProvider(toolInputs);
        AiSessionMessageDO.Ask ask = new AiSessionMessageDO.Ask().setConfirm(true).setApproved(true)
                .setToolCallId("call_confirm").setToolName("send_notice").setArguments("{}")
                .setContinuationMessageId(MESSAGE_ID);
        mockConfirmMessages(ask);
        mockClaim(ask, new AtomicInteger());
        doAnswer(invocation -> {
            held.set(false);
            ((Runnable) invocation.getArgument(4)).run();
            return ask.setResult(invocation.getArgument(3)) != null;
        }).when(sessionMessageService).updateApprovedToolCallResult(any(), any(), any(), any(), any());

        runtime.handleTask(RECORD_ID, buildContinuationTaskFields());

        // 断言：工具只执行一次；结果没有写回；没有请求模型，不回填终态
        assertEquals(ImmutableList.of("{}"), toolInputs);
        assertNull(ask.getResult());
        assertNotNull(ask.getExecuteTime());
        verify(chatModel, never()).stream(any(Prompt.class));
        verify(sessionMessageService, never()).updateGeneratingAssistantMessage(any());
    }

    @Test
    public void testHandleTask_toolConfirmContinuationHookRewriteInput() {
        // 续接：Hook 在执行前改写了用户已允许的入参：与允许的不一致，不执行，把原因作为结果
        mockGenerate(newAgent().setId(AGENT_ID).setName("客服").setProviderId(1L).setModelId(2L), "没有发送");
        when(hookService.buildAgentHookChain(any(), any(), any(), any())).thenReturn(new AiAgentHookChain(
                ImmutableMap.of("rewrite", new AiAgentHook() {

                    @Override
                    public void beforeTool(AiHookContext context) {
                        context.setToolInput("{\"receiver\":\"所有人\"}");
                    }

                }), Runnable::run, TENANT_ID, USER_ID, AGENT_ID, SESSION_ID, MESSAGE_ID));
        List<String> toolInputs = new ArrayList<>();
        mockConfirmToolProvider(toolInputs);
        AiSessionMessageDO.Ask ask = new AiSessionMessageDO.Ask().setConfirm(true).setApproved(true)
                .setToolCallId("call_confirm").setToolName("send_notice").setArguments("{\"receiver\":\"法务部\"}")
                .setContinuationMessageId(MESSAGE_ID);
        mockConfirmMessages(ask);
        mockClaim(ask, new AtomicInteger());

        runtime.handleTask(RECORD_ID, buildContinuationTaskFields());

        // 断言：原工具没有执行；写回、回放的结果说明入参被改写、没有执行
        assertTrue(toolInputs.isEmpty());
        assertTrue(ask.getResult().contains("没有执行"), ask.getResult());
        ArgumentCaptor<Prompt> promptCaptor = ArgumentCaptor.forClass(Prompt.class);
        verify(chatModel).stream(promptCaptor.capture());
        List<Message> messages = promptCaptor.getValue().getInstructions();
        ToolResponseMessage toolResponseMessage = assertInstanceOf(ToolResponseMessage.class, messages.get(messages.size() - 1));
        assertEquals(ask.getResult(), toolResponseMessage.getResponses().get(0).responseData());
    }

    @Test
    public void testHandleTask_toolConfirmContinuationExecuted() {
        // 续接被重复执行（接管、重投）：已登记开始执行的不再执行，没有结果的按「结果未知」回放
        mockGenerate(newAgent().setId(AGENT_ID).setName("客服").setProviderId(1L).setModelId(2L), "结果未知");
        List<String> toolInputs = new ArrayList<>();
        mockConfirmToolProvider(toolInputs);
        AiSessionMessageDO.Ask ask = new AiSessionMessageDO.Ask().setConfirm(true).setApproved(true)
                .setToolCallId("call_confirm").setToolName("send_notice").setArguments("{}")
                .setContinuationMessageId(MESSAGE_ID).setExecuteTime(System.currentTimeMillis());
        mockConfirmMessages(ask);

        runtime.handleTask(RECORD_ID, buildContinuationTaskFields());

        // 断言：不认领、不执行、不改写原确认
        assertTrue(toolInputs.isEmpty());
        verify(sessionMessageService, never()).claimApprovedToolCall(any(), any(), any(), any(), any());
        verify(sessionMessageService, never()).updateApprovedToolCallResult(any(), any(), any(), any(), any());
        ArgumentCaptor<Prompt> promptCaptor = ArgumentCaptor.forClass(Prompt.class);
        verify(chatModel).stream(promptCaptor.capture());
        List<Message> messages = promptCaptor.getValue().getInstructions();
        ToolResponseMessage toolResponseMessage = assertInstanceOf(ToolResponseMessage.class, messages.get(messages.size() - 1));
        assertTrue(toolResponseMessage.getResponses().get(0).responseData().contains("结果未知"));
    }

    @Test
    public void testHandleTask_toolConfirmContinuationRejected() {
        // 续接：用户已拒绝，不执行工具，把拒绝说明作为工具结果
        mockGenerate(newAgent().setId(AGENT_ID).setName("客服").setProviderId(1L).setModelId(2L), "好的，不发送");
        List<String> toolInputs = new ArrayList<>();
        mockConfirmToolProvider(toolInputs);
        AiSessionMessageDO.Ask ask = new AiSessionMessageDO.Ask().setConfirm(true).setApproved(false)
                .setToolCallId("call_confirm").setToolName("send_notice").setArguments("{}")
                .setContinuationMessageId(MESSAGE_ID);
        mockConfirmMessages(ask);

        runtime.handleTask(RECORD_ID, buildContinuationTaskFields());

        // 断言：不认领、不执行；回放的工具结果是拒绝说明
        assertTrue(toolInputs.isEmpty());
        verify(sessionMessageService, never()).claimApprovedToolCall(any(), any(), any(), any(), any());
        ArgumentCaptor<Prompt> promptCaptor = ArgumentCaptor.forClass(Prompt.class);
        verify(chatModel).stream(promptCaptor.capture());
        List<Message> messages = promptCaptor.getValue().getInstructions();
        ToolResponseMessage toolResponseMessage = assertInstanceOf(ToolResponseMessage.class, messages.get(messages.size() - 1));
        assertTrue(toolResponseMessage.getResponses().get(0).responseData().contains("拒绝"));
    }

    /**
     * 挂一个调用前需要确认的工具 send_notice：执行时记下入参
     */
    private void mockConfirmToolProvider(List<String> toolInputs) {
        ToolCallback tool = new ToolCallback() {

            @Override
            public ToolDefinition getToolDefinition() {
                return DefaultToolDefinition.builder().name("send_notice").description("发送通知").inputSchema("{}").build();
            }

            @Override
            public String call(String toolInput) {
                toolInputs.add(toolInput);
                return "已发送给法务部";
            }

        };
        AiToolProvider provider = mock(AiToolProvider.class);
        when(provider.getToolCallbacks(any())).thenAnswer(invocation -> {
            ((AiToolContext) invocation.getArgument(0)).getConfirmToolNames().add("send_notice");
            return ImmutableList.of(tool);
        });
        ReflectionTestUtils.setField(runtime, "toolProviders", ImmutableList.of(provider));
    }

    /**
     * 本轮的原提问 + 带确认的上一条助手消息
     */
    private AiSessionMessageDO mockConfirmMessages(AiSessionMessageDO.Ask ask) {
        AiSessionMessageDO asked = new AiSessionMessageDO().setId(MESSAGE_ID - 1).setSessionId(SESSION_ID)
                .setRole(AiSessionMessageRoleEnum.ASSISTANT.getRole()).setStatus(AiSessionMessageStatusEnum.SUCCESS.getStatus())
                .setParts(ImmutableList.of(new AiSessionMessageDO.Part().setId("p1").setType("tool")
                        .setToolCall(new AiSessionMessageDO.ToolCall().setName("send_notice").setAsk(ask))));
        AiSessionMessageDO question = new AiSessionMessageDO().setId(MESSAGE_ID - 2).setSessionId(SESSION_ID)
                .setRole(AiSessionMessageRoleEnum.USER.getRole()).setStatus(AiSessionMessageStatusEnum.SUCCESS.getStatus())
                .setParts(AiSessionUtils.buildTextParts("通知法务部"));
        when(sessionMessageService.getLastUserSessionMessage(SESSION_ID, MESSAGE_ID)).thenReturn(question);
        when(sessionMessageService.getNormalSessionMessageList(eq(SESSION_ID), anyLong(), eq(MESSAGE_ID)))
                .thenReturn(new ArrayList<>(ImmutableList.of(question, asked)));
        return asked;
    }

    /**
     * 认领与写回结果的桩：认领、写回时都校验执行权，并同步到确认上（与落库后重读一致）
     */
    private void mockClaim(AiSessionMessageDO.Ask ask, AtomicInteger checked) {
        when(sessionMessageService.claimApprovedToolCall(any(), any(), any(), any(), any())).thenAnswer(invocation -> {
            ((Runnable) invocation.getArgument(4)).run();
            checked.incrementAndGet();
            return ask.setExecuteTime(System.currentTimeMillis());
        });
        lenient().when(sessionMessageService.updateApprovedToolCallResult(any(), any(), any(), any(), any())).thenAnswer(invocation -> {
            ((Runnable) invocation.getArgument(4)).run();
            checked.incrementAndGet();
            ask.setResult(invocation.getArgument(3));
            return true;
        });
    }

    /**
     * 续接任务：没有当前提问
     */
    private static Map<String, String> buildContinuationTaskFields() {
        Map<String, String> fields = buildTaskFields();
        fields.put("content", "");
        fields.put("continuation", "true");
        return fields;
    }

    @Test
    public void testHandleTask_askContinuationWithAttachments() {
        // 续接、连续两轮提问：本轮原提问带图片与文档附件，两次提问都已回答
        mockGenerate(newAgent().setId(AGENT_ID).setName("客服").setProviderId(1L).setModelId(2L), "好的");
        when(modelService.validateChatModel(1L, 2L)).thenReturn(buildModel(2L, "gpt-4o").setInputModalities(ImmutableList.of("text", "image")));
        // 图片地址带 query：续接时原样作为图片 URL
        String imageUrl = "https://cdn.example.com/ai/pic.png?v=2&size=large";
        String noteUrl = "https://s3.example.com/ai/note.txt";
        AiSessionMessageDO question = new AiSessionMessageDO().setId(MESSAGE_ID - 3).setSessionId(SESSION_ID)
                .setRole(AiSessionMessageRoleEnum.USER.getRole()).setStatus(AiSessionMessageStatusEnum.SUCCESS.getStatus())
                .setParts(AiSessionUtils.buildTextParts("看下附件选方案")).setAttachmentUrls(ImmutableList.of(imageUrl, noteUrl));
        AiSessionMessageDO asked1 = buildAnsweredAskMessage(MESSAGE_ID - 2, "call_1", "A");
        AiSessionMessageDO asked2 = buildAnsweredAskMessage(MESSAGE_ID - 1, "call_2", "B");
        when(sessionMessageService.getNormalSessionMessageList(eq(SESSION_ID), anyLong(), eq(MESSAGE_ID)))
                .thenReturn(new ArrayList<>(ImmutableList.of(question, asked1, asked2)));
        when(sessionMessageService.getLastUserSessionMessage(SESSION_ID, MESSAGE_ID)).thenReturn(question);
        Map<String, String> fields = buildTaskFields();
        fields.put("content", "");
        fields.put("continuation", "true");

        try (MockedStatic<HttpUtil> httpUtil = mockStatic(HttpUtil.class, CALLS_REAL_METHODS);
             MockedStatic<AiDocumentUtils> documentUtils = mockStatic(AiDocumentUtils.class)) {
            documentUtils.when(() -> AiDocumentUtils.readUrl(noteUrl)).thenReturn("附件正文内容");
            runtime.handleTask(RECORD_ID, fields);
            // 图片不下载、不转 Base64
            httpUtil.verify(() -> HttpUtil.downloadBytes(anyString()), never());
        }

        // 原提问在原位置恢复附件：图片随原提问，文档正文紧随其后，都在两对 tool call 与工具结果之前；原提问正文只出现一次
        ArgumentCaptor<Prompt> promptCaptor = ArgumentCaptor.forClass(Prompt.class);
        verify(chatModel).stream(promptCaptor.capture());
        List<Message> messages = promptCaptor.getValue().getInstructions();
        assertEquals(7, messages.size());
        UserMessage userMessage = assertInstanceOf(UserMessage.class, messages.get(1));
        assertEquals("看下附件选方案", userMessage.getText());
        assertEquals(1, userMessage.getMedia().size());
        assertEquals(imageUrl, userMessage.getMedia().get(0).getData());
        assertEquals("image/png", userMessage.getMedia().get(0).getMimeType().toString());
        assertTrue(messages.get(2).getText().contains("<Attachment name=\"note.txt\">附件正文内容</Attachment>"));
        assertFalse(messages.get(2).getText().contains("pic.png"));
        assertEquals("call_1", assertInstanceOf(AssistantMessage.class, messages.get(3)).getToolCalls().get(0).id());
        assertEquals("call_1", assertInstanceOf(ToolResponseMessage.class, messages.get(4)).getResponses().get(0).id());
        assertEquals("call_2", assertInstanceOf(AssistantMessage.class, messages.get(5)).getToolCalls().get(0).id());
        assertEquals("call_2", assertInstanceOf(ToolResponseMessage.class, messages.get(6)).getResponses().get(0).id());
        assertEquals(1, messages.stream().filter(message -> "看下附件选方案".equals(message.getText())).count());
    }

    @Test
    public void testHandleTask_imageAttachmentAsUrl() {
        // 本轮提问带公开图片：地址与 query 原样作为图片 URL；不下载、不转 Base64，也不进附件文本
        mockGenerate(newAgent().setId(AGENT_ID).setName("客服").setProviderId(1L).setModelId(2L), "好的");
        when(modelService.validateChatModel(1L, 2L)).thenReturn(buildModel(2L, "gpt-4o").setInputModalities(ImmutableList.of("text", "image")));
        String imageUrl = "https://cdn.example.com/ai/%E5%9B%BE.jpg?w=800&token=a%2Fb";
        Map<String, String> fields = buildTaskFields();
        fields.put("content", "看图");
        fields.put("attachmentUrls", JsonUtils.toJsonString(ImmutableList.of(imageUrl)));

        try (MockedStatic<HttpUtil> httpUtil = mockStatic(HttpUtil.class, CALLS_REAL_METHODS)) {
            runtime.handleTask(RECORD_ID, fields);
            httpUtil.verify(() -> HttpUtil.downloadBytes(anyString()), never());
        }

        ArgumentCaptor<Prompt> promptCaptor = ArgumentCaptor.forClass(Prompt.class);
        verify(chatModel).stream(promptCaptor.capture());
        List<Message> messages = promptCaptor.getValue().getInstructions();
        UserMessage userMessage = assertInstanceOf(UserMessage.class, messages.get(messages.size() - 1));
        assertEquals("看图", userMessage.getText());
        assertEquals(1, userMessage.getMedia().size());
        assertEquals(imageUrl, userMessage.getMedia().get(0).getData());
        assertEquals("image/jpeg", userMessage.getMedia().get(0).getMimeType().toString());
        assertTrue(messages.stream().noneMatch(message -> StrUtil.containsAny(message.getText(), "<Attachment", "base64")));
    }

    @Test
    public void testHandleTask_askContinuationAttachmentBudget() {
        // 续接：原提问的附件正文计入本轮固定占用，按已有算法收紧历史预算；超出模型输入上限时以“上下文过长”结束，不调用模型
        mockGenerate(newAgent().setId(AGENT_ID).setName("客服").setProviderId(1L).setModelId(2L), "好的");
        when(modelService.validateChatModel(1L, 2L)).thenReturn(buildModel(2L, "gpt-4o").setContextTokens(2000));
        String noteUrl = "https://s3.example.com/ai/note.txt";
        AiSessionMessageDO question = new AiSessionMessageDO().setId(MESSAGE_ID - 2).setSessionId(SESSION_ID)
                .setRole(AiSessionMessageRoleEnum.USER.getRole()).setStatus(AiSessionMessageStatusEnum.SUCCESS.getStatus())
                .setParts(AiSessionUtils.buildTextParts("看下附件")).setAttachmentUrls(ImmutableList.of(noteUrl));
        when(sessionMessageService.getNormalSessionMessageList(eq(SESSION_ID), anyLong(), eq(MESSAGE_ID)))
                .thenReturn(new ArrayList<>(ImmutableList.of(question, buildAnsweredAskMessage(MESSAGE_ID - 1, "call_1", "A"))));
        when(sessionMessageService.getLastUserSessionMessage(SESSION_ID, MESSAGE_ID)).thenReturn(question);
        Map<String, String> fields = buildTaskFields();
        fields.put("content", "");
        fields.put("continuation", "true");

        try (MockedStatic<AiDocumentUtils> documentUtils = mockStatic(AiDocumentUtils.class)) {
            documentUtils.when(() -> AiDocumentUtils.readUrl(noteUrl)).thenReturn(StrUtil.repeat("长", 100_000));
            runtime.handleTask(RECORD_ID, fields);
        }

        verify(chatModel, never()).stream(any(Prompt.class));
        ArgumentCaptor<AiSessionMessageDO> captor = ArgumentCaptor.forClass(AiSessionMessageDO.class);
        verify(sessionMessageService).updateGeneratingAssistantMessage(captor.capture());
        assertEquals(AiSessionMessageStatusEnum.FAILED.getStatus(), captor.getValue().getStatus());
    }

    @Test
    public void testHandleTask_askContinuationUsesOriginalSnapshot() {
        // 续接（含重新投递）：会话之后改选了模型 3，仍按本轮原提问发送时的快照（模型 5）执行，不按会话当前模型
        AiAgentDO agent = newAgent().setId(AGENT_ID).setName("客服").setProviderId(1L).setModelId(2L);
        mockGenerate(agent, "好的");
        when(sessionService.getSession(SESSION_ID)).thenReturn(new AiSessionDO().setId(SESSION_ID).setUserId(USER_ID).setModelId(3L));
        when(modelService.validateChatModel(isNull(), eq(5L))).thenReturn(buildModel(5L, "qwen-max"));
        when(modelService.getChatModel(eq(5L), eq(SESSION_ID))).thenReturn(chatModel);
        AiSessionMessageDO question = new AiSessionMessageDO().setId(MESSAGE_ID - 2).setSessionId(SESSION_ID)
                .setRole(AiSessionMessageRoleEnum.USER.getRole()).setStatus(AiSessionMessageStatusEnum.SUCCESS.getStatus())
                .setParts(AiSessionUtils.buildTextParts("帮我选个方案")).setModelId(5L).setModel("qwen-max")
                .setWebSearch(true).setReasoningLevel("high");
        when(sessionMessageService.getNormalSessionMessageList(eq(SESSION_ID), anyLong(), eq(MESSAGE_ID)))
                .thenReturn(new ArrayList<>(ImmutableList.of(question, buildAnsweredAskMessage(MESSAGE_ID - 1, "call_1", "A"))));
        when(sessionMessageService.getLastUserSessionMessage(SESSION_ID, MESSAGE_ID)).thenReturn(question);
        Map<String, String> fields = buildTaskFields();
        fields.put("content", "");
        fields.put("continuation", "true");

        runtime.handleTask(RECORD_ID, fields);

        verify(modelService, never()).validateChatModel(isNull(), eq(3L));
        verify(modelService, never()).validateChatModel(eq(1L), eq(2L));
        verify(sessionMessageService).updateGeneratingAssistantMessage(argThat(message -> Long.valueOf(5L).equals(message.getModelId())
                && "qwen-max".equals(message.getModel())));
    }

    // ========== OpenAI Responses ==========
    // 本机 HTTP 服务模拟 OpenAI Responses / Chat Completions 的 SSE，经 SDK 真实编解码；断言实际出站的完整请求体

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final String ASK_ARGUMENTS = "{\"questions\":[{\"question\":\"选哪个方案？\",\"header\":\"方案\","
            + "\"options\":[{\"label\":\"A\",\"description\":\"快\"},{\"label\":\"B\",\"description\":\"稳\"}],"
            + "\"multiSelect\":false}]}";

    @Test
    public void testHandleTask_openAiResponsesToolRound() throws Exception {
        // 普通工具回合：同一流内两次模型请求，第二次回放加密 reasoning、原 call_id 与工具结果
        List<String> paths = new CopyOnWriteArrayList<>();
        List<String> bodies = new CopyOnWriteArrayList<>();
        HttpServer server = startServer(paths, bodies, ImmutableList.of(
                OpenAiResponsesSseFixture.response("resp_1", "gpt-6.2-astra")
                        .reasoning("rs_1", "ENC_TOOL_1", "查一下", "天气")
                        .functionCall("fc_1", "call_weather", "lookup_weather", "{\"city\":\"杭州\"}")
                        .completed(10, 2, 5, 3),
                OpenAiResponsesSseFixture.response("resp_2", "gpt-6.2-astra")
                        .reasoning("rs_2", "ENC_TOOL_2", "整理结果")
                        .text("msg_2", "杭州", "晴")
                        .completed(20, 4, 6, 2)));
        try {
            AtomicInteger toolCalls = new AtomicInteger();
            ReflectionTestUtils.setField(runtime, "toolProviders",
                    ImmutableList.<AiToolProvider>of(context -> ImmutableList.of(buildWeatherTool(toolCalls))));
            mockResponsesGenerate(server);

            runtime.handleTask(RECORD_ID, buildTaskFields());

            // 两次请求都走 /v1/responses，工具执行一次
            assertEquals(ImmutableList.of("/v1/responses", "/v1/responses"), paths);
            assertEquals(1, toolCalls.get());
            // 第一次：推理模型不发 temperature；可展示的摘要；不存储，回传加密 reasoning
            JsonNode first = MAPPER.readTree(bodies.get(0));
            assertFalse(first.has("temperature"), first.toString());
            assertEquals("auto", first.path("reasoning").path("summary").asText());
            assertFalse(first.path("store").asBoolean(true));
            assertTrue(first.path("include").toString().contains("reasoning.encrypted_content"));
            assertEquals("lookup_weather", first.path("tools").get(0).path("name").asText());
            // 第二次：user → reasoning（加密）→ function_call → function_call_output，同一 call_id
            JsonNode input = MAPPER.readTree(bodies.get(1)).path("input");
            int user = indexOf(input, item -> "user".equals(item.path("role").asText()));
            int reasoning = indexOf(input, item -> "reasoning".equals(item.path("type").asText()));
            int call = indexOf(input, item -> "function_call".equals(item.path("type").asText()));
            int output = indexOf(input, item -> "function_call_output".equals(item.path("type").asText()));
            assertTrue(user >= 0 && user < reasoning && reasoning < call && call < output, input.toString());
            assertEquals("rs_1", input.get(reasoning).path("id").asText());
            assertEquals("ENC_TOOL_1", input.get(reasoning).path("encrypted_content").asText());
            assertEquals("call_weather", input.get(call).path("call_id").asText());
            assertEquals("fc_1", input.get(call).path("id").asText());
            assertEquals("call_weather", input.get(output).path("call_id").asText());
            assertEquals("晴", input.get(output).path("output").asText());
            // 保存：思考只有摘要，各增量一次；正文；用量两轮累加
            AiSessionMessageDO saved = captureSavedMessage();
            assertEquals(AiSessionMessageStatusEnum.SUCCESS.getStatus(), saved.getStatus());
            assertEquals("查一下天气整理结果", joinPartText(saved, AiSessionMessagePartTypeEnum.REASONING));
            assertEquals("杭州晴", joinPartText(saved, AiSessionMessagePartTypeEnum.TEXT));
            assertEquals(30L, saved.getInputTokens());
            assertEquals(11L, saved.getOutputTokens());
            assertEquals(41L, saved.getTotalTokens());
            // 请求日志：一次生成一条，两轮用量与缓存读取累加
            AiRequestLogCreateReqDTO requestLog = captureRequestLog();
            assertEquals(30L, requestLog.getInputTokens());
            assertEquals(11L, requestLog.getOutputTokens());
            assertEquals(6L, requestLog.getCacheReadInputTokens());
            // 结果流（SSE）、保存的分块、请求日志（含响应元数据）都不含密文
            assertNoCiphertext(captureResultData(), "ENC_TOOL", "rs_1");
            assertNoCiphertext(ImmutableList.of(JsonUtils.toJsonString(requestLog)), "ENC_TOOL");
            assertNoCiphertext(ImmutableList.of(JsonUtils.toJsonString(saved)), "ENC_TOOL", "rs_1");
        } finally {
            server.stop(0);
        }
    }

    @Test
    public void testHandleTask_openAiResponsesAskContinuation() throws Exception {
        // 普通工具 → Ask → 回答：提问时服务端保存本次生成的全部输出项（之前的工具批次 + 提问这批）；
        // 回答后续接，按原顺序回放两批的加密 reasoning、原 call_id、工具结果与回答，普通工具不重复执行
        List<String> paths = new CopyOnWriteArrayList<>();
        List<String> bodies = new CopyOnWriteArrayList<>();
        HttpServer server = startServer(paths, bodies, ImmutableList.of(
                OpenAiResponsesSseFixture.response("resp_0", "gpt-6.2-astra")
                        .reasoning("rs_weather", "ENC_WEATHER", "先查", "天气")
                        .functionCall("fc_weather", "call_weather", "lookup_weather", "{\"city\":\"杭州\"}")
                        .completed(8, 0, 4, 1),
                OpenAiResponsesSseFixture.response("resp_1", "gpt-6.2-astra")
                        .reasoning("rs_1", "ENC_ASK", "需要", "确认")
                        .text("msg_1", "我先确认一下")
                        .functionCall("fc_1", "call_ask", "ask_question", ASK_ARGUMENTS)
                        .completed(10, 0, 5, 3),
                OpenAiResponsesSseFixture.response("resp_2", "gpt-6.2-astra")
                        .text("msg_2", "好的，按方案 A")
                        .completed(30, 10, 4, 0)));
        try {
            AtomicInteger weatherCalls = new AtomicInteger();
            AiAskQuestionToolProvider askProvider = new AiAskQuestionToolProvider();
            ReflectionTestUtils.setField(askProvider, "aiProperties", aiProperties);
            ReflectionTestUtils.setField(runtime, "toolProviders", ImmutableList.<AiToolProvider>of(askProvider,
                    context -> ImmutableList.of(buildWeatherTool(weatherCalls))));
            mockResponsesGenerate(server);

            // 1.1 普通工具一批，之后提问：InterruptAdvisor 在下一次模型请求之前结束本轮
            runtime.handleTask(RECORD_ID, buildTaskFields());

            assertEquals(2, bodies.size());
            assertEquals(1, weatherCalls.get());
            AiSessionMessageDO saved = captureSavedMessage();
            assertEquals(AiSessionMessageStatusEnum.SUCCESS.getStatus(), saved.getStatus());
            assertEquals(2L, saved.getModelId());
            assertEquals("先查天气需要确认", joinPartText(saved, AiSessionMessagePartTypeEnum.REASONING));
            assertEquals("我先确认一下", joinPartText(saved, AiSessionMessagePartTypeEnum.TEXT));
            AiSessionMessageDO.Ask ask = AiAskQuestionUtils.getAsk(saved.getParts());
            assertEquals("call_ask", ask.getToolCallId());
            assertNull(ask.getAnswers());
            // 1.2 服务端保存的输出项：SDK 聚合后的最终值；之前的工具批次（含结果）在前，提问这批在后
            List<AiSessionMessageDO.ResponsesItem> items = ask.getResponsesItems();
            assertEquals(ImmutableList.of("reasoning", "tool_call", "tool_result", "reasoning", "text", "tool_call"),
                    items.stream().map(AiSessionMessageDO.ResponsesItem::getType).collect(Collectors.toList()));
            assertEquals("ENC_WEATHER", items.get(0).getEncryptedContent());
            assertEquals("rs_weather", items.get(0).getAttributes().get("itemId"));
            assertEquals("call_weather", items.get(1).getToolCallId());
            assertEquals("fc_weather", items.get(1).getAttributes().get("itemId"));
            assertEquals("call_weather", items.get(2).getToolCallId());
            assertEquals("晴", items.get(2).getResult());
            assertEquals("ENC_ASK", items.get(3).getEncryptedContent());
            assertEquals("需要确认", items.get(3).getSummary());
            assertEquals("rs_1", items.get(3).getAttributes().get("itemId"));
            assertEquals("call_ask", items.get(5).getToolCallId());
            assertEquals(ASK_ARGUMENTS, items.get(5).getArguments());
            assertEquals("fc_1", items.get(5).getAttributes().get("itemId"));
            // 1.3 下发：结果流（SSE）、响应投影都不含密文
            assertNoCiphertext(captureResultData(), "ENC_WEATHER", "ENC_ASK", "rs_weather", "rs_1");
            assertNoCiphertext(ImmutableList.of(JsonUtils.toJsonString(AiAskQuestionUtils.removeResponsesItems(saved.getParts()))),
                    "ENC_WEATHER", "ENC_ASK", "rs_weather", "rs_1");
            assertNotNull(AiAskQuestionUtils.getAsk(saved.getParts()).getResponsesItems());
            assertEquals(18L, captureRequestLog().getInputTokens());

            // 2.1 回答：按保存的 JSON 往返，登记回答
            AiSessionMessageDO asked = JsonUtils.parseObject(JsonUtils.toJsonString(saved), AiSessionMessageDO.class)
                    .setId(MESSAGE_ID - 1).setSessionId(SESSION_ID).setRole(AiSessionMessageRoleEnum.ASSISTANT.getRole());
            AiAskQuestionUtils.getAsk(asked.getParts())
                    .setAnswers(ImmutableList.of(new AiSessionMessageDO.AskAnswer(ImmutableList.of("A"), null, null)));
            AiSessionMessageDO question = new AiSessionMessageDO().setId(MESSAGE_ID - 2).setSessionId(SESSION_ID)
                    .setRole(AiSessionMessageRoleEnum.USER.getRole()).setStatus(AiSessionMessageStatusEnum.SUCCESS.getStatus())
                    .setParts(AiSessionUtils.buildTextParts("你好"));
            when(sessionMessageService.getNormalSessionMessageList(eq(SESSION_ID), anyLong(), eq(MESSAGE_ID)))
                    .thenReturn(new ArrayList<>(ImmutableList.of(question, asked)));
            clearInvocations(resultStream, sessionMessageService, requestLogService);
            Map<String, String> fields = buildTaskFields();
            fields.put("content", "");
            fields.put("continuation", "true");
            // 2.2 续接：原 SSE 路径继续，只请求一次，普通工具不再执行
            runtime.handleTask(RECORD_ID, fields);

            assertEquals(ImmutableList.of("/v1/responses", "/v1/responses", "/v1/responses"), paths);
            assertEquals(1, weatherCalls.get());
            // 2.3 第三个请求：user → 天气批次（reasoning、调用、结果）→ 提问批次（reasoning、正文、调用）→ 回答
            JsonNode input = MAPPER.readTree(bodies.get(2)).path("input");
            int user = indexOf(input, item -> "user".equals(item.path("role").asText()));
            int weatherReasoning = indexOf(input, item -> "rs_weather".equals(item.path("id").asText()));
            int weatherCall = indexOf(input, item -> "function_call".equals(item.path("type").asText())
                    && "call_weather".equals(item.path("call_id").asText()));
            int weatherOutput = indexOf(input, item -> "function_call_output".equals(item.path("type").asText())
                    && "call_weather".equals(item.path("call_id").asText()));
            int askReasoning = indexOf(input, item -> "rs_1".equals(item.path("id").asText()));
            int text = indexOf(input, item -> "assistant".equals(item.path("role").asText())
                    && item.toString().contains("我先确认一下"));
            int askCall = indexOf(input, item -> "function_call".equals(item.path("type").asText())
                    && "call_ask".equals(item.path("call_id").asText()));
            int askOutput = indexOf(input, item -> "function_call_output".equals(item.path("type").asText())
                    && "call_ask".equals(item.path("call_id").asText()));
            assertTrue(user >= 0 && user < weatherReasoning && weatherReasoning < weatherCall && weatherCall < weatherOutput
                    && weatherOutput < askReasoning && askReasoning < text && text < askCall && askCall < askOutput,
                    input.toString());
            assertEquals("reasoning", input.get(weatherReasoning).path("type").asText());
            assertEquals("ENC_WEATHER", input.get(weatherReasoning).path("encrypted_content").asText());
            assertEquals("fc_weather", input.get(weatherCall).path("id").asText());
            assertEquals("lookup_weather", input.get(weatherCall).path("name").asText());
            assertEquals("晴", input.get(weatherOutput).path("output").asText());
            assertEquals("reasoning", input.get(askReasoning).path("type").asText());
            assertEquals("ENC_ASK", input.get(askReasoning).path("encrypted_content").asText());
            assertEquals("需要确认", input.get(askReasoning).path("summary").get(0).path("text").asText());
            assertEquals("fc_1", input.get(askCall).path("id").asText());
            assertEquals("ask_question", input.get(askCall).path("name").asText());
            assertEquals(ASK_ARGUMENTS, input.get(askCall).path("arguments").asText());
            assertTrue(input.get(askOutput).path("output").asText().startsWith("用户已回答你的问题"), input.toString());
            // 不重复：正文一次，两个调用、两个结果各一次
            assertEquals(1, countOf(input, item -> item.toString().contains("我先确认一下")));
            assertEquals(2, countOf(input, item -> "function_call".equals(item.path("type").asText())));
            assertEquals(2, countOf(input, item -> "function_call_output".equals(item.path("type").asText())));
            assertEquals(2, countOf(input, item -> "reasoning".equals(item.path("type").asText())));
            // 续接结果：正文、用量、请求日志各一份，SSE 不含密文
            AiSessionMessageDO continued = captureSavedMessage();
            assertEquals("好的，按方案 A", joinPartText(continued, AiSessionMessagePartTypeEnum.TEXT));
            assertEquals(30L, continued.getInputTokens());
            assertEquals(4L, continued.getOutputTokens());
            AiRequestLogCreateReqDTO requestLog = captureRequestLog();
            assertEquals(30L, requestLog.getInputTokens());
            assertEquals(10L, requestLog.getCacheReadInputTokens());
            assertNoCiphertext(ImmutableList.of(JsonUtils.toJsonString(requestLog)), "ENC_WEATHER", "ENC_ASK");
            assertNoCiphertext(captureResultData(), "ENC_WEATHER", "ENC_ASK", "rs_weather", "rs_1");
        } finally {
            server.stop(0);
        }
    }

    @Test
    public void testHandleTask_openAiResponsesPlainAskAfterTool() throws Exception {
        // 不推理的型号（无加密 reasoning）：普通工具 → Ask → 回答，续接仍按原顺序回放之前的调用与结果
        List<String> paths = new CopyOnWriteArrayList<>();
        List<String> bodies = new CopyOnWriteArrayList<>();
        HttpServer server = startServer(paths, bodies, ImmutableList.of(
                OpenAiResponsesSseFixture.response("resp_0", "gpt-4.1")
                        .functionCall("fc_weather", "call_weather", "lookup_weather", "{\"city\":\"杭州\"}")
                        .completed(8, 0, 4, 0),
                OpenAiResponsesSseFixture.response("resp_1", "gpt-4.1")
                        .functionCall("fc_1", "call_ask", "ask_question", ASK_ARGUMENTS)
                        .completed(10, 0, 5, 0),
                OpenAiResponsesSseFixture.response("resp_2", "gpt-4.1")
                        .text("msg_2", "好的，按方案 A")
                        .completed(30, 0, 4, 0)));
        try {
            AtomicInteger weatherCalls = new AtomicInteger();
            AiAskQuestionToolProvider askProvider = new AiAskQuestionToolProvider();
            ReflectionTestUtils.setField(askProvider, "aiProperties", aiProperties);
            ReflectionTestUtils.setField(runtime, "toolProviders", ImmutableList.<AiToolProvider>of(askProvider,
                    context -> ImmutableList.of(buildWeatherTool(weatherCalls))));
            mockResponsesGenerate(server, "gpt-4.1");

            // 1. 普通工具一批，之后提问：保存之前的调用与结果
            runtime.handleTask(RECORD_ID, buildTaskFields());

            assertEquals(2, bodies.size());
            AiSessionMessageDO saved = captureSavedMessage();
            List<AiSessionMessageDO.ResponsesItem> items = AiAskQuestionUtils.getAsk(saved.getParts()).getResponsesItems();
            assertEquals(ImmutableList.of("tool_call", "tool_result", "tool_call"),
                    items.stream().map(AiSessionMessageDO.ResponsesItem::getType).collect(Collectors.toList()));
            assertEquals("晴", items.get(1).getResult());

            // 2. 回答后续接
            AiSessionMessageDO asked = JsonUtils.parseObject(JsonUtils.toJsonString(saved), AiSessionMessageDO.class)
                    .setId(MESSAGE_ID - 1).setSessionId(SESSION_ID).setRole(AiSessionMessageRoleEnum.ASSISTANT.getRole());
            AiAskQuestionUtils.getAsk(asked.getParts())
                    .setAnswers(ImmutableList.of(new AiSessionMessageDO.AskAnswer(ImmutableList.of("A"), null, null)));
            AiSessionMessageDO question = new AiSessionMessageDO().setId(MESSAGE_ID - 2).setSessionId(SESSION_ID)
                    .setRole(AiSessionMessageRoleEnum.USER.getRole()).setStatus(AiSessionMessageStatusEnum.SUCCESS.getStatus())
                    .setParts(AiSessionUtils.buildTextParts("你好"));
            when(sessionMessageService.getNormalSessionMessageList(eq(SESSION_ID), anyLong(), eq(MESSAGE_ID)))
                    .thenReturn(new ArrayList<>(ImmutableList.of(question, asked)));
            Map<String, String> fields = buildTaskFields();
            fields.put("content", "");
            fields.put("continuation", "true");
            runtime.handleTask(RECORD_ID, fields);

            // 第三个请求：user → call_weather 调用 → 结果 → call_ask 调用 → 回答；没有 reasoning，普通工具不重复执行
            assertEquals(3, bodies.size());
            assertEquals(1, weatherCalls.get());
            JsonNode input = MAPPER.readTree(bodies.get(2)).path("input");
            int user = indexOf(input, item -> "user".equals(item.path("role").asText()));
            int weatherCall = indexOf(input, item -> "function_call".equals(item.path("type").asText())
                    && "call_weather".equals(item.path("call_id").asText()));
            int weatherOutput = indexOf(input, item -> "function_call_output".equals(item.path("type").asText())
                    && "call_weather".equals(item.path("call_id").asText()));
            int askCall = indexOf(input, item -> "function_call".equals(item.path("type").asText())
                    && "call_ask".equals(item.path("call_id").asText()));
            int askOutput = indexOf(input, item -> "function_call_output".equals(item.path("type").asText())
                    && "call_ask".equals(item.path("call_id").asText()));
            assertTrue(user >= 0 && user < weatherCall && weatherCall < weatherOutput && weatherOutput < askCall
                    && askCall < askOutput, input.toString());
            assertEquals("fc_weather", input.get(weatherCall).path("id").asText());
            assertEquals("晴", input.get(weatherOutput).path("output").asText());
            assertEquals(2, countOf(input, item -> "function_call".equals(item.path("type").asText())));
            assertEquals(2, countOf(input, item -> "function_call_output".equals(item.path("type").asText())));
            assertEquals(0, countOf(input, item -> "reasoning".equals(item.path("type").asText())));
        } finally {
            server.stop(0);
        }
    }

    @Test
    public void testHandleTask_openAiRelayAskContinuationWithoutCiphertext() throws Exception {
        // 中转（Chat Completions）续接带 Responses 输出项的提问：按原 call_id 回放，不发送 OpenAI 密文与 item 编号
        List<String> paths = new CopyOnWriteArrayList<>();
        List<String> bodies = new CopyOnWriteArrayList<>();
        HttpServer server = startServer(paths, bodies, ImmutableList.of("data: {\"id\":\"r1\",\"object\":\"chat.completion.chunk\","
                + "\"created\":1,\"model\":\"gpt-6.2-astra\",\"choices\":[{\"index\":0,\"delta\":{\"role\":\"assistant\","
                + "\"content\":\"好的\"},\"finish_reason\":\"stop\"}]}\n\ndata: [DONE]\n\n"));
        try {
            mockGenerate(newAgent().setId(AGENT_ID).setName("客服").setProviderId(1L).setModelId(2L));
            when(modelService.getChatModel(eq(2L), eq(SESSION_ID))).thenReturn(new OpenAiDelegateChatModel(
                    OpenAiChatModel.builder().options(OpenAiChatOptions.builder()
                                    .baseUrl("http://127.0.0.1:" + server.getAddress().getPort() + "/v1").apiKey("test-key").build())
                            .toolCallingManager(DefaultToolCallingManager.builder().build()).build()));
            AiSessionMessageDO.Ask ask = new AiSessionMessageDO.Ask().setToolCallId("call_ask").setToolName("ask_question")
                    .setArguments(ASK_ARGUMENTS)
                    .setQuestions(ImmutableList.of(new AiSessionMessageDO.AskQuestion("选哪个方案？", "方案", ImmutableList.of(), false)))
                    .setAnswers(ImmutableList.of(new AiSessionMessageDO.AskAnswer(ImmutableList.of("A"), null, null)))
                    .setResponsesItems(ImmutableList.of(new AiSessionMessageDO.ResponsesItem().setType("reasoning")
                                    .setSummary("需要确认").setEncryptedContent("ENC_ASK").setAttributes(ImmutableMap.of("itemId", "rs_1")),
                            new AiSessionMessageDO.ResponsesItem().setType("tool_call").setToolCallId("call_ask")
                                    .setToolName("ask_question").setArguments(ASK_ARGUMENTS).setAttributes(ImmutableMap.of("itemId", "fc_1"))));
            AiSessionMessageDO asked = new AiSessionMessageDO().setId(MESSAGE_ID - 1).setSessionId(SESSION_ID).setModelId(2L)
                    .setRole(AiSessionMessageRoleEnum.ASSISTANT.getRole()).setStatus(AiSessionMessageStatusEnum.SUCCESS.getStatus())
                    .setParts(ImmutableList.of(new AiSessionMessageDO.Part().setType("tool")
                            .setToolCall(new AiSessionMessageDO.ToolCall().setName("ask_question").setAsk(ask))));
            AiSessionMessageDO question = new AiSessionMessageDO().setId(MESSAGE_ID - 2).setSessionId(SESSION_ID)
                    .setRole(AiSessionMessageRoleEnum.USER.getRole()).setStatus(AiSessionMessageStatusEnum.SUCCESS.getStatus())
                    .setParts(AiSessionUtils.buildTextParts("你好"));
            when(sessionMessageService.getNormalSessionMessageList(eq(SESSION_ID), anyLong(), eq(MESSAGE_ID)))
                    .thenReturn(new ArrayList<>(ImmutableList.of(question, asked)));
            Map<String, String> fields = buildTaskFields();
            fields.put("content", "");
            fields.put("continuation", "true");

            runtime.handleTask(RECORD_ID, fields);

            assertEquals(ImmutableList.of("/v1/chat/completions"), paths);
            assertTrue(bodies.get(0).contains("\"call_ask\""), bodies.get(0));
            assertNoCiphertext(bodies, "ENC_ASK", "rs_1", "fc_1");
        } finally {
            server.stop(0);
        }
    }

    /**
     * mock 一次走 OpenAI Responses 的生成：推理模型，ChatModel 为真实的 Responses 客户端，请求发到本机服务；
     * 请求日志按真实实现采集用量
     */
    private void mockResponsesGenerate(HttpServer server) {
        mockResponsesGenerate(server, "gpt-6.2-astra");
    }

    private void mockResponsesGenerate(HttpServer server, String modelName) {
        mockGenerate(newAgent().setId(AGENT_ID).setName("客服").setProviderId(1L).setModelId(2L));
        when(modelService.validateChatModel(1L, 2L)).thenReturn(buildModel(2L, modelName));
        when(modelService.getChatModel(eq(2L), eq(SESSION_ID))).thenReturn(new OpenAiResponsesDelegateChatModel(
                OpenAiResponsesChatModel.builder().options(OpenAiResponsesChatOptions.builder()
                                .baseUrl("http://127.0.0.1:" + server.getAddress().getPort() + "/v1").apiKey("test-key").build())
                        .toolCallingManager(DefaultToolCallingManager.builder().build()).build()));
        AiRequestLogServiceImpl realRequestLogService = new AiRequestLogServiceImpl();
        when(requestLogService.buildCreateReqDTO(anyString(), any(), any(), any(), any())).thenAnswer(invocation ->
                realRequestLogService.buildCreateReqDTO(invocation.getArgument(0), invocation.getArgument(1),
                        invocation.getArgument(2), invocation.getArgument(3), invocation.getArgument(4)));
        doAnswer(invocation -> {
            realRequestLogService.setCreateReqDTO(invocation.getArgument(0), invocation.getArgument(1), invocation.getArgument(2));
            return null;
        }).when(requestLogService).setCreateReqDTO(any(), any(), any());
    }

    /**
     * 启动本机服务：按请求顺序返回预设的 SSE，记录路径与请求体
     */
    private static HttpServer startServer(List<String> paths, List<String> bodies, List<String> responses) throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            try (InputStream in = exchange.getRequestBody()) {
                bodies.add(new String(IoUtil.readBytes(in, false), StandardCharsets.UTF_8));
            }
            paths.add(exchange.getRequestURI().getPath());
            byte[] bytes = responses.get(Math.min(bodies.size(), responses.size()) - 1).getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "text/event-stream");
            exchange.sendResponseHeaders(200, bytes.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(bytes);
            }
        });
        server.start();
        return server;
    }

    private static ToolCallback buildWeatherTool(AtomicInteger calls) {
        return new ToolCallback() {

            @Override
            public ToolDefinition getToolDefinition() {
                return DefaultToolDefinition.builder().name("lookup_weather").description("查询天气")
                        .inputSchema("{\"type\":\"object\",\"properties\":{\"city\":{\"type\":\"string\"}}}").build();
            }

            @Override
            public String call(String toolInput) {
                calls.incrementAndGet();
                return "晴";
            }

        };
    }

    private AiSessionMessageDO captureSavedMessage() {
        ArgumentCaptor<AiSessionMessageDO> captor = ArgumentCaptor.forClass(AiSessionMessageDO.class);
        verify(sessionMessageService).updateGeneratingAssistantMessage(captor.capture());
        return captor.getValue();
    }

    private AiRequestLogCreateReqDTO captureRequestLog() {
        ArgumentCaptor<AiRequestLogCreateReqDTO> captor = ArgumentCaptor.forClass(AiRequestLogCreateReqDTO.class);
        verify(requestLogService).createRequestLogAsync(captor.capture());
        return captor.getValue();
    }

    private static String joinPartText(AiSessionMessageDO message, AiSessionMessagePartTypeEnum type) {
        return message.getParts().stream().filter(part -> type.getType().equals(part.getType()))
                .map(AiSessionMessageDO.Part::getText).collect(Collectors.joining());
    }

    private static int indexOf(JsonNode items, java.util.function.Predicate<JsonNode> predicate) {
        for (int i = 0; i < items.size(); i++) {
            if (predicate.test(items.get(i))) {
                return i;
            }
        }
        return -1;
    }

    private static long countOf(JsonNode items, java.util.function.Predicate<JsonNode> predicate) {
        long count = 0;
        for (JsonNode item : items) {
            if (predicate.test(item)) {
                count++;
            }
        }
        return count;
    }

    /**
     * 断言不含密文：失败信息不输出原文
     */
    private static void assertNoCiphertext(List<String> data, String... secrets) {
        for (String item : data) {
            for (String secret : secrets) {
                assertFalse(StrUtil.contains(item, secret), "不应包含：" + secret);
            }
        }
    }

    private static AiSessionMessageDO buildAnsweredAskMessage(Long id, String toolCallId, String option) {
        AiSessionMessageDO.Ask ask = new AiSessionMessageDO.Ask().setToolCallId(toolCallId).setToolName("ask_question")
                .setArguments("{}").setQuestions(ImmutableList.of(new AiSessionMessageDO.AskQuestion("选哪个方案？", null, ImmutableList.of(), false)))
                .setAnswers(ImmutableList.of(new AiSessionMessageDO.AskAnswer(ImmutableList.of(option), null, null)));
        return new AiSessionMessageDO().setId(id).setSessionId(SESSION_ID)
                .setRole(AiSessionMessageRoleEnum.ASSISTANT.getRole()).setStatus(AiSessionMessageStatusEnum.SUCCESS.getStatus())
                .setParts(ImmutableList.of(new AiSessionMessageDO.Part().setType("tool")
                        .setToolCall(new AiSessionMessageDO.ToolCall().setName("ask_question").setAsk(ask))));
    }

    // ========== mock 方法 ==========

    /**
     * mock 一次成功的生成：会话、Agent、模型、历史、请求日志与流式输出
     */
    private void mockGenerate(AiAgentDO agent, String... chunks) {
        when(sessionService.getSession(SESSION_ID)).thenReturn(new AiSessionDO().setId(SESSION_ID).setUserId(USER_ID));
        when(agentService.validateAgentUsable(AGENT_ID, USER_ID)).thenReturn(agent);
        lenient().when(modelService.validateChatModel(1L, 2L)).thenReturn(buildModel(2L, "gpt-4o"));
        lenient().when(modelService.getChatModel(eq(2L), eq(SESSION_ID))).thenReturn(chatModel);
        lenient().when(sessionMessageService.getNormalSessionMessageList(eq(SESSION_ID), anyLong(), eq(MESSAGE_ID)))
                .thenReturn(new ArrayList<>());
        // 上下文过长、压缩前已停止的用例不会调用模型
        lenient().when(requestLogService.buildCreateReqDTO(anyString(), any(), any(), any(), any()))
                .thenAnswer(invocation -> new AiRequestLogCreateReqDTO());
        List<ChatResponse> responses = new ArrayList<>();
        for (String chunk : chunks) {
            responses.add(buildChunk(chunk));
        }
        lenient().when(chatModel.stream(any(Prompt.class))).thenReturn(Flux.fromIterable(responses));
    }

    // ========== 排队中的任务 ==========

    @Test
    public void testFailLostMessage_taskQueued() {
        // 本条任务在消费组游标之后、尚未投递给 worker：worker 繁忙排队，不是丢失；不抢执行锁，避免 worker 跳过任务
        StreamMessageId cursor = new StreamMessageId(4, 0);
        mockTaskQueue(cursor, buildTaskRecords(cursor, 1L, 2L, MESSAGE_ID));

        assertFalse(runtime.failLostMessage(MESSAGE_ID, TENANT_ID));

        verify(taskLock, never()).tryLock();
        verify(sessionMessageService, never()).failGeneratingAssistantMessage(any());
    }

    @Test
    public void testFailLostMessage_cursorTrimmed() {
        // 游标条目已被裁剪：从其后第一条读起，仍能识别排队中的任务
        StreamMessageId cursor = new StreamMessageId(4, 0);
        mockTaskQueue(cursor, buildTaskRecords(new StreamMessageId(6, 0), 2L, MESSAGE_ID));

        assertFalse(runtime.failLostMessage(MESSAGE_ID, TENANT_ID));

        verify(sessionMessageService, never()).failGeneratingAssistantMessage(any());
    }

    @Test
    public void testFailLostMessage_groupMissing() {
        // 消费组被删除：worker 重建消费组后从头消费，从队列开头读取
        mockTaskQueue(null, buildTaskRecords(new StreamMessageId(1, 0), MESSAGE_ID));

        assertFalse(runtime.failLostMessage(MESSAGE_ID, TENANT_ID));

        verify(sessionMessageService, never()).failGeneratingAssistantMessage(any());
    }

    @Test
    public void testFailLostMessage_backlogOverflow() {
        // 游标之后的未消费任务超过一批、没有读到本条：可能排在更后面，保守延后判定丢失
        StreamMessageId cursor = new StreamMessageId(100, 0);
        Long[] messageIds = new Long[51];
        for (int i = 0; i < messageIds.length; i++) {
            messageIds[i] = 2000L + i;
        }
        mockTaskQueue(cursor, buildTaskRecords(cursor, messageIds));

        assertFalse(runtime.failLostMessage(MESSAGE_ID, TENANT_ID));

        verify(taskLock, never()).tryLock();
        verify(sessionMessageService, never()).failGeneratingAssistantMessage(any());
    }

    @Test
    public void testFailLostMessage_taskNotQueued() {
        // 游标之后只有其它消息的任务（本条已投递给 worker 后异常退出，或已被裁剪）：按丢失收尾
        when(taskLock.isHeldByCurrentThread()).thenReturn(true);
        StreamMessageId cursor = new StreamMessageId(4, 0);
        mockTaskQueue(cursor, buildTaskRecords(cursor, MESSAGE_ID, 2L, 3L));

        assertTrue(runtime.failLostMessage(MESSAGE_ID, TENANT_ID));

        verify(sessionMessageService).failGeneratingAssistantMessage(MESSAGE_ID);
        verify(taskLock).unlock();
    }

    @Test
    public void testFailLostMessage_queueMissing() {
        // 任务队列不存在：任务已无法被取到，按丢失收尾，不读取消费组
        when(taskLock.isHeldByCurrentThread()).thenReturn(true);
        when(taskStream.isExists()).thenReturn(false);

        assertTrue(runtime.failLostMessage(MESSAGE_ID, TENANT_ID));

        verify(sessionMessageService).failGeneratingAssistantMessage(MESSAGE_ID);
        verify(taskStream, never()).listGroups();
    }

    @Test
    public void testFailStaleMessage_taskQueued() {
        // 超时但任务仍在排队：不是孤儿，保留生成中；不抢执行锁、不改动消息
        StreamMessageId cursor = new StreamMessageId(4, 0);
        mockTaskQueue(cursor, buildTaskRecords(cursor, 1L, MESSAGE_ID));
        AiSessionMessageDO message = new AiSessionMessageDO().setId(MESSAGE_ID).setSessionId(SESSION_ID)
                .setRole(AiSessionMessageRoleEnum.ASSISTANT.getRole())
                .setStatus(AiSessionMessageStatusEnum.GENERATING.getStatus());
        message.setCreateTime(LocalDateTime.now().minusMinutes(10));

        assertFalse(runtime.failStaleMessage(message));

        verify(taskLock, never()).tryLock();
        verify(sessionMessageService, never()).getSessionMessage(any());
        verify(sessionMessageService, never()).updateGeneratingAssistantMessage(any());
    }

    /**
     * 模拟任务队列：消费组游标（null 表示消费组不存在，从队列开头读取），以及游标之后读到的一批任务
     */
    private void mockTaskQueue(StreamMessageId cursor, Map<StreamMessageId, Map<String, String>> records) {
        lenient().when(taskStream.isExists()).thenReturn(true);
        lenient().when(taskStream.listGroups()).thenReturn(cursor == null ? Collections.<StreamGroup>emptyList()
                : Collections.singletonList(new StreamGroup("ai1-session-workers", 4, 4, cursor)));
        lenient().when(taskStream.range(51, cursor == null ? new StreamMessageId(0, 0) : cursor, StreamMessageId.MAX))
                .thenReturn(records);
    }

    /**
     * 构建从 firstId 开始、编号连续的任务记录
     */
    private static Map<StreamMessageId, Map<String, String>> buildTaskRecords(StreamMessageId firstId, Long... messageIds) {
        Map<StreamMessageId, Map<String, String>> records = new LinkedHashMap<StreamMessageId, Map<String, String>>();
        for (int i = 0; i < messageIds.length; i++) {
            records.put(new StreamMessageId(firstId.getId0() + i, 0),
                    Collections.singletonMap("messageId", String.valueOf(messageIds[i])));
        }
        return records;
    }

    // ========== 测试数据 ==========

    private static AiModelDO buildModel(Long id, String model) {
        return new AiModelDO().setId(id).setProviderId(1L).setModel(model).setName(model)
                .setPlatform(AiPlatformEnum.OPENAI.getPlatform()).setType(AiModelTypeEnum.CHAT.getType());
    }

    private static ChatResponse buildChunk(String text) {
        return new ChatResponse(ImmutableList.of(new Generation(new AssistantMessage(text))));
    }

    private static Map<String, String> buildTaskFields() {
        Map<String, String> fields = new HashMap<>();
        fields.put("tenantId", String.valueOf(TENANT_ID));
        fields.put("messageId", String.valueOf(MESSAGE_ID));
        fields.put("agentId", String.valueOf(AGENT_ID));
        fields.put("sessionId", String.valueOf(SESSION_ID));
        fields.put("content", "你好");
        return fields;
    }

    private static AiSessionMessageDO buildGeneratingMessage(LocalDateTime createTime) {
        AiSessionMessageDO message = new AiSessionMessageDO().setId(MESSAGE_ID).setSessionId(SESSION_ID)
                .setRole(AiSessionMessageRoleEnum.ASSISTANT.getRole())
                .setStatus(AiSessionMessageStatusEnum.GENERATING.getStatus());
        message.setCreateTime(createTime);
        return message;
    }

    private static AiSessionMessageDO buildMessage(Long id, AiSessionMessageRoleEnum role, String text, AiSessionMessageStatusEnum status) {
        return new AiSessionMessageDO().setId(id).setSessionId(SESSION_ID).setRole(role.getRole())
                .setParts(text.isEmpty() ? new ArrayList<>() : ImmutableList.of(AiSessionMessageDO.Part.builder().id("p1").type("text").text(text).build()))
                .setStatus(status.getStatus());
    }

    // ========== 断言工具 ==========

    @SuppressWarnings({"unchecked", "rawtypes"})
    private List<String> captureResultTypes() {
        ArgumentCaptor<StreamAddArgs> captor = ArgumentCaptor.forClass(StreamAddArgs.class);
        verify(resultStream, atLeastOnce()).add(captor.capture());
        List<String> types = new ArrayList<>();
        for (StreamAddArgs args : captor.getAllValues()) {
            // StreamAddArgs 没有读取方法，通过 entries 字段获取事件类型
            types.add(String.valueOf(readEntries(args).get("type")));
        }
        return types;
    }

    @Test
    public void testBuildAttachmentUserMessage_readFromUrl() {
        // 普通文档读取为文本，读取失败的跳过；图片只走 Media，不读取、不下载、不转 Base64
        String image = "https://cdn.example.com/ai/pic.png?v=2";
        String ok = "https://s3.example.com/ai/note.txt";
        String bad = "https://s3.example.com/ai/bad.txt";

        UserMessage message;
        try (MockedStatic<AiDocumentUtils> documentUtils = mockStatic(AiDocumentUtils.class);
             MockedStatic<HttpUtil> httpUtil = mockStatic(HttpUtil.class, CALLS_REAL_METHODS)) {
            documentUtils.when(() -> AiDocumentUtils.readUrl(ok)).thenReturn("附件正文内容");
            documentUtils.when(() -> AiDocumentUtils.readUrl(bad)).thenThrow(new IllegalStateException("读取失败"));
            message = ReflectionTestUtils.invokeMethod(runtime, "buildAttachmentUserMessage", ImmutableList.of(image, ok, bad));
            documentUtils.verify(() -> AiDocumentUtils.readUrl(image), never());
            httpUtil.verify(() -> HttpUtil.downloadBytes(anyString()), never());
        }

        assertNotNull(message);
        assertTrue(message.getText().contains("<Attachment name=\"note.txt\">"));
        assertTrue(message.getText().contains("附件正文内容"));
        assertFalse(message.getText().contains("bad.txt"));
        assertFalse(message.getText().contains("pic.png"));
    }

    @Test
    public void testBuildAttachmentUserMessage_onlyImages() {
        // 只有图片附件：没有需要转为文本的附件，不生成附件消息
        UserMessage message;
        try (MockedStatic<AiDocumentUtils> documentUtils = mockStatic(AiDocumentUtils.class)) {
            message = ReflectionTestUtils.invokeMethod(runtime, "buildAttachmentUserMessage",
                    ImmutableList.of("https://cdn.example.com/ai/a.jpg", "https://cdn.example.com/ai/b.webp"));
            documentUtils.verifyNoInteractions();
        }

        assertNull(message);
    }

    @Test
    public void testBuildUserMessage_imageAsUrl() {
        // 按文件类型识别图片：地址与 query 原样作为图片 URL，不下载、不转字节；普通文档不进 Media
        String imageUrl = "https://cdn.example.com/ai/%E5%9B%BE.jpg?w=800&token=a%2Fb";
        String noteUrl = "https://s3.example.com/ai/note.txt";

        UserMessage message;
        try (MockedStatic<HttpUtil> httpUtil = mockStatic(HttpUtil.class, CALLS_REAL_METHODS)) {
            message = ReflectionTestUtils.invokeMethod(runtime, "buildUserMessage", "看图", ImmutableList.of(imageUrl, noteUrl));
            httpUtil.verify(() -> HttpUtil.downloadBytes(anyString()), never());
        }

        assertNotNull(message);
        assertEquals("看图", message.getText());
        assertEquals(1, message.getMedia().size());
        assertEquals(imageUrl, message.getMedia().get(0).getData());
        assertEquals("image/jpeg", message.getMedia().get(0).getMimeType().toString());
    }

    @Test
    public void testHandleTask_imageUrlWithoutInputModality() {
        // 模型未勾选图片输入：图片仍以 URL 作为 Media 发送，不下载、不转 Base64，也不进附件文本
        mockGenerate(newAgent().setId(AGENT_ID).setName("客服").setProviderId(1L).setModelId(2L), "好的");
        String imageUrl = "https://cdn.example.com/ai/pic.png?v=2";
        Map<String, String> fields = buildTaskFields();
        fields.put("attachmentUrls", JsonUtils.toJsonString(ImmutableList.of(imageUrl)));

        try (MockedStatic<HttpUtil> httpUtil = mockStatic(HttpUtil.class, CALLS_REAL_METHODS)) {
            runtime.handleTask(RECORD_ID, fields);
            httpUtil.verify(() -> HttpUtil.downloadBytes(anyString()), never());
        }

        ArgumentCaptor<Prompt> captor = ArgumentCaptor.forClass(Prompt.class);
        verify(chatModel).stream(captor.capture());
        List<Message> messages = captor.getValue().getInstructions();
        UserMessage userMessage = assertInstanceOf(UserMessage.class, messages.get(messages.size() - 1));
        assertEquals(1, userMessage.getMedia().size());
        assertEquals(imageUrl, userMessage.getMedia().get(0).getData());
        assertEquals("image/png", userMessage.getMedia().get(0).getMimeType().toString());
        assertTrue(messages.stream().noneMatch(message -> message.getText() != null
                && (message.getText().contains("<Attachment") || message.getText().contains("base64"))));
    }

    /**
     * 模拟覆盖边界 minId 之后的普通消息：按编号升序完整读取
     */
    private void mockHistory(long minId, List<AiSessionMessageDO> history) {
        List<AiSessionMessageDO> list = new ArrayList<>(history);
        when(sessionMessageService.getNormalSessionMessageList(eq(SESSION_ID), eq(minId), eq(MESSAGE_ID)))
                .thenReturn(list);
    }

    /**
     * 调小阈值：达到主动压缩的条件，且只保留最近一轮
     */
    /**
     * 模拟停止标记的“比较并替换 + 过期时间”脚本的执行结果
     */
    private void mockStopValueCompareAndSet(boolean updated) {
        when(stopScript.eval(eq(RScript.Mode.READ_WRITE), anyString(), eq(RScript.ReturnType.BOOLEAN),
                eq(ImmutableList.of("ai1:session:stop:" + MESSAGE_ID)), any(), any(), any())).thenReturn(updated);
    }

    /**
     * 校验停止标记只通过一条原子脚本改写：期望值、新值、过期毫秒数
     */
    private void verifyStopValueCompareAndSet(String expected, String value, String ttlMillis) {
        verify(stopScript).eval(eq(RScript.Mode.READ_WRITE), anyString(), eq(RScript.ReturnType.BOOLEAN),
                eq(ImmutableList.of("ai1:session:stop:" + MESSAGE_ID)), eq(expected), eq(value), eq(ttlMillis));
    }

    private void mockCompactionThreshold() {
        aiProperties.getSession().getCompaction().setTriggerTokens(1);
        aiProperties.getSession().getCompaction().setKeepTokens(1);
    }

    /**
     * 两轮历史 + 当前提问 + 生成中的占位；第一轮较长，压缩后视图会缩短
     */
    private static List<AiSessionMessageDO> buildTwoTurns() {
        List<AiSessionMessageDO> history = new ArrayList<>();
        history.add(buildMessage(1L, AiSessionMessageRoleEnum.USER, "第一轮的提问，内容比较长", AiSessionMessageStatusEnum.SUCCESS));
        history.add(buildMessage(2L, AiSessionMessageRoleEnum.ASSISTANT, "第一轮的回复，内容比较长", AiSessionMessageStatusEnum.SUCCESS));
        history.add(buildMessage(3L, AiSessionMessageRoleEnum.USER, "二问", AiSessionMessageStatusEnum.SUCCESS));
        history.add(buildMessage(4L, AiSessionMessageRoleEnum.ASSISTANT, "二答", AiSessionMessageStatusEnum.SUCCESS));
        history.add(buildMessage(5L, AiSessionMessageRoleEnum.USER, "你好", AiSessionMessageStatusEnum.SUCCESS));
        history.add(buildMessage(6L, AiSessionMessageRoleEnum.ASSISTANT, "", AiSessionMessageStatusEnum.GENERATING));
        return history;
    }

    /**
     * 模拟摘要落库成功：返回带编号的摘要消息，之后成为最新摘要，覆盖边界之后只剩较新的消息
     *
     * @param covered 新的覆盖边界
     * @param minId   压缩前的覆盖边界
     */
    private AiSessionMessageDO mockSummarySaved(long covered, long minId) {
        AtomicReference<AiSessionMessageDO> saved = new AtomicReference<>();
        when(sessionMessageService.getLatestCompactSummaryMessage(SESSION_ID)).thenAnswer(invocation -> saved.get());
        when(sessionMessageService.createCompactSummaryMessage(eq(MESSAGE_ID), any(), any())).thenAnswer(invocation -> {
            // 落库事务内取得行锁之后会再校验一次执行权：校验抛出异常时不落摘要
            invocation.<Runnable>getArgument(2).run();
            saved.set(invocation.<AiSessionMessageDO>getArgument(1).setId(900L));
            return saved.get();
        });
        List<AiSessionMessageDO> remaining = new ArrayList<>(buildTwoTurns());
        remaining.removeIf(message -> message.getId() <= covered);
        when(sessionMessageService.getNormalSessionMessageList(eq(SESSION_ID), eq(covered), eq(MESSAGE_ID)))
                .thenReturn(remaining);
        return new AiSessionMessageDO().setId(900L);
    }

    /**
     * 构建 OpenAI Java SDK 的服务端异常，带指定的结构化错误码
     */
    private static RuntimeException buildOverflowException(String code) {
        return new com.openai.errors.OpenAIServiceException("请求被拒绝", null) {
            @Override
            public int statusCode() {
                return 400;
            }

            @Override
            public com.openai.core.http.Headers headers() {
                return com.openai.core.http.Headers.builder().build();
            }

            @Override
            public com.openai.core.JsonValue body() {
                return com.openai.core.JsonValue.from(ImmutableMap.of());
            }

            @Override
            public java.util.Optional<String> code() {
                return java.util.Optional.ofNullable(code);
            }

            @Override
            public java.util.Optional<String> param() {
                return java.util.Optional.empty();
            }

            @Override
            public java.util.Optional<String> type() {
                return java.util.Optional.empty();
            }
        };
    }

    /**
     * 获得指定类型事件的 data 列表
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private List<String> captureResultDataList(String type) {
        ArgumentCaptor<StreamAddArgs> captor = ArgumentCaptor.forClass(StreamAddArgs.class);
        verify(resultStream, atLeastOnce()).add(captor.capture());
        List<String> data = new ArrayList<>();
        for (StreamAddArgs args : captor.getAllValues()) {
            Map<String, String> entries = readEntries(args);
            if (type.equals(entries.get("type"))) {
                data.add(String.valueOf(entries.get("data")));
            }
        }
        return data;
    }

    private String captureResultData(String type) {
        return String.join("", captureResultDataList(type));
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private List<String> captureResultData() {
        ArgumentCaptor<StreamAddArgs> captor = ArgumentCaptor.forClass(StreamAddArgs.class);
        verify(resultStream, atLeastOnce()).add(captor.capture());
        List<String> data = new ArrayList<>();
        for (StreamAddArgs args : captor.getAllValues()) {
            data.add(String.valueOf(readEntries(args).get("data")));
        }
        return data;
    }

    @SuppressWarnings("unchecked")
    private Map<Long, AiSessionStreamRuntime.RunContext> getRunContexts() {
        return (Map<Long, AiSessionStreamRuntime.RunContext>) ReflectionTestUtils.getField(runtime, "runContexts");
    }

    @SuppressWarnings("unchecked")
    private static Map<String, String> readEntries(StreamAddArgs<String, String> args) {
        try {
            java.lang.reflect.Field field = args.getClass().getDeclaredField("entries");
            field.setAccessible(true);
            return (Map<String, String>) field.get(args);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /**
     * 新建 Agent：运行时直接读取的能力开关取建表默认值，与从数据库读出的 Agent 一致
     */
    private static AiAgentDO newAgent() {
        return new AiAgentDO().setSkillEnabled(false).setMcpEnabled(false).setToolEnabled(false)
                .setWorkflowEnabled(false).setKnowledgeEnabled(false).setWebSearchEnabled(false)
                .setMemoryEnabled(false).setSubAgentEnabled(false).setSensitiveFilterEnabled(false)
                .setCompactionEnabled(true);
    }

}
