package cn.iocoder.yudao.module.ai1.service.session.runtime;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.ai1.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.model.AiModelDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.session.AiSessionDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.session.AiSessionMessageDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.workflow.AiWorkflowDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.workflow.AiWorkflowVersionDO;
import cn.iocoder.yudao.module.ai1.enums.model.AiModelTypeEnum;
import cn.iocoder.yudao.module.ai1.enums.model.AiPlatformEnum;
import cn.iocoder.yudao.module.ai1.enums.session.AiSessionMessageRoleEnum;
import cn.iocoder.yudao.module.ai1.enums.session.AiSessionMessageStatusEnum;
import cn.iocoder.yudao.module.ai1.enums.session.AiSessionMessageToolConfirmStatusEnum;
import cn.iocoder.yudao.module.ai1.enums.session.AiSessionMessageToolStatusEnum;
import cn.iocoder.yudao.module.ai1.enums.workflow.AiWorkflowRunStatusEnum;
import cn.iocoder.yudao.module.ai1.framework.ai.config.YudaoAiProperties;
import cn.iocoder.yudao.module.ai1.framework.ai.core.tool.AiToolCallback;
import cn.iocoder.yudao.module.ai1.framework.ai.core.tool.AiToolDefinition;
import cn.iocoder.yudao.module.ai1.enums.requestlog.AiRequestLogBizTypeEnum;
import cn.iocoder.yudao.module.ai1.hook.AiAgentHook;
import cn.iocoder.yudao.module.ai1.hook.AiAgentHookChain;
import cn.iocoder.yudao.module.ai1.hook.AiHookContext;
import cn.iocoder.yudao.module.ai1.service.agent.AiAgentService;
import cn.iocoder.yudao.module.ai1.service.hook.AiHookService;
import cn.iocoder.yudao.module.ai1.service.memory.AiMemoryTool;
import cn.iocoder.yudao.module.ai1.service.model.AiModelService;
import cn.iocoder.yudao.module.ai1.service.requestlog.AiRequestLogService;
import cn.iocoder.yudao.module.ai1.service.requestlog.AiRequestLogServiceImpl;
import cn.iocoder.yudao.module.ai1.service.requestlog.dto.AiRequestLogCreateReqDTO;
import cn.iocoder.yudao.module.ai1.service.safety.AiSensitiveWordConfigService;
import cn.iocoder.yudao.module.ai1.service.sandbox.AiSandboxInstanceService;
import cn.iocoder.yudao.module.ai1.service.session.AiSessionMessageService;
import cn.iocoder.yudao.module.ai1.service.session.AiSessionService;
import cn.iocoder.yudao.module.ai1.service.session.bo.AiSessionSubAgentChainBO;
import cn.iocoder.yudao.module.ai1.service.workflow.AiWorkflowRunService;
import cn.iocoder.yudao.module.ai1.service.workflow.AiWorkflowService;
import cn.iocoder.yudao.module.ai1.tool.AiToolContext;
import cn.iocoder.yudao.module.ai1.tool.AiToolProvider;
import cn.iocoder.yudao.module.ai1.tool.workflow.AiWorkflowToolProvider;
import cn.iocoder.yudao.module.ai1.util.AiSessionUtils;
import cn.iocoder.yudao.module.ai1.util.AiSubAgentUtils;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import dev.langchain4j.agent.tool.ToolExecutionRequest;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.ToolExecutionResultMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.StreamingChatModel;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.response.ChatResponse;
import dev.langchain4j.model.chat.response.StreamingChatResponseHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.redisson.api.RBucket;
import org.redisson.api.RLock;
import org.redisson.api.RScript;
import org.redisson.api.RStream;
import org.redisson.api.RTopic;
import org.redisson.api.RedissonClient;
import org.redisson.api.stream.StreamAddArgs;
import org.redisson.api.stream.StreamGroup;
import org.redisson.api.stream.StreamMessageId;
import org.redisson.api.stream.StreamRangeArgs;
import org.redisson.client.codec.Codec;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * {@link AiSessionStreamRuntime} 的单元测试：覆盖一次生成的编排，以及工具确认的续接执行（允许后只执行一次、重复投递不再执行、拒绝不执行），
 * 以及停止回复时等待中的工作流运行随之停止
 *
 * 模型是 LangChain4j 的 {@link StreamingChatModel}，用 Mock 按流式回调回放固定的正文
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
    private StreamingChatModel chatModel;
    @Mock
    private AiSessionEventManager sessionEventManager;
    @Mock
    private AiSandboxInstanceService sandboxInstanceService;
    @Mock
    private AiSensitiveWordConfigService sensitiveWordConfigService;
    @Mock
    private AiHookService hookService;

    @BeforeEach
    public void before() {
        // 直接调用 handleTask 的用例按运行中处理，与 start 之后一致
        ReflectionTestUtils.setField(runtime, "running", true);
        // 默认：Agent 没有选用 Hook，没有工具
        lenient().when(hookService.buildAgentHookChain(any(), any(), any(), any())).thenReturn(AiAgentHookChain.EMPTY);
        ReflectionTestUtils.setField(runtime, "toolProviders", Collections.<AiToolProvider>emptyList());
        lenient().doReturn(taskStream).when(redissonClient).getStream(eq("ai1:session:tasks"), any(Codec.class));
        lenient().doReturn(resultStream).when(redissonClient).getStream(eq("ai1:session:result:" + MESSAGE_ID), any(Codec.class));
        lenient().when(redissonClient.getLock("ai1:session:task-lock:" + MESSAGE_ID)).thenReturn(taskLock);
        lenient().when(taskLock.tryLock()).thenReturn(true);
        lenient().when(taskLock.isHeldByThread(anyLong())).thenReturn(true);
        lenient().doReturn(stopBucket).when(redissonClient).getBucket(eq("ai1:session:stop:" + MESSAGE_ID), any(Codec.class));
        lenient().when(redissonClient.getTopic(eq("ai1:session:stop"), any(Codec.class))).thenReturn(stopTopic);
        lenient().when(redissonClient.getScript(any(Codec.class))).thenReturn(stopScript);
        lenient().when(stopBucket.compareAndSet(startsWith("compacting:"), isNull())).thenReturn(true);
        lenient().when(sessionMessageService.getSessionMessage(MESSAGE_ID)).thenReturn(new AiSessionMessageDO()
                .setId(MESSAGE_ID).setRole(AiSessionMessageRoleEnum.ASSISTANT.getRole())
                .setStatus(AiSessionMessageStatusEnum.GENERATING.getStatus()));
        // 回填默认成功：消息仍在生成中
        lenient().when(sessionMessageService.updateGeneratingAssistantMessage(any())).thenReturn(true);
        // 默认是顶层会话，没有待注入的子 Agent 通知
        lenient().when(sessionService.getSubAgentChain(any())).thenReturn(new AiSessionSubAgentChainBO().setDepth(0).setRootSessionId(SESSION_ID));
        lenient().when(sessionService.consumeSubAgentNoticeList(any(), any())).thenReturn(Collections.emptyList());
        // 上下文压缩使用真实组件，依赖与运行时共用同一组 mock
        AiSessionCompactor sessionCompactor = new AiSessionCompactor();
        ReflectionTestUtils.setField(sessionCompactor, "aiProperties", aiProperties);
        ReflectionTestUtils.setField(sessionCompactor, "sessionMessageService", sessionMessageService);
        ReflectionTestUtils.setField(sessionCompactor, "modelService", modelService);
        ReflectionTestUtils.setField(sessionCompactor, "requestLogService", requestLogService);
        ReflectionTestUtils.setField(runtime, "sessionCompactor", sessionCompactor);
    }

    // ========== 一次生成 ==========

    @Test
    public void testHandleTask_success() {
        mockGenerate(newAgent().setId(AGENT_ID).setName("客服").setProviderId(1L).setModelId(2L), "你好，", "我是客服");

        // 调用
        runtime.handleTask(RECORD_ID, buildTaskFields());
        // 断言：请求末尾是当前提问，正文按增量拼接后成功落库
        ArgumentCaptor<ChatRequest> requestCaptor = ArgumentCaptor.forClass(ChatRequest.class);
        verify(chatModel).chat(requestCaptor.capture(), any(StreamingChatResponseHandler.class));
        List<ChatMessage> messages = requestCaptor.getValue().messages();
        assertEquals("你好", assertInstanceOf(UserMessage.class, messages.get(messages.size() - 1)).singleText());
        ArgumentCaptor<AiSessionMessageDO> captor = ArgumentCaptor.forClass(AiSessionMessageDO.class);
        verify(sessionMessageService).updateGeneratingAssistantMessage(captor.capture());
        assertEquals(AiSessionMessageStatusEnum.SUCCESS.getStatus(), captor.getValue().getStatus());
        assertEquals("你好，我是客服", captor.getValue().getParts().get(0).getText());
    }

    // ========== 失败提示 ==========

    @Test
    public void testHandleTask_continuationImageUrlNotSupported() {
        // 续接：本轮原提问（修复前写入的历史提问）带图片附件，模型是 Ollama
        mockGenerate(newAgent().setId(AGENT_ID).setName("客服").setProviderId(1L).setModelId(2L));
        when(modelService.validateChatModel(1L, 2L)).thenReturn(buildModel(2L, "qwen2.5vl")
                .setPlatform(AiPlatformEnum.OLLAMA.getPlatform()));
        when(sessionMessageService.getLastUserSessionMessage(SESSION_ID, MESSAGE_ID)).thenReturn(new AiSessionMessageDO()
                .setId(MESSAGE_ID - 2).setSessionId(SESSION_ID).setRole(AiSessionMessageRoleEnum.USER.getRole())
                .setParts(AiSessionUtils.buildTextParts("看看这张图"))
                .setAttachmentUrls(ImmutableList.of("http://127.0.0.1:48431/img/legacy.png?token=secret")));

        // 调用
        runtime.handleTask(RECORD_ID, buildContinuationTaskFields());
        // 断言：不调用模型，按失败收尾；error 是平台不支持图片链接的明确原因，不带附件地址
        verify(chatModel, never()).chat(any(ChatRequest.class), any(StreamingChatResponseHandler.class));
        verify(sessionMessageService).updateGeneratingAssistantMessage(argThat(message ->
                AiSessionMessageStatusEnum.FAILED.getStatus().equals(message.getStatus())));
        String error = captureResultData("error");
        assertEquals(JsonUtils.toJsonString("平台(Ollama)暂不支持图片链接输入，请去掉图片附件后重试"), error);
        assertFalse(error.contains("48431"));
    }

    @Test
    public void testHandleTask_failedNoticeNotExposeException() {
        // 模型调用失败，异常信息里带地址：仍是通用提示，不透出原始异常
        mockGenerate(newAgent().setId(AGENT_ID).setName("客服").setProviderId(1L).setModelId(2L));
        doAnswer(invocation -> {
            StreamingChatResponseHandler handler = invocation.getArgument(1);
            handler.onError(new IllegalStateException("400 Bad Request from POST http://127.0.0.1:48430/v1/chat/completions"));
            return null;
        }).when(chatModel).chat(any(ChatRequest.class), any(StreamingChatResponseHandler.class));

        // 调用
        runtime.handleTask(RECORD_ID, buildTaskFields());
        // 断言：调用过模型，error 仍是通用提示
        verify(chatModel).chat(any(ChatRequest.class), any(StreamingChatResponseHandler.class));
        assertEquals(JsonUtils.toJsonString(AiSessionStreamRuntime.FAILED_NOTICE), captureResultData("error"));
    }

    // ========== 工具确认的续接 ==========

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

        // 调用
        runtime.handleTask(RECORD_ID, buildContinuationTaskFields());
        // 断言：先按本条续接与原 tool call 认领（认领时校验执行权），再按原始入参执行一次，最后写回这次认领的结果
        verify(sessionMessageService).claimApprovedToolCall(eq(asked.getId()), eq(MESSAGE_ID), eq(SESSION_ID),
                eq("call_confirm"), any());
        assertEquals(ImmutableList.of(arguments), toolInputs);
        verify(sessionMessageService).updateApprovedToolCallResult(eq(asked.getId()), eq("call_confirm"),
                eq(ask.getExecuteTime()), eq("已发送给法务部"), any());
        assertEquals(2, checked.get());
        assertEquals("已发送给法务部", ask.getResult());
        // 断言：请求末尾是同一编号的 tool call 与工具结果，不追加任何用户消息；唯一的用户消息是本轮原提问
        List<ChatMessage> messages = captureRequestMessages();
        AiMessage toolCallMessage = assertInstanceOf(AiMessage.class, messages.get(messages.size() - 2));
        assertEquals("call_confirm", toolCallMessage.toolExecutionRequests().get(0).id());
        assertEquals(arguments, toolCallMessage.toolExecutionRequests().get(0).arguments());
        ToolExecutionResultMessage toolResultMessage = assertInstanceOf(ToolExecutionResultMessage.class,
                messages.get(messages.size() - 1));
        assertEquals("call_confirm", toolResultMessage.id());
        assertEquals("已发送给法务部", toolResultMessage.text());
        List<UserMessage> userMessages = filterUserMessages(messages);
        assertEquals(1, userMessages.size());
        assertEquals("通知法务部", userMessages.get(0).singleText());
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
    public void testHandleTask_toolConfirmContinuationConfirmTime() {
        // 续接：执行已允许的工具时带上请求确认的时间（确认分块的开始时间），供 MCP 判断执行目标是否有变化；执行结束后清除
        mockGenerate(newAgent().setId(AGENT_ID).setName("客服").setProviderId(1L).setModelId(2L), "已通知法务部");
        long confirmTime = System.currentTimeMillis() - 60000;
        List<Long> confirmTimes = new ArrayList<>();
        AtomicReference<AiToolContext> toolContext = new AtomicReference<>();
        AiToolCallback tool = new AiToolCallback() {

            @Override
            public AiToolDefinition getToolDefinition() {
                return AiToolDefinition.builder().name("send_notice").description("发送通知").build();
            }

            @Override
            public String call(String toolInput) {
                confirmTimes.add(toolContext.get().getApprovedConfirmTime().get());
                return "已发送给法务部";
            }

        };
        AiToolProvider provider = mock(AiToolProvider.class);
        when(provider.getToolCallbacks(any())).thenAnswer(invocation -> {
            toolContext.set(invocation.getArgument(0));
            toolContext.get().getConfirmToolNames().add("send_notice");
            return ImmutableList.of(tool);
        });
        ReflectionTestUtils.setField(runtime, "toolProviders", ImmutableList.of(provider));
        AiSessionMessageDO.Ask ask = new AiSessionMessageDO.Ask().setConfirm(true).setApproved(true)
                .setToolCallId("call_confirm").setToolName("send_notice").setArguments("{}")
                .setContinuationMessageId(MESSAGE_ID);
        AiSessionMessageDO asked = mockConfirmMessages(ask);
        asked.getParts().get(0).getToolCall().setStartTime(confirmTime);
        mockClaim(ask, new AtomicInteger());

        // 调用
        runtime.handleTask(RECORD_ID, buildContinuationTaskFields());
        // 断言：执行时读到的是请求确认的时间，执行结束后清除
        assertEquals(ImmutableList.of(confirmTime), confirmTimes);
        assertNull(toolContext.get().getApprovedConfirmTime().get());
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

        // 调用
        runtime.handleTask(RECORD_ID, buildContinuationTaskFields());
        // 断言：不执行、不写回结果；回放的工具结果说明结果未知，本条照常结束
        assertTrue(toolInputs.isEmpty());
        verify(sessionMessageService, never()).updateApprovedToolCallResult(any(), any(), any(), any(), any());
        List<ChatMessage> messages = captureRequestMessages();
        ToolExecutionResultMessage toolResultMessage = assertInstanceOf(ToolExecutionResultMessage.class,
                messages.get(messages.size() - 1));
        assertTrue(toolResultMessage.text().contains("结果未知"));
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

        // 调用
        runtime.handleTask(RECORD_ID, buildContinuationTaskFields());
        // 断言：没有执行工具、没有请求模型；失去执行权的旧执行方不回填终态、不确认任务
        assertTrue(toolInputs.isEmpty());
        verify(sessionMessageService, never()).updateApprovedToolCallResult(any(), any(), any(), any(), any());
        verify(chatModel, never()).chat(any(ChatRequest.class), any(StreamingChatResponseHandler.class));
        verify(sessionMessageService, never()).updateGeneratingAssistantMessage(any());
        verifyNoInteractions(taskStream);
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

        // 调用
        runtime.handleTask(RECORD_ID, buildContinuationTaskFields());
        // 断言：工具只执行一次；结果没有写回；没有请求模型，不回填终态
        assertEquals(ImmutableList.of("{}"), toolInputs);
        assertNull(ask.getResult());
        assertNotNull(ask.getExecuteTime());
        verify(chatModel, never()).chat(any(ChatRequest.class), any(StreamingChatResponseHandler.class));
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

        // 调用
        runtime.handleTask(RECORD_ID, buildContinuationTaskFields());
        // 断言：原工具没有执行；写回、回放的结果说明入参被改写、没有执行
        assertTrue(toolInputs.isEmpty());
        assertTrue(ask.getResult().contains("没有执行"));
        List<ChatMessage> messages = captureRequestMessages();
        assertEquals(ask.getResult(), assertInstanceOf(ToolExecutionResultMessage.class, messages.get(messages.size() - 1)).text());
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

        // 调用
        runtime.handleTask(RECORD_ID, buildContinuationTaskFields());
        // 断言：不认领、不执行、不改写原确认；回放的工具结果说明结果未知
        assertTrue(toolInputs.isEmpty());
        verify(sessionMessageService, never()).claimApprovedToolCall(any(), any(), any(), any(), any());
        verify(sessionMessageService, never()).updateApprovedToolCallResult(any(), any(), any(), any(), any());
        List<ChatMessage> messages = captureRequestMessages();
        ToolExecutionResultMessage toolResultMessage = assertInstanceOf(ToolExecutionResultMessage.class,
                messages.get(messages.size() - 1));
        assertTrue(toolResultMessage.text().contains("结果未知"));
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

        // 调用
        runtime.handleTask(RECORD_ID, buildContinuationTaskFields());
        // 断言：不认领、不执行；回放的工具结果是拒绝说明
        assertTrue(toolInputs.isEmpty());
        verify(sessionMessageService, never()).claimApprovedToolCall(any(), any(), any(), any(), any());
        List<ChatMessage> messages = captureRequestMessages();
        ToolExecutionResultMessage toolResultMessage = assertInstanceOf(ToolExecutionResultMessage.class,
                messages.get(messages.size() - 1));
        assertTrue(toolResultMessage.text().contains("拒绝"));
    }

    @Test
    public void testHandleTask_toolConfirmContinuationNotThisMessage() {
        // 续接：确认记录的续接占位不是本条（例如旧的续接），不执行，也不改写原确认
        mockGenerate(newAgent().setId(AGENT_ID).setName("客服").setProviderId(1L).setModelId(2L), "好的");
        List<String> toolInputs = new ArrayList<>();
        mockConfirmToolProvider(toolInputs);
        AiSessionMessageDO.Ask ask = new AiSessionMessageDO.Ask().setConfirm(true).setApproved(true)
                .setToolCallId("call_confirm").setToolName("send_notice").setArguments("{}")
                .setContinuationMessageId(MESSAGE_ID + 1);
        mockConfirmMessages(ask);

        // 调用
        runtime.handleTask(RECORD_ID, buildContinuationTaskFields());
        // 断言
        assertTrue(toolInputs.isEmpty());
        verify(sessionMessageService, never()).claimApprovedToolCall(any(), any(), any(), any(), any());
        assertNull(ask.getExecuteTime());
    }

    // ========== 没有用户消息的续轮、接管 ==========

    @Test
    public void testHandleTask_modelOnlyNotice() {
        // 续轮：后台子 Agent 已结束、根会话空闲：上下文按历史还原，只追加一次通知，不补任何用户提问
        mockGenerate(newAgent().setId(AGENT_ID).setName("客服").setProviderId(1L).setModelId(2L), "子任务已完成");
        AiSessionMessageDO question = new AiSessionMessageDO().setId(MESSAGE_ID - 2).setSessionId(SESSION_ID)
                .setRole(AiSessionMessageRoleEnum.USER.getRole()).setStatus(AiSessionMessageStatusEnum.SUCCESS.getStatus())
                .setParts(AiSessionUtils.buildTextParts("后台查一下天气"));
        AiSessionMessageDO answered = new AiSessionMessageDO().setId(MESSAGE_ID - 1).setSessionId(SESSION_ID)
                .setRole(AiSessionMessageRoleEnum.ASSISTANT.getRole()).setStatus(AiSessionMessageStatusEnum.SUCCESS.getStatus())
                .setParts(AiSessionUtils.buildTextParts("已安排子 Agent"));
        when(sessionMessageService.getNormalSessionMessageList(eq(SESSION_ID), anyLong(), eq(MESSAGE_ID)))
                .thenReturn(new ArrayList<>(ImmutableList.of(question, answered)));
        AiSessionMessageDO.Notice notice = new AiSessionMessageDO.Notice().setSessionId(SESSION_ID + 1)
                .setMessageId(MESSAGE_ID + 1).setAgentName("天气助手").setDescription("查天气")
                .setStatus(AiSessionMessageStatusEnum.SUCCESS.getStatus()).setText("晴");
        when(sessionService.consumeSubAgentNoticeList(SESSION_ID, MESSAGE_ID)).thenReturn(ImmutableList.of(notice));

        // 调用
        runtime.handleTask(RECORD_ID, buildModelOnlyTaskFields());
        // 断言：通知只读取一次；请求是「原提问 + 原回复 + 通知」，最后一条是通知，没有空提问或补的「继续」
        verify(sessionService, times(1)).consumeSubAgentNoticeList(SESSION_ID, MESSAGE_ID);
        List<ChatMessage> messages = captureRequestMessages();
        assertTrue(AiSubAgentUtils.isNoticeMessage(messages.get(messages.size() - 1)));
        assertTrue(((UserMessage) messages.get(messages.size() - 1)).singleText().contains("晴"));
        assertEquals("已安排子 Agent", assertInstanceOf(AiMessage.class, messages.get(messages.size() - 2)).text());
        // 用户消息只有原提问与通知（通知以用户消息承载）
        List<UserMessage> userMessages = filterUserMessages(messages);
        assertEquals(2, userMessages.size());
        assertEquals("后台查一下天气", userMessages.get(0).singleText());
        assertTrue(AiSubAgentUtils.isNoticeMessage(userMessages.get(1)));
        // 断言：通知登记在本条消息里，正文随后
        ArgumentCaptor<AiSessionMessageDO> captor = ArgumentCaptor.forClass(AiSessionMessageDO.class);
        verify(sessionMessageService).updateGeneratingAssistantMessage(captor.capture());
        assertEquals("notice", captor.getValue().getParts().get(0).getType());
        assertEquals("子任务已完成", captor.getValue().getParts().get(1).getText());
    }

    @Test
    public void testHandleTask_modelOnlyWithoutNotice() {
        // 续轮：没有待读取的后台结果（已被其他回复读取）：不请求模型，直接成功结束
        mockGenerate(newAgent().setId(AGENT_ID).setName("客服").setProviderId(1L).setModelId(2L), "不会发出");

        // 调用
        runtime.handleTask(RECORD_ID, buildModelOnlyTaskFields());
        // 断言
        verify(chatModel, never()).chat(any(ChatRequest.class), any(StreamingChatResponseHandler.class));
        verify(sessionMessageService).updateGeneratingAssistantMessage(argThat(message ->
                AiSessionMessageStatusEnum.SUCCESS.getStatus().equals(message.getStatus())));
        verify(requestLogService, never()).createRequestLogAsync(any());
    }

    @Test
    public void testHandleTask_reclaimedContinuation() {
        // 已开始的续接被认领（原 worker 中断）：不重新生成，不执行已允许的工具，保留部分输出并按中断失败收尾
        when(resultStream.range(any(StreamRangeArgs.class))).thenReturn(Collections.emptyMap());

        // 调用
        runtime.handleTask(RECORD_ID, buildContinuationTaskFields(), true);
        // 断言
        verify(sessionMessageService, never()).claimApprovedToolCall(any(), any(), any(), any(), any());
        verify(chatModel, never()).chat(any(ChatRequest.class), any(StreamingChatResponseHandler.class));
        verify(sessionMessageService).updateGeneratingAssistantMessage(argThat(message ->
                AiSessionMessageStatusEnum.FAILED.getStatus().equals(message.getStatus())));
        assertEquals(JsonUtils.toJsonString(AiSessionStreamRuntime.INTERRUPTED_MESSAGE), captureResultData("error"));
    }

    // ========== 请求数与摘要 ==========

    @Test
    public void testHandleTask_compactionRequestLog() {
        // 回复开始前压缩：只覆盖较早的完整轮次，最近一轮与当前提问保留；摘要单独记一次请求，对话循环再记一次
        mockGenerate(newAgent().setId(AGENT_ID).setName("客服").setProviderId(1L).setModelId(2L), "好的");
        aiProperties.getSession().getCompaction().setTriggerMessages(4);
        aiProperties.getSession().getCompaction().setKeepMessages(2);
        AiRequestLogServiceImpl realRequestLogService = new AiRequestLogServiceImpl();
        when(requestLogService.buildCreateReqDTO(anyString(), any(), any(), any(), any())).thenAnswer(invocation ->
                realRequestLogService.buildCreateReqDTO(invocation.getArgument(0), invocation.getArgument(1),
                        invocation.getArgument(2), invocation.getArgument(3), invocation.getArgument(4)));
        when(stopBucket.setIfAbsent(startsWith("compacting:"), any(Duration.class))).thenReturn(true);
        AiSessionMessageDO u1 = buildHistoryMessage(1L, AiSessionMessageRoleEnum.USER, "第一问");
        AiSessionMessageDO a1 = buildHistoryMessage(2L, AiSessionMessageRoleEnum.ASSISTANT, "第一答");
        AiSessionMessageDO u2 = buildHistoryMessage(3L, AiSessionMessageRoleEnum.USER, "第二问");
        AiSessionMessageDO a2 = buildHistoryMessage(4L, AiSessionMessageRoleEnum.ASSISTANT, "第二答");
        when(sessionMessageService.getNormalSessionMessageList(SESSION_ID, 0L, MESSAGE_ID))
                .thenReturn(new ArrayList<>(ImmutableList.of(u1, a1, u2, a2)));
        when(sessionMessageService.getNormalSessionMessageList(SESSION_ID, a1.getId(), MESSAGE_ID))
                .thenReturn(new ArrayList<>(ImmutableList.of(u2, a2)));
        AtomicReference<AiSessionMessageDO> summary = new AtomicReference<>();
        when(sessionMessageService.createCompactSummaryMessage(eq(MESSAGE_ID), any(), any())).thenAnswer(invocation -> {
            AiSessionMessageDO created = ((AiSessionMessageDO) invocation.getArgument(1)).setId(500L);
            summary.set(created);
            return created;
        });
        when(sessionMessageService.getLatestCompactSummaryMessage(SESSION_ID)).thenAnswer(invocation -> summary.get());

        // 调用
        runtime.handleTask(RECORD_ID, buildTaskFields());
        // 断言：摘要覆盖到第一轮末尾，不覆盖最近一轮
        assertEquals(a1.getId(), AiSessionUtils.getCompaction(summary.get().getParts()).getCoveredThroughMessageId());
        // 断言：两次模型调用；对话请求是「摘要 + 最近一轮 + 当前提问」，第一轮原文不再出现
        ArgumentCaptor<ChatRequest> requestCaptor = ArgumentCaptor.forClass(ChatRequest.class);
        verify(chatModel, times(2)).chat(requestCaptor.capture(), any(StreamingChatResponseHandler.class));
        List<ChatMessage> messages = requestCaptor.getAllValues().get(1).messages();
        List<UserMessage> userMessages = filterUserMessages(messages);
        assertTrue(userMessages.get(0).singleText().startsWith(AiSessionCompactor.SUMMARY_MESSAGE_PREFIX));
        assertEquals("第二问", userMessages.get(1).singleText());
        assertEquals("你好", userMessages.get(2).singleText());
        assertEquals(3, userMessages.size());
        // 断言：请求日志两条，摘要一条、对话循环一条，各自独立
        ArgumentCaptor<AiRequestLogCreateReqDTO> logCaptor = ArgumentCaptor.forClass(AiRequestLogCreateReqDTO.class);
        verify(requestLogService, times(2)).createRequestLogAsync(logCaptor.capture());
        assertEquals(AiRequestLogBizTypeEnum.SESSION_SUMMARY.getType(), logCaptor.getAllValues().get(0).getBizType());
        assertEquals(SESSION_ID, logCaptor.getAllValues().get(0).getBizId());
        assertEquals(AiRequestLogBizTypeEnum.CHAT.getType(), logCaptor.getAllValues().get(1).getBizType());
        assertEquals(MESSAGE_ID, logCaptor.getAllValues().get(1).getBizId());
    }

    // ========== 停止时等待中的工作流 ==========

    @Test
    public void testHandleTask_stopWhileWaitingWorkflow() {
        // 模型调用工作流工具，工具等待运行结束期间用户停止回复：生成线程被中断，工作流运行随之停止，消息按已停止收尾
        mockGenerate(newAgent().setId(AGENT_ID).setName("客服").setProviderId(1L).setModelId(2L)
                .setUserId(USER_ID).setWorkflowEnabled(true).setWorkflowIds(ImmutableList.of(1L)));
        AiWorkflowService workflowService = mock(AiWorkflowService.class);
        AiWorkflowRunService workflowRunService = mock(AiWorkflowRunService.class);
        AiWorkflowDO workflow = new AiWorkflowDO();
        workflow.setId(1L);
        workflow.setName("出行规划");
        workflow.setUserId(USER_ID);
        workflow.setPublicStatus(false);
        workflow.setStatus(0);
        workflow.setVersion(1);
        when(workflowService.getWorkflowMap(anyCollection())).thenReturn(ImmutableMap.of(1L, workflow));
        when(workflowService.getWorkflow(1L)).thenReturn(workflow);
        when(workflowService.getWorkflowVersion(1L, 1)).thenReturn(new AiWorkflowVersionDO().setWorkflowId(1L).setVersion(1)
                .setGraph("{\"nodes\":[{\"id\":\"start\",\"type\":\"start\",\"data\":{\"config\":{}}}],\"edges\":[]}"));
        when(workflowRunService.executeWorkflow(eq(1L), anyMap(), eq(USER_ID))).thenReturn(91L);
        // 第一次查询状态时用户停止：与停止通知到达本节点时的处理一致（cancelRunContext 中断生成线程）
        when(workflowRunService.getWorkflowRunStatus(91L)).thenAnswer(invocation -> {
            ReflectionTestUtils.invokeMethod(runtime, "cancelRunContext", MESSAGE_ID);
            return AiWorkflowRunStatusEnum.RUNNING.getStatus();
        });
        AiWorkflowToolProvider workflowToolProvider = new AiWorkflowToolProvider();
        ReflectionTestUtils.setField(workflowToolProvider, "workflowService", workflowService);
        ReflectionTestUtils.setField(workflowToolProvider, "workflowRunService", workflowRunService);
        ReflectionTestUtils.setField(workflowToolProvider, "aiProperties", aiProperties);
        ReflectionTestUtils.setField(runtime, "toolProviders", ImmutableList.of(workflowToolProvider));
        // 模型第一轮请求调用工作流工具
        doAnswer(invocation -> {
            StreamingChatResponseHandler handler = invocation.getArgument(1);
            handler.onCompleteResponse(ChatResponse.builder().aiMessage(AiMessage.from(ToolExecutionRequest.builder()
                    .id("call_wf").name("workflow_1").arguments("{}").build())).build());
            return null;
        }).when(chatModel).chat(any(ChatRequest.class), any(StreamingChatResponseHandler.class));

        // 调用
        runtime.handleTask(RECORD_ID, buildTaskFields());
        // 断言：工作流运行被停止；不再发起下一轮模型请求；消息按已停止收尾；中断标记不残留在消费线程
        verify(workflowRunService, timeout(5000)).stopWorkflowRun(91L); // stopRunAsync 异步停止，有界等待
        verify(chatModel, times(1)).chat(any(ChatRequest.class), any(StreamingChatResponseHandler.class));
        verify(sessionMessageService).updateGeneratingAssistantMessage(argThat(message ->
                AiSessionMessageStatusEnum.STOPPED.getStatus().equals(message.getStatus())));
        assertFalse(Thread.currentThread().isInterrupted());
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

    /**
     * 本轮生成的公共桩：会话、Agent、模型，以及按顺序回放正文增量的流式模型
     */
    private void mockGenerate(AiAgentDO agent, String... chunks) {
        when(sessionService.getSession(SESSION_ID)).thenReturn(new AiSessionDO().setId(SESSION_ID).setUserId(USER_ID));
        when(agentService.validateAgentUsable(AGENT_ID, USER_ID)).thenReturn(agent);
        lenient().when(modelService.validateChatModel(1L, 2L)).thenReturn(buildModel(2L, "gpt-4o"));
        lenient().when(modelService.getChatModel(eq(2L), eq(SESSION_ID))).thenReturn(chatModel);
        lenient().when(sessionMessageService.getNormalSessionMessageList(eq(SESSION_ID), anyLong(), eq(MESSAGE_ID)))
                .thenReturn(new ArrayList<>());
        lenient().when(requestLogService.buildCreateReqDTO(anyString(), any(), any(), any(), any()))
                .thenAnswer(invocation -> new AiRequestLogCreateReqDTO());
        lenient().doAnswer(invocation -> {
            StreamingChatResponseHandler handler = invocation.getArgument(1);
            for (String chunk : chunks) {
                handler.onPartialResponse(chunk);
            }
            handler.onCompleteResponse(ChatResponse.builder().aiMessage(AiMessage.from(String.join("", chunks))).build());
            return null;
        }).when(chatModel).chat(any(ChatRequest.class), any(StreamingChatResponseHandler.class));
    }

    /**
     * 挂一个调用前需要确认的工具 send_notice：执行时记下入参
     */
    private void mockConfirmToolProvider(List<String> toolInputs) {
        AiToolCallback tool = new AiToolCallback() {

            @Override
            public AiToolDefinition getToolDefinition() {
                return AiToolDefinition.builder().name("send_notice").description("发送通知").build();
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

    private static AiSessionMessageDO buildHistoryMessage(Long id, AiSessionMessageRoleEnum role, String text) {
        return new AiSessionMessageDO().setId(id).setSessionId(SESSION_ID).setRole(role.getRole())
                .setStatus(AiSessionMessageStatusEnum.SUCCESS.getStatus()).setParts(AiSessionUtils.buildTextParts(text));
    }

    /**
     * 取发给模型的用户消息（含摘要、通知这类以用户消息承载的内容），按顺序
     */
    private static List<UserMessage> filterUserMessages(List<ChatMessage> messages) {
        List<UserMessage> result = new ArrayList<>();
        for (ChatMessage message : messages) {
            if (message instanceof UserMessage) {
                result.add((UserMessage) message);
            }
        }
        return result;
    }

    /**
     * 取发给模型的消息：只调用一次模型
     */
    private List<ChatMessage> captureRequestMessages() {
        ArgumentCaptor<ChatRequest> requestCaptor = ArgumentCaptor.forClass(ChatRequest.class);
        verify(chatModel).chat(requestCaptor.capture(), any(StreamingChatResponseHandler.class));
        return requestCaptor.getValue().messages();
    }

    /**
     * 取写入结果流的某类事件的 data，按写入顺序拼接
     */
    @SuppressWarnings("unchecked")
    private String captureResultData(String type) {
        ArgumentCaptor<StreamAddArgs<String, String>> captor = ArgumentCaptor.forClass(StreamAddArgs.class);
        verify(resultStream, atLeastOnce()).add(captor.capture());
        StringBuilder data = new StringBuilder();
        for (StreamAddArgs<String, String> args : captor.getAllValues()) {
            Map<String, String> entries = (Map<String, String>) ReflectionTestUtils.getField(args, "entries");
            if (entries != null && type.equals(entries.get("type"))) {
                data.append(entries.get("data"));
            }
        }
        return data.toString();
    }

    private static AiModelDO buildModel(Long id, String model) {
        return new AiModelDO().setId(id).setProviderId(1L).setModel(model).setName(model)
                .setPlatform(AiPlatformEnum.OPENAI.getPlatform()).setType(AiModelTypeEnum.CHAT.getType());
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

    private static Map<String, String> buildModelOnlyTaskFields() {
        Map<String, String> fields = buildTaskFields();
        fields.put("content", "");
        fields.put("modelOnly", "true");
        return fields;
    }

    private static Map<String, String> buildContinuationTaskFields() {
        Map<String, String> fields = buildTaskFields();
        fields.put("content", "");
        fields.put("continuation", "true");
        return fields;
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
