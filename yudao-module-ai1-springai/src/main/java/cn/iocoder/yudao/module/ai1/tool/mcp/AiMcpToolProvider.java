package cn.iocoder.yudao.module.ai1.tool.mcp;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.map.MapUtil;
import cn.hutool.core.util.ReUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.digest.DigestUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import cn.iocoder.yudao.module.ai1.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.mcp.AiMcpDO;
import cn.iocoder.yudao.module.ai1.framework.ai.config.YudaoAiProperties;
import cn.iocoder.yudao.module.ai1.service.mcp.AiMcpService;
import cn.iocoder.yudao.module.ai1.tool.AiToolContext;
import cn.iocoder.yudao.module.ai1.tool.AiToolProvider;
import io.modelcontextprotocol.spec.McpSchema;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.ai.tool.function.FunctionToolCallback;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.function.Function;

/**
 * MCP 工具提供者：把 Agent 绑定的 MCP 服务暴露的工具，桥接为 Spring AI ToolCallback
 *
 * 1. 工具名：MCP 名称净化 + "__" + 原始工具名；无有效名称时使用 MCP 编号，超长时保留摘要
 * 2. 入参：透传 MCP 工具的 JSON Schema，调用落地走 {@link AiMcpService#callMcpTool}
 * 3. 只暴露 MCP 配置的允许工具（为空则不暴露）；执行前按会话用户复查；单个服务失败时跳过，不影响会话
 * 4. 工具总数达到阈值（yudao.ai1.mcp.tool-search-threshold，默认 10）时，改为 mcp_tool_search + mcp_tool_call 两个代理工具按需检索、调用，
 *    避免工具定义占满上下文；Spring AI 当前版本没有现成的 Tool Search，这里是等价的轻量实现
 *
 * @author 芋道源码
 */
@Component
@Slf4j
public class AiMcpToolProvider implements AiToolProvider {

    /**
     * MCP 名称与工具名称的分隔符
     */
    private static final String NAME_SEPARATOR = "__";
    // TODO @AI：mcp tool search，和全局的 tool search 是不是一起？不应该有个单独的 mcp tool search 哇？对齐 claude code 这些的话；
    // 保留原因：目前只有 MCP 的工具数量由外部服务决定、可能很多；技能、知识库、联网 provider 各只暴露固定的一个工具，所以检索 + 代理调用只做在本 provider 内。
    // 对齐 Claude Code 的全局 Tool Search，要在 AiSessionStreamRuntime 汇总各 AiToolProvider 的编排层统一做延迟加载，并调整系统提示，
    // 涉及跨 provider 编排，本轮不扩范围
    /**
     * 代理工具名：检索 MCP 工具
     */
    public static final String NAME_TOOL_SEARCH = "mcp_tool_search";
    /**
     * 代理工具名：调用 MCP 工具
     */
    public static final String NAME_TOOL_CALL = "mcp_tool_call";
    /**
     * 检索工具单次返回的最大条数
     */
    private static final int TOOL_SEARCH_LIMIT = 8;

    @Resource
    private AiMcpService mcpService;
    @Resource
    private YudaoAiProperties aiProperties;

    @Override
    public List<ToolCallback> getToolCallbacks(AiToolContext context) {
        // 1. 收集 Agent 可用 MCP 的工具
        List<McpTool> tools = buildTools(context);
        if (CollUtil.isEmpty(tools)) {
            return Collections.emptyList();
        }
        // 2.1 工具数量未达到阈值：直接暴露
        if (tools.size() < aiProperties.getMcp().getToolSearchThreshold()) {
            List<ToolCallback> callbacks = new ArrayList<>(tools.size());
            for (McpTool tool : tools) {
                callbacks.add(buildDirectToolCallback(context, tool));
            }
            return callbacks;
        }
        // 2.2 达到阈值：改为检索 + 代理调用；需要用户确认的工具仍直接暴露，运行时按工具名在执行前暂停
        context.getToolTitles().put(NAME_TOOL_SEARCH, "检索 MCP 工具");
        context.getToolTitles().put(NAME_TOOL_CALL, "调用 MCP 工具");
        Map<String, McpTool> toolMap = new LinkedHashMap<>();
        List<ToolCallback> callbacks = new ArrayList<>();
        for (McpTool tool : tools) {
            if (isConfirmRequired(tool)) {
                callbacks.add(buildDirectToolCallback(context, tool));
            } else {
                toolMap.put(tool.name(), tool);
            }
        }
        if (!toolMap.isEmpty()) {
            callbacks.add(0, new ToolSearchCallback(toolMap));
            callbacks.add(1, new ToolCallProxyCallback(context, toolMap));
        }
        return callbacks;
    }

    /**
     * 直接暴露单个工具：登记标题；需要用户确认时登记到工具上下文
     */
    private ToolCallback buildDirectToolCallback(AiToolContext context, McpTool tool) {
        context.getToolTitles().put(tool.name(), "MCP · " + tool.mcp().getName());
        if (isConfirmRequired(tool)) {
            context.getConfirmToolNames().add(tool.name());
        }
        return buildToolCallback(context, tool);
    }

    /**
     * 工具调用前是否需要用户确认
     */
    private static boolean isConfirmRequired(McpTool tool) {
        return CollUtil.contains(tool.mcp().getConfirmTools(), tool.tool().name());
    }

    @Override
    public String getSystemPrompt(AiToolContext context, List<ToolCallback> toolCallbacks) {
        if (CollUtil.findOne(toolCallbacks, callback -> NAME_TOOL_SEARCH.equals(callback.getToolDefinition().name())) == null) {
            return null;
        }
        return "## MCP 工具\n可用的外部工具较多，需要时先调用 " + NAME_TOOL_SEARCH + " 按关键词检索工具，"
                + "再调用 " + NAME_TOOL_CALL + " 传入工具名与参数执行。";
    }

    /**
     * 收集 Agent 可用 MCP 的工具：MCP 开启、可被会话用户使用，按允许工具过滤
     */
    private List<McpTool> buildTools(AiToolContext context) {
        AiAgentDO agent = context.getAgent();
        if (!Boolean.TRUE.equals(agent.getMcpEnabled()) || CollUtil.isEmpty(agent.getMcpIds())) {
            return Collections.emptyList();
        }
        List<McpTool> tools = new ArrayList<>();
        Set<String> names = new HashSet<>();
        // 执行前按会话用户复查：MCP 启用，且属于会话用户或已公开
        for (AiMcpDO mcp : mcpService.getUsableMcpList(agent, context.getUserId())) {
            // 允许的工具为空表示没有勾选任何工具，不暴露该服务，也无需连接
            if (CollUtil.isEmpty(mcp.getAllowedTools())) {
                continue;
            }
            for (McpSchema.Tool tool : listTools(agent, mcp)) {
                if (!mcp.getAllowedTools().contains(tool.name())) {
                    continue;
                }
                String name = buildToolName(mcp, tool);
                if (names.add(name)) {
                    tools.add(new McpTool(name, mcp, tool));
                }
            }
        }
        return tools;
    }

    /**
     * 列举 MCP 服务暴露的工具；失败时记录日志并返回空列表
     */
    private List<McpSchema.Tool> listTools(AiAgentDO agent, AiMcpDO mcp) {
        try {
            return mcpService.getMcpToolList(mcp);
        } catch (Exception e) {
            log.warn("[listTools][Agent({}) 加载 MCP({}) 工具失败：{}]", agent.getId(), mcp.getName(),
                    mcpService.describeMcpFailure(mcp, e));
            return Collections.emptyList();
        }
    }

    /**
     * 构建单个工具回调：入参 Schema 透传 + MCP 客户端调用落地
     */
    private ToolCallback buildToolCallback(AiToolContext context, McpTool tool) {
        Function<Map<String, Object>, String> function = arguments -> callTool(context, tool, arguments);
        return FunctionToolCallback.builder(tool.name(), function)
                .description(StrUtil.nullToEmpty(tool.tool().description()))
                .inputType(Map.class)
                .inputSchema(JsonUtils.toJsonString(getInputSchema(tool.tool())))
                .build();
    }

    /**
     * 调用 MCP 工具：每次调用前复查授权；失败时只向模型返回脱敏后的信息
     */
    private String callTool(AiToolContext context, McpTool tool, Map<String, Object> arguments) {
        try {
            // 每次调用都复查最新状态（Agent 仍绑定、MCP 启用且可见、工具仍允许）；使用最新的 MCP 配置调用
            return TenantUtils.execute(context.getTenantId(), () -> {
                AiMcpDO mcp = mcpService.validateToolCallable(context.getAgent(), context.getUserId(),
                        tool.mcp().getId(), tool.tool().name());
                return mcpService.callMcpTool(mcp, tool.tool().name(), arguments);
            });
        } catch (ServiceException e) {
            // 复查不通过：作为工具错误返回给模型，不继续连接 MCP
            log.warn("[callTool][MCP({}) 工具({}) 拒绝调用：{}]", tool.mcp().getName(), tool.tool().name(), e.getMessage());
            throw new IllegalStateException("MCP 工具调用失败：" + e.getMessage());
        } catch (Exception e) {
            // 工具结果会发给模型、落库展示：只传脱敏后的信息，不带原异常（避免通过 cause、堆栈泄露请求头、地址凭证）
            String message = mcpService.describeMcpFailure(tool.mcp(), e);
            log.warn("[callTool][MCP({}) 工具({}) 调用失败：{}]", tool.mcp().getName(), tool.tool().name(), message);
            throw new IllegalStateException("MCP 工具调用失败：" + message);
        }
    }

    /**
     * 获得工具的入参 Schema；为空时使用空的 object Schema
     */
    private static Map<String, Object> getInputSchema(McpSchema.Tool tool) {
        Map<String, Object> inputSchema = tool.inputSchema();
        if (MapUtil.isEmpty(inputSchema)) {
            inputSchema = new HashMap<>();
            inputSchema.put("type", "object");
            inputSchema.put("properties", new HashMap<>());
        }
        return inputSchema;
    }

    /**
     * 构建工具名：无有效 MCP 名称时使用编号；超过 64 字符时截短并追加摘要，避免截断后重名
     *
     * @param mcp  MCP 服务
     * @param tool MCP 工具
     * @return 工具名
     */
    static String buildToolName(AiMcpDO mcp, McpSchema.Tool tool) {
        String prefix = slugify(mcp.getName());
        if (StrUtil.isEmpty(prefix)) {
            prefix = "mcp_" + mcp.getId();
        }
        String name = prefix + NAME_SEPARATOR + tool.name();
        // OpenAI 兼容接口的工具名最多 64 字符，保留 47 字符前缀 + "_" + 16 位摘要。
        // 摘要由 MCP 编号和原始工具名生成，避免不同服务或工具截断后重名。
        if (name.length() > 64) {
            String suffix = DigestUtil.sha256Hex(mcp.getId() + ":" + tool.name()).substring(0, 16);
            name = name.substring(0, 47) + "_" + suffix;
        }
        return name;
    }

    /**
     * 名称净化：只保留小写字母、数字、下划线（工具名需匹配 ^[a-zA-Z0-9_-]+$）
     */
    static String slugify(String name) {
        if (StrUtil.isBlank(name)) {
            return "";
        }
        String slug = ReUtil.replaceAll(name.toLowerCase(Locale.ROOT), "[^a-z0-9_]+", "_");
        slug = ReUtil.replaceAll(slug, "_+", "_");
        return ReUtil.replaceAll(slug, "^_+|_+$", "");
    }

    /**
     * MCP 工具
     *
     * @param name 对模型暴露的工具名
     * @param mcp  MCP 服务
     * @param tool MCP 工具定义
     */
    private record McpTool(String name, AiMcpDO mcp, McpSchema.Tool tool) {
    }

    /**
     * mcp_tool_search：按关键词检索工具，返回名称、描述与入参 Schema
     */
    private static class ToolSearchCallback implements ToolCallback {

        private static final ToolDefinition DEFINITION = ToolDefinition.builder().name(NAME_TOOL_SEARCH)
                .description("按关键词检索可用的外部（MCP）工具，返回工具名、描述与入参 JSON Schema。")
                .inputSchema("""
                        {
                          "type": "object",
                          "properties": {
                            "query": { "type": "string", "description": "关键词，多个关键词用空格分隔" }
                          },
                          "required": ["query"]
                        }""").build();

        private final Map<String, McpTool> toolMap;

        ToolSearchCallback(Map<String, McpTool> toolMap) {
            this.toolMap = toolMap;
        }

        @Override
        public ToolDefinition getToolDefinition() {
            return DEFINITION;
        }

        @Override
        public String call(String toolInput, ToolContext toolContext) {
            return call(toolInput);
        }

        @Override
        public String call(String toolInput) {
            Map<String, Object> args = JsonUtils.parseMap(toolInput);
            List<String> keywords = StrUtil.splitTrim(args != null ? StrUtil.nullToEmpty(MapUtil.getStr(args, "query")) : "", ' ');
            // 按命中关键词数排序，未命中时返回前几个
            List<Map.Entry<McpTool, Integer>> scored = new ArrayList<>();
            for (McpTool tool : toolMap.values()) {
                String text = (tool.name() + " " + StrUtil.nullToEmpty(tool.tool().description())).toLowerCase(Locale.ROOT);
                int score = 0;
                for (String keyword : keywords) {
                    if (text.contains(keyword.toLowerCase(Locale.ROOT))) {
                        score++;
                    }
                }
                scored.add(new AbstractMap.SimpleEntry<>(tool, score));
            }
            scored.sort((a, b) -> Integer.compare(b.getValue(), a.getValue()));
            List<Map<String, Object>> result = new ArrayList<>();
            for (Map.Entry<McpTool, Integer> entry : scored) {
                if (result.size() >= TOOL_SEARCH_LIMIT) {
                    break;
                }
                McpTool tool = entry.getKey();
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("name", tool.name());
                item.put("description", StrUtil.nullToEmpty(tool.tool().description()));
                item.put("inputSchema", getInputSchema(tool.tool()));
                result.add(item);
            }
            return JsonUtils.toJsonString(result);
        }

    }

    /**
     * mcp_tool_call：按工具名代理调用 MCP 工具
     */
    private class ToolCallProxyCallback implements ToolCallback {

        private final ToolDefinition definition = ToolDefinition.builder().name(NAME_TOOL_CALL)
                .description("调用外部（MCP）工具：name 为 " + NAME_TOOL_SEARCH + " 返回的工具名，arguments 为符合其入参 Schema 的对象。")
                .inputSchema("""
                        {
                          "type": "object",
                          "properties": {
                            "name": { "type": "string", "description": "工具名" },
                            "arguments": { "type": "object", "description": "工具参数" }
                          },
                          "required": ["name"]
                        }""").build();

        private final AiToolContext context;
        private final Map<String, McpTool> toolMap;

        ToolCallProxyCallback(AiToolContext context, Map<String, McpTool> toolMap) {
            this.context = context;
            this.toolMap = toolMap;
        }

        @Override
        public ToolDefinition getToolDefinition() {
            return definition;
        }

        @Override
        public String call(String toolInput, ToolContext toolContext) {
            return call(toolInput);
        }

        @Override
        @SuppressWarnings("unchecked")
        public String call(String toolInput) {
            Map<String, Object> args = JsonUtils.parseMap(toolInput);
            String name = args != null ? MapUtil.getStr(args, "name") : null;
            McpTool tool = name != null ? toolMap.get(name) : null;
            if (tool == null) {
                return StrUtil.format("工具({})不存在，请先调用 {} 检索", name, NAME_TOOL_SEARCH);
            }
            Object arguments = args.get("arguments");
            return callTool(context, tool, arguments instanceof Map ? (Map<String, Object>) arguments : Collections.emptyMap());
        }

    }

}
