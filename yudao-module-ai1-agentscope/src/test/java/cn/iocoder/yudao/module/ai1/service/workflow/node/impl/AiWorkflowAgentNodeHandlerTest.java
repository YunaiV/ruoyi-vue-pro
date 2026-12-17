package cn.iocoder.yudao.module.ai1.service.workflow.node.impl;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.ai1.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.model.AiModelDO;
import cn.iocoder.yudao.module.ai1.enums.agent.AiToolChoiceStrategyEnum;
import cn.iocoder.yudao.module.ai1.framework.ai.config.YudaoAiProperties;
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
import cn.iocoder.yudao.module.ai1.tool.skill.AiSkillToolProvider;
import cn.iocoder.yudao.module.ai1.tool.websearch.AiWebSearchToolProvider;
import com.alibaba.fastjson2.JSONObject;
import io.agentscope.core.message.ContentBlock;
import io.agentscope.core.message.Msg;
import io.agentscope.core.message.MsgRole;
import io.agentscope.core.message.TextBlock;
import io.agentscope.core.message.ToolResultBlock;
import io.agentscope.core.message.ToolUseBlock;
import io.agentscope.core.model.ChatResponse;
import io.agentscope.core.model.GenerateOptions;
import io.agentscope.core.model.Model;
import io.agentscope.core.model.ToolChoice;
import io.agentscope.core.model.ToolSchema;
import io.agentscope.core.tool.AgentTool;
import io.agentscope.core.tool.ToolCallParam;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

/**
 * {@link AiWorkflowAgentNodeHandler} 的单元测试：强制工具选择在工具调用次数用完后改为「不使用」，让模型收尾；需要用户确认的工具不提供；
 * 原生工具检索与平台工具共用调用次数
 *
 * @author 芋道源码
 */
public class AiWorkflowAgentNodeHandlerTest extends BaseMockitoUnitTest {

    private static final String TOOL_NAME = "mcp_search";
    private static final String CONFIRM_TOOL_NAME = "mcp_delete";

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

    @Test
    public void testExecute_requiredToolChoice_noneAfterBudgetUsedInSameBatch() {
        // mock 方法：工具调用总次数上限 2 次；Agent 配置为「必须使用」工具
        YudaoAiProperties.Session session = new YudaoAiProperties.Session();
        session.getTool().setMaxCallsPerReply(2);
        when(aiProperties.getSession()).thenReturn(session);
        AiAgentDO agent = AiAgentDO.builder().id(10L).name("客服").userId(1L).status(CommonStatusEnum.ENABLE.getStatus()).webSearchEnabled(false)
                .systemPrompt("你是客服").providerId(2L).modelId(3L)
                .toolChoiceStrategy(AiToolChoiceStrategyEnum.REQUIRED.getStrategy()).build();
        when(agentService.validateAgentUsable(10L, 1L)).thenReturn(agent);
        AiModelDO model = AiModelDO.builder().id(3L).platform("OPENAI").model("gpt-4o-mini").build();
        when(modelService.validateChatModel(2L, 3L)).thenReturn(model);
        // 第一轮在同一批里调用 3 次工具（超出上限 1 次），第二轮给出回答
        ScriptedModel chatModel = new ScriptedModel();
        when(modelService.getChatModel(3L)).thenReturn(chatModel);
        when(requestLogService.buildCreateReqDTO(any(), eq(1L), any(), eq(100L), eq(model)))
                .thenReturn(new AiRequestLogCreateReqDTO());
        CountingTool tool = new CountingTool(TOOL_NAME);
        when(mcpToolProvider.getToolCallbacks(any())).thenReturn(Collections.<AgentTool>singletonList(tool));
        AiWorkflowNodeContext context = context("{\"agentId\":10,\"prompt\":\"查询订单\"}");

        // 调用
        Map<String, Object> inputs = handler.buildInputs(context);
        AiWorkflowNodeResult result = handler.execute(context, inputs);

        // 断言：只执行上限内的 2 次，超出的那次返回上限提示
        assertEquals("已查到订单", result.getOutputs().get("text"));
        assertEquals(2, tool.callCount.get());
        assertEquals(2, chatModel.toolChoices.size());
        // 断言：第一次请求按配置「必须使用」；次数用完后的请求改为「不使用」
        assertInstanceOf(ToolChoice.Required.class, chatModel.toolChoices.get(0));
        assertInstanceOf(ToolChoice.None.class, chatModel.toolChoices.get(1));
        assertTrue(chatModel.secondRequestToolResults.stream().anyMatch(text -> text.contains("工具调用次数已达上限（2 次）")),
                String.valueOf(chatModel.secondRequestToolResults));
    }

    @Test
    public void testExecute_confirmToolNotProvided() {
        // mock 方法：Agent 与模型可用
        when(aiProperties.getSession()).thenReturn(new YudaoAiProperties.Session());
        AiAgentDO agent = AiAgentDO.builder().id(10L).name("客服").userId(1L).status(CommonStatusEnum.ENABLE.getStatus()).webSearchEnabled(false)
                .systemPrompt("你是客服").providerId(2L).modelId(3L).build();
        when(agentService.validateAgentUsable(10L, 1L)).thenReturn(agent);
        AiModelDO model = AiModelDO.builder().id(3L).platform("OPENAI").model("gpt-4o-mini").build();
        when(modelService.validateChatModel(2L, 3L)).thenReturn(model);
        ScriptedModel chatModel = new ScriptedModel();
        when(modelService.getChatModel(3L)).thenReturn(chatModel);
        when(requestLogService.buildCreateReqDTO(any(), eq(1L), any(), eq(100L), eq(model)))
                .thenReturn(new AiRequestLogCreateReqDTO());
        // mock 方法：MCP 提供一个普通工具和一个需要用户确认的工具，后者登记到 confirmToolNames
        CountingTool tool = new CountingTool(TOOL_NAME);
        CountingTool confirmTool = new CountingTool(CONFIRM_TOOL_NAME);
        when(mcpToolProvider.getToolCallbacks(any())).thenAnswer(invocation -> {
            ((AiToolContext) invocation.getArgument(0)).getConfirmToolNames().add(CONFIRM_TOOL_NAME);
            return Arrays.<AgentTool>asList(tool, confirmTool);
        });
        AiWorkflowNodeContext context = context("{\"agentId\":10,\"prompt\":\"查询订单\"}");

        // 调用
        AiWorkflowNodeResult result = handler.execute(context, handler.buildInputs(context));
        // 断言：需要确认的工具不提供给模型，普通工具照常执行
        assertEquals("已查到订单", result.getOutputs().get("text"));
        assertEquals(Collections.singletonList(TOOL_NAME), result.getInputs().get("tools"));
        assertEquals(Collections.singletonList(TOOL_NAME), chatModel.firstRequestToolNames);
        assertEquals(3, tool.callCount.get());
        assertEquals(0, confirmTool.callCount.get());
    }

    @Test
    public void testExecute_toolSearchSharesCallBudget() {
        // mock 方法：工具调用总次数上限 1 次；MCP 工具登记为延迟加载
        YudaoAiProperties.Session session = new YudaoAiProperties.Session();
        session.getTool().setMaxCallsPerReply(1);
        when(aiProperties.getSession()).thenReturn(session);
        AiAgentDO agent = AiAgentDO.builder().id(10L).name("客服").userId(1L).status(CommonStatusEnum.ENABLE.getStatus()).webSearchEnabled(false)
                .systemPrompt("你是客服").providerId(2L).modelId(3L).build();
        when(agentService.validateAgentUsable(10L, 1L)).thenReturn(agent);
        AiModelDO model = AiModelDO.builder().id(3L).platform("OPENAI").model("gpt-4o-mini").build();
        when(modelService.validateChatModel(2L, 3L)).thenReturn(model);
        // 第一轮检索工具，第二轮调用检索到的工具，第三轮回答
        Map<String, Object> query = new HashMap<>();
        query.put("query", TOOL_NAME);
        SearchModel chatModel = new SearchModel(
                ToolUseBlock.builder().id("call_1").name("tool_search").input(query).content("{\"query\":\"" + TOOL_NAME + "\"}").build(),
                ToolUseBlock.builder().id("call_2").name(TOOL_NAME).input(new HashMap<String, Object>()).content("{}").build());
        when(modelService.getChatModel(3L)).thenReturn(chatModel);
        when(requestLogService.buildCreateReqDTO(any(), eq(1L), any(), eq(100L), eq(model)))
                .thenReturn(new AiRequestLogCreateReqDTO());
        CountingTool tool = new CountingTool(TOOL_NAME);
        when(mcpToolProvider.getToolCallbacks(any())).thenAnswer(invocation -> {
            ((AiToolContext) invocation.getArgument(0)).getDeferredToolNames().add(TOOL_NAME);
            return Collections.<AgentTool>singletonList(tool);
        });
        AiWorkflowNodeContext context = context("{\"agentId\":10,\"prompt\":\"查询订单\"}");

        // 调用
        AiWorkflowNodeResult result = handler.execute(context, handler.buildInputs(context));

        // 断言：首次请求只有检索工具，检索后工具可见
        assertEquals("已查到订单", result.getOutputs().get("text"));
        assertEquals(Collections.singletonList("tool_search"), chatModel.toolNames.get(0));
        assertTrue(chatModel.toolNames.get(1).contains(TOOL_NAME), String.valueOf(chatModel.toolNames.get(1)));
        // 断言：检索计入节点的调用次数，之后的工具调用超出上限、不执行
        assertEquals(0, tool.callCount.get());
        assertTrue(chatModel.toolResults.get(1).contains("工具调用次数已达上限（1 次）"), String.valueOf(chatModel.toolResults));
    }

    private static AiWorkflowNodeContext context(String config) {
        AiWorkflowRunGraph.Node node = new AiWorkflowRunGraph.Node("agent_1", "agent", null, JSONObject.parseObject(config));
        return new AiWorkflowNodeContext(100L, 1L, 1L, node, new HashMap<>());
    }

    /**
     * 脚本化假模型：记录每次请求的 tool_choice、第一次请求下发的工具名；第一轮返回同一批 3 个工具调用，之后返回文本
     */
    private static class ScriptedModel implements Model {

        private final List<ToolChoice> toolChoices = new ArrayList<>();
        private final List<String> firstRequestToolNames = new ArrayList<>();
        private final List<String> secondRequestToolResults = new ArrayList<>();

        @Override
        public Flux<ChatResponse> stream(List<Msg> messages, List<ToolSchema> tools, GenerateOptions options) {
            return Flux.defer(() -> {
                toolChoices.add(options != null ? options.getToolChoice() : null);
                if (toolChoices.size() == 1) {
                    tools.forEach(tool -> firstRequestToolNames.add(tool.getName()));
                    List<ContentBlock> toolCalls = new ArrayList<>();
                    for (int i = 1; i <= 3; i++) {
                        toolCalls.add(ToolUseBlock.builder().id("call_" + i).name(TOOL_NAME).content("{}").build());
                    }
                    return Flux.just(ChatResponse.builder().content(toolCalls).build());
                }
                collectToolResults(messages);
                return Flux.just(ChatResponse.builder().content(Collections.<ContentBlock>singletonList(
                        TextBlock.builder().text("已查到订单").build())).build());
            });
        }

        private void collectToolResults(List<Msg> messages) {
            for (Msg message : messages) {
                if (message.getRole() != MsgRole.TOOL) {
                    continue;
                }
                for (ToolResultBlock result : message.getContentBlocks(ToolResultBlock.class)) {
                    StringBuilder text = new StringBuilder();
                    for (ContentBlock block : result.getOutput()) {
                        if (block instanceof TextBlock) {
                            text.append(((TextBlock) block).getText());
                        }
                    }
                    secondRequestToolResults.add(text.toString());
                }
            }
        }

        @Override
        public String getModelName() {
            return "gpt-4o-mini";
        }

    }

    /**
     * 按脚本返回工具调用的假模型：脚本用完后返回文本；记录每次请求的工具名、上一批工具结果
     */
    private static class SearchModel implements Model {

        private final List<ToolUseBlock> script;
        private final List<List<String>> toolNames = new ArrayList<>();
        private final List<String> toolResults = new ArrayList<>();

        private SearchModel(ToolUseBlock... script) {
            this.script = Arrays.asList(script);
        }

        @Override
        public Flux<ChatResponse> stream(List<Msg> messages, List<ToolSchema> tools, GenerateOptions options) {
            return Flux.defer(() -> {
                int index = toolNames.size();
                List<String> names = new ArrayList<>();
                tools.forEach(tool -> names.add(tool.getName()));
                toolNames.add(names);
                Msg last = messages.get(messages.size() - 1);
                if (last.getRole() == MsgRole.TOOL) {
                    for (ToolResultBlock result : last.getContentBlocks(ToolResultBlock.class)) {
                        StringBuilder text = new StringBuilder();
                        result.getOutput().forEach(block -> text.append(block instanceof TextBlock ? ((TextBlock) block).getText() : ""));
                        toolResults.add(text.toString());
                    }
                }
                ContentBlock content = index < script.size() ? script.get(index)
                        : TextBlock.builder().text("已查到订单").build();
                return Flux.just(ChatResponse.builder().content(Collections.singletonList(content)).build());
            });
        }

        @Override
        public String getModelName() {
            return "gpt-4o-mini";
        }

    }

    /**
     * 计数工具：记录实际执行次数
     */
    private static class CountingTool implements AgentTool {

        private final String name;
        private final AtomicInteger callCount = new AtomicInteger();

        private CountingTool(String name) {
            this.name = name;
        }

        @Override
        public String getName() {
            return name;
        }

        @Override
        public String getDescription() {
            return "查询订单";
        }

        @Override
        public Map<String, Object> getParameters() {
            Map<String, Object> parameters = new LinkedHashMap<>();
            parameters.put("type", "object");
            parameters.put("properties", new LinkedHashMap<String, Object>());
            return parameters;
        }

        @Override
        public Mono<ToolResultBlock> callAsync(ToolCallParam param) {
            return Mono.fromSupplier(() -> ToolResultBlock.text("订单 " + callCount.incrementAndGet()));
        }

    }

}
