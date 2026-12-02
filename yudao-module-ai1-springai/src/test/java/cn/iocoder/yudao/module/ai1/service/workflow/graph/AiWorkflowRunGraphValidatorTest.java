package cn.iocoder.yudao.module.ai1.service.workflow.graph;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link AiWorkflowRunGraphValidator}、{@link AiWorkflowGraphParser} 的单元测试：连线规则（条件分支、汇合、并行分叉与顺序链分支）、节点配置、
 * 必然先执行完的节点引用；结构校验与完整校验的边界；引用的渲染与取值
 *
 * @author 芋道源码
 */
public class AiWorkflowRunGraphValidatorTest {

    private static final String START = node("start", "start", "{\"parameters\":[{\"name\":\"question\",\"required\":true}]}");
    private static final String KB = node("kb_1", "knowledge", "{\"knowledgeId\":1,\"query\":\"{{start.question}}\",\"topK\":5}");
    private static final String LLM = node("llm_1", "llm", "{\"modelId\":3,\"userPrompt\":\"问题：{{start.question}}\\n资料：{{kb_1.text}}\"}");
    private static final String COND = node("cond_1", "condition", "{\"cases\":[{\"id\":\"c1\",\"logic\":\"AND\",\"conditions\":"
            + "[{\"left\":\"{{llm_1.text}}\",\"operator\":\"CONTAINS\",\"right\":\"转人工\"}]}]}");
    private static final String TPL = node("tpl_1", "template", "{\"template\":\"转人工：{{llm_1.text}}\"}");

    /**
     * 开始 → 知识检索 → 大模型 → 条件（c1 → 模板 → 结束；默认 → 结束）
     */
    private static String validGraph(String end) {
        return graph(List.of(START, KB, LLM, COND, TPL, end), List.of(
                edge("e1", "start", "kb_1", null), edge("e2", "kb_1", "llm_1", null),
                edge("e3", "llm_1", "cond_1", null), edge("e4", "cond_1", "tpl_1", "case:c1"),
                edge("e5", "cond_1", "end", "default"), edge("e6", "tpl_1", "end", null)));
    }

    @Test
    public void testValidate_success() {
        String end = node("end", "end", "{\"outputs\":[{\"name\":\"answer\",\"value\":\"{{llm_1.text}}\"},"
                + "{\"name\":\"branch\",\"value\":\"{{cond_1.branch}}\"}]}");
        AiWorkflowRunGraphValidator.Result result = AiWorkflowRunGraphValidator.validate(validGraph(end));
        assertEquals(List.of(), result.getErrors());
        assertNotNull(result.getGraph());
        assertEquals("start", result.getGraph().getStartNodeId());
        assertEquals("end", result.getGraph().getEndNodeId());
        assertEquals(List.of("start", "kb_1", "llm_1", "cond_1", "tpl_1", "end"), List.copyOf(result.getGraph().getNodeMap().keySet()));
    }

    @Test
    public void testValidate_referenceInsideBranchAfterMerge() {
        // 结束节点在汇合之后，不能引用条件分支内的模板节点
        String end = node("end", "end", "{\"outputs\":[{\"name\":\"text\",\"value\":\"{{tpl_1.output}}\"}]}");
        List<AiWorkflowGraphError> errors = AiWorkflowRunGraphValidator.validate(validGraph(end)).getErrors();
        assertEquals(1, errors.size());
        assertEquals("end", errors.get(0).getNodeId());
        assertEquals("outputs[0].value", errors.get(0).getField());
        assertTrue(errors.get(0).getMessage().contains("不一定先执行"));
    }

    @Test
    public void testValidate_unknownOutputField() {
        String end = node("end", "end", "{\"outputs\":[{\"name\":\"text\",\"value\":\"{{llm_1.output}}\"}]}");
        List<AiWorkflowGraphError> errors = AiWorkflowRunGraphValidator.validate(validGraph(end)).getErrors();
        assertEquals(1, errors.size());
        assertTrue(errors.get(0).getMessage().contains("字段不存在"));
    }

    @Test
    public void testValidate_conditionDefaultNotConnected() {
        String end = node("end", "end", "{\"outputs\":[{\"name\":\"text\",\"value\":\"{{llm_1.text}}\"}]}");
        String graph = graph(List.of(START, KB, LLM, COND, TPL, end), List.of(
                edge("e1", "start", "kb_1", null), edge("e2", "kb_1", "llm_1", null),
                edge("e3", "llm_1", "cond_1", null), edge("e4", "cond_1", "tpl_1", "case:c1"),
                edge("e6", "tpl_1", "end", null)));
        List<AiWorkflowGraphError> errors = AiWorkflowRunGraphValidator.validate(graph).getErrors();
        assertEquals(1, errors.size());
        assertEquals("cond_1", errors.get(0).getNodeId());
        assertEquals("default", errors.get(0).getField());
    }

    @Test
    public void testValidate_conditionUnknownHandle() {
        String end = node("end", "end", "{\"outputs\":[{\"name\":\"text\",\"value\":\"x\"}]}");
        String graph = graph(List.of(START, KB, LLM, COND, TPL, end), List.of(
                edge("e1", "start", "kb_1", null), edge("e2", "kb_1", "llm_1", null),
                edge("e3", "llm_1", "cond_1", null), edge("e4", "cond_1", "tpl_1", "case:c1"),
                edge("e5", "cond_1", "end", "default"), edge("e7", "cond_1", "end", "case:c9"),
                edge("e6", "tpl_1", "end", null)));
        List<AiWorkflowGraphError> errors = AiWorkflowRunGraphValidator.validate(graph).getErrors();
        assertEquals(1, errors.size());
        assertEquals("e7", errors.get(0).getEdgeId());
    }

    /**
     * 开始 → 分叉 {a；b1 → b2（顺序链）} → 汇合 join → 结束
     */
    private static String parallelGraph(String b2Template, String joinTemplate) {
        String end = node("end", "end", "{\"outputs\":[{\"name\":\"text\",\"value\":\"{{join.output}}\"}]}");
        return graph(List.of(START, tpl("a", "A:{{start.question}}"), tpl("b1", "B1"), tpl("b2", b2Template),
                tpl("join", joinTemplate), end), List.of(
                edge("e1", "start", "a", null), edge("e2", "start", "b1", null), edge("e3", "b1", "b2", null),
                edge("e4", "a", "join", null), edge("e5", "b2", "join", null), edge("e6", "join", "end", null)));
    }

    @Test
    public void testValidate_parallelFork() {
        // 分支内引用分叉前、本分支前序节点；汇合节点引用全部分支
        AiWorkflowRunGraphValidator.Result result = AiWorkflowRunGraphValidator.validate(
                parallelGraph("{{b1.output}}{{start.question}}", "{{a.output}}|{{b2.output}}|{{b1.output}}"));
        assertEquals(List.of(), result.getErrors());
        AiWorkflowRunGraph.Fork fork = result.getGraph().getForkMap().get("start");
        assertEquals(List.of(List.of("a"), List.of("b1", "b2")), fork.getBranches());
        assertEquals("join", fork.getJoinNodeId());
        assertEquals(List.of("b1", "b2"), result.getGraph().getBranchMap().get("b2"));
    }

    @Test
    public void testValidate_parallelReferenceSiblingBranch() {
        List<AiWorkflowGraphError> errors = AiWorkflowRunGraphValidator.validate(
                parallelGraph("{{a.output}}", "x")).getErrors();
        assertEquals(1, errors.size());
        assertEquals("b2", errors.get(0).getNodeId());
        assertTrue(errors.get(0).getMessage().contains("其它并行分支"));
    }

    @Test
    public void testValidate_parallelForkDirectToJoin() {
        String end = node("end", "end", "{\"outputs\":[{\"name\":\"text\",\"value\":\"x\"}]}");
        String graph = graph(List.of(START, tpl("a", "A"), end), List.of(
                edge("e1", "start", "a", null), edge("e2", "start", "end", null), edge("e3", "a", "end", null)));
        List<AiWorkflowGraphError> errors = AiWorkflowRunGraphValidator.validate(graph).getErrors();
        assertEquals(1, errors.size());
        assertEquals("e2", errors.get(0).getEdgeId());
        assertTrue(errors.get(0).getMessage().contains("每个并行分支至少需要一个节点"));
    }

    @Test
    public void testValidate_parallelInvalidShape() {
        String end = node("end", "end", "{\"outputs\":[{\"name\":\"text\",\"value\":\"x\"}]}");
        // 1. 分支内再分叉
        String nested = graph(List.of(START, tpl("a", "A"), tpl("b", "B"), tpl("c", "C"), tpl("d", "D"), tpl("j", "J"), end),
                List.of(edge("e1", "start", "a", null), edge("e2", "start", "b", null), edge("e3", "a", "c", null),
                        edge("e4", "a", "d", null), edge("e5", "c", "j", null), edge("e6", "d", "j", null),
                        edge("e7", "b", "j", null), edge("e8", "j", "end", null)));
        List<AiWorkflowGraphError> errors = AiWorkflowRunGraphValidator.validate(nested).getErrors();
        assertTrue(errors.stream().anyMatch(error -> "a".equals(error.getNodeId()) && error.getMessage().contains("不能再分叉")));

        // 2. 条件分支不能放进并行分支
        String cond = node("cond_1", "condition", "{\"cases\":[{\"id\":\"c1\",\"conditions\":"
                + "[{\"left\":\"{{start.question}}\",\"operator\":\"NOT_EMPTY\"}]}]}");
        String withCondition = graph(List.of(START, tpl("a", "A"), cond, tpl("j", "J"), end),
                List.of(edge("e1", "start", "a", null), edge("e2", "start", "cond_1", null),
                        edge("e3", "a", "j", null), edge("e4", "cond_1", "j", "case:c1"),
                        edge("e5", "cond_1", "j", "default"), edge("e6", "j", "end", null)));
        errors = AiWorkflowRunGraphValidator.validate(withCondition).getErrors();
        assertEquals(1, errors.size(), errors.toString());
        assertEquals("cond_1", errors.get(0).getNodeId());
        assertTrue(errors.get(0).getMessage().contains("不能放进并行分支"));

        // 3. 汇合节点还连接了分叉外的节点（条件默认出口）
        String extraJoinInput = graph(List.of(START, cond.replace("cond_1", "cond_2"), tpl("f", "F"), tpl("a", "A"),
                        tpl("b", "B"), tpl("j", "J"), end),
                List.of(edge("e1", "start", "cond_2", null), edge("e2", "cond_2", "f", "case:c1"),
                        edge("e3", "cond_2", "j", "default"), edge("e4", "f", "a", null), edge("e5", "f", "b", null),
                        edge("e6", "a", "j", null), edge("e7", "b", "j", null), edge("e8", "j", "end", null)));
        errors = AiWorkflowRunGraphValidator.validate(extraJoinInput).getErrors();
        assertEquals(1, errors.size());
        assertEquals("j", errors.get(0).getNodeId());
        assertTrue(errors.get(0).getMessage().contains("汇合节点(j)只能连接分叉节点(f)的 2 个分支"));

        // 4. 重复连线
        String duplicate = graph(List.of(START, tpl("a", "A"), end), List.of(edge("e1", "start", "a", null),
                edge("e2", "start", "a", null), edge("e3", "a", "end", null)));
        errors = AiWorkflowRunGraphValidator.validate(duplicate).getErrors();
        assertEquals(1, errors.size());
        assertEquals("e2", errors.get(0).getEdgeId());
    }

    @Test
    public void testValidate_cycleAndUnreachable() {
        String end = node("end", "end", "{\"outputs\":[{\"name\":\"text\",\"value\":\"x\"}]}");
        String a = node("a", "template", "{\"template\":\"\"}");
        String b = node("b", "template", "{\"template\":\"\"}");
        String graph = graph(List.of(START, a, b, end), List.of(
                edge("e1", "start", "end", null), edge("e2", "a", "b", null), edge("e3", "b", "a", null)));
        List<AiWorkflowGraphError> errors = AiWorkflowRunGraphValidator.validate(graph).getErrors();
        assertEquals(1, errors.size());
        assertEquals("节点之间存在环", errors.get(0).getMessage());
    }

    @Test
    public void testValidate_nodeConfig() {
        String llm = node("llm_1", "llm", "{\"modelId\":0,\"userPrompt\":\" \",\"temperature\":3,\"maxRetries\":1.5}");
        String knowledge = node("kb_1", "knowledge", "{\"query\":\"q\",\"topK\":21,\"retrievalMode\":\"BAD\"}");
        String end = node("end", "end", "{\"outputs\":[{\"name\":\"a\",\"value\":\"1\"},{\"name\":\"a\",\"value\":\"2\"}]}");
        String graph = graph(List.of(START, knowledge, llm, end), List.of(edge("e1", "start", "kb_1", null),
                edge("e2", "kb_1", "llm_1", null), edge("e3", "llm_1", "end", null)));
        List<AiWorkflowGraphError> errors = AiWorkflowRunGraphValidator.validate(graph).getErrors();
        assertEquals(List.of("knowledgeId", "topK", "retrievalMode", "modelId", "userPrompt", "temperature", "maxRetries",
                "outputs[1].name"), errors.stream().map(AiWorkflowGraphError::getField).toList());
    }

    @Test
    public void testValidate_unsupportedType() {
        String graph = graph(List.of(START, node("x", "http", "{}"), node("end", "end", "{\"outputs\":[]}")), List.of());
        AiWorkflowRunGraphValidator.Result result = AiWorkflowRunGraphValidator.validate(graph);
        assertNull(result.getGraph());
        assertEquals("type", result.getErrors().get(0).getField());
    }

    @Test
    public void testValidate_reservedIdPrefix() {
        // 准备参数：合法的三节点图，把模板节点编号（含边与引用）改为 "__" 开头
        String graph = graph(List.of(START, tpl("__draft", "{{start.question}}"),
                        node("end", "end", "{\"outputs\":[{\"name\":\"text\",\"value\":\"{{__draft.output}}\"}]}")),
                List.of(edge("e1", "start", "__draft", null), edge("e2", "__draft", "end", null)));

        // 调用：完整校验与保存用的结构校验都拒绝
        List<AiWorkflowGraphError> errors = AiWorkflowRunGraphValidator.validate(graph).getErrors();
        // 断言：首个错误定位到该节点的 id 字段；该节点被拒后，连到它的两条边随之报告节点不存在
        assertEquals("__draft", errors.get(0).getNodeId());
        assertEquals("id", errors.get(0).getField());
        assertTrue(errors.get(0).getMessage().contains("__"));
        assertEquals(List.of("e1:target", "e2:source"), errors.subList(1, errors.size()).stream()
                .map(error -> error.getEdgeId() + ":" + error.getField()).toList());
        assertEquals(errors, AiWorkflowRunGraphValidator.validateStructure(graph));
    }

    @Test
    public void testValidateStructure_draftAndNotJson() {
        // 空图草稿：结构校验通过（允许保存），完整校验仍报缺少节点
        assertEquals(List.of(), AiWorkflowRunGraphValidator.validateStructure("{}"));
        assertEquals(List.of(AiWorkflowGraphError.ofGraph("nodes", "缺少节点")), AiWorkflowRunGraphValidator.validate("{}").getErrors());
        // 只有开始节点的未完成图：结构校验通过，完整校验报缺少结束节点
        String unfinished = graph(List.of(START), List.of());
        assertEquals(List.of(), AiWorkflowRunGraphValidator.validateStructure(unfinished));
        assertEquals(List.of(AiWorkflowGraphError.ofGraph("nodes", "必须有且只有一个结束节点")),
                AiWorkflowRunGraphValidator.validate(unfinished).getErrors());
        // 不是 JSON 对象：两种校验返回同一个整图错误
        List<AiWorkflowGraphError> notJson = List.of(AiWorkflowGraphError.ofGraph(null, "工作流模型不是合法的 JSON 对象"));
        assertEquals(notJson, AiWorkflowRunGraphValidator.validateStructure("abc"));
        assertEquals(notJson, AiWorkflowRunGraphValidator.validate("abc").getErrors());
        assertNull(AiWorkflowRunGraphValidator.validate("abc").getGraph());
    }

    @Test
    public void testParserReference() {
        Map<String, Object> outputs = Map.of("start", Map.of("name", "{{start.age}}", "age", 18,
                "profile", Map.of("city", "上海")));
        // 只替换一次；对象渲染为 JSON；路径不存在渲染为空串
        assertEquals("{{start.age}}/18/{\"city\":\"上海\"}/", AiWorkflowGraphParser.render(
                "{{start.name}}/{{ start.age }}/{{start.profile}}/{{start.none}}", outputs));
        // 整串只是一个引用时保留原始类型
        assertEquals(18, AiWorkflowGraphParser.evaluate("{{start.age}}", outputs));
        assertEquals("上海", AiWorkflowGraphParser.evaluate("{{start.profile.city}}", outputs));
    }

    // ========== 构造图 ==========

    private static String node(String id, String type, String config) {
        return "{\"id\":\"" + id + "\",\"type\":\"" + type + "\",\"position\":{\"x\":0,\"y\":0},"
                + "\"data\":{\"name\":\"" + id + "\",\"config\":" + config + "}}";
    }

    private static String tpl(String id, String template) {
        return node(id, "template", "{\"template\":\"" + template + "\"}");
    }

    private static String edge(String id, String source, String target, String sourceHandle) {
        return "{\"id\":\"" + id + "\",\"source\":\"" + source + "\",\"target\":\"" + target + "\""
                + (sourceHandle != null ? ",\"sourceHandle\":\"" + sourceHandle + "\"" : "") + "}";
    }

    private static String graph(List<String> nodes, List<String> edges) {
        return "{\"nodes\":[" + String.join(",", nodes) + "],\"edges\":[" + String.join(",", edges) + "]}";
    }

}
