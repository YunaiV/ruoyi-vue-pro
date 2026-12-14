package cn.iocoder.yudao.module.ai1.tool.mcp;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.ai1.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.mcp.AiMcpDO;
import cn.iocoder.yudao.module.ai1.framework.ai.config.YudaoAiProperties;
import cn.iocoder.yudao.module.ai1.service.mcp.AiMcpService;
import cn.iocoder.yudao.module.ai1.tool.AiToolContext;
import io.modelcontextprotocol.spec.McpSchema;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.IntStream;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.MCP_TOOL_NOT_CALLABLE;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * {@link AiMcpToolProvider} 的单元测试：工具名规则、允许工具过滤、会话用户复查、失败跳过、Tool Search 阈值
 *
 * @author 芋道源码
 */
public class AiMcpToolProviderTest extends BaseMockitoUnitTest {

    private static final Long USER_ID = 100L;

    @InjectMocks
    private AiMcpToolProvider toolProvider;

    @Mock
    private AiMcpService mcpService;

    @BeforeEach
    public void setUp() {
        ReflectionTestUtils.setField(toolProvider, "aiProperties", new YudaoAiProperties());
    }

    // ========== 工具名规则 ==========

    @Test
    public void testBuildTools_chineseNames() {
        List<ToolCallback> callbacks = buildTools(List.of(buildMcp(1L, "高德地图"), buildMcp(2L, "百度地图")), List.of("search"));
        assertEquals(List.of("mcp_1__search", "mcp_2__search"), names(callbacks));
    }

    @Test
    public void testBuildTools_emptyNames() {
        List<AiMcpDO> mcps = List.of(buildMcp(1L, "   "), buildMcp(2L, "___"), buildMcp(3L, "!!!"));
        assertEquals(List.of("mcp_1__search", "mcp_2__search", "mcp_3__search"), names(buildTools(mcps, List.of("search"))));
    }

    @Test
    public void testBuildTools_englishName() {
        assertEquals("github__search", names(buildTools(List.of(buildMcp(1L, "GitHub")), List.of("search"))).get(0));
    }

    @Test
    public void testBuildTools_nameAtLimit() {
        List<ToolCallback> callbacks = buildTools(List.of(buildMcp(1L, "a".repeat(56))), List.of("search"));
        assertEquals("a".repeat(56) + "__search", names(callbacks).get(0));
        assertEquals(64, names(callbacks).get(0).length());
    }

    @Test
    public void testBuildTools_longToolNames() {
        String prefix = "search_" + "a".repeat(80);
        List<String> names = names(buildTools(List.of(buildMcp(1L, "GitHub")), List.of(prefix + "_first", prefix + "_second")));
        assertEquals(64, names.get(0).length());
        assertEquals(64, names.get(1).length());
        assertTrue(names.get(0).matches("[a-zA-Z0-9_-]+"));
        assertNotEquals(names.get(0), names.get(1));
    }

    @Test
    public void testBuildTools_longMcpNames() {
        String prefix = "a".repeat(80);
        List<String> names = names(buildTools(List.of(buildMcp(1L, prefix + "_first"), buildMcp(2L, prefix + "_second")),
                List.of("search")));
        assertEquals(64, names.get(0).length());
        assertEquals(64, names.get(1).length());
        assertNotEquals(names.get(0), names.get(1));
    }

    @Test
    public void testBuildTools_callOriginalTool() {
        AiMcpDO mcp = buildMcp(1L, "高德地图");
        String toolName = "search_" + "a".repeat(80);
        Map<String, Object> arguments = Map.of("query", "北京");
        when(mcpService.validateToolCallable(any(AiAgentDO.class), eq(USER_ID), eq(1L), eq(toolName))).thenReturn(mcp);
        when(mcpService.callMcpTool(mcp, toolName, arguments)).thenReturn("搜索结果");
        List<ToolCallback> callbacks = buildTools(List.of(mcp), List.of(toolName));

        String result = callbacks.get(0).call("{\"query\":\"北京\"}");

        assertEquals("搜索结果", JsonUtils.parseObject(result, String.class));
        verify(mcpService).callMcpTool(mcp, toolName, arguments);
    }

    // ========== 允许工具、复查、失败跳过 ==========

    @Test
    public void testGetToolCallbacks_allowedToolsFilter() {
        AiMcpDO mcp = buildMcp(1L, "GitHub").setAllowedTools(List.of("search"));
        stubListTools(mcp, List.of("search", "delete_repo"));

        assertEquals(List.of("github__search"), names(toolProvider.getToolCallbacks(buildContext(List.of(1L)))));
    }

    @Test
    public void testGetToolCallbacks_emptyAllowedToolsExposesNothing() {
        // 允许清单为空：不暴露任何工具，也不连接该服务
        AiMcpDO mcp = buildMcp(1L, "GitHub").setAllowedTools(List.of());
        when(mcpService.getUsableMcpList(any(AiAgentDO.class), eq(USER_ID))).thenReturn(List.of(mcp));

        assertTrue(toolProvider.getToolCallbacks(buildContext(List.of(1L))).isEmpty());
        verify(mcpService, never()).getMcpToolList(any());
    }

    @Test
    public void testGetToolCallbacks_mcpDisabledOrNoBinding() {
        AiToolContext disabled = AiToolContext.builder().userId(USER_ID)
                .agent(new AiAgentDO().setId(1L).setMcpEnabled(false).setMcpIds(List.of(1L))).build();
        AiToolContext noBinding = AiToolContext.builder().userId(USER_ID)
                .agent(new AiAgentDO().setId(1L).setMcpEnabled(true)).build();

        assertTrue(toolProvider.getToolCallbacks(disabled).isEmpty());
        assertTrue(toolProvider.getToolCallbacks(noBinding).isEmpty());
        verifyNoInteractions(mcpService);
    }

    @Test
    public void testGetToolCallbacks_rechecksBySessionUser() {
        // 按会话用户而不是 Agent 创建者复查可用性（本人或公开且启用，由 Service 判定）
        AiToolContext context = AiToolContext.builder().userId(USER_ID)
                .agent(new AiAgentDO().setId(1L).setUserId(999L).setMcpEnabled(true).setMcpIds(List.of(1L))).build();
        when(mcpService.getUsableMcpList(context.getAgent(), USER_ID)).thenReturn(List.of());

        assertTrue(toolProvider.getToolCallbacks(context).isEmpty());
        verify(mcpService).getUsableMcpList(context.getAgent(), USER_ID);
    }

    @Test
    public void testGetToolCallbacks_failedMcpSkipped() {
        // 一个 MCP 列工具失败不影响另一个
        AiMcpDO bad = buildMcp(1L, "bad").setAllowedTools(List.of("search"));
        AiMcpDO good = buildMcp(2L, "good").setAllowedTools(List.of("search"));
        when(mcpService.getUsableMcpList(any(AiAgentDO.class), eq(USER_ID))).thenReturn(List.of(bad, good));
        when(mcpService.getMcpToolList(bad)).thenThrow(new IllegalStateException("连接失败"));
        when(mcpService.getMcpToolList(good)).thenReturn(buildTools(List.of("search")));

        assertEquals(List.of("good__search"), names(toolProvider.getToolCallbacks(buildContext(List.of(1L, 2L)))));
    }

    @Test
    public void testCallTool_rechecksOnEveryCall() {
        // 调用时 Agent 已解绑 / MCP 已禁用 / 已下架 / 工具已收回：复查不通过，不连接 MCP，作为工具错误返回
        AiMcpDO mcp = buildMcp(1L, "GitHub");
        List<ToolCallback> callbacks = buildTools(List.of(mcp), List.of("search"));
        when(mcpService.validateToolCallable(any(AiAgentDO.class), eq(USER_ID), eq(1L), eq("search")))
                .thenThrow(exception(MCP_TOOL_NOT_CALLABLE, "search", "MCP 已删除、禁用或不再对你可见"));

        Exception ex = assertThrows(Exception.class, () -> callbacks.get(0).call("{}"));

        assertTrue(ex.getMessage().contains("MCP 工具调用失败"), ex.getMessage());
        verify(mcpService, never()).callMcpTool(any(), any(), any());
    }

    @Test
    public void testCallTool_usesLatestMcpConfig() {
        // 复查返回库里最新的 MCP：用最新配置调用，而不是会话开始时的快照
        AiMcpDO stale = buildMcp(1L, "GitHub");
        AiMcpDO latest = buildMcp(1L, "GitHub").setUrl("https://new.example.com/mcp");
        List<ToolCallback> callbacks = buildTools(List.of(stale), List.of("search"));
        when(mcpService.validateToolCallable(any(AiAgentDO.class), eq(USER_ID), eq(1L), eq("search"))).thenReturn(latest);
        when(mcpService.callMcpTool(latest, "search", Map.of())).thenReturn("ok");

        callbacks.get(0).call("{}");

        verify(mcpService).callMcpTool(latest, "search", Map.of());
        verify(mcpService, never()).callMcpTool(eq(stale), any(), any());
    }

    // ========== Tool Search ==========

    @Test
    public void testGetToolCallbacks_belowThresholdExposesDirectly() {
        AiMcpDO mcp = buildMcp(1L, "big");
        List<String> toolNames = IntStream.range(0, 9).mapToObj(i -> "tool_" + i).toList();

        List<ToolCallback> callbacks = buildTools(List.of(mcp), toolNames);

        assertEquals(9, callbacks.size());
        assertNull(toolProvider.getSystemPrompt(buildContext(List.of(1L)), callbacks));
    }

    @Test
    public void testGetToolCallbacks_atThresholdUsesToolSearch() {
        AiMcpDO first = buildMcp(1L, "weather");
        AiMcpDO second = buildMcp(2L, "docs");
        List<String> firstTools = List.of("get_weather", "get_forecast", "get_alerts", "list_cities", "get_history");
        List<String> secondTools = List.of("search_docs", "read_doc", "list_docs", "create_doc", "delete_doc");
        when(mcpService.getUsableMcpList(any(AiAgentDO.class), eq(USER_ID))).thenReturn(List.of(first, second));
        when(mcpService.getMcpToolList(first)).thenReturn(buildTools(firstTools));
        when(mcpService.getMcpToolList(second)).thenReturn(buildTools(secondTools));
        AiToolContext context = buildContext(List.of(1L, 2L));

        // 总数 10 个：只暴露检索与代理调用两个元工具
        List<ToolCallback> callbacks = toolProvider.getToolCallbacks(context);
        assertEquals(List.of("mcp_tool_search", "mcp_tool_call"), names(callbacks));
        assertNotNull(toolProvider.getSystemPrompt(context, callbacks));

        // 按关键词检索：命中的工具排在前面，并带入参 Schema
        List<Map<String, Object>> found = JsonUtils.parseObject(callbacks.get(0).call("{\"query\":\"weather\"}"),
                new com.fasterxml.jackson.core.type.TypeReference<>() {});
        assertEquals("weather__get_weather", found.get(0).get("name"));
        assertTrue(found.size() <= 8);
        assertNotNull(found.get(0).get("inputSchema"));

        // 代理调用：回到原始工具名；未知工具给出提示
        when(mcpService.validateToolCallable(any(AiAgentDO.class), eq(USER_ID), eq(1L), eq("get_weather"))).thenReturn(first);
        when(mcpService.callMcpTool(eq(first), eq("get_weather"), any())).thenReturn("晴");
        assertEquals("晴", callbacks.get(1).call("{\"name\":\"weather__get_weather\",\"arguments\":{\"city\":\"北京\"}}"));
        verify(mcpService).callMcpTool(first, "get_weather", Map.of("city", "北京"));
        assertTrue(callbacks.get(1).call("{\"name\":\"nope\"}").contains("不存在"));
        verify(mcpService, never()).callMcpTool(eq(second), any(), any());
    }

    @Test
    public void testGetToolCallbacks_thresholdConfigurable() {
        YudaoAiProperties properties = new YudaoAiProperties();
        properties.getMcp().setToolSearchThreshold(2);
        ReflectionTestUtils.setField(toolProvider, "aiProperties", properties);

        assertEquals(List.of("mcp_tool_search", "mcp_tool_call"),
                names(buildTools(List.of(buildMcp(1L, "a")), List.of("x", "y"))));
    }

    @Test
    public void testGetToolCallbacks_confirmToolsRegistered() {
        AiMcpDO mcp = buildMcp(1L, "GitHub").setAllowedTools(List.of("search", "delete_repo"))
                .setConfirmTools(List.of("delete_repo"));
        stubListTools(mcp, List.of("search", "delete_repo"));
        AiToolContext context = buildContext(List.of(1L));

        // 需确认的工具：登记到上下文，由统一的工具执行入口在调用前拦截
        assertEquals(List.of("github__search", "github__delete_repo"), names(toolProvider.getToolCallbacks(context)));
        assertEquals(Set.of("github__delete_repo"), context.getConfirmToolNames());
    }

    @Test
    public void testGetToolCallbacks_toolSearchKeepsConfirmToolsDirect() {
        YudaoAiProperties properties = new YudaoAiProperties();
        properties.getMcp().setToolSearchThreshold(2);
        ReflectionTestUtils.setField(toolProvider, "aiProperties", properties);
        AiMcpDO mcp = buildMcp(1L, "a").setConfirmTools(List.of("y"));
        stubListTools(mcp, List.of("x", "y"));
        AiToolContext context = buildContext(List.of(1L));

        // 工具检索模式：需确认的工具不走代理调用，保持直接暴露，确认卡片才能对应到具体工具
        assertEquals(List.of("mcp_tool_search", "mcp_tool_call", "a__y"), names(toolProvider.getToolCallbacks(context)));
        assertEquals(Set.of("a__y"), context.getConfirmToolNames());
    }

    // ========== 测试数据 ==========

    private List<ToolCallback> buildTools(List<AiMcpDO> mcps, List<String> toolNames) {
        when(mcpService.getUsableMcpList(any(AiAgentDO.class), eq(USER_ID))).thenReturn(mcps);
        for (AiMcpDO mcp : mcps) {
            when(mcpService.getMcpToolList(mcp)).thenReturn(buildTools(toolNames));
        }
        return toolProvider.getToolCallbacks(buildContext(mcps.stream().map(AiMcpDO::getId).toList()));
    }

    private void stubListTools(AiMcpDO mcp, List<String> toolNames) {
        when(mcpService.getUsableMcpList(any(AiAgentDO.class), eq(USER_ID))).thenReturn(List.of(mcp));
        when(mcpService.getMcpToolList(mcp)).thenReturn(buildTools(toolNames));
    }

    private static List<McpSchema.Tool> buildTools(List<String> toolNames) {
        return toolNames.stream().map(name -> McpSchema.Tool.builder(name)
                .description("测试工具 " + name).inputSchema(Map.of("type", "object")).build()).toList();
    }

    private static AiToolContext buildContext(List<Long> mcpIds) {
        return AiToolContext.builder().tenantId(1L).userId(USER_ID)
                .agent(new AiAgentDO().setId(1L).setUserId(USER_ID).setMcpEnabled(true).setMcpIds(mcpIds)).build();
    }

    /**
     * 默认允许全部测试工具的 MCP：每个测试工具名都在允许清单内
     */
    private static AiMcpDO buildMcp(Long id, String name) {
        return new AiMcpDO().setId(id).setName(name).setStatus(CommonStatusEnum.ENABLE.getStatus())
                .setAllowedTools(ALL_TOOLS);
    }

    private static final List<String> ALL_TOOLS = buildAllTools();

    private static List<String> buildAllTools() {
        List<String> tools = new ArrayList<>(List.of("search", "x", "y", "get_weather", "get_forecast", "get_alerts",
                "list_cities", "get_history", "search_docs", "read_doc", "list_docs", "create_doc", "delete_doc",
                "search_" + "a".repeat(80), "search_" + "a".repeat(80) + "_first", "search_" + "a".repeat(80) + "_second"));
        IntStream.range(0, 9).forEach(i -> tools.add("tool_" + i));
        return tools;
    }

    private static List<String> names(List<ToolCallback> callbacks) {
        return callbacks.stream().map(callback -> callback.getToolDefinition().name()).toList();
    }

}
