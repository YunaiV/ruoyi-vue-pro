package cn.iocoder.yudao.module.ai.service.session.runtime;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.ai.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.model.AiModelDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.session.AiSessionDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.session.AiSessionMessageDO;
import cn.iocoder.yudao.module.ai.enums.model.AiModelTypeEnum;
import cn.iocoder.yudao.module.ai.enums.model.AiPlatformEnum;
import cn.iocoder.yudao.module.ai.enums.session.AiSessionMessageRoleEnum;
import cn.iocoder.yudao.module.ai.enums.session.AiSessionMessageStatusEnum;
import cn.iocoder.yudao.module.ai.enums.session.AiSessionMessageToolConfirmStatusEnum;
import cn.iocoder.yudao.module.ai.enums.session.AiSessionMessageToolStatusEnum;
import cn.iocoder.yudao.module.ai.framework.ai.config.YudaoAiProperties;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.openai.OpenAiResponsesDelegateChatModel;
import cn.iocoder.yudao.module.ai.hook.AiAgentHook;
import cn.iocoder.yudao.module.ai.hook.AiAgentHookChain;
import cn.iocoder.yudao.module.ai.hook.AiHookContext;
import cn.iocoder.yudao.module.ai.service.agent.AiAgentService;
import cn.iocoder.yudao.module.ai.service.hook.AiHookService;
import cn.iocoder.yudao.module.ai.service.memory.AiMemoryTool;
import cn.iocoder.yudao.module.ai.service.model.AiModelService;
import cn.iocoder.yudao.module.ai.service.requestlog.AiRequestLogService;
import cn.iocoder.yudao.module.ai.service.requestlog.dto.AiRequestLogCreateReqDTO;
import cn.iocoder.yudao.module.ai.service.safety.AiSensitiveWordConfigService;
import cn.iocoder.yudao.module.ai.service.sandbox.AiSandboxInstanceService;
import cn.iocoder.yudao.module.ai.service.session.AiSessionMessageService;
import cn.iocoder.yudao.module.ai.service.session.AiSessionService;
import cn.iocoder.yudao.module.ai.service.session.bo.AiSessionSubAgentChainBO;
import cn.iocoder.yudao.module.ai.tool.AiAgentTool;
import cn.iocoder.yudao.module.ai.tool.AiHarnessNativeTool;
import cn.iocoder.yudao.module.ai.tool.AiToolContext;
import cn.iocoder.yudao.module.ai.tool.AiToolDefinition;
import cn.iocoder.yudao.module.ai.tool.AiToolProvider;
import cn.iocoder.yudao.module.ai.tool.mcp.AiMcpToolSearchNativeTool;
import cn.iocoder.yudao.module.ai.tool.todo.AiTodoWriteNativeTool;
import cn.iocoder.yudao.module.ai.util.AiSessionUtils;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import io.agentscope.core.message.ContentBlock;
import io.agentscope.core.message.Msg;
import io.agentscope.core.message.MsgRole;
import io.agentscope.core.message.TextBlock;
import io.agentscope.core.message.ToolResultBlock;
import io.agentscope.core.message.ToolUseBlock;
import io.agentscope.core.model.ChatResponse;
import io.agentscope.core.model.GenerateOptions;
import io.agentscope.core.model.Model;
import io.agentscope.core.model.ToolSchema;
import io.agentscope.core.tool.AgentTool;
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
import org.redisson.client.codec.Codec;
import org.springframework.test.util.ReflectionTestUtils;
import reactor.core.publisher.Flux;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link AiSessionStreamRuntime} 的单元测试类（AgentScope 实现）：工具调用确认的续接执行
 *
 * 其余生成流程由 {@link AiSessionStreamContractTest} 的共用契约场景覆盖；这里用记录请求的脚本化假模型，
 * 断言续接时已允许的工具只执行一次、结果写回原确认，并按原 tool call 回放给模型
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
    private AiSessionEventManager sessionEventManager;
    @Mock
    private AiSandboxInstanceService sandboxInstanceService;
    @Mock
    private AiSensitiveWordConfigService sensitiveWordConfigService;
    /** 原生 todo_write 由 HarnessAgent 内置提供；这里不涉及任务清单，mock 默认未启用 */
    @Mock
    private AiTodoWriteNativeTool todoWriteNativeTool;
    @Mock
    private AiHookService hookService;

    /**
     * 假模型收到的每次请求
     */
    private final List<List<Msg>> requests = new ArrayList<>();

    @BeforeEach
    public void before() {
        ReflectionTestUtils.setField(runtime, "running", true);
        lenient().when(hookService.buildAgentHookChain(any(), any(), any(), any())).thenReturn(AiAgentHookChain.EMPTY);
        lenient().doReturn(taskStream).when(redissonClient).getStream(eq("ai:session:tasks"), any(Codec.class));
        lenient().doReturn(resultStream).when(redissonClient).getStream(eq("ai:session:result:" + MESSAGE_ID), any(Codec.class));
        lenient().when(redissonClient.getLock("ai:session:task-lock:" + MESSAGE_ID)).thenReturn(taskLock);
        lenient().when(taskLock.tryLock()).thenReturn(true);
        lenient().when(taskLock.isHeldByThread(anyLong())).thenReturn(true);
        lenient().doReturn(stopBucket).when(redissonClient).getBucket(eq("ai:session:stop:" + MESSAGE_ID), any(Codec.class));
        lenient().when(redissonClient.getTopic(eq("ai:session:stop"), any(Codec.class))).thenReturn(stopTopic);
        lenient().when(redissonClient.getScript(any(Codec.class))).thenReturn(stopScript);
        lenient().when(stopBucket.compareAndSet(startsWith("compacting:"), isNull())).thenReturn(true);
        lenient().when(sessionMessageService.getSessionMessage(MESSAGE_ID)).thenReturn(new AiSessionMessageDO()
                .setId(MESSAGE_ID).setRole(AiSessionMessageRoleEnum.ASSISTANT.getRole())
                .setStatus(AiSessionMessageStatusEnum.GENERATING.getStatus()));
        lenient().when(sessionMessageService.updateGeneratingAssistantMessage(any())).thenReturn(true);
        lenient().when(sessionService.getSubAgentChain(any())).thenReturn(new AiSessionSubAgentChainBO().setDepth(0).setRootSessionId(SESSION_ID));
        lenient().when(sessionService.consumeSubAgentNoticeList(any(), any())).thenReturn(Collections.emptyList());
        lenient().when(requestLogService.buildCreateReqDTO(anyString(), any(), any(), any(), any()))
                .thenAnswer(invocation -> new AiRequestLogCreateReqDTO());
        // 上下文压缩使用真实组件
        AiSessionCompactor sessionCompactor = new AiSessionCompactor();
        ReflectionTestUtils.setField(sessionCompactor, "aiProperties", aiProperties);
        ReflectionTestUtils.setField(sessionCompactor, "sessionMessageService", sessionMessageService);
        ReflectionTestUtils.setField(sessionCompactor, "modelService", modelService);
        ReflectionTestUtils.setField(sessionCompactor, "requestLogService", requestLogService);
        ReflectionTestUtils.setField(runtime, "sessionCompactor", sessionCompactor);
    }

    @Test
    public void testHandleTask_toolConfirmContinuation() {
        // mock 方法：Agent、模型、需要确认的工具
        mockGenerate("已通知法务部");
        List<String> toolInputs = new ArrayList<>();
        mockConfirmToolProvider(toolInputs);
        // mock 数据：原提问 + 已允许、指向本条续接、还没执行的确认
        String arguments = "{\"receiver\":\"法务部\"}";
        AiSessionMessageDO.Ask ask = new AiSessionMessageDO.Ask().setConfirm(true).setApproved(true)
                .setToolCallId("call_confirm").setToolName("send_notice").setArguments(arguments)
                .setContinuationMessageId(MESSAGE_ID);
        AiSessionMessageDO asked = mockConfirmMessages(ask);
        AtomicInteger checked = new AtomicInteger();
        mockClaim(ask, checked);

        // 调用
        runtime.handleTask(RECORD_ID, buildContinuationFields());
        // 断言：先按本条续接与原 tool call 认领（认领时校验执行权），再按原始入参执行一次，最后写回这次认领的结果
        verify(sessionMessageService).claimApprovedToolCall(eq(asked.getId()), eq(MESSAGE_ID), eq(SESSION_ID),
                eq("call_confirm"), any());
        assertEquals(ImmutableList.of(arguments), toolInputs);
        verify(sessionMessageService).updateApprovedToolCallResult(eq(asked.getId()), eq("call_confirm"),
                eq(ask.getExecuteTime()), eq("已发送给法务部"), any());
        assertEquals(2, checked.get());
        assertNotNull(ask.getExecuteTime());
        assertEquals("已发送给法务部", ask.getResult());
        // 断言：请求末尾是同一编号的 tool call 与工具结果
        List<Msg> messages = requests.get(0);
        Msg toolCallMessage = messages.get(messages.size() - 2);
        assertEquals(MsgRole.ASSISTANT, toolCallMessage.getRole());
        ToolUseBlock toolUse = toolCallMessage.getContentBlocks(ToolUseBlock.class).get(0);
        assertEquals("call_confirm", toolUse.getId());
        assertEquals(arguments, toolUse.getContent());
        ToolResultBlock toolResult = getLastToolResult(messages);
        assertEquals("call_confirm", toolResult.getId());
        assertEquals("已发送给法务部", getText(toolResult.getOutput()));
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
        // mock 方法
        mockGenerate("结果未知");
        List<String> toolInputs = new ArrayList<>();
        mockConfirmToolProvider(toolInputs);
        // mock 数据：续接被重复执行（接管、重投），确认已登记开始执行、没有结果
        AiSessionMessageDO.Ask ask = new AiSessionMessageDO.Ask().setConfirm(true).setApproved(true)
                .setToolCallId("call_confirm").setToolName("send_notice").setArguments("{}")
                .setContinuationMessageId(MESSAGE_ID).setExecuteTime(System.currentTimeMillis());
        mockConfirmMessages(ask);

        // 调用
        runtime.handleTask(RECORD_ID, buildContinuationFields());
        // 断言：不认领、不执行、不改写原确认；按「结果未知」回放
        assertTrue(toolInputs.isEmpty());
        verify(sessionMessageService, never()).claimApprovedToolCall(any(), any(), any(), any(), any());
        verify(sessionMessageService, never()).updateApprovedToolCallResult(any(), any(), any(), any(), any());
        assertTrue(getText(getLastToolResult(requests.get(0)).getOutput()).contains("结果未知"));
    }

    @Test
    public void testHandleTask_toolConfirmContinuationNotClaimed() {
        // mock 方法
        mockGenerate("结果未知，请核查");
        List<String> toolInputs = new ArrayList<>();
        mockConfirmToolProvider(toolInputs);
        // mock 数据：同一次确认已被其他执行方认领（并发的 worker、接管）
        AiSessionMessageDO.Ask ask = new AiSessionMessageDO.Ask().setConfirm(true).setApproved(true)
                .setToolCallId("call_confirm").setToolName("send_notice").setArguments("{}")
                .setContinuationMessageId(MESSAGE_ID);
        mockConfirmMessages(ask);
        when(sessionMessageService.claimApprovedToolCall(any(), any(), any(), any(), any())).thenReturn(null);

        // 调用
        runtime.handleTask(RECORD_ID, buildContinuationFields());
        // 断言：不执行、不写回结果；没有结果的按「结果未知」回放，不自动重跑
        assertTrue(toolInputs.isEmpty());
        verify(sessionMessageService, never()).updateApprovedToolCallResult(any(), any(), any(), any(), any());
        assertTrue(getText(getLastToolResult(requests.get(0)).getOutput()).contains("结果未知"));
    }

    @Test
    public void testHandleTask_toolConfirmContinuationHookRewriteInput() {
        // mock 方法：Hook 在执行前改写了用户已允许的入参
        mockGenerate("没有发送");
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
        runtime.handleTask(RECORD_ID, buildContinuationFields());
        // 断言：原工具没有执行；写回、回放的结果说明入参被改写、没有执行
        assertTrue(toolInputs.isEmpty());
        assertTrue(ask.getResult().contains("没有执行"));
        assertEquals(ask.getResult(), getText(getLastToolResult(requests.get(0)).getOutput()));
    }

    @Test
    public void testHandleTask_toolConfirmContinuationRejected() {
        // mock 方法
        mockGenerate("好的，不发送");
        List<String> toolInputs = new ArrayList<>();
        mockConfirmToolProvider(toolInputs);
        // mock 数据：用户已拒绝
        AiSessionMessageDO.Ask ask = new AiSessionMessageDO.Ask().setConfirm(true).setApproved(false)
                .setToolCallId("call_confirm").setToolName("send_notice").setArguments("{}")
                .setContinuationMessageId(MESSAGE_ID);
        mockConfirmMessages(ask);

        // 调用
        runtime.handleTask(RECORD_ID, buildContinuationFields());
        // 断言：不认领、不执行工具，把拒绝说明作为工具结果
        assertTrue(toolInputs.isEmpty());
        verify(sessionMessageService, never()).claimApprovedToolCall(any(), any(), any(), any(), any());
        assertTrue(getText(getLastToolResult(requests.get(0)).getOutput()).contains("拒绝"));
    }

    // ========== 固定占用估算 ==========

    @Test
    public void testGetPromptOverheadChars_deferredToolsNotCounted() {
        // 准备参数：阈值以上的大量 MCP 工具，入参结构都很大，全部延迟加载；另有一个直接可见的工具，启用 todo_write 与 tool_search
        List<AgentTool> tools = new ArrayList<>();
        Set<String> deferredToolNames = new HashSet<>();
        for (int i = 0; i < 200; i++) {
            AgentTool tool = buildSchemaTool("github__tool_" + i, 20000);
            tools.add(tool);
            deferredToolNames.add(tool.getName());
        }
        AgentTool direct = buildSchemaTool("read_skill", 100);
        tools.add(direct);
        List<AiHarnessNativeTool> nativeTools = ImmutableList.of(new AiTodoWriteNativeTool(), AiMcpToolSearchNativeTool.INSTANCE);

        // 调用
        long chars = AiSessionStreamRuntime.getPromptOverheadChars("系统指令", null, null, tools, deferredToolNames, nativeTools);
        // 断言：只计入实际发送的：系统指令、直接可见的工具、原生定义的 todo_write 与 tool_search 各一次；延迟加载的不计入
        assertEquals("todo_write", AiTodoWriteNativeTool.DEFINITION.getName());
        assertEquals("tool_search", AiMcpToolSearchNativeTool.DEFINITION.getName());
        assertEquals("系统指令".length() + getToolChars(direct) + getToolChars(AiTodoWriteNativeTool.DEFINITION)
                + getToolChars(AiMcpToolSearchNativeTool.DEFINITION), chars);
        assertTrue(chars < 20000, String.valueOf(chars));

        // 调用：没有延迟加载、没有原生工具时，全部工具都随请求发送
        long allChars = AiSessionStreamRuntime.getPromptOverheadChars("系统指令", null, null, tools,
                Collections.<String>emptySet(), Collections.<AiHarnessNativeTool>emptyList());
        // 断言
        assertTrue(allChars > 200L * 20000, String.valueOf(allChars));
    }

    // ========== 失败提示 ==========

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
                .setAttachmentUrls(ImmutableList.of("http://127.0.0.1:48421/img/legacy.png?token=secret")));

        // 调用：回答提问后的续接
        runtime.handleTask(RECORD_ID, buildContinuationFields());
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
    public void testHandleTask_failedNoticeNotExposeException() {
        // mock 方法：没有工具；模型调用失败，异常信息里带地址
        ReflectionTestUtils.setField(runtime, "toolProviders", Collections.<AiToolProvider>emptyList());
        when(sessionService.getSession(SESSION_ID)).thenReturn(new AiSessionDO().setId(SESSION_ID).setUserId(USER_ID));
        when(agentService.validateAgentUsable(AGENT_ID, USER_ID)).thenReturn(newAgent().setId(AGENT_ID)
                .setName("客服").setProviderId(1L).setModelId(2L));
        when(modelService.validateChatModel(1L, 2L)).thenReturn(new AiModelDO().setId(2L).setProviderId(1L)
                .setModel("gpt-4o").setName("gpt-4o").setPlatform(AiPlatformEnum.OPENAI.getPlatform())
                .setType(AiModelTypeEnum.CHAT.getType()));
        when(modelService.getChatModel(eq(2L), eq(SESSION_ID))).thenReturn(new Model() {

            @Override
            public Flux<ChatResponse> stream(List<Msg> messages, List<ToolSchema> tools, GenerateOptions options) {
                return Flux.error(new IllegalStateException("400 Bad Request from POST http://127.0.0.1:48420/v1/chat/completions"));
            }

            @Override
            public String getModelName() {
                return "gpt-4o";
            }

        });

        // 调用：普通提问
        Map<String, String> fields = buildContinuationFields();
        fields.put("content", "你好");
        fields.remove("continuation");
        runtime.handleTask(RECORD_ID, fields);
        // 断言：调用过模型；其它失败仍是通用提示，不透出原始异常
        verify(modelService).getChatModel(eq(2L), eq(SESSION_ID));
        assertEquals(JsonUtils.toJsonString(AiSessionStreamRuntime.FAILED_NOTICE), captureResultData("error"));
    }

    @Test
    public void testHandleTask_responsesReasoningOptionsNotSupported() {
        // mock 方法：没有工具；模型走 OpenAI Responses，已保存的思考参数带 Responses 发不出的 store（供应商改为官方端点之前保存的）
        ReflectionTestUtils.setField(runtime, "toolProviders", Collections.<AiToolProvider>emptyList());
        when(sessionService.getSession(SESSION_ID)).thenReturn(new AiSessionDO().setId(SESSION_ID).setUserId(USER_ID));
        when(agentService.validateAgentUsable(AGENT_ID, USER_ID)).thenReturn(newAgent().setId(AGENT_ID)
                .setName("客服").setProviderId(1L).setModelId(2L));
        AiModelDO model = new AiModelDO().setId(2L).setProviderId(1L).setModel("gpt-5").setName("gpt-5")
                .setPlatform(AiPlatformEnum.OPENAI.getPlatform()).setType(AiModelTypeEnum.CHAT.getType())
                .setReasoningConfig(new AiModelDO.ReasoningConfig(ImmutableList.of(new AiModelDO.ReasoningLevel("high",
                        new LinkedHashMap<>(ImmutableMap.<String, Object>of("reasoning_effort", "high", "store", true)))), "high"));
        when(modelService.validateChatModel(1L, 2L)).thenReturn(model);
        when(modelService.validateReasoningPlatform(model)).thenReturn(AiPlatformEnum.OPENAI);
        // 本机不可达的地址：校验在调用模型之前，不会发出请求
        when(modelService.getChatModel(eq(2L), eq(SESSION_ID))).thenReturn(OpenAiResponsesDelegateChatModel.build(
                "http://127.0.0.1:1/v1", "sk-test", null, "gpt-5", false));

        // 调用：普通提问
        Map<String, String> fields = buildContinuationFields();
        fields.put("content", "你好");
        fields.remove("continuation");
        runtime.handleTask(RECORD_ID, fields);
        // 断言：按失败收尾，error 提示具体的参数，不是通用提示
        ArgumentCaptor<AiSessionMessageDO> captor = ArgumentCaptor.forClass(AiSessionMessageDO.class);
        verify(sessionMessageService).updateGeneratingAssistantMessage(captor.capture());
        assertEquals(AiSessionMessageStatusEnum.FAILED.getStatus(), captor.getValue().getStatus());
        String error = JsonUtils.parseObject(captureResultData("error"), String.class);
        assertNotNull(error);
        assertTrue(error.startsWith("思考配置不正确") && error.contains("store"), error);
    }

    // ========== 停止 ==========

    @Test
    public void testRunContextCancel_interruptToolThreads() throws Exception {
        // 准备参数：worker 线程之外的工具线程（AgentScope 在 Reactor 线程执行工具）登记后阻塞等待
        AiSessionStreamRuntime.RunContext context = new AiSessionStreamRuntime.RunContext(new Thread(() -> {
        }));
        AiToolContext.ToolThreads toolThreads = new AiToolContext.ToolThreads();
        context.setToolThreads(toolThreads);
        CountDownLatch entered = new CountDownLatch(1);
        CountDownLatch interrupted = new CountDownLatch(1);
        Thread toolThread = new Thread(() -> {
            toolThreads.enter();
            try {
                entered.countDown();
                Thread.sleep(10_000);
            } catch (InterruptedException e) {
                interrupted.countDown();
            } finally {
                toolThreads.exit();
            }
        });
        toolThread.start();
        assertTrue(entered.await(5, TimeUnit.SECONDS));

        // 调用
        context.cancel("已停止");

        // 断言：停止时一并中断工具线程
        assertTrue(interrupted.await(5, TimeUnit.SECONDS));
        toolThread.join(5_000);
    }

    @Test
    public void testRunContextSetToolThreads_afterCancel() {
        // 准备参数：已停止的运行上下文
        AiSessionStreamRuntime.RunContext context = new AiSessionStreamRuntime.RunContext(new Thread(() -> {
        }));
        context.cancel("已停止");
        AiToolContext.ToolThreads toolThreads = new AiToolContext.ToolThreads();

        // 调用
        context.setToolThreads(toolThreads);

        // 断言：之后登记的工具不再执行
        assertThrows(CancellationException.class, toolThreads::enter);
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
                : Collections.singletonList(new StreamGroup("ai-session-workers", 4, 4, cursor)));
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
     * 会话、Agent、模型：假模型记录请求，回复一段正文
     */
    private void mockGenerate(String text) {
        when(sessionService.getSession(SESSION_ID)).thenReturn(new AiSessionDO().setId(SESSION_ID).setUserId(USER_ID));
        when(agentService.validateAgentUsable(AGENT_ID, USER_ID)).thenReturn(newAgent().setId(AGENT_ID)
                .setName("客服").setProviderId(1L).setModelId(2L));
        when(modelService.validateChatModel(1L, 2L)).thenReturn(new AiModelDO().setId(2L).setProviderId(1L)
                .setModel("gpt-4o").setName("gpt-4o").setPlatform(AiPlatformEnum.OPENAI.getPlatform())
                .setType(AiModelTypeEnum.CHAT.getType()));
        when(modelService.getChatModel(eq(2L), eq(SESSION_ID))).thenReturn(new Model() {

            @Override
            public Flux<ChatResponse> stream(List<Msg> messages, List<ToolSchema> tools, GenerateOptions options) {
                return Flux.defer(() -> {
                    requests.add(new ArrayList<>(messages));
                    return Flux.just(ChatResponse.builder().content(ImmutableList.of(TextBlock.builder().text(text).build())).build());
                });
            }

            @Override
            public String getModelName() {
                return "gpt-4o";
            }

        });
    }

    /**
     * 入参结构很大的工具：description 填充到指定长度
     */
    private static AgentTool buildSchemaTool(String name, int schemaChars) {
        String inputSchema = "{\"type\":\"object\",\"properties\":{\"q\":{\"type\":\"string\",\"description\":\""
                + StrUtil.repeat('x', schemaChars) + "\"}}}";
        AiToolDefinition definition = AiToolDefinition.builder().name(name).description("工具 " + name)
                .inputSchema(inputSchema).build();
        return new AiAgentTool() {

            @Override
            public AiToolDefinition getToolDefinition() {
                return definition;
            }

            @Override
            public String call(String toolInput) {
                return "ok";
            }

        };
    }

    private static long getToolChars(AgentTool tool) {
        return StrUtil.length(tool.getName()) + StrUtil.length(tool.getDescription())
                + StrUtil.length(JsonUtils.toJsonString(tool.getParameters()));
    }

    /**
     * 挂一个调用前需要确认的工具 send_notice：执行时记下入参
     */
    private void mockConfirmToolProvider(List<String> toolInputs) {
        AiToolDefinition definition = AiToolDefinition.builder().name("send_notice").description("发送通知")
                .inputSchema("{\"type\":\"object\",\"properties\":{\"receiver\":{\"type\":\"string\"}}}").build();
        AgentTool tool = new AiAgentTool() {

            @Override
            public AiToolDefinition getToolDefinition() {
                return definition;
            }

            @Override
            public String call(String toolInput) {
                toolInputs.add(toolInput);
                return "已发送给法务部";
            }

        };
        AiToolProvider provider = context -> {
            context.getConfirmToolNames().add("send_notice");
            return ImmutableList.of(tool);
        };
        ReflectionTestUtils.setField(runtime, "toolProviders", ImmutableList.of(provider));
    }

    /**
     * 认领成功（认领与写回都校验执行权），写回的结果记在原确认上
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
        lenient().when(sessionMessageService.getLastUserSessionMessage(SESSION_ID, MESSAGE_ID)).thenReturn(question);
        when(sessionMessageService.getNormalSessionMessageList(eq(SESSION_ID), anyLong(), eq(MESSAGE_ID)))
                .thenReturn(new ArrayList<>(ImmutableList.of(question, asked)));
        return asked;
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

    private static Map<String, String> buildContinuationFields() {
        Map<String, String> fields = new HashMap<>();
        fields.put("tenantId", String.valueOf(TENANT_ID));
        fields.put("messageId", String.valueOf(MESSAGE_ID));
        fields.put("agentId", String.valueOf(AGENT_ID));
        fields.put("sessionId", String.valueOf(SESSION_ID));
        fields.put("content", "");
        fields.put("continuation", "true");
        return fields;
    }

    private static ToolResultBlock getLastToolResult(List<Msg> messages) {
        Msg last = messages.get(messages.size() - 1);
        assertEquals(MsgRole.TOOL, last.getRole());
        return last.getContentBlocks(ToolResultBlock.class).get(0);
    }

    private static String getText(List<ContentBlock> blocks) {
        StringBuilder text = new StringBuilder();
        if (blocks != null) {
            blocks.forEach(block -> {
                if (block instanceof TextBlock) {
                    TextBlock textBlock = (TextBlock) block;
                    text.append(textBlock.getText());
                }
            });
        }
        return text.toString();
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
