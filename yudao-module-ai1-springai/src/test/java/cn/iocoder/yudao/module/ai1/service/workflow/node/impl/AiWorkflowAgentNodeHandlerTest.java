package cn.iocoder.yudao.module.ai1.service.workflow.node.impl;

import cn.hutool.core.util.ReflectUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.ai1.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.model.AiModelDO;
import cn.iocoder.yudao.module.ai1.framework.ai.config.YudaoAiProperties;
import cn.iocoder.yudao.module.ai1.framework.ai.core.webserch.AiWebFetchResponse;
import cn.iocoder.yudao.module.ai1.framework.ai.core.webserch.AiWebSearchClient;
import cn.iocoder.yudao.module.ai1.framework.ai.core.webserch.AiWebSearchResponse;
import cn.iocoder.yudao.module.ai1.service.agent.AiAgentService;
import cn.iocoder.yudao.module.ai1.service.model.AiModelService;
import cn.iocoder.yudao.module.ai1.service.requestlog.AiRequestLogService;
import cn.iocoder.yudao.module.ai1.service.requestlog.dto.AiRequestLogCreateReqDTO;
import cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowRunGraph;
import cn.iocoder.yudao.module.ai1.service.workflow.node.AiWorkflowNodeContext;
import cn.iocoder.yudao.module.ai1.service.workflow.node.AiWorkflowNodeResult;
import cn.iocoder.yudao.module.ai1.tool.AiToolContext;
import cn.iocoder.yudao.module.ai1.tool.knowledge.AiKnowledgeSearchToolProvider;
import cn.iocoder.yudao.module.ai1.tool.mcp.AiMcpToolProvider;
import cn.iocoder.yudao.module.ai1.tool.mcp.AiMcpToolSearchAdvisor;
import cn.iocoder.yudao.module.ai1.tool.skill.AiSkillToolProvider;
import cn.iocoder.yudao.module.ai1.tool.websearch.AiWebSearchToolProvider;
import com.alibaba.fastjson2.JSONObject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.ai.tool.function.FunctionToolCallback;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.AGENT_DISABLE;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.AGENT_NOT_ACCESSIBLE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * {@link AiWorkflowAgentNodeHandler} 的单元测试：按发起用户复核 Agent 可用、使用 Agent 配置单次回答、工具按发起用户装配并限次、
 * 工具循环的轮数兜底，按 Agent 联网开关装配联网搜索并经工具循环执行，需要用户确认的工具不提供
 *
 * @author 芋道源码
 */
public class AiWorkflowAgentNodeHandlerTest extends BaseMockitoUnitTest {

    @InjectMocks
    private AiWorkflowAgentNodeHandler handler;

    @Mock
    private AiAgentService agentService;
    @Mock
    private AiModelService modelService;
    @Mock
    private AiRequestLogService requestLogService;
    @Mock
    private YudaoAiProperties aiProperties;
    @Mock
    private AiKnowledgeSearchToolProvider knowledgeSearchToolProvider;
    @Mock
    private AiMcpToolProvider mcpToolProvider;
    @Mock
    private AiSkillToolProvider skillToolProvider;
    @Mock
    private AiWebSearchToolProvider webSearchToolProvider;

    @BeforeEach
    public void setUp() {
        lenient().when(aiProperties.getSession()).thenReturn(new YudaoAiProperties.Session());
    }

    @Test
    public void testExecute_success() {
        // mock 方法：Agent 有系统指令、温度，模型可用；MCP 提供一个工具
        AiAgentDO agent = AiAgentDO.builder().id(10L).name("客服").userId(1L).status(CommonStatusEnum.ENABLE.getStatus()).webSearchEnabled(false)
                .systemPrompt("你是客服").providerId(2L).modelId(3L).temperature(0.3).maxTokens(512).build();
        when(agentService.validateAgentUsable(10L, 1L)).thenReturn(agent);
        AiModelDO model = AiModelDO.builder().id(3L).platform("OPENAI").model("gpt-4o-mini").maxOutputTokens(256).build();
        when(modelService.validateChatModel(2L, 3L)).thenReturn(model);
        ChatModel chatModel = mockChatModel();
        when(modelService.getChatModel(3L)).thenReturn(chatModel);
        when(chatModel.call(any(Prompt.class))).thenReturn(new ChatResponse(Collections.singletonList(new Generation(new AssistantMessage("您好")))));
        when(requestLogService.buildCreateReqDTO(any(), eq(1L), any(), eq(100L), eq(model))).thenReturn(new AiRequestLogCreateReqDTO());
        ToolCallback mcpTool = mock(ToolCallback.class);
        lenient().when(mcpTool.getToolDefinition()).thenReturn(ToolDefinition.builder().name("mcp_search").description("d").inputSchema("{}").build());
        when(mcpToolProvider.getToolCallbacks(any())).thenReturn(Collections.singletonList(mcpTool));
        // 技能提供方装配失败：跳过、不重试，记录在输入快照
        when(skillToolProvider.getToolCallbacks(any())).thenThrow(new IllegalStateException("技能服务不可用"));
        AiWorkflowNodeContext context = context("{\"agentId\":10,\"prompt\":\"问题：{{start.question}}\"}", 1L);

        // 调用
        Map<String, Object> inputs = handler.buildInputs(context);
        AiWorkflowNodeResult result = handler.execute(context, inputs);
        // 断言：输出
        assertEquals("您好", result.getOutputs().get("text"));
        assertTrue(result.getOutputs().get("usage") instanceof Map);
        assertEquals(Collections.singletonList("mcp_search"), result.getInputs().get("tools"));
        assertEquals(1, ((List<?>) result.getInputs().get("skippedToolProviders")).size());
        // 断言：Prompt 使用 Agent 的系统指令与渲染后的输入
        ArgumentCaptor<Prompt> promptCaptor = ArgumentCaptor.forClass(Prompt.class);
        verify(chatModel).call(promptCaptor.capture());
        Prompt prompt = promptCaptor.getValue();
        assertEquals("你是客服", prompt.getSystemMessage().getText());
        assertEquals("问题：退货", prompt.getUserMessage().getText());
        assertEquals(0.3, prompt.getOptions().getTemperature());
        assertEquals(256, prompt.getOptions().getMaxTokens()); // 取 Agent 与模型上限的较小值
        // 断言：工具按发起用户装配，没有会话
        ArgumentCaptor<AiToolContext> toolContextCaptor = ArgumentCaptor.forClass(AiToolContext.class);
        verify(knowledgeSearchToolProvider).getToolCallbacks(toolContextCaptor.capture());
        AiToolContext toolContext = toolContextCaptor.getValue();
        assertEquals(1L, toolContext.getUserId());
        assertEquals(1L, toolContext.getTenantId());
        assertEquals(agent, toolContext.getAgent());
        assertNull(toolContext.getSessionId());
        assertNull(toolContext.getSandbox());
        assertFalse(toolContext.isWebSearch()); // Agent 未开启联网
        verify(skillToolProvider).getToolCallbacks(any());
        verify(webSearchToolProvider).getToolCallbacks(any());
        verify(agentService).validateAgentUsable(10L, 1L);
    }

    @Test
    public void testExecute_confirmToolNotProvided() {
        // mock 方法：Agent 与模型可用；模型调用普通工具一次后回答
        mockAgent(false);
        ChatModel chatModel = mockChatModel();
        when(modelService.getChatModel(3L)).thenReturn(chatModel);
        AssistantMessage toolCall = AssistantMessage.builder().content("").toolCalls(Collections.singletonList(
                new AssistantMessage.ToolCall("call_1", "function", "mcp_search", "{}"))).build();
        when(chatModel.call(any(Prompt.class)))
                .thenReturn(new ChatResponse(Collections.singletonList(new Generation(toolCall))))
                .thenReturn(new ChatResponse(Collections.singletonList(new Generation(new AssistantMessage("已查到")))));
        // mock 方法：MCP 提供一个普通工具和一个需要用户确认的工具，后者登记到 confirmToolNames
        AtomicInteger mcpCallCount = new AtomicInteger();
        Function<Map<String, Object>, String> mcpFunction = arguments -> "订单 " + mcpCallCount.incrementAndGet();
        ToolCallback mcpTool = FunctionToolCallback.builder("mcp_search", mcpFunction).description("d")
                .inputType(Map.class).inputSchema("{\"type\":\"object\",\"properties\":{}}").build();
        ToolCallback confirmTool = mock(ToolCallback.class);
        when(confirmTool.getToolDefinition()).thenReturn(ToolDefinition.builder().name("mcp_delete").description("d").inputSchema("{}").build());
        when(mcpToolProvider.getToolCallbacks(any())).thenAnswer(invocation -> {
            ((AiToolContext) invocation.getArgument(0)).getConfirmToolNames().add("mcp_delete");
            return Arrays.asList(mcpTool, confirmTool);
        });
        AiWorkflowNodeContext context = context("{\"agentId\":10,\"prompt\":\"hi\"}", 1L);

        // 调用
        AiWorkflowNodeResult result = handler.execute(context, handler.buildInputs(context));
        // 断言：需要确认的工具不提供给模型，普通工具照常执行
        assertEquals("已查到", result.getOutputs().get("text"));
        assertEquals(Collections.singletonList("mcp_search"), result.getInputs().get("tools"));
        assertEquals(1, mcpCallCount.get());
        verify(confirmTool, never()).call(any(), any());
        ArgumentCaptor<Prompt> promptCaptor = ArgumentCaptor.forClass(Prompt.class);
        verify(chatModel, times(2)).call(promptCaptor.capture());
        List<Message> secondMessages = promptCaptor.getAllValues().get(1).getInstructions();
        // FunctionToolCallback 默认把返回值序列化为 JSON，String 结果带引号
        assertEquals("\"订单 1\"", ((ToolResponseMessage) secondMessages.get(secondMessages.size() - 1)).getResponses().get(0).responseData());
    }

    @Test
    public void testExecute_mcpToolSearch() {
        // mock 方法：Agent 与模型可用；MCP 工具延迟加载，模型先检索、再调用检索到的工具、最后回答
        mockAgent(false);
        ChatModel chatModel = mockChatModel();
        when(modelService.getChatModel(3L)).thenReturn(chatModel);
        AssistantMessage searchCall = AssistantMessage.builder().content("").toolCalls(Collections.singletonList(
                new AssistantMessage.ToolCall("call_1", "function", AiMcpToolSearchAdvisor.TOOL_SEARCH_NAME, "{\"query\":\"order\"}"))).build();
        AssistantMessage orderCall = AssistantMessage.builder().content("").toolCalls(Collections.singletonList(
                new AssistantMessage.ToolCall("call_2", "function", "mcp_order", "{}"))).build();
        when(chatModel.call(any(Prompt.class)))
                .thenReturn(new ChatResponse(Collections.singletonList(new Generation(searchCall))))
                .thenReturn(new ChatResponse(Collections.singletonList(new Generation(orderCall))))
                .thenReturn(new ChatResponse(Collections.singletonList(new Generation(new AssistantMessage("已发货")))));
        AtomicInteger orderCallCount = new AtomicInteger();
        Function<Map<String, Object>, String> orderFunction = arguments -> "订单 " + orderCallCount.incrementAndGet();
        ToolCallback orderTool = FunctionToolCallback.builder("mcp_order", orderFunction).description("Query order")
                .inputType(Map.class).inputSchema("{\"type\":\"object\",\"properties\":{}}").build();
        ToolCallback weatherTool = FunctionToolCallback.builder("mcp_weather", orderFunction).description("Query weather")
                .inputType(Map.class).inputSchema("{\"type\":\"object\",\"properties\":{}}").build();
        when(mcpToolProvider.getToolCallbacks(any())).thenAnswer(invocation -> {
            ((AiToolContext) invocation.getArgument(0)).getDeferredToolNames().addAll(Arrays.asList("mcp_order", "mcp_weather"));
            return Arrays.asList(orderTool, weatherTool);
        });
        AiWorkflowNodeContext context = context("{\"agentId\":10,\"prompt\":\"hi\"}", 1L);

        // 调用
        AiWorkflowNodeResult result = handler.execute(context, handler.buildInputs(context));
        // 断言：输出为最终回答，订单工具只执行一次；输入快照记录装配的工具
        assertEquals("已发货", result.getOutputs().get("text"));
        assertEquals(1, orderCallCount.get());
        assertEquals(Arrays.asList("mcp_order", "mcp_weather"), result.getInputs().get("tools"));
        // 断言：第一次只发检索工具，检索后加入订单工具
        ArgumentCaptor<Prompt> promptCaptor = ArgumentCaptor.forClass(Prompt.class);
        verify(chatModel, times(3)).call(promptCaptor.capture());
        assertEquals(Collections.singletonList(AiMcpToolSearchAdvisor.TOOL_SEARCH_NAME), getToolNames(promptCaptor.getAllValues().get(0)));
        assertEquals(Arrays.asList(AiMcpToolSearchAdvisor.TOOL_SEARCH_NAME, "mcp_order"), getToolNames(promptCaptor.getAllValues().get(1)));
    }

    private static List<String> getToolNames(Prompt prompt) {
        List<String> names = new ArrayList<>();
        for (ToolCallback callback : ((ToolCallingChatOptions) prompt.getOptions()).getToolCallbacks()) {
            names.add(callback.getToolDefinition().name());
        }
        return names;
    }

    @Test
    public void testExecute_webSearch() {
        // mock 方法：Agent 开启联网，全局联网搜索客户端可用（支持读取网页）；模型先调用 web_search，再基于结果回答
        AiWebSearchClient webSearchClient = mock(AiWebSearchClient.class);
        when(webSearchClient.isFetchSupported()).thenReturn(true);
        AiWebSearchResponse.WebPage page = new AiWebSearchResponse.WebPage();
        page.setTitle("退货政策");
        page.setUrl("https://example.com/return");
        page.setSummary("七天无理由退货");
        AiWebSearchResponse searchResponse = new AiWebSearchResponse();
        searchResponse.setLists(Collections.singletonList(page));
        when(webSearchClient.search(any())).thenReturn(searchResponse);
        useWebSearchToolProvider(webSearchClient);
        AiAgentDO agent = mockAgent(true);
        ChatModel chatModel = mockChatModel();
        when(modelService.getChatModel(3L)).thenReturn(chatModel);
        AssistantMessage toolCall = AssistantMessage.builder().content("").toolCalls(Collections.singletonList(
                new AssistantMessage.ToolCall("call_1", "function", "web_search", "{\"query\":\"退货政策 2026\"}"))).build();
        when(chatModel.call(any(Prompt.class)))
                .thenReturn(new ChatResponse(Collections.singletonList(new Generation(toolCall))))
                .thenReturn(new ChatResponse(Collections.singletonList(new Generation(
                        new AssistantMessage("支持七天无理由退货，见 [退货政策](https://example.com/return)")))));
        AiWorkflowNodeContext context = context("{\"agentId\":10,\"prompt\":\"问题：{{start.question}}\"}", 1L);

        // 调用
        AiWorkflowNodeResult result = handler.execute(context, handler.buildInputs(context));
        // 断言：输出结构不变，为最终回答；输入快照记录装配的联网工具
        assertEquals("支持七天无理由退货，见 [退货政策](https://example.com/return)", result.getOutputs().get("text"));
        assertEquals(Arrays.asList("text", "usage"), new ArrayList<>(result.getOutputs().keySet()));
        assertEquals(Arrays.asList("web_search", "web_fetch"), result.getInputs().get("tools"));
        // 断言：工具循环。第一次请求带联网规则；工具真实执行一次，结果（含来源链接）交回模型
        ArgumentCaptor<Prompt> promptCaptor = ArgumentCaptor.forClass(Prompt.class);
        verify(chatModel, times(2)).call(promptCaptor.capture());
        assertTrue(promptCaptor.getAllValues().get(0).getSystemMessage().getText().contains("## 联网搜索"));
        verify(webSearchClient).search(any());
        List<Message> secondMessages = promptCaptor.getAllValues().get(1).getInstructions();
        ToolResponseMessage toolResponse = (ToolResponseMessage) secondMessages.get(secondMessages.size() - 1);
        assertEquals("call_1", toolResponse.getResponses().get(0).id());
        assertEquals("web_search", toolResponse.getResponses().get(0).name());
        assertTrue(toolResponse.getResponses().get(0).responseData().contains("[退货政策](https://example.com/return)"),
                toolResponse.getResponses().get(0).responseData());
    }

    @Test
    public void testExecute_webFetch() {
        // mock 方法：Agent 开启联网；模型调用 web_fetch 读取网页，没有会话、不登记结构化引用时也能正常返回
        AiWebSearchClient webSearchClient = mock(AiWebSearchClient.class);
        when(webSearchClient.isFetchSupported()).thenReturn(true);
        AiWebFetchResponse fetchResponse = new AiWebFetchResponse();
        fetchResponse.setTitle("退货政策");
        fetchResponse.setContent("七天无理由退货，运费由买家承担");
        when(webSearchClient.fetch("https://example.com/return")).thenReturn(fetchResponse);
        useWebSearchToolProvider(webSearchClient);
        mockAgent(true);
        ChatModel chatModel = mockChatModel();
        when(modelService.getChatModel(3L)).thenReturn(chatModel);
        AssistantMessage toolCall = AssistantMessage.builder().content("").toolCalls(Collections.singletonList(
                new AssistantMessage.ToolCall("call_1", "function", "web_fetch", "{\"url\":\"https://example.com/return\"}"))).build();
        when(chatModel.call(any(Prompt.class)))
                .thenReturn(new ChatResponse(Collections.singletonList(new Generation(toolCall))))
                .thenReturn(new ChatResponse(Collections.singletonList(new Generation(new AssistantMessage("运费由买家承担")))));
        AiWorkflowNodeContext context = context("{\"agentId\":10,\"prompt\":\"hi\"}", 1L);

        // 调用
        AiWorkflowNodeResult result = handler.execute(context, handler.buildInputs(context));
        // 断言
        assertEquals("运费由买家承担", result.getOutputs().get("text"));
        ArgumentCaptor<Prompt> promptCaptor = ArgumentCaptor.forClass(Prompt.class);
        verify(chatModel, times(2)).call(promptCaptor.capture());
        List<Message> secondMessages = promptCaptor.getAllValues().get(1).getInstructions();
        String responseData = ((ToolResponseMessage) secondMessages.get(secondMessages.size() - 1)).getResponses().get(0).responseData();
        assertTrue(responseData.contains("七天无理由退货，运费由买家承担"), responseData);
        assertTrue(responseData.contains("[退货政策](https://example.com/return)"), responseData);
    }

    @Test
    public void testExecute_webSearchDisabled() {
        // mock 方法：全局客户端可用，但 Agent 未开启联网
        AiWebSearchClient webSearchClient = mock(AiWebSearchClient.class);
        useWebSearchToolProvider(webSearchClient);
        mockAgent(false);
        ChatModel chatModel = mockChatModel();
        when(modelService.getChatModel(3L)).thenReturn(chatModel);
        when(chatModel.call(any(Prompt.class))).thenReturn(new ChatResponse(Collections.singletonList(new Generation(new AssistantMessage("您好")))));
        AiWorkflowNodeContext context = context("{\"agentId\":10,\"prompt\":\"hi\"}", 1L);

        // 调用
        AiWorkflowNodeResult result = handler.execute(context, handler.buildInputs(context));
        // 断言：不装配联网工具，不追加联网规则，不访问客户端
        assertEquals("您好", result.getOutputs().get("text"));
        assertEquals(Collections.emptyList(), result.getInputs().get("tools"));
        ArgumentCaptor<Prompt> promptCaptor = ArgumentCaptor.forClass(Prompt.class);
        verify(chatModel).call(promptCaptor.capture());
        assertFalse(promptCaptor.getValue().getSystemMessage().getText().contains("## 联网搜索"));
        verifyNoInteractions(webSearchClient);
    }

    @Test
    public void testExecute_agentDisabled() {
        when(agentService.validateAgentUsable(10L, 1L)).thenThrow(exception(AGENT_DISABLE, "客服"));
        AiWorkflowNodeContext context = context("{\"agentId\":10,\"prompt\":\"hi\"}", 1L);
        ServiceException exception = assertThrows(ServiceException.class, () -> handler.execute(context, handler.buildInputs(context)));
        assertEquals(AGENT_DISABLE.getCode(), exception.getCode());
        verify(modelService, never()).validateChatModel(any(), anyLong());
    }

    @Test
    public void testExecute_agentNotAccessible() {
        // 他人私有、无 Agent 管理权限：由 validateAgentUsable 按发起用户判定
        when(agentService.validateAgentUsable(10L, 2L)).thenThrow(exception(AGENT_NOT_ACCESSIBLE, "他人的 Agent"));
        AiWorkflowNodeContext context = context("{\"agentId\":10,\"prompt\":\"hi\"}", 2L);
        ServiceException exception = assertThrows(ServiceException.class, () -> handler.execute(context, handler.buildInputs(context)));
        assertEquals(AGENT_NOT_ACCESSIBLE.getCode(), exception.getCode());
        verify(modelService, never()).getChatModel(anyLong());
    }

    @Test
    public void testExecute_noUser() {
        // 没有发起用户：即使是公开 Agent 也不允许
        AiWorkflowNodeContext context = context("{\"agentId\":10,\"prompt\":\"hi\"}", null);
        ServiceException exception = assertThrows(ServiceException.class, () -> handler.execute(context, handler.buildInputs(context)));
        assertEquals(AGENT_NOT_ACCESSIBLE.getCode(), exception.getCode());
        verify(agentService, never()).validateAgentUsable(any(), any());
    }

    @Test
    public void testExecute_toolLimitThenAnswer() {
        // mock 方法：工具调用上限 1 次；模型请求两次工具，第二次得到「已达上限」的提示后正常回答
        useMaxCallsPerReply(1);
        mockAgent(false);
        ChatModel chatModel = mockChatModel();
        when(modelService.getChatModel(3L)).thenReturn(chatModel);
        ChatResponse toolCallResponse = toolCallResponse("mcp_search");
        when(chatModel.call(any(Prompt.class))).thenReturn(toolCallResponse).thenReturn(toolCallResponse)
                .thenReturn(new ChatResponse(Collections.singletonList(new Generation(new AssistantMessage("基于已有信息回答")))));
        AtomicInteger mcpCallCount = mockMcpSearchTool();
        AiWorkflowNodeContext context = context("{\"agentId\":10,\"prompt\":\"hi\"}", 1L);

        // 调用
        AiWorkflowNodeResult result = handler.execute(context, handler.buildInputs(context));
        // 断言：原工具只执行 1 次，超出的调用收到提示，模型随后的回答作为输出
        assertEquals("基于已有信息回答", result.getOutputs().get("text"));
        assertEquals(1, mcpCallCount.get());
        ArgumentCaptor<Prompt> promptCaptor = ArgumentCaptor.forClass(Prompt.class);
        verify(chatModel, times(3)).call(promptCaptor.capture());
        List<Message> lastMessages = promptCaptor.getAllValues().get(2).getInstructions();
        assertTrue(((ToolResponseMessage) lastMessages.get(lastMessages.size() - 1)).getResponses().get(0)
                .responseData().contains("已达上限（1 次）"));
    }

    @Test
    public void testExecute_toolLoopRoundLimit() {
        // mock 方法：工具调用上限 2 次；模型忽略「已达上限」的提示，每一轮都请求工具
        useMaxCallsPerReply(2);
        mockAgent(false);
        ChatModel chatModel = mockChatModel();
        when(modelService.getChatModel(3L)).thenReturn(chatModel);
        when(chatModel.call(any(Prompt.class))).thenReturn(toolCallResponse("mcp_search"));
        AtomicInteger mcpCallCount = mockMcpSearchTool();
        AiWorkflowNodeContext context = context("{\"agentId\":10,\"prompt\":\"hi\"}", 1L);

        // 调用
        AiWorkflowNodeResult result = handler.execute(context, handler.buildInputs(context));
        // 断言：第 2 * 2 + 8 = 12 轮结束循环，不再执行工具，以这一轮的回复作为结果
        verify(chatModel, times(12)).call(any(Prompt.class));
        assertEquals(2, mcpCallCount.get());
        assertEquals("", result.getOutputs().get("text"));
    }

    @Test
    public void testExecute_mcpToolSearchRoundLimit() {
        // mock 方法：工具调用上限 2 次；MCP 工具延迟加载，模型忽略「已达上限」的提示，每一轮都请求检索工具
        useMaxCallsPerReply(2);
        mockAgent(false);
        ChatModel chatModel = mockChatModel();
        when(modelService.getChatModel(3L)).thenReturn(chatModel);
        AssistantMessage searchCall = AssistantMessage.builder().content("").toolCalls(Collections.singletonList(
                new AssistantMessage.ToolCall("call_1", "function", AiMcpToolSearchAdvisor.TOOL_SEARCH_NAME, "{\"query\":\"order\"}"))).build();
        when(chatModel.call(any(Prompt.class))).thenReturn(new ChatResponse(Collections.singletonList(new Generation(searchCall))));
        ToolCallback orderTool = FunctionToolCallback.builder("mcp_order", (Function<Map<String, Object>, String>) arguments -> "订单")
                .description("Query order").inputType(Map.class).inputSchema("{\"type\":\"object\",\"properties\":{}}").build();
        when(mcpToolProvider.getToolCallbacks(any())).thenAnswer(invocation -> {
            ((AiToolContext) invocation.getArgument(0)).getDeferredToolNames().add("mcp_order");
            return Collections.singletonList(orderTool);
        });
        AiWorkflowNodeContext context = context("{\"agentId\":10,\"prompt\":\"hi\"}", 1L);

        // 调用
        AiWorkflowNodeResult result = handler.execute(context, handler.buildInputs(context));
        // 断言：延迟加载时轮数兜底同样生效：第 2 * 2 + 8 = 12 轮结束循环，以这一轮的回复作为结果
        ArgumentCaptor<Prompt> promptCaptor = ArgumentCaptor.forClass(Prompt.class);
        verify(chatModel, times(12)).call(promptCaptor.capture());
        assertEquals("", result.getOutputs().get("text"));
        // 断言：检索工具与普通工具一样计入次数上限，超出后收到提示
        List<Message> lastMessages = promptCaptor.getAllValues().get(11).getInstructions();
        assertTrue(((ToolResponseMessage) lastMessages.get(lastMessages.size() - 1)).getResponses().get(0)
                .responseData().contains("已达上限（2 次）"));
    }

    @Test
    public void testLimitedToolCallback() {
        ToolCallback delegate = mock(ToolCallback.class);
        when(delegate.call(any(), any())).thenReturn("ok");
        AtomicInteger callCount = new AtomicInteger();
        AiWorkflowAgentNodeHandler.LimitedToolCallback callback = new AiWorkflowAgentNodeHandler.LimitedToolCallback(delegate, callCount, 2);
        assertEquals("ok", callback.call("{}"));
        assertEquals("ok", callback.call("{}"));
        assertTrue(callback.call("{}").contains("已达上限（2 次）"));
        verify(delegate, times(2)).call(any(), any());
    }

    @Test
    public void testGetTimeoutAndRetries() {
        AiWorkflowRunGraph.Node node = new AiWorkflowRunGraph.Node("agent_1", "agent", null, JSONObject.parseObject("{}"));
        assertEquals(120, handler.getTimeoutSeconds(node));
        assertEquals(300, handler.getTimeoutSeconds(new AiWorkflowRunGraph.Node("agent_1", "agent", null,
                JSONObject.parseObject("{\"timeoutSeconds\":9999}")))); // 按校验器上限归一
        assertEquals(0, handler.getMaxRetries(node)); // 工具可能有副作用，不重试
    }

    /**
     * 设置每次执行的工具调用总次数上限
     */
    private void useMaxCallsPerReply(int maxCallsPerReply) {
        YudaoAiProperties.Session session = new YudaoAiProperties.Session();
        session.getTool().setMaxCallsPerReply(maxCallsPerReply);
        when(aiProperties.getSession()).thenReturn(session);
    }

    /**
     * MCP 提供一个真实执行的 mcp_search 工具
     *
     * @return 工具的执行次数
     */
    private AtomicInteger mockMcpSearchTool() {
        AtomicInteger callCount = new AtomicInteger();
        Function<Map<String, Object>, String> function = arguments -> "订单 " + callCount.incrementAndGet();
        ToolCallback mcpTool = FunctionToolCallback.builder("mcp_search", function).description("d")
                .inputType(Map.class).inputSchema("{\"type\":\"object\",\"properties\":{}}").build();
        when(mcpToolProvider.getToolCallbacks(any())).thenReturn(Collections.singletonList(mcpTool));
        return callCount;
    }

    /**
     * 只请求调用一次指定工具、没有正文的模型响应
     */
    private static ChatResponse toolCallResponse(String toolName) {
        AssistantMessage toolCall = AssistantMessage.builder().content("").toolCalls(Collections.singletonList(
                new AssistantMessage.ToolCall("call_1", "function", toolName, "{}"))).build();
        return new ChatResponse(Collections.singletonList(new Generation(toolCall)));
    }

    /**
     * 使用真实的联网搜索工具提供者，客户端为给定的 mock
     */
    private void useWebSearchToolProvider(AiWebSearchClient webSearchClient) {
        AiWebSearchToolProvider provider = new AiWebSearchToolProvider();
        ReflectUtil.setFieldValue(provider, "webSearchClient", webSearchClient);
        ReflectUtil.setFieldValue(handler, "webSearchToolProvider", provider);
    }

    /**
     * 可用的 Agent（编号 10，发起用户 1）与模型；其它工具提供方不提供工具
     */
    private AiAgentDO mockAgent(boolean webSearchEnabled) {
        AiAgentDO agent = AiAgentDO.builder().id(10L).name("客服").userId(1L).status(CommonStatusEnum.ENABLE.getStatus())
                .systemPrompt("你是客服").providerId(2L).modelId(3L).webSearchEnabled(webSearchEnabled).build();
        when(agentService.validateAgentUsable(10L, 1L)).thenReturn(agent);
        AiModelDO model = AiModelDO.builder().id(3L).platform("OPENAI").model("gpt-4o-mini").build();
        when(modelService.validateChatModel(2L, 3L)).thenReturn(model);
        when(requestLogService.buildCreateReqDTO(any(), eq(1L), any(), eq(100L), eq(model))).thenReturn(new AiRequestLogCreateReqDTO());
        return agent;
    }

    /**
     * 对话模型：ChatClient 以模型的默认选项为底合并本次选项
     */
    private static ChatModel mockChatModel() {
        ChatModel chatModel = mock(ChatModel.class);
        lenient().when(chatModel.getOptions()).thenReturn(OpenAiChatOptions.builder().build());
        return chatModel;
    }

    private static AiWorkflowNodeContext context(String config, Long userId) {
        AiWorkflowRunGraph.Node node = new AiWorkflowRunGraph.Node("agent_1", "agent", null, JSONObject.parseObject(config));
        return new AiWorkflowNodeContext(100L, 1L, userId, node, Collections.<String, Object>singletonMap("start", Collections.singletonMap("question", "退货")));
    }

}
