package cn.iocoder.yudao.module.ai1.service.workflow.node.impl;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.ai1.dal.dataobject.mcp.AiMcpDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.tool.AiToolDO;
import cn.iocoder.yudao.module.ai1.service.channel.AiChannelService;
import cn.iocoder.yudao.module.ai1.service.mcp.AiMcpService;
import cn.iocoder.yudao.module.ai1.service.tool.AiToolService;
import cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowRunGraph;
import cn.iocoder.yudao.module.ai1.service.workflow.node.AiWorkflowNodeContext;
import cn.iocoder.yudao.module.ai1.service.workflow.node.AiWorkflowNodeResult;
import com.alibaba.fastjson2.JSONObject;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.AGENT_RESOURCE_NOT_ACCESSIBLE;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.CHANNEL_NOT_EXISTS;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.CHANNEL_SEND_FAIL;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.MCP_TOOL_CALL_ERROR;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.MCP_TOOL_NOT_CALLABLE;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.WORKFLOW_EXECUTE_FAIL;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link AiWorkflowMcpNodeHandler}、{@link AiWorkflowToolNodeHandler}、{@link AiWorkflowChannelNodeHandler} 的单元测试：
 * 入参求值与按 Schema 转换、按发起用户复核、允许清单、需确认的工具、结果的 JSON 解析、失败信息、超时归一
 *
 * @author 芋道源码
 */
public class AiWorkflowToolNodeHandlerTest extends BaseMockitoUnitTest {

    private static final Long USER_ID = 100L;

    @InjectMocks
    private AiWorkflowMcpNodeHandler mcpNodeHandler;
    @InjectMocks
    private AiWorkflowToolNodeHandler toolNodeHandler;
    @InjectMocks
    private AiWorkflowChannelNodeHandler channelNodeHandler;

    @Mock
    private AiMcpService mcpService;
    @Mock
    private AiToolService toolService;
    @Mock
    private AiChannelService channelService;

    // ========== MCP 工具 ==========

    @Test
    public void testMcp_success() {
        // 准备参数：整串只是一个引用时保留原始类型，否则为渲染后的文本
        AiWorkflowNodeContext context = context("mcp", "{\"mcpId\":5,\"toolName\":\"query_order\",\"arguments\":["
                + "{\"name\":\"orderId\",\"value\":\"{{start.orderId}}\"},{\"name\":\"note\",\"value\":\"订单 {{start.orderId}}\"}]}", USER_ID);
        Map<String, Object> inputs = mcpNodeHandler.buildInputs(context);
        assertEquals(5L, inputs.get("mcpId"));
        assertEquals("query_order", inputs.get("toolName"));
        assertEquals(ImmutableMap.of("orderId", 1001, "note", "订单 1001"), inputs.get("arguments"));
        // mock 方法：列举不到工具时不转换入参
        AiMcpDO mcp = new AiMcpDO().setId(5L).setAllowedTools(ImmutableList.of("query_order"));
        when(mcpService.getMcp(5L)).thenReturn(mcp);
        when(mcpService.getMcpToolList(same(mcp))).thenReturn(Collections.emptyList());
        when(mcpService.callMcpToolOrThrow(same(mcp), eq("query_order"), anyMap())).thenReturn("{\"status\":\"已发货\"}");

        // 调用
        AiWorkflowNodeResult result = mcpNodeHandler.execute(context, inputs);
        // 断言
        verify(mcpService).validateMcpListUsable(Collections.singleton(5L), USER_ID);
        verify(mcpService).callMcpToolOrThrow(same(mcp), eq("query_order"), eq(ImmutableMap.of("orderId", 1001, "note", "订单 1001")));
        assertEquals("{\"status\":\"已发货\"}", result.getOutputs().get("text"));
        assertEquals("已发货", ((JSONObject) result.getOutputs().get("json")).getString("status"));
        assertEquals(inputs.get("arguments"), result.getInputs().get("arguments"));
    }

    @Test
    public void testMcp_notAccessible() {
        AiWorkflowNodeContext context = context("mcp", "{\"mcpId\":5,\"toolName\":\"query_order\"}", USER_ID);
        Map<String, Object> inputs = mcpNodeHandler.buildInputs(context);

        // 没有发起用户
        assertServiceException(() -> mcpNodeHandler.execute(context("mcp", "{\"mcpId\":5,\"toolName\":\"query_order\"}", null), inputs),
                AGENT_RESOURCE_NOT_ACCESSIBLE, "MCP", 5L);
        // 发起用户无权使用
        doThrow(exception(AGENT_RESOURCE_NOT_ACCESSIBLE, "MCP", "订单")).when(mcpService)
                .validateMcpListUsable(Collections.singleton(5L), USER_ID);
        assertServiceException(() -> mcpNodeHandler.execute(context, inputs), AGENT_RESOURCE_NOT_ACCESSIBLE, "MCP", "订单");
        verify(mcpService, never()).callMcpToolOrThrow(any(), anyString(), anyMap());
    }

    @Test
    public void testMcp_toolNotAllowedAndCallFail() {
        AiWorkflowNodeContext context = context("mcp", "{\"mcpId\":5,\"toolName\":\"delete_order\"}", USER_ID);
        Map<String, Object> inputs = mcpNodeHandler.buildInputs(context);
        AiMcpDO mcp = new AiMcpDO().setId(5L).setAllowedTools(ImmutableList.of("query_order"));
        when(mcpService.getMcp(5L)).thenReturn(mcp);

        // 工具不在允许清单内
        assertServiceException(() -> mcpNodeHandler.execute(context, inputs), MCP_TOOL_NOT_CALLABLE, "delete_order", "工具不在允许清单内");
        verify(mcpService, never()).callMcpToolOrThrow(any(), anyString(), anyMap());

        // 调用失败：使用脱敏后的失败描述；结果不是 JSON 时 json 为 null
        mcp.setAllowedTools(ImmutableList.of("delete_order"));
        RuntimeException error = new IllegalStateException("token=abc");
        when(mcpService.callMcpToolOrThrow(same(mcp), eq("delete_order"), anyMap())).thenThrow(error).thenReturn("已删除");
        when(mcpService.describeMcpFailure(mcp, error)).thenReturn("IllegalStateException: token=***");
        ServiceException exception = assertThrows(ServiceException.class, () -> mcpNodeHandler.execute(context, inputs));
        assertEquals(WORKFLOW_EXECUTE_FAIL.getCode(), exception.getCode());
        assertEquals("MCP 工具(delete_order)调用失败：IllegalStateException: token=***", exception.getMessage());
        AiWorkflowNodeResult result = mcpNodeHandler.execute(context, inputs);
        assertEquals("已删除", result.getOutputs().get("text"));
        assertNull(result.getOutputs().get("json"));

        // 工具返回错误结果：业务异常原样抛出
        when(mcpService.callMcpToolOrThrow(same(mcp), eq("delete_order"), anyMap()))
                .thenThrow(exception(MCP_TOOL_CALL_ERROR, "delete_order", "订单不存在"));
        assertServiceException(() -> mcpNodeHandler.execute(context, inputs), MCP_TOOL_CALL_ERROR, "delete_order", "订单不存在");
    }

    @Test
    public void testMcp_confirmTool() {
        // 准备参数
        AiWorkflowNodeContext context = context("mcp", "{\"mcpId\":5,\"toolName\":\"delete_order\"}", USER_ID);
        Map<String, Object> inputs = mcpNodeHandler.buildInputs(context);
        // mock 方法：工具在允许清单内，但调用前需要用户确认
        AiMcpDO mcp = new AiMcpDO().setId(5L).setAllowedTools(ImmutableList.of("query_order", "delete_order"))
                .setConfirmTools(ImmutableList.of("delete_order"));
        when(mcpService.getMcp(5L)).thenReturn(mcp);

        // 调用，并断言异常
        ServiceException exception = assertThrows(ServiceException.class, () -> mcpNodeHandler.execute(context, inputs));
        assertEquals(WORKFLOW_EXECUTE_FAIL.getCode(), exception.getCode());
        assertEquals("MCP 工具(delete_order)调用前需要用户确认，不能在工作流里直接执行", exception.getMessage());
        // 断言：仍先按发起用户复核，且不连接 MCP
        verify(mcpService).validateMcpListUsable(Collections.singleton(5L), USER_ID);
        verify(mcpService, never()).getMcpToolList(any());
        verify(mcpService, never()).callMcpToolOrThrow(any(), anyString(), anyMap());
    }

    // ========== 工具 ==========

    @Test
    public void testTool_successWithConvertedArguments() {
        // 准备参数：文本入参按工具的入参 Schema 转换
        AiWorkflowNodeContext context = context("tool", "{\"toolId\":7,\"arguments\":["
                + "{\"name\":\"count\",\"value\":\" 3 \"},{\"name\":\"price\",\"value\":\"9.5\"},{\"name\":\"vip\",\"value\":\"true\"},"
                + "{\"name\":\"tags\",\"value\":\"[\\\"a\\\"]\"},{\"name\":\"extra\",\"value\":\"{\\\"k\\\":1}\"},"
                + "{\"name\":\"orderId\",\"value\":\"{{start.orderId}}\"},{\"name\":\"note\",\"value\":\"5\"}]}", USER_ID);
        Map<String, Object> inputs = toolNodeHandler.buildInputs(context);
        AiToolDO tool = new AiToolDO().setId(7L).setName("下单").setNeedConfirm(false).setInputSchema("{\"type\":\"object\",\"properties\":{"
                + "\"count\":{\"type\":\"integer\"},\"price\":{\"type\":\"number\"},\"vip\":{\"type\":\"boolean\"},"
                + "\"tags\":{\"type\":\"array\"},\"extra\":{\"type\":\"object\"},\"orderId\":{\"type\":\"integer\"},\"note\":{\"type\":\"string\"}}}");
        when(toolService.getTool(7L)).thenReturn(tool);
        when(toolService.executeTool(same(tool), anyString())).thenReturn("[1,2]");

        // 调用
        AiWorkflowNodeResult result = toolNodeHandler.execute(context, inputs);
        // 断言
        verify(toolService).validateToolListUsable(Collections.singleton(7L), USER_ID);
        ArgumentCaptor<String> argumentsCaptor = ArgumentCaptor.forClass(String.class);
        verify(toolService).executeTool(same(tool), argumentsCaptor.capture());
        JSONObject arguments = JSONObject.parseObject(argumentsCaptor.getValue());
        assertEquals(3, arguments.get("count"));
        assertEquals(new BigDecimal("9.5"), arguments.getBigDecimal("price"));
        assertEquals(true, arguments.get("vip"));
        assertEquals(ImmutableList.of("a"), arguments.getJSONArray("tags"));
        assertEquals(1, arguments.getJSONObject("extra").get("k"));
        assertEquals(1001, arguments.get("orderId")); // 引用保留原始类型
        assertEquals("5", arguments.get("note")); // string 不转换
        assertEquals("[1,2]", result.getOutputs().get("text"));
        assertEquals(ImmutableList.of(1, 2), result.getOutputs().get("json"));
    }

    @Test
    public void testTool_fail() {
        AiWorkflowNodeContext context = context("tool", "{\"toolId\":7,\"arguments\":[{\"name\":\"count\",\"value\":\"三\"}]}", USER_ID);
        Map<String, Object> inputs = toolNodeHandler.buildInputs(context);

        // 没有发起用户
        assertServiceException(() -> toolNodeHandler.execute(context("tool", "{\"toolId\":7}", null), inputs),
                AGENT_RESOURCE_NOT_ACCESSIBLE, "工具", 7L);

        // 调用前需要用户确认的工具不能执行
        AiToolDO tool = new AiToolDO().setId(7L).setName("下单").setNeedConfirm(true)
                .setInputSchema("{\"type\":\"object\",\"properties\":{\"count\":{\"type\":\"integer\"}}}");
        when(toolService.getTool(7L)).thenReturn(tool);
        ServiceException exception = assertThrows(ServiceException.class, () -> toolNodeHandler.execute(context, inputs));
        assertEquals("工具(下单)调用前需要用户确认，不能在工作流里直接执行", exception.getMessage());

        // 入参转不成 Schema 声明的类型
        tool.setNeedConfirm(false);
        exception = assertThrows(ServiceException.class, () -> toolNodeHandler.execute(context, inputs));
        assertEquals(WORKFLOW_EXECUTE_FAIL.getCode(), exception.getCode());
        assertEquals("入参(count)应为 integer，实际为(三)", exception.getMessage());
        verify(toolService, never()).executeTool(any(), anyString());
    }

    // ========== 消息推送 ==========

    @Test
    public void testChannel() {
        // 准备参数：标题渲染后为空时置为 null
        AiWorkflowNodeContext context = context("channel", "{\"channelId\":9,\"title\":\"{{start.none}}\","
                + "\"content\":\"订单 {{start.orderId}} 已发货\"}", USER_ID);
        Map<String, Object> inputs = channelNodeHandler.buildInputs(context);
        assertNull(inputs.get("title"));
        assertEquals("订单 1001 已发货", inputs.get("content"));

        // 推送成功
        AiWorkflowNodeResult result = channelNodeHandler.execute(context, inputs);
        verify(channelService).sendChannelMessage(9L, USER_ID, null, "订单 1001 已发货");
        assertEquals(ImmutableMap.of("success", true), result.getOutputs());

        // 推送失败：节点失败
        doThrow(exception(CHANNEL_SEND_FAIL, "值班群", "HTTP 500")).when(channelService)
                .sendChannelMessage(9L, USER_ID, null, "订单 1001 已发货");
        assertServiceException(() -> channelNodeHandler.execute(context, inputs), CHANNEL_SEND_FAIL, "值班群", "HTTP 500");

        // 没有发起用户；内容渲染后为空
        assertServiceException(() -> channelNodeHandler.execute(context("channel", "{\"channelId\":9,\"content\":\"x\"}", null), inputs),
                CHANNEL_NOT_EXISTS);
        AiWorkflowNodeContext blankContext = context("channel", "{\"channelId\":9,\"content\":\"{{start.none}}\"}", USER_ID);
        ServiceException exception = assertThrows(ServiceException.class,
                () -> channelNodeHandler.execute(blankContext, channelNodeHandler.buildInputs(blankContext)));
        assertEquals("消息内容渲染后为空", exception.getMessage());
    }

    @Test
    public void testGetTimeoutSeconds() {
        // 缺省用默认值，超出上限按上限
        assertEquals(60, mcpNodeHandler.getTimeoutSeconds(node("mcp", "{}")));
        assertEquals(120, mcpNodeHandler.getTimeoutSeconds(node("mcp", "{\"timeoutSeconds\":999}")));
        assertEquals(30, toolNodeHandler.getTimeoutSeconds(node("tool", "{}")));
        assertEquals(60, toolNodeHandler.getTimeoutSeconds(node("tool", "{\"timeoutSeconds\":999}")));
        assertEquals(30, channelNodeHandler.getTimeoutSeconds(node("channel", "{}")));
        assertEquals(1, channelNodeHandler.getTimeoutSeconds(node("channel", "{\"timeoutSeconds\":0}")));
        // 都不重试
        assertEquals(0, mcpNodeHandler.getMaxRetries(node("mcp", "{\"maxRetries\":2}")));
        assertEquals(0, toolNodeHandler.getMaxRetries(node("tool", "{\"maxRetries\":2}")));
        assertEquals(0, channelNodeHandler.getMaxRetries(node("channel", "{\"maxRetries\":2}")));
    }

    private static AiWorkflowRunGraph.Node node(String type, String config) {
        return new AiWorkflowRunGraph.Node("n_1", type, null, JSONObject.parseObject(config));
    }

    private static AiWorkflowNodeContext context(String type, String config, Long userId) {
        return new AiWorkflowNodeContext(1L, 1L, userId, node(type, config), ImmutableMap.of("start", ImmutableMap.of("orderId", 1001)));
    }

}
