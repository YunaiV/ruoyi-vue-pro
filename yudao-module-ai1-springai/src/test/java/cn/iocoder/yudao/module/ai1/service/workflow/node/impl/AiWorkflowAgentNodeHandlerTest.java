package cn.iocoder.yudao.module.ai1.service.workflow.node.impl;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.ai1.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.model.AiModelDO;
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
import com.alibaba.fastjson2.JSONObject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.AGENT_DISABLE;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.AGENT_NOT_ACCESSIBLE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link AiWorkflowAgentNodeHandler} 的单元测试：按发起用户复核 Agent 可用、使用 Agent 配置单次回答、工具按发起用户装配并限次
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

    @BeforeEach
    public void setUp() {
        lenient().when(aiProperties.getSession()).thenReturn(new YudaoAiProperties.Session());
    }

    @Test
    public void testExecute_success() {
        // 准备：Agent 有系统指令、温度，模型可用；MCP 提供一个工具
        AiAgentDO agent = AiAgentDO.builder().id(10L).name("客服").userId(1L).status(CommonStatusEnum.ENABLE.getStatus())
                .systemPrompt("你是客服").providerId(2L).modelId(3L).temperature(0.3).maxTokens(512).build();
        when(agentService.validateAgentUsable(10L, 1L)).thenReturn(agent);
        AiModelDO model = AiModelDO.builder().id(3L).platform("OPENAI").model("gpt-4o-mini").maxOutputTokens(256).build();
        when(modelService.validateChatModel(2L, 3L)).thenReturn(model);
        ChatModel chatModel = mock(ChatModel.class);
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
        verify(skillToolProvider).getToolCallbacks(any());
        verify(agentService).validateAgentUsable(10L, 1L);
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
    public void testLimitedToolCallback() {
        ToolCallback delegate = mock(ToolCallback.class);
        when(delegate.call(any(), any())).thenReturn("ok");
        AtomicInteger callCount = new AtomicInteger();
        AiWorkflowAgentNodeHandler.LimitedToolCallback callback = new AiWorkflowAgentNodeHandler.LimitedToolCallback(delegate, callCount, 2);
        assertEquals("ok", callback.call("{}"));
        assertEquals("ok", callback.call("{}"));
        assertTrue(callback.call("{}").contains("已达上限（2 次）"));
        verify(delegate, org.mockito.Mockito.times(2)).call(any(), any());
    }

    @Test
    public void testGetTimeoutAndRetries() {
        AiWorkflowRunGraph.Node node = new AiWorkflowRunGraph.Node("agent_1", "agent", null, JSONObject.parseObject("{}"));
        assertEquals(120, handler.getTimeoutSeconds(node));
        assertEquals(300, handler.getTimeoutSeconds(new AiWorkflowRunGraph.Node("agent_1", "agent", null,
                JSONObject.parseObject("{\"timeoutSeconds\":9999}")))); // 按校验器上限归一
        assertEquals(0, handler.getMaxRetries(node)); // 工具可能有副作用，不重试
    }

    private static AiWorkflowNodeContext context(String config, Long userId) {
        AiWorkflowRunGraph.Node node = new AiWorkflowRunGraph.Node("agent_1", "agent", null, JSONObject.parseObject(config));
        return new AiWorkflowNodeContext(100L, 1L, userId, node, Collections.<String, Object>singletonMap("start", Collections.singletonMap("question", "退货")));
    }

}
