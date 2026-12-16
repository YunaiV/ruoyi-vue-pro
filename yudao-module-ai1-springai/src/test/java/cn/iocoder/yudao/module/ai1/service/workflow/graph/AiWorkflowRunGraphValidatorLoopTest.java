package cn.iocoder.yudao.module.ai1.service.workflow.graph;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link AiWorkflowRunGraphValidator} 第 5、6 阶段节点的单元测试：循环容器（体内连线、入口、嵌套、引用范围、配置）、
 * 人工确认（表单字段、输出引用）、联网搜索、生图的配置
 *
 * @author 芋道源码
 */
public class AiWorkflowRunGraphValidatorLoopTest {

    private static final String START = node("start", "start", "{\"parameters\":[{\"name\":\"list\"}]}");
    private static final String LOOP = node("loop_1", "loop", "{\"mode\":\"ARRAY\",\"items\":\"{{start.list}}\","
            + "\"outputs\":[{\"name\":\"texts\",\"value\":\"{{tpl_b.output}}\"}]}");
    private static final String BODY = bodyNode("tpl_b", "template", "loop_1", "{\"template\":\"{{loop_1.index}}:{{loop_1.item}}\"}");

    private static String end(String value) {
        return node("end", "end", "{\"outputs\":[{\"name\":\"a\",\"value\":\"" + value + "\"}]}");
    }

    private static final List<String> LOOP_EDGES = Arrays.asList(edge("e1", "start", "loop_1"), edge("e2", "loop_1", "end"));

    // ========== 循环 ==========

    @Test
    public void testLoop_success() {
        AiWorkflowRunGraphValidator.Result result = AiWorkflowRunGraphValidator.validate(
                graph(Arrays.asList(START, LOOP, BODY, end("{{loop_1.texts}} {{loop_1.count}}")), LOOP_EDGES));
        assertEquals(Collections.emptyList(), result.getErrors());
        // 体内节点紧跟在循环节点之后
        assertEquals(Arrays.asList("start", "loop_1", "tpl_b", "end"), new ArrayList<>(result.getGraph().getNodeMap().keySet()));
        AiWorkflowRunGraph.Loop loop = result.getGraph().getLoopMap().get("loop_1");
        assertNotNull(loop);
        assertEquals("tpl_b", loop.getEntryNodeId());
        assertEquals(Collections.singletonList("tpl_b"), loop.getExitNodeIds());
        assertEquals("end", loop.getNextNodeId());
        assertEquals(AiWorkflowRunGraphValidator.LOOP_DEFAULT_MAX_ITERATIONS, loop.getMaxIterations());
        assertEquals("loop_1", result.getGraph().getNodeMap().get("tpl_b").getParentId());
    }

    @Test
    public void testLoop_referenceScope() {
        // 循环之后不能引用 item、体内节点
        assertError(graph(Arrays.asList(START, LOOP, BODY, end("{{loop_1.item}}")), LOOP_EDGES), "end", "字段不存在");
        assertError(graph(Arrays.asList(START, LOOP, BODY, end("{{tpl_b.output}}")), LOOP_EDGES), "end", null);
        // 体内不能引用循环的收集输出
        String body = bodyNode("tpl_b", "template", "loop_1", "{\"template\":\"{{loop_1.texts}}\"}");
        assertError(graph(Arrays.asList(START, LOOP, body, end("x")), LOOP_EDGES), "tpl_b", "字段不存在");
    }

    @Test
    public void testLoop_crossContainerEdge() {
        List<String> edges = new ArrayList<>(LOOP_EDGES);
        edges.add(edge("e3", "start", "tpl_b"));
        List<AiWorkflowGraphError> errors = AiWorkflowRunGraphValidator.validate(
                graph(Arrays.asList(START, LOOP, BODY, end("x")), edges)).getErrors();
        assertEquals(1, errors.size());
        assertEquals("e3", errors.get(0).getEdgeId());
        assertTrue(errors.get(0).getMessage().contains("不能跨越循环容器"));
    }

    @Test
    public void testLoop_nestedAndForbidden() {
        String innerLoop = bodyNode("loop_2", "loop", "loop_1", "{\"mode\":\"COUNT\",\"count\":1}");
        assertError(graph(Arrays.asList(START, LOOP, BODY, innerLoop, end("x")), LOOP_EDGES), "loop_2", "循环不能嵌套");
        String orphan = bodyNode("tpl_c", "template", "start", "{\"template\":\"x\"}");
        assertError(graph(Arrays.asList(START, LOOP, BODY, orphan, end("x")), LOOP_EDGES), "tpl_c", "不存在或不是循环节点");
    }

    @Test
    public void testLoop_bodyStructure() {
        // 体内为空
        assertError(graph(Arrays.asList(START, LOOP, end("x")), LOOP_EDGES), "loop_1", "至少需要一个节点");
        // 两个入口
        String body2 = bodyNode("tpl_c", "template", "loop_1", "{\"template\":\"x\"}");
        assertError(graph(Arrays.asList(START, LOOP, BODY, body2, end("x")), LOOP_EDGES), "loop_1", "只有一个入口");
        // 体内并行分叉
        String body3 = bodyNode("tpl_d", "template", "loop_1", "{\"template\":\"x\"}");
        List<String> edges = new ArrayList<>(LOOP_EDGES);
        edges.add(edge("e3", "tpl_b", "tpl_c"));
        edges.add(edge("e4", "tpl_b", "tpl_d"));
        assertError(graph(Arrays.asList(START, LOOP, BODY, body2, body3, end("x")), edges), "tpl_b", "不能并行分叉");
    }

    @Test
    public void testLoop_config() {
        // 模式不合法、COUNT 超过最大轮数、输出名与 item 重名
        assertError(loopGraph("{\"mode\":\"BAD\"}"), "loop_1", "循环模式只能是");
        assertError(loopGraph("{\"mode\":\"COUNT\",\"count\":30,\"maxIterations\":10}"), "loop_1", "循环次数");
        assertError(loopGraph("{\"mode\":\"COUNT\"}"), "loop_1", "循环次数不能为空");
        assertError(loopGraph("{\"mode\":\"ARRAY\"}"), "loop_1", "循环数组");
        assertError(loopGraph("{\"mode\":\"COUNT\",\"count\":1,\"maxIterations\":101}"), "loop_1", "最大轮数");
        assertError(loopGraph("{\"mode\":\"COUNT\",\"count\":1,\"outputs\":[{\"name\":\"item\",\"value\":\"x\"}]}"),
                "loop_1", "不能是 item、index、count");
        // 通过
        assertEquals(Collections.emptyList(), AiWorkflowRunGraphValidator.validate(
                loopGraph("{\"mode\":\"COUNT\",\"count\":3,\"maxIterations\":3}")).getErrors());
    }

    @Test
    public void testLoop_outputValueRequired() {
        // 输出只填名称、值为空或空白：每轮只会收集到 null，不能通过
        assertError(loopGraph("{\"mode\":\"COUNT\",\"count\":1,\"outputs\":[{\"name\":\"texts\"}]}"),
                "loop_1", "输出(texts)的值不能为空");
        assertError(loopGraph("{\"mode\":\"COUNT\",\"count\":1,\"outputs\":[{\"name\":\"texts\",\"value\":\" \"}]}"),
                "loop_1", "输出(texts)的值不能为空");
        // 名称为空时只报名称，不重复报值
        List<AiWorkflowGraphError> errors = AiWorkflowRunGraphValidator.validate(
                loopGraph("{\"mode\":\"COUNT\",\"count\":1,\"outputs\":[{\"name\":\"\"}]}")).getErrors();
        assertEquals(1, errors.size(), errors.toString());
        assertTrue(errors.get(0).getMessage().contains("输出的名称不能为空"), errors.toString());
    }

    private static String loopGraph(String loopConfig) {
        return graph(Arrays.asList(START, node("loop_1", "loop", loopConfig), BODY, end("x")), LOOP_EDGES);
    }

    // ========== 人工确认 ==========

    @Test
    public void testConfirm_successAndOutputReference() {
        String confirm = node("confirm_1", "confirm", "{\"message\":\"请确认 {{start.list}}\",\"timeoutHours\":24,\"fields\":["
                + "{\"name\":\"approved\",\"type\":\"boolean\",\"required\":true},"
                + "{\"name\":\"level\",\"type\":\"select\",\"options\":[\"高\",\"低\"]}]}");
        String graph = graph(Arrays.asList(START, confirm, end("{{confirm_1.approved}} {{confirm_1.level}} "
                        + "{{confirm_1.confirmUserId}} {{confirm_1.confirmTime}}")),
                Arrays.asList(edge("e1", "start", "confirm_1"), edge("e2", "confirm_1", "end")));
        assertEquals(Collections.emptyList(), AiWorkflowRunGraphValidator.validate(graph).getErrors());
        // 引用不存在的字段
        String graph2 = graph(Arrays.asList(START, confirm, end("{{confirm_1.other}}")),
                Arrays.asList(edge("e1", "start", "confirm_1"), edge("e2", "confirm_1", "end")));
        assertError(graph2, "end", "字段不存在");
    }

    @Test
    public void testConfirm_config() {
        assertNodeError("confirm", "{}", "确认提示");
        assertNodeError("confirm", "{\"message\":\"m\",\"timeoutHours\":721}", "超时小时数");
        assertNodeError("confirm", "{\"message\":\"m\",\"fields\":{}}", "表单字段必须是数组");
        assertNodeError("confirm", "{\"message\":\"m\",\"fields\":[{\"name\":\"a\",\"type\":\"file\"}]}", "类型只能是");
        assertNodeError("confirm", "{\"message\":\"m\",\"fields\":[{\"name\":\"a\",\"type\":\"select\",\"options\":[]}]}", "至少需要一个选项");
        assertNodeError("confirm", "{\"message\":\"m\",\"fields\":[{\"name\":\"a\",\"type\":\"text\"},{\"name\":\"a\",\"type\":\"text\"}]}", "重复");
        assertNodeError("confirm", "{\"message\":\"m\",\"fields\":[{\"name\":\"confirmUserId\",\"type\":\"text\"}]}", "不能与确认人");
        assertNodeError("confirm", "{\"message\":\"m\",\"fields\":[{\"name\":\"1a\",\"type\":\"text\"}]}", "只能包含字母");
    }

    // ========== 联网搜索、生图 ==========

    @Test
    public void testSearch_config() {
        assertNodeError("search", "{}", "搜索内容");
        assertNodeError("search", "{\"query\":\"q\",\"count\":11}", "结果条数");
        assertNodeError("search", "{\"query\":\"q\",\"timeoutSeconds\":31}", "超时秒数");
        assertNodeError("search", "{\"query\":\"{{start.none}} {{x_1.text}}\"}", "x_1");
        // 通过，并且后续可以引用 text、results、total
        String search = node("n_1", "search", "{\"query\":\"{{start.list}}\",\"count\":3,\"summary\":true}");
        String graph = graph(Arrays.asList(START, search, end("{{n_1.text}} {{n_1.results}} {{n_1.total}}")),
                Arrays.asList(edge("e1", "start", "n_1"), edge("e2", "n_1", "end")));
        assertEquals(Collections.emptyList(), AiWorkflowRunGraphValidator.validate(graph).getErrors());
    }

    @Test
    public void testImage_config() {
        assertNodeError("image", "{\"prompt\":\"p\"}", "模型");
        assertNodeError("image", "{\"modelId\":1}", "提示词");
        assertNodeError("image", "{\"modelId\":1,\"prompt\":\"p\",\"referenceImageUrls\":\"a\"}", "参考图必须是数组");
        assertNodeError("image", "{\"modelId\":1,\"prompt\":\"p\",\"mode\":22}", "MJ 生成方式");
        assertNodeError("image", "{\"modelId\":1,\"prompt\":\"p\",\"timeoutSeconds\":601}", "超时秒数");
        // 通过，并且后续可以引用 url、urls、imageId、width、height
        String image = node("n_1", "image", "{\"modelId\":1,\"prompt\":\"画 {{start.list}}\",\"referenceImageUrls\":[\"{{start.list}}\"],"
                + "\"mode\":20,\"width\":1024,\"height\":1024}");
        String graph = graph(Arrays.asList(START, image, end("{{n_1.url}} {{n_1.urls}} {{n_1.imageId}} {{n_1.width}} {{n_1.height}}")),
                Arrays.asList(edge("e1", "start", "n_1"), edge("e2", "n_1", "end")));
        assertEquals(Collections.emptyList(), AiWorkflowRunGraphValidator.validate(graph).getErrors());
    }

    @Test
    public void testStart_parameterName() {
        // 参数名与引用、前端规则一致：去掉首尾空格后为字母、数字、下划线、中划线；按去掉空格后的名称判断重复
        String trimmed = graph(Arrays.asList(node("start", "start", "{\"parameters\":[{\"name\":\" q-1_x \"}]}"), end("{{start.q-1_x}}")),
                Arrays.asList(edge("e1", "start", "end")));
        assertEquals(Collections.emptyList(), AiWorkflowRunGraphValidator.validate(trimmed).getErrors());
        assertError(graph(Arrays.asList(node("start", "start", "{\"parameters\":[{\"name\":\"a.b\"}]}"), end("x")),
                Arrays.asList(edge("e1", "start", "end"))), "start", "只能包含字母、数字、下划线、中划线");
        assertError(graph(Arrays.asList(node("start", "start", "{\"parameters\":[{\"name\":\" q \"},{\"name\":\"q\"}]}"), end("x")),
                Arrays.asList(edge("e1", "start", "end"))), "start", "参数名(q)重复");
    }

    // ========== 辅助 ==========

    /**
     * 断言图校验不通过，并且有该节点（messagePart 不为空时还包含该内容）的错误
     */
    private static void assertError(String graph, String nodeId, String messagePart) {
        AiWorkflowRunGraphValidator.Result result = AiWorkflowRunGraphValidator.validate(graph);
        assertNull(result.getGraph());
        boolean matched = false;
        for (AiWorkflowGraphError error : result.getErrors()) {
            if (nodeId.equals(error.getNodeId()) && (messagePart == null || error.getMessage().contains(messagePart))) {
                matched = true;
                break;
            }
        }
        assertTrue(matched, nodeId + " / " + messagePart + " → " + result.getErrors());
    }

    /**
     * 断言 开始 → 节点 → 结束 的图中，该节点有包含 messagePart 的配置错误
     */
    private static void assertNodeError(String type, String config, String messagePart) {
        assertError(graph(Arrays.asList(START, node("n_1", type, config), end("x")),
                Arrays.asList(edge("e1", "start", "n_1"), edge("e2", "n_1", "end"))), "n_1", messagePart);
    }

    private static String node(String id, String type, String config) {
        return "{\"id\":\"" + id + "\",\"type\":\"" + type + "\",\"data\":{\"name\":\"" + id + "\",\"config\":" + config + "}}";
    }

    private static String bodyNode(String id, String type, String parentId, String config) {
        return "{\"id\":\"" + id + "\",\"type\":\"" + type + "\",\"parentNode\":\"" + parentId + "\","
                + "\"data\":{\"name\":\"" + id + "\",\"config\":" + config + "}}";
    }

    private static String edge(String id, String source, String target) {
        return "{\"id\":\"" + id + "\",\"source\":\"" + source + "\",\"target\":\"" + target + "\"}";
    }

    private static String graph(List<String> nodes, List<String> edges) {
        StringBuilder builder = new StringBuilder("{\"nodes\":[");
        for (int i = 0; i < nodes.size(); i++) {
            builder.append(i > 0 ? "," : "").append(nodes.get(i));
        }
        builder.append("],\"edges\":[");
        for (int i = 0; i < edges.size(); i++) {
            builder.append(i > 0 ? "," : "").append(edges.get(i));
        }
        return builder.append("]}").toString();
    }

}
