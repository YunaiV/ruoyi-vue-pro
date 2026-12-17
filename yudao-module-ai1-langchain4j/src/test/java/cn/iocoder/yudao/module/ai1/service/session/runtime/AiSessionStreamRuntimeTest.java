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
import cn.iocoder.yudao.module.ai1.hook.AiAgentHookChain;
import cn.iocoder.yudao.module.ai1.service.agent.AiAgentService;
import cn.iocoder.yudao.module.ai1.service.hook.AiHookService;
import cn.iocoder.yudao.module.ai1.service.memory.AiMemoryTool;
import cn.iocoder.yudao.module.ai1.service.model.AiModelService;
import cn.iocoder.yudao.module.ai1.service.requestlog.AiRequestLogService;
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
import org.redisson.api.stream.StreamMessageId;
import org.redisson.client.codec.Codec;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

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
        // 续接：用户已允许的工具先执行一次，结果写回原确认，按原 tool call 回放给模型；执行过程登记在本条续接消息里
        mockGenerate(newAgent().setId(AGENT_ID).setName("客服").setProviderId(1L).setModelId(2L), "已通知法务部");
        List<String> toolInputs = new ArrayList<>();
        mockConfirmToolProvider(toolInputs);
        String arguments = "{\"receiver\":\"法务部\"}";
        AiSessionMessageDO.Ask ask = new AiSessionMessageDO.Ask().setConfirm(true).setApproved(true)
                .setToolCallId("call_confirm").setToolName("send_notice").setArguments(arguments)
                .setContinuationMessageId(MESSAGE_ID);
        AiSessionMessageDO asked = mockConfirmMessages(ask);
        when(sessionMessageService.updateSuccessAssistantMessageParts(eq(asked.getId()), any())).thenReturn(true);

        // 调用
        runtime.handleTask(RECORD_ID, buildContinuationTaskFields());
        // 断言：工具按原始入参执行一次；先登记开始执行，再保存结果
        assertEquals(ImmutableList.of(arguments), toolInputs);
        verify(sessionMessageService, times(2)).updateSuccessAssistantMessageParts(eq(asked.getId()), any());
        assertNotNull(ask.getExecuteTime());
        assertEquals("已发送给法务部", ask.getResult());
        // 断言：请求末尾是同一编号的 tool call 与工具结果
        List<ChatMessage> messages = captureRequestMessages();
        AiMessage toolCallMessage = assertInstanceOf(AiMessage.class, messages.get(messages.size() - 2));
        assertEquals("call_confirm", toolCallMessage.toolExecutionRequests().get(0).id());
        assertEquals(arguments, toolCallMessage.toolExecutionRequests().get(0).arguments());
        ToolExecutionResultMessage toolResultMessage = assertInstanceOf(ToolExecutionResultMessage.class,
                messages.get(messages.size() - 1));
        assertEquals("call_confirm", toolResultMessage.id());
        assertEquals("已发送给法务部", toolResultMessage.text());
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
        // 断言：不执行、不改写原确认；回放的工具结果说明结果未知
        assertTrue(toolInputs.isEmpty());
        verify(sessionMessageService, never()).updateSuccessAssistantMessageParts(any(), any());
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
        // 断言：不执行；回放的工具结果是拒绝说明
        assertTrue(toolInputs.isEmpty());
        verify(sessionMessageService, never()).updateSuccessAssistantMessageParts(any(), any());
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
        verify(sessionMessageService, never()).updateSuccessAssistantMessageParts(any(), any());
        assertNull(ask.getExecuteTime());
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
