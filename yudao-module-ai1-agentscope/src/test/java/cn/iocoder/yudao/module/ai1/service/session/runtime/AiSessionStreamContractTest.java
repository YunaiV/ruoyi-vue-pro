package cn.iocoder.yudao.module.ai1.service.session.runtime;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.ai1.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.model.AiModelDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.session.AiSessionDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.session.AiSessionMessageDO;
import cn.iocoder.yudao.module.ai1.enums.model.AiModelTypeEnum;
import cn.iocoder.yudao.module.ai1.enums.model.AiPlatformEnum;
import cn.iocoder.yudao.module.ai1.enums.session.AiSessionMessageRoleEnum;
import cn.iocoder.yudao.module.ai1.enums.session.AiSessionMessageStatusEnum;
import cn.iocoder.yudao.module.ai1.framework.ai.config.YudaoAiProperties;
import cn.iocoder.yudao.module.ai1.service.agent.AiAgentService;
import cn.iocoder.yudao.module.ai1.service.memory.AiMemoryTool;
import cn.iocoder.yudao.module.ai1.service.model.AiModelService;
import cn.iocoder.yudao.module.ai1.service.requestlog.AiRequestLogService;
import cn.iocoder.yudao.module.ai1.service.requestlog.AiRequestLogServiceImpl;
import cn.iocoder.yudao.module.ai1.service.requestlog.dto.AiRequestLogCreateReqDTO;
import cn.iocoder.yudao.module.ai1.hook.AiAgentHookChain;
import cn.iocoder.yudao.module.ai1.service.hook.AiHookService;
import cn.iocoder.yudao.module.ai1.service.safety.AiSensitiveWordConfigService;
import cn.iocoder.yudao.module.ai1.service.sandbox.AiSandboxInstanceService;
import cn.iocoder.yudao.module.ai1.service.session.AiSessionMessageService;
import cn.iocoder.yudao.module.ai1.service.session.AiSessionService;
import cn.iocoder.yudao.module.ai1.service.session.bo.AiSessionSubAgentChainBO;
import cn.iocoder.yudao.module.ai1.service.session.runtime.AiSessionStreamContractScenario.Actual;
import cn.iocoder.yudao.module.ai1.service.session.runtime.AiSessionStreamContractScenario.RequestMessage;
import cn.iocoder.yudao.module.ai1.service.session.runtime.AiSessionStreamContractScenario.RequestToolCall;
import cn.iocoder.yudao.module.ai1.service.session.runtime.AiSessionStreamContractScenario.Round;
import cn.iocoder.yudao.module.ai1.tool.AiAgentTool;
import cn.iocoder.yudao.module.ai1.tool.AiToolDefinition;
import cn.iocoder.yudao.module.ai1.tool.AiToolProvider;
import cn.iocoder.yudao.module.ai1.tool.ask.AiAskQuestionToolProvider;
import cn.iocoder.yudao.module.ai1.tool.todo.AiTodoWriteNativeTool;
import com.fasterxml.jackson.databind.JsonNode;
import com.google.common.collect.ImmutableList;
import io.agentscope.core.message.ContentBlock;
import io.agentscope.core.message.Msg;
import io.agentscope.core.message.MsgRole;
import io.agentscope.core.message.TextBlock;
import io.agentscope.core.message.ThinkingBlock;
import io.agentscope.core.message.ToolResultBlock;
import io.agentscope.core.message.ToolUseBlock;
import io.agentscope.core.model.ChatResponse;
import io.agentscope.core.model.ChatUsage;
import io.agentscope.core.model.GenerateOptions;
import io.agentscope.core.model.Model;
import io.agentscope.core.model.ToolSchema;
import io.agentscope.core.tool.AgentTool;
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
import reactor.core.publisher.Flux;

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
 * 会话流式回复的契约测试（AgentScope 实现）：按 {@link AiSessionStreamContractScenario} 的场景文件驱动一次生成，
 * 比对模型请求、SSE 事件、落库消息、请求日志
 *
 * 场景文件与期望值是三个制品共用的契约，由 Spring AI 制品里的同名测试录制；本类只换脚本化假模型，只比对、不录制
 *
 * @author 芋道源码
 */
public class AiSessionStreamContractTest extends BaseMockitoUnitTest {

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
    @Mock
    private AiHookService hookService;
    /** 原生 todo_write 由 HarnessAgent 内置提供；契约场景不涉及任务清单，mock 默认未启用 */
    @Mock
    private AiTodoWriteNativeTool todoWriteNativeTool;

    @BeforeEach
    public void setUp() {
        ReflectionTestUtils.setField(runtime, "running", true);
        // 默认：Agent 没有选用 Hook
        lenient().when(hookService.buildAgentHookChain(any(), any(), any(), any())).thenReturn(AiAgentHookChain.EMPTY);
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
        lenient().when(sessionMessageService.updateGeneratingAssistantMessage(any())).thenReturn(true);
        lenient().when(sessionService.getSubAgentChain(any())).thenReturn(new AiSessionSubAgentChainBO().setDepth(0).setRootSessionId(SESSION_ID));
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

    // ========== 引擎适配：工具、假模型、请求规整 ==========

    private List<AiToolProvider> buildToolProviders(AiSessionStreamContractScenario scenario, Actual actual) {
        List<AiToolProvider> providers = new ArrayList<>();
        if (CollUtil.isNotEmpty(scenario.getTools())) {
            providers.add(context -> {
                List<AgentTool> callbacks = new ArrayList<>();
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

    private static AgentTool buildToolCallback(AiSessionStreamContractScenario.Tool tool, Actual actual) {
        AiToolDefinition definition = AiToolDefinition.builder().name(tool.getName())
                .description(tool.getDescription()).inputSchema(tool.getInputSchema()).build();
        return new AiAgentTool() {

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
    private static class ScriptedModel implements Model {

        private final AiSessionStreamContractScenario scenario;
        private final Actual actual;
        private final AtomicInteger requestIndex = new AtomicInteger();

        private ScriptedModel(AiSessionStreamContractScenario scenario, Actual actual) {
            this.scenario = scenario;
            this.actual = actual;
        }

        @Override
        public Flux<ChatResponse> stream(List<Msg> messages, List<ToolSchema> tools, GenerateOptions options) {
            return Flux.defer(() -> {
                actual.getRequests().add(buildRequestMessages(messages));
                actual.getRequestTools().add(buildRequestTools(tools));
                int index = requestIndex.getAndIncrement();
                if (index >= scenario.getRounds().size()) {
                    return Flux.error(new IllegalStateException("契约场景没有第 " + (index + 1) + " 轮模型输出"));
                }
                return buildRound(scenario.getRounds().get(index));
            });
        }

        @Override
        public String getModelName() {
            return "gpt-4o";
        }

    }

    private static Flux<ChatResponse> buildRound(Round round) {
        List<ChatResponse> chunks = new ArrayList<>();
        for (String reasoning : round.getReasoning()) {
            chunks.add(ChatResponse.builder().content(ImmutableList.of(ThinkingBlock.builder().thinking(reasoning).build())).build());
        }
        for (String text : round.getText()) {
            chunks.add(ChatResponse.builder().content(ImmutableList.of(TextBlock.builder().text(text).build())).build());
        }
        // 最后一个 chunk：工具调用与用量
        List<ContentBlock> toolCalls = new ArrayList<>();
        round.getToolCalls().forEach(toolCall -> toolCalls.add(ToolUseBlock.builder().id(toolCall.getId())
                .name(toolCall.getName()).content(toolCall.getArguments()).build()));
        ChatResponse.Builder last = ChatResponse.builder().content(toolCalls);
        if (round.getInputTokens() != null || round.getOutputTokens() != null) {
            last.usage(ChatUsage.builder()
                    .inputTokens(round.getInputTokens() != null ? round.getInputTokens().intValue() : 0)
                    .outputTokens(round.getOutputTokens() != null ? round.getOutputTokens().intValue() : 0).build());
        }
        chunks.add(last.build());
        Flux<ChatResponse> flux = Flux.fromIterable(chunks);
        return round.getError() != null ? flux.concatWith(Flux.error(new IllegalStateException(round.getError()))) : flux;
    }

    private static List<RequestMessage> buildRequestMessages(List<Msg> requestMessages) {
        List<RequestMessage> messages = new ArrayList<>();
        for (Msg message : requestMessages) {
            if (message.getRole() == MsgRole.SYSTEM) {
                messages.add(new RequestMessage().setRole("system").setText(getText(message.getContent())));
            } else if (message.getRole() == MsgRole.USER) {
                messages.add(new RequestMessage().setRole("user").setText(getText(message.getContent())));
            } else if (message.getRole() == MsgRole.ASSISTANT) {
                RequestMessage item = new RequestMessage().setRole("assistant")
                        .setText(StrUtil.emptyToNull(getText(message.getContent())));
                List<ToolUseBlock> toolUses = message.getContentBlocks(ToolUseBlock.class);
                if (CollUtil.isNotEmpty(toolUses)) {
                    List<RequestToolCall> toolCalls = new ArrayList<>();
                    toolUses.forEach(toolUse -> toolCalls.add(new RequestToolCall()
                            .setCallId(toolUse.getId()).setName(toolUse.getName()).setArguments(toolUse.getContent())));
                    item.setToolCalls(toolCalls);
                }
                messages.add(item);
            } else if (message.getRole() == MsgRole.TOOL) {
                // 一条 tool 消息可能带多个结果：按结果拆成多条，与其它制品「一个结果一条消息」的形态对齐
                message.getContentBlocks(ToolResultBlock.class).forEach(result -> messages.add(new RequestMessage().setRole("tool")
                        .setToolCallId(result.getId()).setToolName(result.getName()).setText(getText(result.getOutput()))));
            }
        }
        return messages;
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

    private static List<String> buildRequestTools(List<ToolSchema> tools) {
        List<String> names = new ArrayList<>();
        if (tools != null) {
            tools.forEach(tool -> names.add(tool.getName()));
        }
        Collections.sort(names);
        return names;
    }

    // ========== 结果采集：与引擎无关 ==========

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
