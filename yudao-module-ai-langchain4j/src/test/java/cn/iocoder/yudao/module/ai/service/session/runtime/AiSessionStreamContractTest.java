package cn.iocoder.yudao.module.ai.service.session.runtime;

import cn.hutool.core.collection.CollUtil;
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
import cn.iocoder.yudao.module.ai.framework.ai.config.YudaoAiProperties;
import cn.iocoder.yudao.module.ai.framework.ai.core.tool.AiToolCallback;
import cn.iocoder.yudao.module.ai.framework.ai.core.tool.AiToolDefinition;
import cn.iocoder.yudao.module.ai.service.agent.AiAgentService;
import cn.iocoder.yudao.module.ai.service.memory.AiMemoryTool;
import cn.iocoder.yudao.module.ai.service.model.AiModelService;
import cn.iocoder.yudao.module.ai.service.requestlog.AiRequestLogService;
import cn.iocoder.yudao.module.ai.service.requestlog.AiRequestLogServiceImpl;
import cn.iocoder.yudao.module.ai.service.requestlog.dto.AiRequestLogCreateReqDTO;
import cn.iocoder.yudao.module.ai.hook.AiAgentHookChain;
import cn.iocoder.yudao.module.ai.service.hook.AiHookService;
import cn.iocoder.yudao.module.ai.service.safety.AiSensitiveWordConfigService;
import cn.iocoder.yudao.module.ai.service.sandbox.AiSandboxInstanceService;
import cn.iocoder.yudao.module.ai.service.session.AiSessionMessageService;
import cn.iocoder.yudao.module.ai.service.session.AiSessionService;
import cn.iocoder.yudao.module.ai.service.session.bo.AiSessionSubAgentChainRespBO;
import cn.iocoder.yudao.module.ai.service.session.runtime.AiSessionStreamContractScenario.Actual;
import cn.iocoder.yudao.module.ai.service.session.runtime.AiSessionStreamContractScenario.RequestMessage;
import cn.iocoder.yudao.module.ai.service.session.runtime.AiSessionStreamContractScenario.RequestToolCall;
import cn.iocoder.yudao.module.ai.service.session.runtime.AiSessionStreamContractScenario.Round;
import cn.iocoder.yudao.module.ai.tool.AiToolProvider;
import cn.iocoder.yudao.module.ai.tool.ask.AiAskQuestionToolProvider;
import com.fasterxml.jackson.databind.JsonNode;
import dev.langchain4j.agent.tool.ToolExecutionRequest;
import dev.langchain4j.agent.tool.ToolSpecification;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.Content;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.TextContent;
import dev.langchain4j.data.message.ToolExecutionResultMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.StreamingChatModel;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.response.ChatResponse;
import dev.langchain4j.model.chat.response.PartialThinking;
import dev.langchain4j.model.chat.response.StreamingChatResponseHandler;
import dev.langchain4j.model.output.TokenUsage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 会话流式回复的契约测试（LangChain4j 实现）：按 {@link AiSessionStreamContractScenario} 的场景文件驱动一次生成，
 * 比对模型请求、SSE 事件、落库消息、请求日志
 *
 * 场景文件与期望值是三个制品共用的契约，由 Spring AI 制品里的同名测试录制；本类只换脚本化假模型，只比对、不录制
 *
 * @author 芋道源码
 */
public class AiSessionStreamContractTest extends BaseMockitoUnitTest {

    /**
     * 租户编号
     */
    private static final Long TENANT_ID = 1L;
    /**
     * 消息编号
     */
    private static final Long MESSAGE_ID = 1024L;
    /**
     * Agent 编号
     */
    private static final Long AGENT_ID = 1L;
    /**
     * 会话编号
     */
    private static final Long SESSION_ID = 10L;
    /**
     * 用户编号
     */
    private static final Long USER_ID = 100L;
    /**
     * 结果流的记录编号
     */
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
    @Mock
    private AiHookService hookService;

    @BeforeEach
    public void setUp() {
        ReflectionTestUtils.setField(runtime, "running", true);
        // 默认：Agent 没有选用 Hook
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
        lenient().when(sessionService.getSubAgentChain(any())).thenReturn(new AiSessionSubAgentChainRespBO().setDepth(0).setRootSessionId(SESSION_ID));
        lenient().when(sessionService.consumeSubAgentNoticeList(any(), any())).thenReturn(Collections.emptyList());
        // 上下文压缩使用真实组件
        AiSessionCompactor sessionCompactor = new AiSessionCompactor();
        ReflectionTestUtils.setField(sessionCompactor, "aiProperties", aiProperties);
        ReflectionTestUtils.setField(sessionCompactor, "sessionMessageService", sessionMessageService);
        ReflectionTestUtils.setField(sessionCompactor, "modelService", modelService);
        ReflectionTestUtils.setField(sessionCompactor, "requestLogService", requestLogService);
        ReflectionTestUtils.setField(runtime, "sessionCompactor", sessionCompactor);
    }

    static List<String> scenarioNames() {
        return AiSessionStreamContractScenario.listNames();
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("scenarioNames")
    public void testContract(String name) {
        // 准备参数
        AiSessionStreamContractScenario scenario = AiSessionStreamContractScenario.load(name);
        Map<String, String> fields = new HashMap<>();
        fields.put("tenantId", String.valueOf(TENANT_ID));
        fields.put("messageId", String.valueOf(MESSAGE_ID));
        fields.put("agentId", String.valueOf(AGENT_ID));
        fields.put("sessionId", String.valueOf(SESSION_ID));
        fields.put("content", "你好");
        Actual actual = new Actual();
        // mock 方法：会话、Agent、模型、历史、请求日志
        if (scenario.getMaxToolCalls() != null) {
            aiProperties.getSession().getTool().setMaxCallsPerReply(scenario.getMaxToolCalls());
        }
        when(sessionService.getSession(SESSION_ID)).thenReturn(new AiSessionDO().setId(SESSION_ID).setUserId(USER_ID));
        when(agentService.validateAgentUsable(AGENT_ID, USER_ID)).thenReturn(newAgent().setId(AGENT_ID)
                .setName("客服").setProviderId(1L).setModelId(2L));
        when(modelService.validateChatModel(1L, 2L)).thenReturn(new AiModelDO().setId(2L).setProviderId(1L)
                .setModel("gpt-4o").setName("gpt-4o").setPlatform(AiPlatformEnum.OPENAI.getPlatform())
                .setType(AiModelTypeEnum.CHAT.getType()));
        lenient().when(modelService.getChatModel(eq(2L), eq(SESSION_ID))).thenReturn(new ScriptedModel(scenario, actual));
        lenient().when(sessionMessageService.getNormalSessionMessageList(eq(SESSION_ID), anyLong(), eq(MESSAGE_ID)))
                .thenReturn(new ArrayList<>());
        // 请求日志的快照与用量采集使用真实实现：用量是契约的一部分
        AiRequestLogServiceImpl realRequestLogService = new AiRequestLogServiceImpl();
        lenient().when(requestLogService.buildCreateReqDTO(anyString(), any(), any(), any(), any())).thenAnswer(invocation ->
                realRequestLogService.buildCreateReqDTO(invocation.getArgument(0), invocation.getArgument(1),
                        invocation.getArgument(2), invocation.getArgument(3), invocation.getArgument(4)));
        lenient().doAnswer(invocation -> {
            realRequestLogService.setCreateReqDTO(invocation.getArgument(0), invocation.getArgument(1), invocation.getArgument(2));
            return null;
        }).when(requestLogService).setCreateReqDTO(any(), any(), any());
        // mock 方法：工具
        ReflectionTestUtils.setField(runtime, "toolProviders", buildToolProviders(scenario, actual));

        // 调用
        runtime.handleTask(RECORD_ID, fields);
        // 断言：模型请求、SSE 事件、落库消息、请求日志
        collectEvents(actual);
        collectMessage(actual);
        collectRequestLog(actual);
        JsonNode normalized = AiSessionStreamContractScenario.normalize(actual);
        assertNotNull(scenario.getExpect(), "场景(" + name + ") 还没有录制期望值");
        assertEquals(AiSessionStreamContractScenario.toPrettyString(scenario.getExpect()),
                AiSessionStreamContractScenario.toPrettyString(normalized));
    }

    private List<AiToolProvider> buildToolProviders(AiSessionStreamContractScenario scenario, Actual actual) {
        List<AiToolProvider> providers = new ArrayList<>();
        if (CollUtil.isNotEmpty(scenario.getTools())) {
            providers.add(context -> {
                List<AiToolCallback> callbacks = new ArrayList<>();
                scenario.getTools().forEach(tool -> callbacks.add(buildToolCallback(tool, actual)));
                return callbacks;
            });
        }
        if (Boolean.TRUE.equals(scenario.getAskQuestion())) {
            AiAskQuestionToolProvider askProvider = new AiAskQuestionToolProvider();
            ReflectionTestUtils.setField(askProvider, "aiProperties", aiProperties);
            providers.add(askProvider);
        }
        return providers;
    }

    private static AiToolCallback buildToolCallback(AiSessionStreamContractScenario.Tool tool, Actual actual) {
        AiToolDefinition definition = AiToolDefinition.builder().name(tool.getName())
                .description(tool.getDescription()).inputSchema(tool.getInputSchema()).build();
        return new AiToolCallback() {

            @Override
            public AiToolDefinition getToolDefinition() {
                return definition;
            }

            @Override
            public String call(String toolInput) {
                synchronized (actual) {
                    actual.getToolExecutions().merge(tool.getName(), 1, Integer::sum);
                }
                if (tool.getError() != null) {
                    throw new IllegalStateException(tool.getError());
                }
                return tool.getResult();
            }

        };
    }

    /**
     * 脚本化假模型：记录每次请求的消息与工具，按请求次序返回场景里的各轮输出
     */
    private static class ScriptedModel implements StreamingChatModel {

        /**
         * 契约场景
         */
        private final AiSessionStreamContractScenario scenario;
        /**
         * 实际产生的结果
         */
        private final Actual actual;
        /**
         * 当前的请求序号
         */
        private final AtomicInteger requestIndex = new AtomicInteger();

        private ScriptedModel(AiSessionStreamContractScenario scenario, Actual actual) {
            this.scenario = scenario;
            this.actual = actual;
        }

        @Override
        public void chat(ChatRequest request, StreamingChatResponseHandler handler) {
            actual.getRequests().add(buildRequestMessages(request.messages()));
            actual.getRequestTools().add(buildRequestTools(request.toolSpecifications()));
            int index = requestIndex.getAndIncrement();
            if (index >= scenario.getRounds().size()) {
                handler.onError(new IllegalStateException("契约场景没有第 " + (index + 1) + " 轮模型输出"));
                return;
            }
            playRound(scenario.getRounds().get(index), handler);
        }

    }

    private static void playRound(Round round, StreamingChatResponseHandler handler) {
        // 增量：先思考、后正文
        round.getReasoning().forEach(reasoning -> handler.onPartialThinking(new PartialThinking(reasoning)));
        round.getText().forEach(handler::onPartialResponse);
        if (round.getError() != null) {
            handler.onError(new IllegalStateException(round.getError()));
            return;
        }
        // 完整响应：正文、思考、工具调用与用量
        List<ToolExecutionRequest> toolCalls = new ArrayList<>();
        round.getToolCalls().forEach(toolCall -> toolCalls.add(ToolExecutionRequest.builder().id(toolCall.getId())
                .name(toolCall.getName()).arguments(toolCall.getArguments()).build()));
        AiMessage aiMessage = AiMessage.builder().text(StrUtil.emptyToNull(String.join("", round.getText())))
                .thinking(StrUtil.emptyToNull(String.join("", round.getReasoning())))
                .toolExecutionRequests(toolCalls).build();
        ChatResponse.Builder response = ChatResponse.builder().aiMessage(aiMessage);
        if (round.getInputTokens() != null || round.getOutputTokens() != null) {
            response.tokenUsage(new TokenUsage(
                    round.getInputTokens() != null ? round.getInputTokens().intValue() : 0,
                    round.getOutputTokens() != null ? round.getOutputTokens().intValue() : 0));
        }
        handler.onCompleteResponse(response.build());
    }

    private static List<RequestMessage> buildRequestMessages(List<ChatMessage> requestMessages) {
        List<RequestMessage> messages = new ArrayList<>();
        for (ChatMessage message : requestMessages) {
            if (message instanceof SystemMessage) {
                SystemMessage systemMessage = (SystemMessage) message;
                messages.add(new RequestMessage().setRole("system").setText(systemMessage.text()));
            } else if (message instanceof UserMessage) {
                UserMessage userMessage = (UserMessage) message;
                messages.add(new RequestMessage().setRole("user").setText(getText(userMessage.contents())));
            } else if (message instanceof AiMessage) {
                AiMessage aiMessage = (AiMessage) message;
                RequestMessage item = new RequestMessage().setRole("assistant")
                        .setText(StrUtil.emptyToNull(aiMessage.text()));
                if (aiMessage.hasToolExecutionRequests()) {
                    List<RequestToolCall> toolCalls = new ArrayList<>();
                    aiMessage.toolExecutionRequests().forEach(toolCall -> toolCalls.add(new RequestToolCall()
                            .setCallId(toolCall.id()).setName(toolCall.name()).setArguments(toolCall.arguments())));
                    item.setToolCalls(toolCalls);
                }
                messages.add(item);
            } else if (message instanceof ToolExecutionResultMessage) {
                ToolExecutionResultMessage toolResult = (ToolExecutionResultMessage) message;
                messages.add(new RequestMessage().setRole("tool").setToolCallId(toolResult.id())
                        .setToolName(toolResult.toolName()).setText(toolResult.text()));
            }
        }
        return messages;
    }

    private static String getText(List<Content> contents) {
        StringBuilder text = new StringBuilder();
        if (contents != null) {
            contents.forEach(content -> {
                if (content instanceof TextContent) {
                    TextContent textContent = (TextContent) content;
                    text.append(textContent.text());
                }
            });
        }
        return text.toString();
    }

    private static List<String> buildRequestTools(List<ToolSpecification> tools) {
        List<String> names = new ArrayList<>();
        if (tools != null) {
            tools.forEach(tool -> names.add(tool.name()));
        }
        Collections.sort(names);
        return names;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private void collectEvents(Actual actual) {
        ArgumentCaptor<StreamAddArgs> captor = ArgumentCaptor.forClass(StreamAddArgs.class);
        verify(resultStream, atLeastOnce()).add(captor.capture());
        for (StreamAddArgs args : captor.getAllValues()) {
            Map<String, String> entries = (Map<String, String>) ReflectionTestUtils.getField(args, "entries");
            Map<String, Object> event = new LinkedHashMap<>();
            event.put("type", entries.get("type"));
            String data = entries.get("data");
            event.put("data", JsonUtils.isJson(data) ? JsonUtils.parseTree(data) : data);
            actual.getEvents().add(event);
        }
    }

    private void collectMessage(Actual actual) {
        ArgumentCaptor<AiSessionMessageDO> captor = ArgumentCaptor.forClass(AiSessionMessageDO.class);
        verify(sessionMessageService).updateGeneratingAssistantMessage(captor.capture());
        actual.setMessage(JsonUtils.parseTree(JsonUtils.toJsonString(captor.getValue())));
    }

    private void collectRequestLog(Actual actual) {
        ArgumentCaptor<AiRequestLogCreateReqDTO> captor = ArgumentCaptor.forClass(AiRequestLogCreateReqDTO.class);
        verify(requestLogService, atLeastOnce()).createRequestLogAsync(captor.capture());
        // 一次生成只写一条请求日志；只比对与引擎无关的字段
        AiRequestLogCreateReqDTO requestLog = captor.getValue();
        actual.getRequestLog().put("count", captor.getAllValues().size());
        actual.getRequestLog().put("status", requestLog.getStatus());
        actual.getRequestLog().put("inputTokens", requestLog.getInputTokens());
        actual.getRequestLog().put("outputTokens", requestLog.getOutputTokens());
        actual.getRequestLog().put("totalTokens", requestLog.getTotalTokens());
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
