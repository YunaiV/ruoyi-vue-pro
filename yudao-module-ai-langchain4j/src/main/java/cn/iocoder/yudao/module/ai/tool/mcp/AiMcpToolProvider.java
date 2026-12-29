package cn.iocoder.yudao.module.ai.tool.mcp;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.date.LocalDateTimeUtil;
import cn.hutool.core.map.MapUtil;
import cn.hutool.core.util.ReUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.digest.DigestUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import cn.iocoder.yudao.module.ai.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.mcp.AiMcpDO;
import cn.iocoder.yudao.module.ai.framework.ai.config.YudaoAiProperties;
import cn.iocoder.yudao.module.ai.framework.ai.core.tool.AiToolCallback;
import cn.iocoder.yudao.module.ai.framework.ai.core.tool.AiToolDefinition;
import cn.iocoder.yudao.module.ai.service.mcp.AiMcpService;
import cn.iocoder.yudao.module.ai.tool.AiToolContext;
import cn.iocoder.yudao.module.ai.tool.AiToolExecutionException;
import cn.iocoder.yudao.module.ai.tool.AiToolProvider;
import io.modelcontextprotocol.spec.McpSchema;
import jakarta.annotation.Resource;
import lombok.Value;
import lombok.experimental.Accessors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.AbstractMap;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * MCP 工具提供者：把 Agent 绑定的 MCP 服务暴露的工具，桥接为平台的 {@link AiToolCallback}，由会话运行时的工具循环执行
 *
 * 1. 工具名：MCP 名称净化 + "__" + 净化后的工具名；无有效名称时使用 MCP 编号；超过 64 字符或净化后重名时截短并追加摘要，
 *    摘要由 MCP 编号和原始工具名生成，与装配顺序无关；调用、授权复查仍使用原始工具名
 * 2. 入参：透传 MCP 工具的 JSON Schema，调用落地走 {@link AiMcpService#callMcpTool}；入参不是 JSON 对象时作为工具错误返回给模型
 * 3. 只暴露 MCP 配置的允许工具（为空则不暴露）；执行前按会话用户复查，装配后新改为需要确认的工具不执行；单个服务失败时跳过，不影响会话。
 *    用户已允许的调用，请求确认之后 Agent 绑定或 MCP 设置有变化时不执行（确认只记了工具名，同名可能已指向别的目标）
 * 4. 工具总数达到阈值（yudao.ai.mcp.tool-search-threshold，默认 10）时，改为 mcp_tool_search + mcp_tool_call 两个代理工具按需检索、调用，
 *    避免工具定义占满上下文，这里是轻量实现
 * 5. 工具错误统一抛出 {@link AiToolExecutionException}，由会话运行时的工具循环作为工具结果返回给模型，不中断本轮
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
    /**
     * 对模型暴露的工具名最大长度（OpenAI 兼容接口的限制）
     */
    private static final int NAME_MAX_LENGTH = 64;
    /**
     * 用户已允许的调用在请求确认之后执行目标有变化时的说明
     */
    static final String APPROVED_TARGET_CHANGED_MESSAGE = "MCP 工具（{}）在请求用户确认之后，Agent 的绑定或 MCP 的设置有变化，"
            + "用户允许的可能已不是同一个目标，没有执行。如仍需要，请单独重新调用该工具，等待用户再次确认";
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
    public List<AiToolCallback> getToolCallbacks(AiToolContext context) {
        // 1. 收集 Agent 可用 MCP 的工具
        List<McpTool> tools = buildTools(context);
        if (CollUtil.isEmpty(tools)) {
            return Collections.emptyList();
        }
        // 2.1 工具数量未达到阈值：直接暴露
        if (tools.size() < aiProperties.getMcp().getToolSearchThreshold()) {
            List<AiToolCallback> callbacks = new ArrayList<>(tools.size());
            for (McpTool tool : tools) {
                callbacks.add(buildDirectToolCallback(context, tool));
            }
            return callbacks;
        }
        // 2.2 达到阈值：改为检索 + 代理调用；需要用户确认的工具仍直接暴露，运行时按工具名在执行前暂停
        context.getToolTitles().put(NAME_TOOL_SEARCH, "检索 MCP 工具");
        context.getToolTitles().put(NAME_TOOL_CALL, "调用 MCP 工具");
        Map<String, McpTool> toolMap = new LinkedHashMap<>();
        List<AiToolCallback> callbacks = new ArrayList<>();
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
    private AiToolCallback buildDirectToolCallback(AiToolContext context, McpTool tool) {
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
    public String getSystemPrompt(AiToolContext context, List<AiToolCallback> toolCallbacks) {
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
        if (!agent.getMcpEnabled() || CollUtil.isEmpty(agent.getMcpIds())) {
            return Collections.emptyList();
        }
        // 1. 按允许工具过滤；同一 MCP 重复列出的同名工具只保留一个
        List<McpTool> candidates = new ArrayList<>();
        Set<String> keys = new HashSet<>();
        // 执行前按会话用户复查：MCP 启用，且属于会话用户或已公开
        for (AiMcpDO mcp : mcpService.getUsableMcpList(agent, context.getUserId())) {
            // 允许的工具为空表示没有勾选任何工具，不暴露该服务，也无需连接
            if (CollUtil.isEmpty(mcp.getAllowedTools())) {
                continue;
            }
            for (McpSchema.Tool tool : listTools(agent, mcp)) {
                if (mcp.getAllowedTools().contains(tool.name()) && keys.add(mcp.getId() + ":" + tool.name())) {
                    candidates.add(new McpTool(buildToolName(mcp, tool.name(), false), mcp, tool));
                }
            }
        }
        // 2. 重名（同名 MCP 的同名工具、净化后相同）的工具全部改用摘要名：不让其中某个占用原名，避免顺序变化后同一个名字指向别的工具
        Map<String, Integer> nameCounts = CollUtil.countMap(CollUtil.map(candidates, McpTool::name, true));
        List<McpTool> tools = new ArrayList<>(candidates.size());
        Set<String> names = new HashSet<>();
        for (McpTool candidate : candidates) {
            String name = nameCounts.get(candidate.name()) > 1
                    ? buildToolName(candidate.mcp(), candidate.tool().name(), true) : candidate.name();
            if (!names.add(name)) {
                log.warn("[buildTools][Agent({}) MCP({}) 工具({}) 名称冲突，未暴露]", agent.getId(),
                        candidate.mcp().getId(), candidate.tool().name());
                continue;
            }
            tools.add(new McpTool(name, candidate.mcp(), candidate.tool()));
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
            log.warn("[listTools][Agent({}) 加载 MCP({}) 工具失败，原因({})]", agent.getId(), mcp.getName(),
                    mcpService.describeMcpFailure(mcp, e));
            return Collections.emptyList();
        }
    }

    /**
     * 构建单个工具回调：入参 Schema 透传 + MCP 客户端调用落地
     */
    private AiToolCallback buildToolCallback(AiToolContext context, McpTool tool) {
        AiToolDefinition definition = AiToolDefinition.builder().name(tool.name())
                .description(StrUtil.nullToEmpty(tool.tool().description()))
                .inputSchema(JsonUtils.toJsonString(getInputSchema(tool.tool()))).build();
        return new AiToolCallback() {

            @Override
            public AiToolDefinition getToolDefinition() {
                return definition;
            }

            @Override
            public String call(String toolInput) {
                return callTool(context, tool, parseArguments(toolInput), false);
            }

        };
    }

    /**
     * 调用 MCP 工具：每次调用前复查授权；失败时只向模型返回脱敏后的信息
     *
     * @param context   工具上下文
     * @param tool      MCP 工具
     * @param arguments 工具参数
     * @param proxy     是否经 mcp_tool_call 代理调用
     * @return 工具结果
     */
    private String callTool(AiToolContext context, McpTool tool, Map<String, Object> arguments, boolean proxy) {
        String toolName = tool.tool().name();
        // 1. 复查最新状态（Agent 仍绑定、MCP 启用且可见、工具仍允许），取得最新的 MCP 配置
        AiMcpDO mcp;
        try {
            mcp = TenantUtils.execute(context.getTenantId(), () -> mcpService.validateToolCallable(
                    context.getAgent(), context.getUserId(), tool.mcp().getId(), toolName));
        } catch (ServiceException e) {
            // 复查不通过：作为工具错误返回给模型，不继续连接 MCP
            log.warn("[callTool][MCP({}) 工具({}) 拒绝调用，原因({})]", tool.mcp().getName(), toolName, e.getMessage());
            throw new AiToolExecutionException("MCP 工具调用失败：" + e.getMessage());
        } catch (Exception e) {
            String message = mcpService.describeMcpFailure(tool.mcp(), e);
            log.warn("[callTool][MCP({}) 工具({}) 复查失败，原因({})]", tool.mcp().getName(), toolName, message);
            throw new AiToolExecutionException("MCP 工具调用失败：" + message);
        }
        // 2.1 装配时不需要确认、执行前改为需要确认：本次没有经过用户确认，不执行
        if (CollUtil.contains(mcp.getConfirmTools(), toolName) && !context.getConfirmToolNames().contains(tool.name())) {
            log.warn("[callTool][MCP({}) 工具({}) 已改为需要确认，拒绝本次调用]", mcp.getName(), toolName);
            throw new AiToolExecutionException(buildConfirmAddedMessage(context, tool, proxy));
        }
        // 2.2 续接时用户已允许的调用：确认只记了工具名，请求确认之后 Agent 改了绑定（如换绑同名 MCP）或 MCP 改了设置（名称、连接、
        // 确认清单）时，同一个工具名可能已指向别的目标，不执行
        Long confirmTime = context.getApprovedConfirmTime().get();
        if (confirmTime != null && (isChangedSince(context.getAgent().getUpdateTime(), confirmTime)
                || isChangedSince(mcp.getUpdateTime(), confirmTime))) {
            log.warn("[callTool][MCP({}) 工具({}) 请求确认之后配置有变化，不执行已允许的调用]", mcp.getName(), toolName);
            throw new AiToolExecutionException(StrUtil.format(APPROVED_TARGET_CHANGED_MESSAGE, tool.name()));
        }
        // 3. 使用最新的 MCP 配置调用；工具结果会发给模型、落库展示，失败时按最新配置脱敏，不带原异常（避免通过 cause、堆栈泄露请求头、地址凭证）
        try {
            return TenantUtils.execute(context.getTenantId(), () -> mcpService.callMcpTool(mcp, toolName, arguments));
        } catch (Exception e) {
            String message = mcpService.describeMcpFailure(mcp, e);
            log.warn("[callTool][MCP({}) 工具({}) 调用失败，原因({})]", mcp.getName(), toolName, message);
            throw new AiToolExecutionException("MCP 工具调用失败：" + message);
        }
    }

    /**
     * 构建「装配后改为需要确认」的提示：直接暴露的工具登记到确认名单，重新调用时由运行时请求用户确认；
     * 代理调用无法逐个工具确认，下一轮装配时该工具会改为直接暴露
     */
    private static String buildConfirmAddedMessage(AiToolContext context, McpTool tool, boolean proxy) {
        if (proxy) {
            return StrUtil.format("MCP 工具（{}）已改为调用前需要用户确认，不能经 {} 调用，本次没有执行。请向用户说明，用户再次发送消息后可直接调用该工具重试",
                    tool.name(), NAME_TOOL_CALL);
        }
        context.getConfirmToolNames().add(tool.name());
        return StrUtil.format("MCP 工具（{}）已改为调用前需要用户确认，本次没有执行。请单独重新调用该工具，等待用户确认", tool.name());
    }

    /**
     * 配置是否在请求确认之后有变化：按秒比较，同一秒内的修改也算变化（库中的时间可能截掉毫秒），宁可不执行
     *
     * @param updateTime  配置的最后修改时间，可为空
     * @param confirmTime 请求确认的时间，毫秒时间戳
     * @return 是否有变化
     */
    private static boolean isChangedSince(LocalDateTime updateTime, long confirmTime) {
        return updateTime != null
                && !updateTime.isBefore(LocalDateTimeUtil.of(confirmTime).truncatedTo(ChronoUnit.SECONDS));
    }

    /**
     * 解析模型给出的入参：为空时视为空对象；不是 JSON 对象时作为工具错误返回给模型，不回显原始入参
     */
    private static Map<String, Object> parseArguments(String toolInput) {
        if (StrUtil.isBlank(toolInput)) {
            return new LinkedHashMap<>();
        }
        Map<String, Object> arguments = JsonUtils.parseMap(toolInput);
        if (arguments == null) {
            throw new AiToolExecutionException("MCP 工具入参不是合法的 JSON 对象，请按入参 Schema 传入 JSON 对象后重试");
        }
        return arguments;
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
     * 构建工具名：无有效 MCP 名称时使用编号；超过 64 字符或需要消歧时截短并追加摘要
     *
     * @param mcp      MCP 服务
     * @param toolName MCP 服务侧的原始工具名
     * @param digest   是否强制追加摘要（重名消歧）
     * @return 工具名，匹配 ^[a-zA-Z0-9_-]{1,64}$
     */
    static String buildToolName(AiMcpDO mcp, String toolName, boolean digest) {
        String prefix = slugify(mcp.getName());
        if (StrUtil.isEmpty(prefix)) {
            prefix = "mcp_" + mcp.getId();
        }
        String name = prefix + NAME_SEPARATOR + ReUtil.replaceAll(StrUtil.nullToEmpty(toolName), "[^a-zA-Z0-9_-]+", "_");
        if (!digest && name.length() <= NAME_MAX_LENGTH) {
            return name;
        }
        // 保留最多 47 字符前缀 + "_" + 16 位摘要；摘要由 MCP 编号和原始工具名生成，不同服务或工具不会重名，也不随装配顺序变化
        String suffix = DigestUtil.sha256Hex(mcp.getId() + ":" + toolName).substring(0, 16);
        return StrUtil.subPre(name, NAME_MAX_LENGTH - 17) + "_" + suffix;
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
    @Value
    @Accessors(fluent = true)
    private static class McpTool {

        /**
         * 工具名
         */
        String name;
        /**
         * 工具所属的 MCP 服务
         */
        AiMcpDO mcp;
        /**
         * MCP 服务返回的工具定义
         */
        McpSchema.Tool tool;

    }

    /**
     * mcp_tool_search：按关键词检索工具，返回名称、描述与入参 Schema
     */
    private static class ToolSearchCallback implements AiToolCallback {

        /**
         * 工具定义：名称、描述与入参 Schema
         */
        private static final AiToolDefinition DEFINITION = AiToolDefinition.builder().name(NAME_TOOL_SEARCH)
                .description("按关键词检索可用的外部（MCP）工具，返回工具名、描述与入参 JSON Schema。")
                .inputSchema("{\n"
                        + "  \"type\": \"object\",\n"
                        + "  \"properties\": {\n"
                        + "    \"query\": { \"type\": \"string\", \"description\": \"关键词，多个关键词用空格分隔\" }\n"
                        + "  },\n"
                        + "  \"required\": [\"query\"]\n"
                        + "}").build();

        /**
         * 可检索的工具；key 为工具名
         */
        private final Map<String, McpTool> toolMap;

        ToolSearchCallback(Map<String, McpTool> toolMap) {
            this.toolMap = toolMap;
        }

        @Override
        public AiToolDefinition getToolDefinition() {
            return DEFINITION;
        }

        @Override
        public String call(String toolInput) {
            Map<String, Object> args = parseArguments(toolInput);
            List<String> keywords = StrUtil.splitTrim(StrUtil.nullToEmpty(MapUtil.getStr(args, "query")), ' ');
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
    private class ToolCallProxyCallback implements AiToolCallback {

        /**
         * 工具定义：名称、描述与入参 Schema
         */
        private final AiToolDefinition definition = AiToolDefinition.builder().name(NAME_TOOL_CALL)
                .description("调用外部（MCP）工具：name 为 " + NAME_TOOL_SEARCH + " 返回的工具名，arguments 为符合其入参 Schema 的对象。")
                .inputSchema("{\n"
                        + "  \"type\": \"object\",\n"
                        + "  \"properties\": {\n"
                        + "    \"name\": { \"type\": \"string\", \"description\": \"工具名\" },\n"
                        + "    \"arguments\": { \"type\": \"object\", \"description\": \"工具参数\" }\n"
                        + "  },\n"
                        + "  \"required\": [\"name\"]\n"
                        + "}").build();

        /**
         * 工具上下文
         */
        private final AiToolContext context;
        /**
         * 可调用的工具；key 为工具名
         */
        private final Map<String, McpTool> toolMap;

        ToolCallProxyCallback(AiToolContext context, Map<String, McpTool> toolMap) {
            this.context = context;
            this.toolMap = toolMap;
        }

        @Override
        public AiToolDefinition getToolDefinition() {
            return definition;
        }

        @Override
        @SuppressWarnings("unchecked")
        public String call(String toolInput) {
            Map<String, Object> args = parseArguments(toolInput);
            String name = MapUtil.getStr(args, "name");
            McpTool tool = name != null ? toolMap.get(name) : null;
            if (tool == null) {
                return StrUtil.format("工具({})不存在，请先调用 {} 检索", name, NAME_TOOL_SEARCH);
            }
            // arguments 省略时按空对象调用；给出但不是对象（含 null、字符串、数组）时报错，不能当成空对象调用
            Object arguments = args.get("arguments");
            if (args.containsKey("arguments") && !(arguments instanceof Map)) {
                throw new AiToolExecutionException("arguments 必须是 JSON 对象，请按工具的入参 Schema 传入后重试");
            }
            return callTool(context, tool, arguments != null ? (Map<String, Object>) arguments : new LinkedHashMap<>(), true);
        }

    }

}
