package cn.iocoder.yudao.module.ai1.service.session.runtime;

import cn.hutool.http.HttpUtil;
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
import cn.iocoder.yudao.module.ai1.enums.session.AiSessionMessageRoleEnum;
import cn.iocoder.yudao.module.ai1.enums.session.AiSessionMessageStatusEnum;
import cn.iocoder.yudao.module.ai1.framework.ai.config.YudaoAiProperties;
import cn.iocoder.yudao.module.ai1.service.agent.AiAgentService;
import cn.iocoder.yudao.module.ai1.service.memory.AiMemoryTool;
import cn.iocoder.yudao.module.ai1.service.model.AiModelService;
import cn.iocoder.yudao.module.ai1.service.requestlog.AiRequestLogService;
import cn.iocoder.yudao.module.ai1.service.requestlog.dto.AiRequestLogCreateReqDTO;
import cn.iocoder.yudao.module.ai1.service.session.AiSessionMessageService;
import cn.iocoder.yudao.module.ai1.service.session.AiSessionService;
import cn.iocoder.yudao.module.ai1.tool.AiToolProvider;
import cn.iocoder.yudao.module.ai1.util.AiDocumentUtils;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.Spy;
import org.redisson.api.RBucket;
import org.redisson.api.RLock;
import org.redisson.api.RStream;
import org.redisson.api.RTopic;
import org.redisson.api.RedissonClient;
import org.redisson.api.stream.StreamAddArgs;
import org.redisson.api.stream.StreamCreateGroupArgs;
import org.redisson.api.stream.StreamMessageId;
import org.redisson.api.stream.StreamRangeArgs;
import org.redisson.api.stream.StreamReadArgs;
import org.redisson.api.stream.StreamReadGroupArgs;
import org.redisson.client.RedisException;
import org.redisson.client.codec.Codec;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import reactor.core.publisher.Flux;

import java.io.ByteArrayInputStream;
import java.io.IOException;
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
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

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

    @BeforeEach
    public void before() {
        // 直接调用 handleTask 的用例按运行中处理，与 start 之后一致
        ReflectionTestUtils.setField(runtime, "running", true);
        ReflectionTestUtils.setField(runtime, "toolProviders", Collections.<AiToolProvider>emptyList());
        lenient().doReturn(taskStream).when(redissonClient).getStream(eq("ai1:session:tasks"), any(Codec.class));
        lenient().doReturn(resultStream).when(redissonClient).getStream(eq("ai1:session:result:" + MESSAGE_ID), any(Codec.class));
        lenient().when(redissonClient.getLock("ai1:session:task-lock:" + MESSAGE_ID)).thenReturn(taskLock);
        lenient().when(taskLock.tryLock()).thenReturn(true);
        lenient().when(taskLock.isHeldByThread(anyLong())).thenReturn(true);
        lenient().doReturn(stopBucket).when(redissonClient).getBucket(eq("ai1:session:stop:" + MESSAGE_ID), any(Codec.class));
        lenient().when(redissonClient.getTopic(eq("ai1:session:stop"), any(Codec.class))).thenReturn(stopTopic);
        // ChatClient 会读取模型默认选项
        lenient().when(chatModel.getOptions()).thenReturn(ToolCallingChatOptions.builder().build());
        lenient().when(sessionMessageService.getSessionMessage(MESSAGE_ID)).thenReturn(new AiSessionMessageDO()
                .setId(MESSAGE_ID).setRole(AiSessionMessageRoleEnum.ASSISTANT.getRole())
                .setStatus(AiSessionMessageStatusEnum.GENERATING.getStatus()));
    }

    // ========== SSE 转发 ==========

    @Test
    public void testStreamResult_disconnectedMustNotComplete() throws Exception {
        SseEmitter emitter = mock(SseEmitter.class);
        // mock 连接断开
        doThrow(new IOException("client disconnected")).when(emitter).send(any(SseEmitter.SseEventBuilder.class));

        Boolean shouldComplete = ReflectionTestUtils.invokeMethod(runtime, "streamResult", emitter, MESSAGE_ID, null, TENANT_ID);

        assertEquals(Boolean.FALSE, shouldComplete);
        verifyNoInteractions(resultStream);
        verify(emitter, never()).complete();
    }

    @Test
    public void testStreamResult_terminalMustComplete() {
        SseEmitter emitter = mock(SseEmitter.class);
        when(resultStream.read(any(StreamReadArgs.class)))
                .thenReturn(ImmutableMap.of(RECORD_ID, ImmutableMap.of("type", "done", "data", "")));

        Boolean shouldComplete = ReflectionTestUtils.invokeMethod(runtime, "streamResult", emitter, MESSAGE_ID, null, TENANT_ID);

        assertEquals(Boolean.TRUE, shouldComplete);
    }

    @Test
    public void testStreamResult_resumeFromLastEventId() {
        SseEmitter emitter = mock(SseEmitter.class);
        ArgumentCaptor<StreamReadArgs> captor = ArgumentCaptor.forClass(StreamReadArgs.class);
        when(resultStream.read(captor.capture()))
                .thenReturn(ImmutableMap.of(new StreamMessageId(5, 1), ImmutableMap.of("type", "done", "data", "")));

        // 携带 lastEventId：从断点之后读取，不重新生成
        Boolean shouldComplete = ReflectionTestUtils.invokeMethod(runtime, "streamResult", emitter, MESSAGE_ID, "5-0", TENANT_ID);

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
        verify(sessionMessageService, never()).updateSessionMessage(any());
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
        mockGenerate(new AiAgentDO().setId(AGENT_ID).setName("客服").setProviderId(1L).setModelId(2L), "您好");
        when(agentService.validateAgentUsable(AGENT_ID, USER_ID)).thenAnswer(invocation -> {
            tenantIdInGenerate.set(TenantContextHolder.getTenantId());
            return new AiAgentDO().setId(AGENT_ID).setName("客服").setProviderId(1L).setModelId(2L);
        });
        Map<String, String> fields = buildTaskFields();
        fields.remove("tenantId");

        runtime.handleTask(RECORD_ID, fields);

        assertNull(tenantIdInGenerate.get());
        verify(sessionMessageService).updateSessionMessage(argThat(message ->
                AiSessionMessageStatusEnum.SUCCESS.getStatus().equals(message.getStatus())));
        verify(taskStream).ack("ai1-session-workers", RECORD_ID);
    }

    @Test
    public void testHandleTask_generateInTaskTenant() {
        AtomicReference<Long> tenantIdInGenerate = new AtomicReference<>();
        mockGenerate(new AiAgentDO().setId(AGENT_ID).setName("客服").setProviderId(1L).setModelId(2L), "您", "好");
        when(agentService.validateAgentUsable(AGENT_ID, USER_ID)).thenAnswer(invocation -> {
            tenantIdInGenerate.set(TenantContextHolder.getTenantId());
            return new AiAgentDO().setId(AGENT_ID).setName("客服").setProviderId(1L).setModelId(2L);
        });

        runtime.handleTask(RECORD_ID, buildTaskFields());

        // 任务租户内生成，结束后清理
        assertEquals(TENANT_ID, tenantIdInGenerate.get());
        assertNull(TenantContextHolder.getTenantId());
        // 回填：正文分块、实际模型、状态；刷新会话活跃时间
        ArgumentCaptor<AiSessionMessageDO> captor = ArgumentCaptor.forClass(AiSessionMessageDO.class);
        verify(sessionMessageService).updateSessionMessage(captor.capture());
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
        mockGenerate(new AiAgentDO().setId(AGENT_ID).setName("客服").setProviderId(1L).setModelId(2L),
                "你好", " ", "\n", "世界", "");

        runtime.handleTask(RECORD_ID, buildTaskFields());

        verify(sessionMessageService).updateSessionMessage(argThat(message ->
                message.getParts().size() == 1 && "你好 \n世界".equals(message.getParts().get(0).getText())));
    }

    @Test
    public void testHandleTask_requestLogCarriesAgentAndSession() {
        mockGenerate(new AiAgentDO().setId(AGENT_ID).setName("客服").setProviderId(1L).setModelId(2L), "您好");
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
    public void testHandleTask_sessionModelOverridesAgentModel() {
        // 会话改选了模型：按所选模型运行，不按 Agent 默认模型
        AiAgentDO agent = new AiAgentDO().setId(AGENT_ID).setName("客服").setProviderId(1L).setModelId(2L);
        mockGenerate(agent, "您好");
        when(sessionService.getSession(SESSION_ID)).thenReturn(new AiSessionDO().setId(SESSION_ID).setUserId(USER_ID).setModelId(3L));
        when(modelService.validateChatModel(isNull(), eq(3L))).thenReturn(buildModel(3L, "deepseek-chat"));
        when(modelService.getChatModel(eq(3L), eq(SESSION_ID))).thenReturn(chatModel);

        runtime.handleTask(RECORD_ID, buildTaskFields());

        verify(modelService, never()).validateChatModel(eq(1L), eq(2L));
        verify(sessionMessageService).updateSessionMessage(argThat(message -> Long.valueOf(3L).equals(message.getModelId())
                && "deepseek-chat".equals(message.getModel())));
    }

    @Test
    public void testHandleTask_revalidateAgentUsable() {
        // P3：生成可能发生在其他节点，Agent 对会话用户不再可用时失败，不调用模型
        when(sessionService.getSession(SESSION_ID)).thenReturn(new AiSessionDO().setId(SESSION_ID).setUserId(USER_ID));
        when(agentService.validateAgentUsable(AGENT_ID, USER_ID)).thenThrow(new IllegalStateException("Agent 不可用"));

        runtime.handleTask(RECORD_ID, buildTaskFields());

        verifyNoInteractions(chatModel);
        verify(sessionMessageService).updateSessionMessage(argThat(message ->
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

        verify(sessionMessageService).updateSessionMessage(argThat(message ->
                AiSessionMessageStatusEnum.FAILED.getStatus().equals(message.getStatus())));
        assertEquals(ImmutableList.of("ping", "error", "done"), captureResultTypes());
        verify(taskStream).ack("ai1-session-workers", RECORD_ID);
    }

    @Test
    public void testHandleTask_historyDropsOldestWholeRoundByTokenBudget() {
        // F7：历史按 Token 预算丢弃最早的整轮，不会从助手回复开始
        mockGenerate(new AiAgentDO().setId(AGENT_ID).setName("客服").setProviderId(1L).setModelId(2L), "您好");
        aiProperties.getSession().getHistory().setMaxTokens(5); // 预算很小，只够保留最近一轮
        List<AiSessionMessageDO> history = new ArrayList<>();
        history.add(buildMessage(1L, AiSessionMessageRoleEnum.USER, "第一轮的提问，内容比较长比较长", AiSessionMessageStatusEnum.SUCCESS));
        history.add(buildMessage(2L, AiSessionMessageRoleEnum.ASSISTANT, "第一轮的回复，内容比较长比较长", AiSessionMessageStatusEnum.SUCCESS));
        history.add(buildMessage(3L, AiSessionMessageRoleEnum.USER, "二问", AiSessionMessageStatusEnum.SUCCESS));
        history.add(buildMessage(4L, AiSessionMessageRoleEnum.ASSISTANT, "二答", AiSessionMessageStatusEnum.SUCCESS));
        // 当前提问已落库，应被移除；生成中的占位应被忽略
        history.add(buildMessage(5L, AiSessionMessageRoleEnum.USER, "你好", AiSessionMessageStatusEnum.SUCCESS));
        history.add(buildMessage(6L, AiSessionMessageRoleEnum.ASSISTANT, "", AiSessionMessageStatusEnum.GENERATING));
        when(sessionMessageService.getSessionMessageListBySessionIdAndIdLessThan(eq(SESSION_ID), eq(MESSAGE_ID), anyInt()))
                .thenReturn(history);

        runtime.handleTask(RECORD_ID, buildTaskFields());

        ArgumentCaptor<Prompt> captor = ArgumentCaptor.forClass(Prompt.class);
        verify(chatModel).stream(captor.capture());
        List<Message> messages = captor.getValue().getInstructions();
        assertInstanceOf(SystemMessage.class, messages.get(0));
        // 剩余：二问、二答、当前提问
        assertEquals(4, messages.size());
        assertEquals("二问", messages.get(1).getText());
        assertInstanceOf(AssistantMessage.class, messages.get(2));
        assertEquals("你好", messages.get(3).getText());
    }

    @Test
    public void testHandleTask_injectMemory() {
        AiAgentDO agent = new AiAgentDO().setId(AGENT_ID).setName("客服").setProviderId(1L).setModelId(2L).setMemoryEnabled(true);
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
        AiAgentDO agent = new AiAgentDO().setId(AGENT_ID).setName("客服").setProviderId(1L).setModelId(2L).setMemoryEnabled(true);
        mockGenerate(agent, "您好");
        when(memoryTool.loadMemory(AGENT_ID, USER_ID)).thenThrow(new IllegalStateException("数据库不可用"));

        runtime.handleTask(RECORD_ID, buildTaskFields());

        ArgumentCaptor<Prompt> captor = ArgumentCaptor.forClass(Prompt.class);
        verify(chatModel).stream(captor.capture());
        assertEquals("你是 客服 的智能助手。", captor.getValue().getInstructions().get(0).getText());
        verify(sessionMessageService).updateSessionMessage(argThat(message ->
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

        // 已完成且已有 done：只确认，不再生成、不改写
        verifyNoInteractions(chatModel);
        verify(resultStream, never()).add(any());
        verify(sessionMessageService, never()).updateSessionMessage(any());
        verify(taskStream).ack("ai1-session-workers", RECORD_ID);
        verify(taskLock).unlock();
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
        verify(sessionMessageService).updateSessionMessage(argThat(message ->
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
        verify(sessionMessageService).updateSessionMessage(argThat(message ->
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
        verify(sessionMessageService, never()).updateSessionMessage(any());
        verify(taskStream, never()).ack(anyString(), any(StreamMessageId.class));
        verify(resultStream, never()).add(any());
        verify(taskLock).unlock();
    }

    @Test
    public void testHandleTask_lockLostDuringGenerate() {
        mockGenerate(new AiAgentDO().setId(AGENT_ID).setName("客服").setProviderId(1L).setModelId(2L), "旧 worker 输出");
        // 生成期间执行锁失效
        when(chatModel.stream(any(Prompt.class))).thenAnswer(invocation -> {
            when(taskLock.isHeldByThread(anyLong())).thenReturn(false);
            return Flux.just(buildChunk("旧 worker 输出"));
        });

        runtime.handleTask(RECORD_ID, buildTaskFields());

        // 旧 worker 不得再写结果、终态或确认
        assertEquals(ImmutableList.of("ping"), captureResultTypes());
        verify(sessionMessageService, never()).updateSessionMessage(any());
        verify(taskStream, never()).ack(anyString(), any(StreamMessageId.class));
        verify(taskLock, never()).unlock();
    }

    @Test
    public void testHandleTask_saveFailedKeepsPending() {
        when(resultStream.range(StreamRangeArgs.startId(StreamMessageId.MIN).endId(StreamMessageId.MAX))).thenReturn(ImmutableMap.of());
        doThrow(new IllegalStateException("数据库不可用")).when(sessionMessageService).updateSessionMessage(any());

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
            return null;
        }).when(sessionMessageService).updateSessionMessage(any());
        mockGenerate(new AiAgentDO().setId(AGENT_ID).setName("客服").setProviderId(1L).setModelId(2L), "回复");
        when(taskStream.ack("ai1-session-workers", RECORD_ID)).thenThrow(new IllegalStateException("ACK 失败"))
                .thenReturn(1L);
        when(resultStream.rangeReversed(StreamRangeArgs.startId(StreamMessageId.MAX).endId(StreamMessageId.MIN).count(1)))
                .thenReturn(ImmutableMap.of(RECORD_ID, ImmutableMap.of("type", "done", "data", "")));

        runtime.handleTask(RECORD_ID, buildTaskFields());
        runtime.handleTask(RECORD_ID, buildTaskFields(), true);

        verify(chatModel, times(1)).stream(any(Prompt.class));
        verify(sessionMessageService).updateSessionMessage(any());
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
        verify(sessionMessageService, never()).updateSessionMessage(any());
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

        verify(sessionMessageService, never()).updateSessionMessage(any());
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
        verify(sessionMessageService, never()).updateSessionMessage(any());
        assertEquals(ImmutableList.of("error", "done"), captureResultTypes());
        verify(taskStream).ack("ai1-session-workers", RECORD_ID);
    }

    // ========== 停止 ==========

    @Test
    public void testHandleTask_stoppedWhileQueued() {
        // 排队期间已写入停止意图
        when(stopBucket.isExists()).thenReturn(true);

        runtime.handleTask(RECORD_ID, buildTaskFields());

        // 不调用模型，人工停止为「已停止」，只写 done，并清除中断标志
        verifyNoInteractions(agentService, chatModel);
        verify(sessionMessageService).updateSessionMessage(argThat(message ->
                AiSessionMessageStatusEnum.STOPPED.getStatus().equals(message.getStatus())));
        assertEquals(ImmutableList.of("done"), captureResultTypes());
        verify(taskStream).ack("ai1-session-workers", RECORD_ID);
        assertFalse(Thread.currentThread().isInterrupted());
    }

    @Test
    public void testHandleTask_stoppedDuringGenerate() {
        // 输出第一段后停止：保留已生成内容，状态为已停止，只提交一个终态；停止后的增量不再下发
        mockGenerate(new AiAgentDO().setId(AGENT_ID).setName("客服").setProviderId(1L).setModelId(2L), "第一段", "第二段", "第三段");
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

        verify(sessionMessageService).updateSessionMessage(argThat(message ->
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
        mockGenerate(new AiAgentDO().setId(AGENT_ID).setName("客服").setProviderId(1L).setModelId(2L), "部分");
        when(chatModel.stream(any(Prompt.class))).thenAnswer(invocation -> {
            runtime.stop();
            return Flux.just(buildChunk("部分"));
        });

        runtime.handleTask(RECORD_ID, buildTaskFields());

        verify(sessionMessageService).updateSessionMessage(argThat(message ->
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
        verify(stopBucket, never()).isExists();
        verify(sessionMessageService).updateSessionMessage(argThat(message ->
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

        runtime.cancel(SESSION_ID);

        verify(stopBucket).set("1", Duration.ofSeconds(3600));
        verify(stopTopic).publish(String.valueOf(MESSAGE_ID));
        verify(sessionMessageService).updateSessionMessage(argThat(message ->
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

        runtime.cancel(SESSION_ID);

        verify(stopBucket).set("1", Duration.ofSeconds(3600));
        verify(stopTopic).publish(String.valueOf(MESSAGE_ID));
        verify(sessionMessageService, never()).updateSessionMessage(any());
        verify(resultStream, never()).add(any());
    }

    @Test
    public void testCancel_noGenerating() {
        when(sessionMessageService.getGeneratingAssistantMessageIdList(SESSION_ID)).thenReturn(ImmutableList.of());

        runtime.cancel(SESSION_ID);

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
        when(stopBucket.isExists()).thenReturn(true);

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
        verify(sessionMessageService, never()).updateSessionMessage(any());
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
        verify(sessionMessageService).updateSessionMessage(argThat(updateObj ->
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
        verify(sessionMessageService, never()).updateSessionMessage(any());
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
        verify(sessionMessageService, never()).updateSessionMessage(any());
        verify(sessionService, never()).touchSession(any());
        verify(resultStream, never()).add(any());
        verify(taskLock, never()).unlock();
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
        lenient().when(sessionMessageService.getSessionMessageListBySessionIdAndIdLessThan(eq(SESSION_ID), eq(MESSAGE_ID), anyInt()))
                .thenReturn(new ArrayList<>());
        when(requestLogService.buildCreateReqDTO(anyString(), any(), any(), any(), any()))
                .thenAnswer(invocation -> new AiRequestLogCreateReqDTO());
        List<ChatResponse> responses = new ArrayList<>();
        for (String chunk : chunks) {
            responses.add(buildChunk(chunk));
        }
        lenient().when(chatModel.stream(any(Prompt.class))).thenReturn(Flux.fromIterable(responses));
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
        mockGenerate(new AiAgentDO().setId(AGENT_ID).setName("客服").setProviderId(1L).setModelId(2L), "好的");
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

}
