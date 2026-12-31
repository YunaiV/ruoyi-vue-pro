package cn.iocoder.yudao.module.ai.service.workflow.node.impl;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.ai.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.model.AiModelDO;
import cn.iocoder.yudao.module.ai.framework.ai.config.YudaoAiProperties;
import cn.iocoder.yudao.module.ai.framework.ai.core.tool.AiToolCallback;
import cn.iocoder.yudao.module.ai.framework.ai.core.tool.AiToolDefinition;
import cn.iocoder.yudao.module.ai.service.agent.AiAgentService;
import cn.iocoder.yudao.module.ai.service.model.AiModelService;
import cn.iocoder.yudao.module.ai.service.requestlog.AiRequestLogService;
import cn.iocoder.yudao.module.ai.service.requestlog.dto.AiRequestLogCreateReqDTO;
import cn.iocoder.yudao.module.ai.service.workflow.graph.AiWorkflowRunGraph;
import cn.iocoder.yudao.module.ai.service.workflow.node.AiWorkflowNodeContext;
import cn.iocoder.yudao.module.ai.service.workflow.node.AiWorkflowNodeResult;
import cn.iocoder.yudao.module.ai.tool.AiToolContext;
import cn.iocoder.yudao.module.ai.tool.knowledge.AiKnowledgeSearchToolProvider;
import cn.iocoder.yudao.module.ai.tool.mcp.AiMcpToolProvider;
import cn.iocoder.yudao.module.ai.tool.skill.AiSkillToolProvider;
import cn.iocoder.yudao.module.ai.tool.websearch.AiWebSearchToolProvider;
import com.alibaba.fastjson2.JSONObject;
import dev.langchain4j.agent.tool.ToolExecutionRequest;
import dev.langchain4j.agent.tool.ToolSpecification;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.ToolExecutionResultMessage;
import dev.langchain4j.model.chat.StreamingChatModel;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.response.ChatResponse;
import dev.langchain4j.model.chat.response.StreamingChatResponseHandler;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

/**
 * {@link AiWorkflowAgentNodeHandler} 的单元测试：需要用户确认的工具不提供，普通工具照常执行
 *
 * @author 芋道源码
 */
public class AiWorkflowAgentNodeHandlerTest extends BaseMockitoUnitTest {

    /**
     * 无需确认的工具名
     */
    private static final String TOOL_NAME = "mcp_search";
    /**
     * 需要确认的工具名
     */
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
    public void testExecute_confirmToolNotProvided() {
        // mock 方法：Agent 与模型可用；模型调用普通工具一次后回答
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
            return Arrays.<AiToolCallback>asList(tool, confirmTool);
        });
        AiWorkflowNodeContext context = context("{\"agentId\":10,\"prompt\":\"查询订单\"}");

        // 调用
        AiWorkflowNodeResult result = handler.execute(context, handler.buildInputs(context));
        // 断言：需要确认的工具不提供给模型，普通工具照常执行、结果交回模型
        assertEquals("已查到订单", result.getOutputs().get("text"));
        assertEquals(Collections.singletonList(TOOL_NAME), result.getInputs().get("tools"));
        assertEquals(Collections.singletonList(TOOL_NAME), chatModel.firstRequestToolNames);
        assertEquals(1, tool.callCount.get());
        assertEquals(0, confirmTool.callCount.get());
        assertEquals(Collections.singletonList("订单 1"), chatModel.secondRequestToolResults);
    }

    private static AiWorkflowNodeContext context(String config) {
        AiWorkflowRunGraph.Node node = new AiWorkflowRunGraph.Node("agent_1", "agent", null, JSONObject.parseObject(config));
        return new AiWorkflowNodeContext(100L, 1L, 1L, node, new HashMap<>());
    }

    /**
     * 脚本化假模型：记录第一次请求下发的工具名；第一轮调用一次 {@link #TOOL_NAME}，之后返回文本
     */
    private static class ScriptedModel implements StreamingChatModel {

        /**
         * 模型请求次数
         */
        private final AtomicInteger requestCount = new AtomicInteger();
        /**
         * 首次请求携带的工具名
         */
        private final List<String> firstRequestToolNames = new ArrayList<>();
        /**
         * 第二次请求携带的工具结果
         */
        private final List<String> secondRequestToolResults = new ArrayList<>();

        @Override
        public void chat(ChatRequest request, StreamingChatResponseHandler handler) {
            if (requestCount.incrementAndGet() == 1) {
                for (ToolSpecification specification : request.toolSpecifications()) {
                    firstRequestToolNames.add(specification.name());
                }
                handler.onCompleteResponse(ChatResponse.builder().aiMessage(AiMessage.from(ToolExecutionRequest.builder()
                        .id("call_1").name(TOOL_NAME).arguments("{}").build())).build());
                return;
            }
            for (ChatMessage message : request.messages()) {
                if (message instanceof ToolExecutionResultMessage) {
                    secondRequestToolResults.add(((ToolExecutionResultMessage) message).text());
                }
            }
            handler.onCompleteResponse(ChatResponse.builder().aiMessage(AiMessage.from("已查到订单")).build());
        }

    }

    /**
     * 计数工具：记录实际执行次数
     */
    private static class CountingTool implements AiToolCallback {

        /**
         * 工具名
         */
        private final String name;
        /**
         * 调用次数
         */
        private final AtomicInteger callCount = new AtomicInteger();

        private CountingTool(String name) {
            this.name = name;
        }

        @Override
        public AiToolDefinition getToolDefinition() {
            return AiToolDefinition.builder().name(name).description("查询订单").build();
        }

        @Override
        public String call(String toolInput) {
            return "订单 " + callCount.incrementAndGet();
        }

    }

}
