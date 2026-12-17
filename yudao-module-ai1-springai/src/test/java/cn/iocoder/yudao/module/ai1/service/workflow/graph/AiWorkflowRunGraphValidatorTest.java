package cn.iocoder.yudao.module.ai1.service.workflow.graph;

import com.alibaba.fastjson2.JSONObject;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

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
        return graph(ImmutableList.of(START, KB, LLM, COND, TPL, end), ImmutableList.of(
                edge("e1", "start", "kb_1", null), edge("e2", "kb_1", "llm_1", null),
                edge("e3", "llm_1", "cond_1", null), edge("e4", "cond_1", "tpl_1", "case:c1"),
                edge("e5", "cond_1", "end", "default"), edge("e6", "tpl_1", "end", null)));
    }

    @Test
    public void testValidate_success() {
        String end = node("end", "end", "{\"outputs\":[{\"name\":\"answer\",\"value\":\"{{llm_1.text}}\"},"
                + "{\"name\":\"branch\",\"value\":\"{{cond_1.branch}}\"}]}");
        AiWorkflowRunGraphValidator.Result result = AiWorkflowRunGraphValidator.validate(validGraph(end));
        assertEquals(ImmutableList.of(), result.getErrors());
        assertNotNull(result.getGraph());
        assertEquals("start", result.getGraph().getStartNodeId());
        assertEquals("end", result.getGraph().getEndNodeId());
        assertEquals(ImmutableList.of("start", "kb_1", "llm_1", "cond_1", "tpl_1", "end"), ImmutableList.copyOf(result.getGraph().getNodeMap().keySet()));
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
        String graph = graph(ImmutableList.of(START, KB, LLM, COND, TPL, end), ImmutableList.of(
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
        String graph = graph(ImmutableList.of(START, KB, LLM, COND, TPL, end), ImmutableList.of(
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
        return graph(ImmutableList.of(START, tpl("a", "A:{{start.question}}"), tpl("b1", "B1"), tpl("b2", b2Template),
                tpl("join", joinTemplate), end), ImmutableList.of(
                edge("e1", "start", "a", null), edge("e2", "start", "b1", null), edge("e3", "b1", "b2", null),
                edge("e4", "a", "join", null), edge("e5", "b2", "join", null), edge("e6", "join", "end", null)));
    }

    @Test
    public void testValidate_parallelFork() {
        // 分支内引用分叉前、本分支前序节点；汇合节点引用全部分支
        AiWorkflowRunGraphValidator.Result result = AiWorkflowRunGraphValidator.validate(
                parallelGraph("{{b1.output}}{{start.question}}", "{{a.output}}|{{b2.output}}|{{b1.output}}"));
        assertEquals(ImmutableList.of(), result.getErrors());
        AiWorkflowRunGraph.Fork fork = result.getGraph().getForkMap().get("start");
        assertEquals(ImmutableList.of(ImmutableList.of("a"), ImmutableList.of("b1", "b2")), fork.getBranches());
        assertEquals("join", fork.getJoinNodeId());
        assertEquals(ImmutableList.of("b1", "b2"), result.getGraph().getBranchMap().get("b2"));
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
        String graph = graph(ImmutableList.of(START, tpl("a", "A"), end), ImmutableList.of(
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
        String nested = graph(ImmutableList.of(START, tpl("a", "A"), tpl("b", "B"), tpl("c", "C"), tpl("d", "D"), tpl("j", "J"), end),
                ImmutableList.of(edge("e1", "start", "a", null), edge("e2", "start", "b", null), edge("e3", "a", "c", null),
                        edge("e4", "a", "d", null), edge("e5", "c", "j", null), edge("e6", "d", "j", null),
                        edge("e7", "b", "j", null), edge("e8", "j", "end", null)));
        List<AiWorkflowGraphError> errors = AiWorkflowRunGraphValidator.validate(nested).getErrors();
        assertTrue(errors.stream().anyMatch(error -> "a".equals(error.getNodeId()) && error.getMessage().contains("不能再分叉")));

        // 2. 条件分支不能放进并行分支
        String cond = node("cond_1", "condition", "{\"cases\":[{\"id\":\"c1\",\"conditions\":"
                + "[{\"left\":\"{{start.question}}\",\"operator\":\"NOT_EMPTY\"}]}]}");
        String withCondition = graph(ImmutableList.of(START, tpl("a", "A"), cond, tpl("j", "J"), end),
                ImmutableList.of(edge("e1", "start", "a", null), edge("e2", "start", "cond_1", null),
                        edge("e3", "a", "j", null), edge("e4", "cond_1", "j", "case:c1"),
                        edge("e5", "cond_1", "j", "default"), edge("e6", "j", "end", null)));
        errors = AiWorkflowRunGraphValidator.validate(withCondition).getErrors();
        assertEquals(1, errors.size(), errors.toString());
        assertEquals("cond_1", errors.get(0).getNodeId());
        assertTrue(errors.get(0).getMessage().contains("不能放进并行分支"));

        // 3. 汇合节点还连接了分叉外的节点（条件默认出口）
        String extraJoinInput = graph(ImmutableList.of(START, cond.replace("cond_1", "cond_2"), tpl("f", "F"), tpl("a", "A"),
                        tpl("b", "B"), tpl("j", "J"), end),
                ImmutableList.of(edge("e1", "start", "cond_2", null), edge("e2", "cond_2", "f", "case:c1"),
                        edge("e3", "cond_2", "j", "default"), edge("e4", "f", "a", null), edge("e5", "f", "b", null),
                        edge("e6", "a", "j", null), edge("e7", "b", "j", null), edge("e8", "j", "end", null)));
        errors = AiWorkflowRunGraphValidator.validate(extraJoinInput).getErrors();
        assertEquals(1, errors.size());
        assertEquals("j", errors.get(0).getNodeId());
        assertTrue(errors.get(0).getMessage().contains("汇合节点(j)只能连接分叉节点(f)的 2 个分支"));

        // 4. 重复连线
        String duplicate = graph(ImmutableList.of(START, tpl("a", "A"), end), ImmutableList.of(edge("e1", "start", "a", null),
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
        String graph = graph(ImmutableList.of(START, a, b, end), ImmutableList.of(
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
        String graph = graph(ImmutableList.of(START, knowledge, llm, end), ImmutableList.of(edge("e1", "start", "kb_1", null),
                edge("e2", "kb_1", "llm_1", null), edge("e3", "llm_1", "end", null)));
        List<AiWorkflowGraphError> errors = AiWorkflowRunGraphValidator.validate(graph).getErrors();
        assertEquals(ImmutableList.of("knowledgeId", "topK", "retrievalMode", "modelId", "userPrompt", "temperature", "maxRetries",
                "outputs[1].name"), errors.stream().map(AiWorkflowGraphError::getField).collect(Collectors.toList()));
    }

    @Test
    public void testValidate_unsupportedType() {
        // loop、video 已支持，改用不存在的类型
        String graph = graph(ImmutableList.of(START, node("x", "ppt", "{}"), node("end", "end", "{\"outputs\":[]}")), ImmutableList.of());
        AiWorkflowRunGraphValidator.Result result = AiWorkflowRunGraphValidator.validate(graph);
        assertNull(result.getGraph());
        assertEquals("type", result.getErrors().get(0).getField());
    }

    @Test
    public void testValidate_reservedIdPrefix() {
        // 准备参数：合法的三节点图，把模板节点编号（含边与引用）改为 "__" 开头
        String graph = graph(ImmutableList.of(START, tpl("__draft", "{{start.question}}"),
                        node("end", "end", "{\"outputs\":[{\"name\":\"text\",\"value\":\"{{__draft.output}}\"}]}")),
                ImmutableList.of(edge("e1", "start", "__draft", null), edge("e2", "__draft", "end", null)));

        // 调用：完整校验与保存用的结构校验都拒绝
        List<AiWorkflowGraphError> errors = AiWorkflowRunGraphValidator.validate(graph).getErrors();
        // 断言：首个错误定位到该节点的 id 字段；该节点被拒后，连到它的两条边随之报告节点不存在
        assertEquals("__draft", errors.get(0).getNodeId());
        assertEquals("id", errors.get(0).getField());
        assertTrue(errors.get(0).getMessage().contains("__"));
        assertEquals(ImmutableList.of("e1:target", "e2:source"), errors.subList(1, errors.size()).stream()
                .map(error -> error.getEdgeId() + ":" + error.getField()).collect(Collectors.toList()));
        assertEquals(errors, AiWorkflowRunGraphValidator.validateStructure(graph));
    }

    @Test
    public void testValidateStructure_draftAndNotJson() {
        // 空图草稿：结构校验通过（允许保存），完整校验仍报缺少节点
        assertEquals(ImmutableList.of(), AiWorkflowRunGraphValidator.validateStructure("{}"));
        assertEquals(ImmutableList.of(AiWorkflowGraphError.ofGraph("nodes", "缺少节点")), AiWorkflowRunGraphValidator.validate("{}").getErrors());
        // 只有开始节点的未完成图：结构校验通过，完整校验报缺少结束节点
        String unfinished = graph(ImmutableList.of(START), ImmutableList.of());
        assertEquals(ImmutableList.of(), AiWorkflowRunGraphValidator.validateStructure(unfinished));
        assertEquals(ImmutableList.of(AiWorkflowGraphError.ofGraph("nodes", "必须有且只有一个结束节点")),
                AiWorkflowRunGraphValidator.validate(unfinished).getErrors());
        // 不是 JSON 对象：两种校验返回同一个整图错误
        List<AiWorkflowGraphError> notJson = ImmutableList.of(AiWorkflowGraphError.ofGraph(null, "工作流模型不是合法的 JSON 对象"));
        assertEquals(notJson, AiWorkflowRunGraphValidator.validateStructure("abc"));
        assertEquals(notJson, AiWorkflowRunGraphValidator.validate("abc").getErrors());
        assertNull(AiWorkflowRunGraphValidator.validate("abc").getGraph());
    }

    @Test
    public void testParserReference() {
        Map<String, Object> outputs = ImmutableMap.of("start", ImmutableMap.of("name", "{{start.age}}", "age", 18,
                "profile", ImmutableMap.of("city", "上海")));
        // 只替换一次；对象渲染为 JSON；路径不存在渲染为空串
        assertEquals("{{start.age}}/18/{\"city\":\"上海\"}/", AiWorkflowGraphParser.render(
                "{{start.name}}/{{ start.age }}/{{start.profile}}/{{start.none}}", outputs));
        // 整串只是一个引用时保留原始类型
        assertEquals(18, AiWorkflowGraphParser.evaluate("{{start.age}}", outputs));
        assertEquals("上海", AiWorkflowGraphParser.evaluate("{{start.profile.city}}", outputs));
    }

    // ========== HTTP 请求、JS 代码、Agent ==========

    @Test
    public void testValidate_scriptAndAgentNodes() {
        // 开始 → HTTP → JS 代码 → Agent → 结束：引用 HTTP 响应体的下级字段、JS 代码的任意输出字段
        String http = node("http_1", "http", JSONObject.toJSONString(ImmutableMap.of("method", "POST",
                "url", "https://api.example.com/v1/{{start.question}}",
                "params", ImmutableList.of(ImmutableMap.of("name", "q", "value", "{{start.question}}")),
                "headers", ImmutableList.of(ImmutableMap.of("name", "X-Trace", "value", "1")),
                "bodyType", "json", "body", "{\"q\": {{start.question}}, \"n\": 1}", "timeoutSeconds", 30)));
        String code = node("code_1", "code", JSONObject.toJSONString(ImmutableMap.of(
                "inputs", ImmutableList.of(ImmutableMap.of("name", "data", "value", "{{http_1.body.items}}")),
                "code", "function main(input) { return { size: input.data.length } }", "timeoutSeconds", 5)));
        String agent = node("agent_1", "agent", JSONObject.toJSONString(ImmutableMap.of("agentId", 10,
                "prompt", "共 {{code_1.size}} 条，状态 {{http_1.statusCode}}")));
        String end = node("end", "end", "{\"outputs\":[{\"name\":\"text\",\"value\":\"{{agent_1.text}}\"}]}");
        AiWorkflowRunGraphValidator.Result result = AiWorkflowRunGraphValidator.validate(graph(ImmutableList.of(START, http, code, agent, end),
                ImmutableList.of(edge("e1", "start", "http_1", null), edge("e2", "http_1", "code_1", null),
                        edge("e3", "code_1", "agent_1", null), edge("e4", "agent_1", "end", null))));
        assertEquals(ImmutableList.of(), result.getErrors());

        // 并行分支内可以放 HTTP、JS 代码、Agent
        String join = tpl("join", "{{http_1.body}}{{code_1.size}}");
        String end2 = node("end", "end", "{\"outputs\":[{\"name\":\"text\",\"value\":\"{{join.output}}\"}]}");
        String code2 = node("code_1", "code", "{\"code\":\"function main(input) { return { size: 1 } }\"}");
        String http2 = node("http_1", "http", "{\"method\":\"GET\",\"url\":\"https://api.example.com\",\"maxRetries\":2}");
        result = AiWorkflowRunGraphValidator.validate(graph(ImmutableList.of(START, http2, code2, join, end2),
                ImmutableList.of(edge("e1", "start", "http_1", null), edge("e2", "start", "code_1", null),
                        edge("e3", "http_1", "join", null), edge("e4", "code_1", "join", null), edge("e5", "join", "end", null))));
        assertEquals(ImmutableList.of(), result.getErrors());
    }

    @Test
    public void testValidate_httpCredentialHeadersAllowed() {
        // Authorization、X-Api-Key 等凭据类请求头可以配置，值可以引用变量
        String http = node("http_1", "http", "{\"method\":\"GET\",\"url\":\"https://api.example.com\","
                + "\"headers\":[{\"name\":\"Authorization\",\"value\":\"Bearer x\"},{\"name\":\"X-Api-Key\",\"value\":\"{{start.question}}\"}]}");
        String end = node("end", "end", "{\"outputs\":[{\"name\":\"text\",\"value\":\"{{http_1.body}}\"}]}");
        AiWorkflowRunGraphValidator.Result result = AiWorkflowRunGraphValidator.validate(graph(ImmutableList.of(START, http, end),
                ImmutableList.of(edge("e1", "start", "http_1", null), edge("e2", "http_1", "end", null))));
        assertEquals(ImmutableList.of(), result.getErrors());
    }

    @Test
    public void testValidate_httpConfigErrors() {
        // 连接控制类请求头由 HTTP 客户端管理
        assertNodeError("http", "{\"method\":\"GET\",\"url\":\"https://a.com\",\"headers\":[{\"name\":\"Host\",\"value\":\"b.com\"}]}", "不允许配置");
        assertNodeError("http", "{\"method\":\"GET\",\"url\":\"https://a.com\",\"headers\":[{\"name\":\"Content-Length\",\"value\":\"1\"}]}", "不允许配置");
        // Hutool 不能可靠发送 PATCH
        assertNodeError("http", "{\"method\":\"PATCH\",\"url\":\"https://a.com\"}", "请求方法只能是");
        assertNodeError("http", "{\"method\":\"GET\",\"url\":\"{{start.question}}/x\"}", "必须以 http:// 或 https:// 开头");
        assertNodeError("http", "{\"method\":\"GET\",\"url\":\"https://{{start.question}}/x\"}", "协议与主机不能使用引用");
        assertNodeError("http", "{\"method\":\"GET\",\"url\":\"https://api.{{start.question}}.com\"}", "协议与主机不能使用引用");
        assertNodeError("http", "{\"method\":\"GET\",\"url\":\"https://u:p@a.com/\"}", "用户名密码");
        assertNodeError("http", "{\"method\":\"GET\",\"url\":\"ftp://a.com/\"}", "必须以 http:// 或 https:// 开头");
        assertNodeError("http", "{\"method\":\"TRACE\",\"url\":\"https://a.com\"}", "请求方法只能是");
        assertNodeError("http", "{\"method\":\"GET\",\"url\":\"https://a.com\",\"bodyType\":\"text\",\"body\":\"x\"}", "GET 请求不能带请求体");
        assertNodeError("http", "{\"method\":\"POST\",\"url\":\"https://a.com\",\"maxRetries\":1}", "重试只支持 GET");
        assertNodeError("http", "{\"method\":\"POST\",\"url\":\"https://a.com\",\"bodyType\":\"json\",\"body\":\"{\\\"q\\\": {{start.question}}\"}", "JSON 请求体格式不正确");
        assertNodeError("http", "{\"method\":\"GET\",\"url\":\"https://a.com\",\"timeoutSeconds\":31}", "超时秒数必须在 1 ~ 30 之间");
        // 引用 HTTP 不输出的字段（响应头）
        String http = node("http_1", "http", "{\"method\":\"GET\",\"url\":\"https://a.com\"}");
        String end = node("end", "end", "{\"outputs\":[{\"name\":\"text\",\"value\":\"{{http_1.headers}}\"}]}");
        List<AiWorkflowGraphError> errors = AiWorkflowRunGraphValidator.validate(graph(ImmutableList.of(START, http, end),
                ImmutableList.of(edge("e1", "start", "http_1", null), edge("e2", "http_1", "end", null)))).getErrors();
        assertEquals(1, errors.size());
        assertTrue(errors.get(0).getMessage().contains("字段不存在"), errors.get(0).getMessage());
    }

    @Test
    public void testValidate_codeAndAgentConfigErrors() {
        assertNodeError("code", "{\"code\":\"var a = 1\"}", "必须定义 function main(input)");
        assertNodeError("code", "{\"code\":\"function main(input) { return {} }\",\"inputs\":[{\"name\":\"1a\",\"value\":\"\"}]}", "只能包含字母");
        assertNodeError("code", "{\"code\":\"function main(input) { return {} }\",\"timeoutSeconds\":6}", "超时秒数必须在 1 ~ 5 之间");
        assertNodeError("agent", "{\"prompt\":\"hi\"}", "Agent不能为空");
        assertNodeError("agent", "{\"agentId\":1,\"prompt\":\" \"}", "输入提示不能为空");
        assertNodeError("agent", "{\"agentId\":1,\"prompt\":\"{{start.none}}{{x.y}}\"}", "指向的节点不存在");
    }

    @Test
    public void testValidate_creationNodes() {
        // 开始 → 文字识别 → 思维导图 → 语音合成 → 语音识别 → 生成音乐 → 生成视频 → 结束：引用上游的输出字段
        String ocr = node("ocr_1", "ocr", "{\"modelId\":1,\"fileUrl\":\"{{start.question}}\",\"timeoutSeconds\":600}");
        String mindMap = node("mindmap_1", "mindmap", "{\"modelId\":2,\"prompt\":\"整理：{{ocr_1.text}}\"}");
        String speech = node("speech_1", "speech", "{\"modelId\":3,\"inputText\":\"{{mindmap_1.text}}\",\"voice\":\"Cherry\","
                + "\"format\":\"wav\",\"speed\":1.5,\"timeoutSeconds\":1800}");
        String asr = node("asr_1", "asr", "{\"modelId\":4,\"fileUrl\":\"{{speech_1.url}}\"}");
        String music = node("music_1", "music", "{\"modelId\":5,\"generateMode\":2,\"title\":\"{{ocr_1.ocrId}}\","
                + "\"lyric\":\"{{asr_1.text}}\",\"tags\":\"pop\",\"makeInstrumental\":false}");
        String video = node("video_1", "video", "{\"modelId\":6,\"type\":2,\"inputUrls\":{\"image\":[\"https://a.png\"],"
                + "\"audio\":[\"{{music_1.url}}\",\"{{music_1.urls}}\"]},\"timeoutSeconds\":3600}");
        String end = node("end", "end", "{\"outputs\":[{\"name\":\"video\",\"value\":\"{{video_1.url}}\"},"
                + "{\"name\":\"ids\",\"value\":\"{{music_1.musicIds}}\"},{\"name\":\"tokens\",\"value\":\"{{mindmap_1.usage.totalTokens}}\"}]}");
        AiWorkflowRunGraphValidator.Result result = AiWorkflowRunGraphValidator.validate(graph(
                Arrays.asList(START, ocr, mindMap, speech, asr, music, video, end), Arrays.asList(
                        edge("e1", "start", "ocr_1", null), edge("e2", "ocr_1", "mindmap_1", null),
                        edge("e3", "mindmap_1", "speech_1", null), edge("e4", "speech_1", "asr_1", null),
                        edge("e5", "asr_1", "music_1", null), edge("e6", "music_1", "video_1", null),
                        edge("e7", "video_1", "end", null))));
        assertEquals(Arrays.asList(), result.getErrors());

        // 并行分支：创作类节点可以放进分支
        String b1 = node("ocr_2", "ocr", "{\"modelId\":1,\"fileUrl\":\"https://a.png\"}");
        String b2 = node("asr_2", "asr", "{\"modelId\":4,\"fileUrl\":\"https://a.wav\"}");
        String join = node("end", "end", "{\"outputs\":[{\"name\":\"a\",\"value\":\"{{ocr_2.text}}{{asr_2.asrId}}\"}]}");
        result = AiWorkflowRunGraphValidator.validate(graph(Arrays.asList(START, b1, b2, join), Arrays.asList(
                edge("e1", "start", "ocr_2", null), edge("e2", "start", "asr_2", null),
                edge("e3", "ocr_2", "end", null), edge("e4", "asr_2", "end", null))));
        assertEquals(Arrays.asList(), result.getErrors());
    }

    @Test
    public void testValidate_creationNodeConfigErrors() {
        // 文字识别、语音识别
        assertNodeError("ocr", "{\"fileUrl\":\"https://a.png\"}", "模型不能为空");
        assertNodeError("asr", "{\"modelId\":1,\"fileUrl\":\" \"}", "文件地址不能为空");
        assertNodeError("ocr", "{\"modelId\":1,\"fileUrl\":\"https://a.png\",\"timeoutSeconds\":601}", "超时秒数必须在 1 ~ 600 之间");
        // 语音合成
        assertNodeError("speech", "{\"modelId\":1,\"inputText\":\"hi\",\"format\":\"mp3\"}", "音色不能为空");
        assertNodeError("speech", "{\"modelId\":1,\"inputText\":\"hi\",\"voice\":\"v\"}", "音频格式不能为空");
        assertNodeError("speech", "{\"modelId\":1,\"inputText\":\"hi\",\"voice\":\"v\",\"format\":\"mp3\",\"speed\":\"fast\"}", "语速必须是数字");
        assertNodeError("speech", "{\"modelId\":1,\"inputText\":\"hi\",\"voice\":\"v\",\"format\":\"mp3\",\"timeoutSeconds\":1801}",
                "超时秒数必须在 1 ~ 1800 之间");
        // 生成视频：创作类型、生成方式、输入文件的角色与格式、超时
        assertNodeError("video", "{\"modelId\":1,\"type\":4}", "创作类型只能是");
        assertNodeError("video", "{\"modelId\":1,\"mode\":\"sketch\"}", "生成方式只能是");
        assertNodeError("video", "{\"modelId\":1,\"inputUrls\":[\"https://a.png\"]}", "输入文件必须是对象");
        assertNodeError("video", "{\"modelId\":1,\"inputUrls\":{\"cover\":[\"https://a.png\"]}}", "角色(cover)不支持");
        assertNodeError("video", "{\"modelId\":1,\"inputUrls\":{\"first_frame\":\"https://a.png\"}}", "输入文件必须是数组");
        assertNodeError("video", "{\"modelId\":1,\"inputUrls\":{\"first_frame\":[1]}}", "输入文件必须是文本");
        assertNodeError("video", "{\"modelId\":1,\"inputUrls\":{\"first_frame\":[\"{{x.url}}\"]}}", "指向的节点不存在");
        assertNodeError("video", "{\"modelId\":1,\"timeoutSeconds\":3601}", "超时秒数必须在 1 ~ 3600 之间");
        // 生成音乐：只支持灵感、自定义模式
        assertNodeError("music", "{\"modelId\":1,\"prompt\":\"p\"}", "生成模式只能是");
        assertNodeError("music", "{\"modelId\":1,\"generateMode\":3}", "生成模式只能是");
        assertNodeError("music", "{\"modelId\":1,\"generateMode\":1,\"makeInstrumental\":\"yes\"}", "是否纯音乐必须是布尔值");
        assertNodeError("music", "{\"modelId\":1,\"generateMode\":1,\"timeoutSeconds\":1801}", "超时秒数必须在 1 ~ 1800 之间");
        // 思维导图
        assertNodeError("mindmap", "{\"modelId\":1}", "生成需求不能为空");
        assertNodeError("mindmap", "{\"modelId\":1,\"prompt\":\"p\",\"timeoutSeconds\":301}", "超时秒数必须在 1 ~ 300 之间");
        // 引用不输出的字段
        String speech = node("speech_1", "speech", "{\"modelId\":1,\"inputText\":\"hi\",\"voice\":\"v\",\"format\":\"mp3\"}");
        String end = node("end", "end", "{\"outputs\":[{\"name\":\"text\",\"value\":\"{{speech_1.audioUrl}}\"}]}");
        List<AiWorkflowGraphError> errors = AiWorkflowRunGraphValidator.validate(graph(Arrays.asList(START, speech, end),
                Arrays.asList(edge("e1", "start", "speech_1", null), edge("e2", "speech_1", "end", null)))).getErrors();
        assertEquals(1, errors.size());
        assertTrue(errors.get(0).getMessage().contains("字段不存在"), errors.get(0).getMessage());
    }

    @Test
    public void testRenderJson() {
        // JSON 模板：引用按 JSON 值替换
        assertEquals("{\"q\": \"a\\\"b\", \"n\": null}", AiWorkflowGraphParser.renderJson("{\"q\": {{start.q}}, \"n\": {{start.none}}}",
                ImmutableMap.of("start", ImmutableMap.of("q", "a\"b"))));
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
