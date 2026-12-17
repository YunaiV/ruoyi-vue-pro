package cn.iocoder.yudao.module.ai1.service.workflow.graph;

import com.alibaba.fastjson2.JSONObject;
import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link AiWorkflowRunGraphValidator} 的单元测试：MCP 工具、工具、消息推送、意图识别节点的配置与连线，
 * 大模型、Agent 节点的结构化输出，单节点试跑的配置校验
 *
 * @author 芋道源码
 */
public class AiWorkflowRunGraphValidatorNodeTest {

    private static final String START = node("start", "start", "{\"parameters\":[{\"name\":\"question\",\"required\":true}]}");
    private static final String INTENT = node("intent_1", "intent", "{\"modelId\":3,\"query\":\"{{start.question}}\","
            + "\"intents\":[{\"id\":\"refund\",\"name\":\"退款\",\"description\":\"申请退款、退货\"},{\"id\":\"invoice\",\"name\":\"开票\"}]}");
    private static final String SCHEMA = "{\\\"type\\\":\\\"object\\\",\\\"properties\\\":{\\\"city\\\":{\\\"type\\\":\\\"string\\\"}},\\\"required\\\":[\\\"city\\\"]}";

    @Test
    public void testValidate_newNodes_success() {
        // 开始 → 大模型（结构化输出）→ 意图识别（退款 → MCP → 工具；开票 → 消息推送；默认）→ 结束
        String llm = node("llm_1", "llm", "{\"modelId\":3,\"userPrompt\":\"{{start.question}}\","
                + "\"structuredOutput\":{\"enabled\":true,\"schema\":\"" + SCHEMA + "\"}}");
        String intent = node("intent_1", "intent", "{\"modelId\":3,\"query\":\"{{llm_1.structured.city}}\",\"instruction\":\"{{start.question}}\","
                + "\"intents\":[{\"id\":\"refund\",\"name\":\"退款\",\"description\":\"申请退款、退货\"},{\"id\":\"invoice\",\"name\":\"开票\"}],"
                + "\"timeoutSeconds\":60,\"maxRetries\":1}");
        String mcp = node("mcp_1", "mcp", "{\"mcpId\":5,\"toolName\":\"query_order\","
                + "\"arguments\":[{\"name\":\"city\",\"value\":\"{{llm_1.structured.city}}\"}],\"timeoutSeconds\":30}");
        String tool = node("tool_1", "tool", "{\"toolId\":7,\"arguments\":[{\"name\":\"order\",\"value\":\"{{mcp_1.json}}\"}]}");
        String channel = node("channel_1", "channel", "{\"channelId\":9,\"title\":\"开票申请\","
                + "\"content\":\"{{start.question}} / {{intent_1.intent}} / {{intent_1.reason}}\"}");
        String end = node("end", "end", "{\"outputs\":[{\"name\":\"branch\",\"value\":\"{{intent_1.branch}}\"}]}");
        AiWorkflowRunGraphValidator.Result result = AiWorkflowRunGraphValidator.validate(graph(
                ImmutableList.of(START, llm, intent, mcp, tool, channel, end), ImmutableList.of(
                        edge("e1", "start", "llm_1", null), edge("e2", "llm_1", "intent_1", null),
                        edge("e3", "intent_1", "mcp_1", "case:refund"), edge("e4", "mcp_1", "tool_1", null),
                        edge("e5", "tool_1", "end", null), edge("e6", "intent_1", "channel_1", "case:invoice"),
                        edge("e7", "channel_1", "end", null), edge("e8", "intent_1", "end", "default"))));
        assertEquals(ImmutableList.of(), result.getErrors());
        assertNotNull(result.getGraph());
        // 意图识别的多条出边按出口路由，不是并行分叉
        assertTrue(result.getGraph().getForkMap().isEmpty());
    }

    @Test
    public void testValidate_intentEdges() {
        String end = node("end", "end", "{\"outputs\":[{\"name\":\"text\",\"value\":\"x\"}]}");
        // 默认出口、开票意图没有连线；多一条没有对应意图的连线
        List<AiWorkflowGraphError> errors = AiWorkflowRunGraphValidator.validate(graph(ImmutableList.of(START, INTENT, end), ImmutableList.of(
                edge("e1", "start", "intent_1", null), edge("e2", "intent_1", "end", "case:refund"),
                edge("e3", "intent_1", "end", "case:none")))).getErrors();
        assertEquals(3, errors.size());
        assertTrue(errors.stream().anyMatch(error -> "e3".equals(error.getEdgeId())
                && error.getMessage().contains("意图识别(intent_1)的连线(e3)没有对应的意图")), errors.toString());
        assertTrue(errors.stream().anyMatch(error -> "case:invoice".equals(error.getField())
                && error.getMessage().contains("意图(invoice)未连线")), errors.toString());
        assertTrue(errors.stream().anyMatch(error -> "default".equals(error.getField())
                && error.getMessage().contains("其它意图未连线")), errors.toString());
    }

    @Test
    public void testValidate_intentConfigErrors() {
        assertNodeError("intent", "{\"query\":\"x\",\"intents\":[{\"id\":\"a\",\"name\":\"甲\"}]}", "模型不能为空");
        assertNodeError("intent", "{\"modelId\":3,\"intents\":[{\"id\":\"a\",\"name\":\"甲\"}]}", "识别内容不能为空");
        assertNodeError("intent", "{\"modelId\":3,\"query\":\"x\",\"intents\":[]}", "至少需要一个意图");
        assertNodeError("intent", "{\"modelId\":3,\"query\":\"x\",\"intents\":[{\"id\":\"default\",\"name\":\"甲\"}]}", "不能是 default");
        assertNodeError("intent", "{\"modelId\":3,\"query\":\"x\",\"intents\":[{\"id\":\"a\",\"name\":\"甲\"},{\"id\":\"a\",\"name\":\"乙\"}]}", "意图编号(a)重复");
        assertNodeError("intent", "{\"modelId\":3,\"query\":\"x\",\"intents\":[{\"id\":\"a\",\"name\":\"甲\"},{\"id\":\"b\",\"name\":\" 甲 \"}]}", "意图名称(甲)重复");
        assertNodeError("intent", "{\"modelId\":3,\"query\":\"x\",\"intents\":[{\"id\":\"a\",\"name\":\" \"}]}", "意图名称不能为空");
        assertNodeError("intent", "{\"modelId\":3,\"query\":\"x\",\"intents\":[{\"id\":\"a\",\"name\":\"甲\",\"description\":1}]}", "意图说明必须是文本");
        assertNodeError("intent", "{\"modelId\":3,\"query\":\"{{none.text}}\",\"intents\":[{\"id\":\"a\",\"name\":\"甲\"}]}", "指向的节点不存在");
        assertNodeError("intent", "{\"modelId\":3,\"query\":\"x\",\"maxRetries\":3,\"intents\":[{\"id\":\"a\",\"name\":\"甲\"}]}", "重试次数必须在 0 ~ 2 之间");
    }

    @Test
    public void testValidate_mcpToolChannelConfigErrors() {
        assertNodeError("mcp", "{\"toolName\":\"t\"}", "MCP 服务不能为空");
        assertNodeError("mcp", "{\"mcpId\":5}", "工具名称不能为空");
        assertNodeError("mcp", "{\"mcpId\":5,\"toolName\":\"t\",\"arguments\":{}}", "入参必须是数组");
        assertNodeError("mcp", "{\"mcpId\":5,\"toolName\":\"t\",\"arguments\":[{\"name\":\"a\",\"value\":\"1\"},{\"name\":\"a\",\"value\":\"2\"}]}", "入参(a)重复");
        assertNodeError("mcp", "{\"mcpId\":5,\"toolName\":\"t\",\"arguments\":[{\"name\":\"a\",\"value\":\"{{start.question.}}\"}]}", "格式不正确");
        assertNodeError("mcp", "{\"mcpId\":5,\"toolName\":\"t\",\"timeoutSeconds\":121}", "超时秒数必须在 1 ~ 120 之间");
        assertNodeError("tool", "{}", "工具不能为空");
        assertNodeError("tool", "{\"toolId\":7,\"arguments\":[{\"name\":\"\",\"value\":\"1\"}]}", "入参的名称不能为空");
        assertNodeError("tool", "{\"toolId\":7,\"arguments\":[{\"name\":\"a\",\"value\":1}]}", "入参(a)的值必须是文本");
        assertNodeError("tool", "{\"toolId\":7,\"timeoutSeconds\":61}", "超时秒数必须在 1 ~ 60 之间");
        assertNodeError("channel", "{\"content\":\"x\"}", "消息渠道不能为空");
        assertNodeError("channel", "{\"channelId\":9,\"content\":\" \"}", "消息内容不能为空");
        assertNodeError("channel", "{\"channelId\":9,\"title\":1,\"content\":\"x\"}", "标题必须是文本");
    }

    @Test
    public void testValidate_structuredOutputErrors() {
        String prefix = "{\"modelId\":3,\"userPrompt\":\"x\",\"structuredOutput\":";
        assertNodeError("llm", prefix + "1}", "结构化输出格式不正确");
        assertNodeError("llm", prefix + "{\"enabled\":\"yes\"}}", "结构化输出的开关必须是布尔值");
        assertNodeError("llm", prefix + "{\"enabled\":true}}", "结构化输出的 JSON Schema 不能为空");
        assertNodeError("llm", prefix + "{\"enabled\":true,\"schema\":\"abc\"}}", "不是合法的 JSON 对象");
        assertNodeError("llm", prefix + "{\"enabled\":true,\"schema\":\"{\\\"type\\\":\\\"array\\\"}\"}}", "顶层的 type 必须是 object");
        assertNodeError("llm", prefix + "{\"enabled\":true,\"schema\":\"{\\\"type\\\":\\\"object\\\",\\\"properties\\\":{}}\"}}", "properties 至少需要一个属性");
        assertNodeError("llm", prefix + "{\"enabled\":true,\"schema\":\"{\\\"type\\\":\\\"object\\\",\\\"properties\\\":{\\\"a\\\":{}},\\\"required\\\":[\\\"b\\\"]}\"}}",
                "required 里的属性(b)没有在 properties 定义");
        assertNodeError("agent", "{\"agentId\":10,\"prompt\":\"x\",\"structuredOutput\":{\"enabled\":true,\"schema\":\"\"}}",
                "结构化输出的 JSON Schema 不能为空");

        // 没有开启时不校验 Schema
        String llm = node("n_1", "llm", prefix + "{\"enabled\":false,\"schema\":\"abc\"}}");
        String end = node("end", "end", "{\"outputs\":[{\"name\":\"text\",\"value\":\"{{n_1.text}}\"}]}");
        assertEquals(ImmutableList.of(), AiWorkflowRunGraphValidator.validate(graph(ImmutableList.of(START, llm, end),
                ImmutableList.of(edge("e1", "start", "n_1", null), edge("e2", "n_1", "end", null)))).getErrors());
    }

    @Test
    public void testValidateNodeConfig() {
        // 只校验节点自身：意图识别没有连线不要求出口；引用的上游节点不在图里也不报错（试跑时手填）
        AiWorkflowRunGraph.Node intent = new AiWorkflowRunGraph.Node("intent_1", "intent", null, JSONObject.parseObject(
                "{\"modelId\":3,\"query\":\"{{ghost.text}}\",\"intents\":[{\"id\":\"a\",\"name\":\"甲\"}]}"));
        assertEquals(ImmutableList.of(), AiWorkflowRunGraphValidator.validateNodeConfig(intent));

        // 节点配置与完整校验同一口径：开了结构化输出没填 Schema、超时超过上限、引用格式不正确
        AiWorkflowRunGraph.Node llm = new AiWorkflowRunGraph.Node("llm_1", "llm", null, JSONObject.parseObject(
                "{\"modelId\":3,\"userPrompt\":\"{{start.question.}}\",\"timeoutSeconds\":301,\"structuredOutput\":{\"enabled\":true}}"));
        List<AiWorkflowGraphError> errors = AiWorkflowRunGraphValidator.validateNodeConfig(llm);
        assertEquals(3, errors.size(), errors.toString());
        assertTrue(errors.stream().allMatch(error -> "llm_1".equals(error.getNodeId())), errors.toString());
        assertTrue(errors.stream().anyMatch(error -> error.getMessage().contains("格式不正确")), errors.toString());
        assertTrue(errors.stream().anyMatch(error -> error.getMessage().contains("超时秒数必须在 1 ~ 300 之间")), errors.toString());
        assertTrue(errors.stream().anyMatch(error -> error.getMessage().contains("结构化输出的 JSON Schema 不能为空")), errors.toString());
    }

    @Test
    public void testValidate_unknownOutputFieldOfNewNodes() {
        String mcp = node("n_1", "mcp", "{\"mcpId\":5,\"toolName\":\"t\"}");
        String end = node("end", "end", "{\"outputs\":[{\"name\":\"text\",\"value\":\"{{n_1.body}}\"}]}");
        List<AiWorkflowGraphError> errors = AiWorkflowRunGraphValidator.validate(graph(ImmutableList.of(START, mcp, end),
                ImmutableList.of(edge("e1", "start", "n_1", null), edge("e2", "n_1", "end", null)))).getErrors();
        assertEquals(1, errors.size());
        assertTrue(errors.get(0).getMessage().contains("引用{{n_1.body}}的字段不存在"), errors.toString());
    }

    @Test
    public void testValidate_parallelBranchOfNewNodes() {
        // 开始 → 分叉 {MCP；工具；消息推送} → 汇合 → 结束：三种节点可以作并行分支
        String mcp = node("mcp_1", "mcp", "{\"mcpId\":5,\"toolName\":\"t\"}");
        String tool = node("tool_1", "tool", "{\"toolId\":7}");
        String channel = node("channel_1", "channel", "{\"channelId\":9,\"content\":\"{{start.question}}\"}");
        String join = node("join", "template", "{\"template\":\"{{mcp_1.text}}{{tool_1.text}}{{channel_1.success}}\"}");
        String end = node("end", "end", "{\"outputs\":[{\"name\":\"text\",\"value\":\"{{join.output}}\"}]}");
        AiWorkflowRunGraphValidator.Result result = AiWorkflowRunGraphValidator.validate(graph(
                ImmutableList.of(START, mcp, tool, channel, join, end), ImmutableList.of(
                        edge("e1", "start", "mcp_1", null), edge("e2", "start", "tool_1", null), edge("e3", "start", "channel_1", null),
                        edge("e4", "mcp_1", "join", null), edge("e5", "tool_1", "join", null), edge("e6", "channel_1", "join", null),
                        edge("e7", "join", "end", null))));
        assertEquals(ImmutableList.of(), result.getErrors());
        assertEquals(3, result.getGraph().getForkMap().get("start").getBranches().size());
    }

    /**
     * 断言 开始 → 节点 → 结束 的图中，该节点有包含 messagePart 的配置错误
     */
    private static void assertNodeError(String type, String config, String messagePart) {
        String target = node("n_1", type, config);
        String end = node("end", "end", "{\"outputs\":[{\"name\":\"text\",\"value\":\"x\"}]}");
        List<AiWorkflowGraphError> errors = AiWorkflowRunGraphValidator.validate(graph(ImmutableList.of(START, target, end),
                ImmutableList.of(edge("e1", "start", "n_1", null), edge("e2", "n_1", "end", null)))).getErrors();
        assertTrue(errors.stream().anyMatch(error -> "n_1".equals(error.getNodeId()) && error.getMessage().contains(messagePart)),
                config + " → " + errors);
    }

    // ========== 构造图 ==========

    private static String node(String id, String type, String config) {
        return "{\"id\":\"" + id + "\",\"type\":\"" + type + "\",\"position\":{\"x\":0,\"y\":0},"
                + "\"data\":{\"name\":\"" + id + "\",\"config\":" + config + "}}";
    }

    private static String edge(String id, String source, String target, String sourceHandle) {
        return "{\"id\":\"" + id + "\",\"source\":\"" + source + "\",\"target\":\"" + target + "\""
                + (sourceHandle != null ? ",\"sourceHandle\":\"" + sourceHandle + "\"" : "") + "}";
    }

    private static String graph(List<String> nodes, List<String> edges) {
        return "{\"nodes\":[" + String.join(",", nodes) + "],\"edges\":[" + String.join(",", edges) + "]}";
    }

}
