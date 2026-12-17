package cn.iocoder.yudao.module.ai1.tool.mcp;

import cn.hutool.core.date.LocalDateTimeUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.ai1.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.mcp.AiMcpDO;
import cn.iocoder.yudao.module.ai1.framework.ai.config.YudaoAiProperties;
import cn.iocoder.yudao.module.ai1.framework.ai.core.tool.AiToolCallback;
import cn.iocoder.yudao.module.ai1.service.mcp.AiMcpService;
import cn.iocoder.yudao.module.ai1.tool.AiToolContext;
import cn.iocoder.yudao.module.ai1.tool.AiToolExecutionException;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSet;
import io.modelcontextprotocol.spec.McpSchema;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.MCP_TOOL_NOT_CALLABLE;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * {@link AiMcpToolProvider} 的单元测试：工具名规则、允许工具过滤、会话用户复查、失败跳过、Tool Search 阈值、入参解析与工具错误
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
        List<AiToolCallback> callbacks = buildTools(ImmutableList.of(buildMcp(1L, "高德地图"), buildMcp(2L, "百度地图")), ImmutableList.of("search"));
        assertEquals(ImmutableList.of("mcp_1__search", "mcp_2__search"), names(callbacks));
    }

    @Test
    public void testBuildTools_emptyNames() {
        List<AiMcpDO> mcps = ImmutableList.of(buildMcp(1L, "   "), buildMcp(2L, "___"), buildMcp(3L, "!!!"));
        assertEquals(ImmutableList.of("mcp_1__search", "mcp_2__search", "mcp_3__search"), names(buildTools(mcps, ImmutableList.of("search"))));
    }

    @Test
    public void testBuildTools_englishName() {
        assertEquals("github__search", names(buildTools(ImmutableList.of(buildMcp(1L, "GitHub")), ImmutableList.of("search"))).get(0));
    }

    @Test
    public void testBuildTools_nameAtLimit() {
        List<AiToolCallback> callbacks = buildTools(ImmutableList.of(buildMcp(1L, StrUtil.repeat("a", 56))), ImmutableList.of("search"));
        assertEquals(StrUtil.repeat("a", 56) + "__search", names(callbacks).get(0));
        assertEquals(64, names(callbacks).get(0).length());
    }

    @Test
    public void testBuildTools_longToolNames() {
        String prefix = "search_" + StrUtil.repeat("a", 80);
        List<String> names = names(buildTools(ImmutableList.of(buildMcp(1L, "GitHub")), ImmutableList.of(prefix + "_first", prefix + "_second")));
        assertEquals(64, names.get(0).length());
        assertEquals(64, names.get(1).length());
        assertTrue(names.get(0).matches("[a-zA-Z0-9_-]+"));
        assertNotEquals(names.get(0), names.get(1));
    }

    @Test
    public void testBuildTools_longMcpNames() {
        String prefix = StrUtil.repeat("a", 80);
        List<String> names = names(buildTools(ImmutableList.of(buildMcp(1L, prefix + "_first"), buildMcp(2L, prefix + "_second")),
                ImmutableList.of("search")));
        assertEquals(64, names.get(0).length());
        assertEquals(64, names.get(1).length());
        assertNotEquals(names.get(0), names.get(1));
    }

    @Test
    public void testBuildTools_callOriginalTool() {
        AiMcpDO mcp = buildMcp(1L, "高德地图");
        String toolName = "search_" + StrUtil.repeat("a", 80);
        Map<String, Object> arguments = ImmutableMap.of("query", "北京");
        when(mcpService.validateToolCallable(any(AiAgentDO.class), eq(USER_ID), eq(1L), eq(toolName))).thenReturn(mcp);
        when(mcpService.callMcpTool(mcp, toolName, arguments)).thenReturn("搜索结果");
        List<AiToolCallback> callbacks = buildTools(ImmutableList.of(mcp), ImmutableList.of(toolName));

        String result = call(callbacks.get(0), "{\"query\":\"北京\"}");

        assertEquals("搜索结果", result);
        verify(mcpService).callMcpTool(mcp, toolName, arguments);
    }

    @Test
    public void testBuildTools_illegalToolNames() {
        // mock 方法
        List<String> toolNames = ImmutableList.of("repo.search", "repo/search", "issue.list");
        AiMcpDO mcp = buildMcp(1L, "GitHub").setAllowedTools(toolNames);
        stubListTools(mcp, toolNames);
        when(mcpService.validateToolCallable(any(AiAgentDO.class), eq(USER_ID), eq(1L), eq("repo/search"))).thenReturn(mcp);
        when(mcpService.callMcpTool(mcp, "repo/search", ImmutableMap.of())).thenReturn("ok");

        // 调用
        List<AiToolCallback> callbacks = toolProvider.getToolCallbacks(buildContext(ImmutableList.of(1L)));
        // 断言：非法字符替换为下划线；净化后重名的两个工具都暴露，并追加摘要消歧
        List<String> names = names(callbacks);
        assertEquals(3, names.size());
        names.forEach(name -> assertTrue(name.matches("[a-zA-Z0-9_-]{1,64}"), name));
        assertTrue(names.get(0).startsWith("github__repo_search_"), names.get(0));
        assertTrue(names.get(1).startsWith("github__repo_search_"), names.get(1));
        assertNotEquals(names.get(0), names.get(1));
        assertEquals("github__issue_list", names.get(2));
        // 断言：调用仍使用原始工具名
        assertEquals("ok", call(callbacks.get(1), "{}"));
    }

    @Test
    public void testBuildTools_sameNameMcpsStable() {
        // mock 方法：两次装配的 MCP 顺序相反
        AiMcpDO first = buildMcp(1L, "GitHub");
        AiMcpDO second = buildMcp(2L, "GitHub");
        when(mcpService.getUsableMcpList(any(AiAgentDO.class), eq(USER_ID)))
                .thenReturn(ImmutableList.of(first, second), ImmutableList.of(second, first));
        when(mcpService.getMcpToolList(first)).thenReturn(buildTools(ImmutableList.of("search")));
        when(mcpService.getMcpToolList(second)).thenReturn(buildTools(ImmutableList.of("search")));
        when(mcpService.validateToolCallable(any(AiAgentDO.class), eq(USER_ID), eq(2L), eq("search"))).thenReturn(second);
        when(mcpService.callMcpTool(second, "search", ImmutableMap.of())).thenReturn("second");

        // 调用
        List<String> names = names(toolProvider.getToolCallbacks(buildContext(ImmutableList.of(1L, 2L))));
        List<AiToolCallback> reversed = toolProvider.getToolCallbacks(buildContext(ImmutableList.of(1L, 2L)));
        // 断言：同名 MCP 的同名工具都暴露，都不占用原名；顺序变化后同一个名字仍指向同一个 MCP
        assertEquals(2, names.size());
        assertNotEquals(names.get(0), names.get(1));
        names.forEach(name -> assertTrue(name.matches("github__search_[0-9a-f]{16}"), name));
        assertEquals(ImmutableList.of(names.get(1), names.get(0)), names(reversed));
        assertEquals("second", call(reversed.get(0), "{}"));
    }

    // ========== 允许工具、复查、失败跳过 ==========

    @Test
    public void testGetToolCallbacks_allowedToolsFilter() {
        AiMcpDO mcp = buildMcp(1L, "GitHub").setAllowedTools(ImmutableList.of("search"));
        stubListTools(mcp, ImmutableList.of("search", "delete_repo"));

        assertEquals(ImmutableList.of("github__search"), names(toolProvider.getToolCallbacks(buildContext(ImmutableList.of(1L)))));
    }

    @Test
    public void testGetToolCallbacks_emptyAllowedToolsExposesNothing() {
        // 允许清单为空：不暴露任何工具，也不连接该服务
        AiMcpDO mcp = buildMcp(1L, "GitHub").setAllowedTools(ImmutableList.of());
        when(mcpService.getUsableMcpList(any(AiAgentDO.class), eq(USER_ID))).thenReturn(ImmutableList.of(mcp));

        assertTrue(toolProvider.getToolCallbacks(buildContext(ImmutableList.of(1L))).isEmpty());
        verify(mcpService, never()).getMcpToolList(any());
    }

    @Test
    public void testGetToolCallbacks_mcpDisabledOrNoBinding() {
        AiToolContext disabled = AiToolContext.builder().userId(USER_ID)
                .agent(new AiAgentDO().setId(1L).setMcpEnabled(false).setMcpIds(ImmutableList.of(1L))).build();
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
                .agent(new AiAgentDO().setId(1L).setUserId(999L).setMcpEnabled(true).setMcpIds(ImmutableList.of(1L))).build();
        when(mcpService.getUsableMcpList(context.getAgent(), USER_ID)).thenReturn(ImmutableList.of());

        assertTrue(toolProvider.getToolCallbacks(context).isEmpty());
        verify(mcpService).getUsableMcpList(context.getAgent(), USER_ID);
    }

    @Test
    public void testGetToolCallbacks_failedMcpSkipped() {
        // 一个 MCP 列工具失败不影响另一个
        AiMcpDO bad = buildMcp(1L, "bad").setAllowedTools(ImmutableList.of("search"));
        AiMcpDO good = buildMcp(2L, "good").setAllowedTools(ImmutableList.of("search"));
        when(mcpService.getUsableMcpList(any(AiAgentDO.class), eq(USER_ID))).thenReturn(ImmutableList.of(bad, good));
        when(mcpService.getMcpToolList(bad)).thenThrow(new IllegalStateException("连接失败"));
        when(mcpService.getMcpToolList(good)).thenReturn(buildTools(ImmutableList.of("search")));

        assertEquals(ImmutableList.of("good__search"), names(toolProvider.getToolCallbacks(buildContext(ImmutableList.of(1L, 2L)))));
    }

    @Test
    public void testCallTool_rechecksOnEveryCall() {
        // 调用时 Agent 已解绑 / MCP 已禁用 / 已下架 / 工具已收回：复查不通过，不连接 MCP，作为工具错误返回
        AiMcpDO mcp = buildMcp(1L, "GitHub");
        List<AiToolCallback> callbacks = buildTools(ImmutableList.of(mcp), ImmutableList.of("search"));
        when(mcpService.validateToolCallable(any(AiAgentDO.class), eq(USER_ID), eq(1L), eq("search")))
                .thenThrow(exception(MCP_TOOL_NOT_CALLABLE, "search", "MCP 已删除、禁用或不再对你可见"));

        // AiToolExecutionException 才会被会话运行时的工具循环作为工具结果返回给模型，不中断本轮
        AiToolExecutionException ex = assertThrows(AiToolExecutionException.class, () -> call(callbacks.get(0), "{}"));

        assertTrue(ex.getMessage().contains("MCP 工具调用失败"), ex.getMessage());
        verify(mcpService, never()).callMcpTool(any(), any(), any());
    }

    @Test
    public void testCallTool_failureDescribedByLatestMcp() {
        // mock 方法：最新配置换了地址凭证，调用失败
        AiMcpDO stale = buildMcp(1L, "GitHub");
        AiMcpDO latest = buildMcp(1L, "GitHub").setUrl("https://new.example.com/mcp?token=new-secret");
        List<AiToolCallback> callbacks = buildTools(ImmutableList.of(stale), ImmutableList.of("search"));
        IllegalStateException failure = new IllegalStateException("连接失败 token=new-secret");
        when(mcpService.validateToolCallable(any(AiAgentDO.class), eq(USER_ID), eq(1L), eq("search"))).thenReturn(latest);
        when(mcpService.callMcpTool(latest, "search", ImmutableMap.of())).thenThrow(failure);
        when(mcpService.describeMcpFailure(latest, failure)).thenReturn("连接失败 token=***");

        // 调用，并断言异常
        AiToolExecutionException ex = assertThrows(AiToolExecutionException.class, () -> call(callbacks.get(0), "{}"));
        // 断言：按最新配置脱敏，不带原异常
        assertEquals("MCP 工具调用失败：连接失败 token=***", ex.getMessage());
        assertNull(ex.getCause());
        verify(mcpService, never()).describeMcpFailure(eq(stale), any());
    }

    @Test
    public void testCallTool_confirmAddedAfterAssembly() {
        // mock 方法：装配时不需要确认，执行前改为需要确认
        AiMcpDO mcp = buildMcp(1L, "GitHub");
        AiMcpDO latest = buildMcp(1L, "GitHub").setConfirmTools(ImmutableList.of("search"));
        stubListTools(mcp, ImmutableList.of("search"));
        AiToolContext context = buildContext(ImmutableList.of(1L));
        List<AiToolCallback> callbacks = toolProvider.getToolCallbacks(context);
        when(mcpService.validateToolCallable(any(AiAgentDO.class), eq(USER_ID), eq(1L), eq("search"))).thenReturn(latest);

        // 调用，并断言异常
        AiToolExecutionException ex = assertThrows(AiToolExecutionException.class, () -> call(callbacks.get(0), "{}"));
        // 断言：本次不执行；登记到确认名单，重新调用时由运行时请求用户确认
        assertTrue(ex.getMessage().contains("需要用户确认"), ex.getMessage());
        assertEquals(ImmutableSet.of("github__search"), context.getConfirmToolNames());
        verify(mcpService, never()).callMcpTool(any(), any(), any());
    }

    @Test
    public void testCallTool_invalidArguments() {
        // mock 方法
        List<AiToolCallback> callbacks = buildTools(ImmutableList.of(buildMcp(1L, "GitHub")), ImmutableList.of("search"));

        // 调用，并断言异常：入参不是 JSON 对象时作为工具错误返回，不回显原始入参
        for (String input : ImmutableList.of("{bad", "[1]", "\"text\"", "null")) {
            AiToolExecutionException ex = assertThrows(AiToolExecutionException.class, () -> call(callbacks.get(0), input));
            assertTrue(ex.getMessage().contains("不是合法的 JSON 对象"), ex.getMessage());
        }
        // 断言：没有复查、调用
        verify(mcpService, never()).validateToolCallable(any(), any(), any(), any());
        verify(mcpService, never()).callMcpTool(any(), any(), any());
    }

    @Test
    public void testCallTool_usesLatestMcpConfig() {
        // 复查返回库里最新的 MCP：用最新配置调用，而不是会话开始时的快照
        AiMcpDO stale = buildMcp(1L, "GitHub");
        AiMcpDO latest = buildMcp(1L, "GitHub").setUrl("https://new.example.com/mcp");
        List<AiToolCallback> callbacks = buildTools(ImmutableList.of(stale), ImmutableList.of("search"));
        when(mcpService.validateToolCallable(any(AiAgentDO.class), eq(USER_ID), eq(1L), eq("search"))).thenReturn(latest);
        when(mcpService.callMcpTool(latest, "search", ImmutableMap.of())).thenReturn("ok");

        call(callbacks.get(0), "{}");

        verify(mcpService).callMcpTool(latest, "search", ImmutableMap.of());
        verify(mcpService, never()).callMcpTool(eq(stale), any(), any());
    }

    @Test
    public void testCallTool_approvedTargetChanged() {
        // 准备参数：用户已允许的续接调用，确认登记于 confirmTime；确认只记了工具名 github__search
        long confirmTime = System.currentTimeMillis();
        LocalDateTime before = LocalDateTimeUtil.of(confirmTime).minusMinutes(5);
        LocalDateTime after = LocalDateTimeUtil.of(confirmTime).plusSeconds(3);
        // mock 方法：确认之后 Agent 换绑了另一个同名的 MCP（编号 2），同一个工具名指向了它
        AiMcpDO swapped = buildMcp(2L, "GitHub").setConfirmTools(ImmutableList.of("search"));
        swapped.setUpdateTime(before);
        stubListTools(swapped, ImmutableList.of("search"));
        AiToolContext context = buildContext(ImmutableList.of(2L));
        context.getAgent().setUpdateTime(after);
        AiToolCallback callback = toolProvider.getToolCallbacks(context).get(0);
        assertEquals("github__search", callback.getToolDefinition().name());
        when(mcpService.validateToolCallable(any(AiAgentDO.class), eq(USER_ID), eq(2L), eq("search"))).thenReturn(swapped);
        context.getApprovedConfirmTime().set(confirmTime);

        // 调用，并断言异常：Agent 的绑定在确认之后有变化，不执行
        AiToolExecutionException ex = assertThrows(AiToolExecutionException.class, () -> call(callback, "{}"));
        assertTrue(ex.getMessage().contains("没有执行"), ex.getMessage());
        // 调用，并断言异常：Agent 没变、MCP 的设置（名称、连接）在确认之后有变化，同样不执行
        context.getAgent().setUpdateTime(before);
        swapped.setUpdateTime(after);
        assertThrows(AiToolExecutionException.class, () -> call(callback, "{}"));
        // 调用，并断言异常：同一秒内的修改（库中的时间可能截掉毫秒）也按有变化处理
        swapped.setUpdateTime(LocalDateTimeUtil.of(confirmTime).withNano(0));
        assertThrows(AiToolExecutionException.class, () -> call(callback, "{}"));
        // 断言：都没有调用 MCP
        verify(mcpService, never()).callMcpTool(any(), any(), any());

        // 调用：确认之后都没有变化时照常执行；不是续接的已允许调用时不做这项检查
        swapped.setUpdateTime(before);
        when(mcpService.callMcpTool(swapped, "search", ImmutableMap.of())).thenReturn("ok");
        assertEquals("ok", call(callback, "{}"));
        context.getApprovedConfirmTime().set(null);
        swapped.setUpdateTime(after);
        assertEquals("ok", call(callback, "{}"));
        verify(mcpService, times(2)).callMcpTool(swapped, "search", ImmutableMap.of());
    }

    // ========== Tool Search ==========

    @Test
    public void testGetToolCallbacks_belowThresholdExposesDirectly() {
        AiMcpDO mcp = buildMcp(1L, "big");
        List<String> toolNames = IntStream.range(0, 9).mapToObj(i -> "tool_" + i).collect(Collectors.toList());

        List<AiToolCallback> callbacks = buildTools(ImmutableList.of(mcp), toolNames);

        assertEquals(9, callbacks.size());
        assertNull(toolProvider.getSystemPrompt(buildContext(ImmutableList.of(1L)), callbacks));
    }

    @Test
    public void testGetToolCallbacks_atThresholdUsesToolSearch() {
        AiMcpDO first = buildMcp(1L, "weather");
        AiMcpDO second = buildMcp(2L, "docs");
        List<String> firstTools = ImmutableList.of("get_weather", "get_forecast", "get_alerts", "list_cities", "get_history");
        List<String> secondTools = ImmutableList.of("search_docs", "read_doc", "list_docs", "create_doc", "delete_doc");
        when(mcpService.getUsableMcpList(any(AiAgentDO.class), eq(USER_ID))).thenReturn(ImmutableList.of(first, second));
        when(mcpService.getMcpToolList(first)).thenReturn(buildTools(firstTools));
        when(mcpService.getMcpToolList(second)).thenReturn(buildTools(secondTools));
        AiToolContext context = buildContext(ImmutableList.of(1L, 2L));

        // 总数 10 个：只暴露检索与代理调用两个元工具
        List<AiToolCallback> callbacks = toolProvider.getToolCallbacks(context);
        assertEquals(ImmutableList.of("mcp_tool_search", "mcp_tool_call"), names(callbacks));
        assertNotNull(toolProvider.getSystemPrompt(context, callbacks));

        // 按关键词检索：命中的工具排在前面，并带入参 Schema
        List<Map<String, Object>> found = JsonUtils.parseObject(call(callbacks.get(0), "{\"query\":\"weather\"}"),
                new com.fasterxml.jackson.core.type.TypeReference<List<Map<String, Object>>>() {});
        assertEquals("weather__get_weather", found.get(0).get("name"));
        assertTrue(found.size() <= 8);
        assertNotNull(found.get(0).get("inputSchema"));

        // 代理调用：回到原始工具名；未知工具给出提示
        when(mcpService.validateToolCallable(any(AiAgentDO.class), eq(USER_ID), eq(1L), eq("get_weather"))).thenReturn(first);
        when(mcpService.callMcpTool(eq(first), eq("get_weather"), any())).thenReturn("晴");
        assertEquals("晴", call(callbacks.get(1), "{\"name\":\"weather__get_weather\",\"arguments\":{\"city\":\"北京\"}}"));
        verify(mcpService).callMcpTool(first, "get_weather", ImmutableMap.of("city", "北京"));
        assertTrue(call(callbacks.get(1), "{\"name\":\"nope\"}").contains("不存在"));
        verify(mcpService, never()).callMcpTool(eq(second), any(), any());
    }

    @Test
    public void testGetToolCallbacks_thresholdConfigurable() {
        YudaoAiProperties properties = new YudaoAiProperties();
        properties.getMcp().setToolSearchThreshold(2);
        ReflectionTestUtils.setField(toolProvider, "aiProperties", properties);

        assertEquals(ImmutableList.of("mcp_tool_search", "mcp_tool_call"),
                names(buildTools(ImmutableList.of(buildMcp(1L, "a")), ImmutableList.of("x", "y"))));
    }

    @Test
    public void testGetToolCallbacks_confirmToolsRegistered() {
        AiMcpDO mcp = buildMcp(1L, "GitHub").setAllowedTools(ImmutableList.of("search", "delete_repo"))
                .setConfirmTools(ImmutableList.of("delete_repo"));
        stubListTools(mcp, ImmutableList.of("search", "delete_repo"));
        AiToolContext context = buildContext(ImmutableList.of(1L));

        // 需确认的工具：登记到上下文，由统一的工具执行入口在调用前拦截
        assertEquals(ImmutableList.of("github__search", "github__delete_repo"), names(toolProvider.getToolCallbacks(context)));
        assertEquals(ImmutableSet.of("github__delete_repo"), context.getConfirmToolNames());
    }

    @Test
    public void testGetToolCallbacks_toolSearchKeepsConfirmToolsDirect() {
        YudaoAiProperties properties = new YudaoAiProperties();
        properties.getMcp().setToolSearchThreshold(2);
        ReflectionTestUtils.setField(toolProvider, "aiProperties", properties);
        AiMcpDO mcp = buildMcp(1L, "a").setConfirmTools(ImmutableList.of("y"));
        stubListTools(mcp, ImmutableList.of("x", "y"));
        AiToolContext context = buildContext(ImmutableList.of(1L));

        // 工具检索模式：需确认的工具不走代理调用，保持直接暴露，确认卡片才能对应到具体工具
        assertEquals(ImmutableList.of("mcp_tool_search", "mcp_tool_call", "a__y"), names(toolProvider.getToolCallbacks(context)));
        assertEquals(ImmutableSet.of("a__y"), context.getConfirmToolNames());
    }

    @Test
    public void testToolCallProxy_arguments() {
        // mock 方法
        AiMcpDO mcp = buildMcp(1L, "a");
        List<AiToolCallback> callbacks = buildProxyTools(mcp, buildContext(ImmutableList.of(1L)));
        when(mcpService.validateToolCallable(any(AiAgentDO.class), eq(USER_ID), eq(1L), eq("x"))).thenReturn(mcp);
        when(mcpService.callMcpTool(mcp, "x", ImmutableMap.of())).thenReturn("ok");

        // 调用，并断言异常：arguments 给出但不是对象，不能当成空对象调用
        for (String arguments : ImmutableList.of("\"oops\"", "[1]", "null")) {
            AiToolExecutionException ex = assertThrows(AiToolExecutionException.class,
                    () -> call(callbacks.get(1), "{\"name\":\"a__x\",\"arguments\":" + arguments + "}"));
            assertTrue(ex.getMessage().contains("arguments 必须是 JSON 对象"), ex.getMessage());
        }
        // 调用，并断言异常：入参 JSON 解析失败，检索、代理都作为工具错误返回
        assertThrows(AiToolExecutionException.class, () -> call(callbacks.get(0), "{bad"));
        assertThrows(AiToolExecutionException.class, () -> call(callbacks.get(1), "{bad"));
        verify(mcpService, never()).validateToolCallable(any(), any(), any(), any());
        // 调用：省略 arguments 时按空对象调用
        assertEquals("ok", call(callbacks.get(1), "{\"name\":\"a__x\"}"));
    }

    @Test
    public void testToolCallProxy_failureDescribedByLatestMcp() {
        // mock 方法
        AiMcpDO stale = buildMcp(1L, "a");
        AiMcpDO latest = buildMcp(1L, "a").setUrl("https://new.example.com/mcp?token=new-secret");
        List<AiToolCallback> callbacks = buildProxyTools(stale, buildContext(ImmutableList.of(1L)));
        IllegalStateException failure = new IllegalStateException("连接失败 token=new-secret");
        when(mcpService.validateToolCallable(any(AiAgentDO.class), eq(USER_ID), eq(1L), eq("x"))).thenReturn(latest);
        when(mcpService.callMcpTool(latest, "x", ImmutableMap.of())).thenThrow(failure);
        when(mcpService.describeMcpFailure(latest, failure)).thenReturn("连接失败 token=***");

        // 调用，并断言异常
        AiToolExecutionException ex = assertThrows(AiToolExecutionException.class,
                () -> call(callbacks.get(1), "{\"name\":\"a__x\",\"arguments\":{}}"));
        // 断言
        assertEquals("MCP 工具调用失败：连接失败 token=***", ex.getMessage());
        verify(mcpService, never()).describeMcpFailure(eq(stale), any());
    }

    @Test
    public void testToolCallProxy_confirmAddedAfterAssembly() {
        // mock 方法：经代理调用的工具在执行前改为需要确认
        AiMcpDO mcp = buildMcp(1L, "a");
        AiMcpDO latest = buildMcp(1L, "a").setConfirmTools(ImmutableList.of("x"));
        AiToolContext context = buildContext(ImmutableList.of(1L));
        List<AiToolCallback> callbacks = buildProxyTools(mcp, context);
        when(mcpService.validateToolCallable(any(AiAgentDO.class), eq(USER_ID), eq(1L), eq("x"))).thenReturn(latest);

        // 调用，并断言异常
        AiToolExecutionException ex = assertThrows(AiToolExecutionException.class,
                () -> call(callbacks.get(1), "{\"name\":\"a__x\",\"arguments\":{}}"));
        // 断言：本次不执行；代理调用无法逐个确认，不登记确认名单（登记后会绕过确认直接执行）
        assertTrue(ex.getMessage().contains("需要用户确认"), ex.getMessage());
        assertTrue(context.getConfirmToolNames().isEmpty());
        verify(mcpService, never()).callMcpTool(any(), any(), any());
    }

    // ========== 测试数据 ==========

    private List<AiToolCallback> buildTools(List<AiMcpDO> mcps, List<String> toolNames) {
        when(mcpService.getUsableMcpList(any(AiAgentDO.class), eq(USER_ID))).thenReturn(mcps);
        for (AiMcpDO mcp : mcps) {
            when(mcpService.getMcpToolList(mcp)).thenReturn(buildTools(toolNames));
        }
        return toolProvider.getToolCallbacks(buildContext(mcps.stream().map(AiMcpDO::getId).collect(Collectors.toList())));
    }

    /**
     * 工具检索模式：阈值设为 2，MCP 暴露 x、y 两个工具，返回检索、代理两个工具
     */
    private List<AiToolCallback> buildProxyTools(AiMcpDO mcp, AiToolContext context) {
        YudaoAiProperties properties = new YudaoAiProperties();
        properties.getMcp().setToolSearchThreshold(2);
        ReflectionTestUtils.setField(toolProvider, "aiProperties", properties);
        stubListTools(mcp, ImmutableList.of("x", "y"));
        return toolProvider.getToolCallbacks(context);
    }

    private void stubListTools(AiMcpDO mcp, List<String> toolNames) {
        when(mcpService.getUsableMcpList(any(AiAgentDO.class), eq(USER_ID))).thenReturn(ImmutableList.of(mcp));
        when(mcpService.getMcpToolList(mcp)).thenReturn(buildTools(toolNames));
    }

    private static List<McpSchema.Tool> buildTools(List<String> toolNames) {
        return toolNames.stream().map(name -> McpSchema.Tool.builder(name)
                .description("测试工具 " + name).inputSchema(ImmutableMap.of("type", "object")).build()).collect(Collectors.toList());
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
        List<String> tools = new ArrayList<>(ImmutableList.of("search", "x", "y", "get_weather", "get_forecast", "get_alerts",
                "list_cities", "get_history", "search_docs", "read_doc", "list_docs", "create_doc", "delete_doc",
                "search_" + StrUtil.repeat("a", 80), "search_" + StrUtil.repeat("a", 80) + "_first", "search_" + StrUtil.repeat("a", 80) + "_second"));
        IntStream.range(0, 9).forEach(i -> tools.add("tool_" + i));
        return tools;
    }

    private static String call(AiToolCallback tool, String input) {
        return tool.call(input);
    }

    private static List<String> names(List<AiToolCallback> callbacks) {
        return callbacks.stream().map(callback -> callback.getToolDefinition().name()).collect(Collectors.toList());
    }

}
