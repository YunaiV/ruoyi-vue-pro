package cn.iocoder.yudao.module.ai1.service.workflow.graph;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.ai1.enums.workflow.AiWorkflowNodeTypeEnum;
import cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowRunGraph.Edge;
import cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowRunGraph.Node;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONException;
import com.alibaba.fastjson2.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * AI 工作流图解析器
 *
 * 1. 画布：把 Vue Flow 图的 JSON 文本解析为节点、边，并识别空图草稿；只做结构解析，拓扑与节点配置由 {@link AiWorkflowRunGraphValidator} 校验
 * 2. 引用：解析、取值、渲染 {{节点编号.字段路径}}
 *    2.1 字段路径可多级（a.b.c），只按对象的键逐级取值，不支持数组下标
 *    2.2 只替换一次：替换进来的内容不再解析，避免把上游数据当模板执行
 *    2.3 取值为 null 或路径不存在时渲染为空串；数字、布尔渲染为文本；对象、数组渲染为紧凑 JSON
 *
 * @author 芋道源码
 */
public class AiWorkflowGraphParser {

    static final String GRAPH_NOT_JSON_MESSAGE = "工作流模型不是合法的 JSON 对象";

    // TODO @AI：注释；
    private static final String NODES_KEY = "nodes";
    // TODO @AI：注释；
    private static final String EDGES_KEY = "edges";
    /**
     * 空图草稿允许出现的字段
     */
    private static final Set<String> GRAPH_DRAFT_KEYS = Set.of(NODES_KEY, EDGES_KEY);

    /**
     * 节点编号的保留前缀：LangGraph4j 拒绝以此开头的节点编号
     */
    private static final String RESERVED_ID_PREFIX = "__";
    /**
     * 节点编号、分支编号：字母、数字、下划线、中划线；节点编号最长 64（node_key 列长度）
     */
    static final Pattern ID_PATTERN = Pattern.compile("^[A-Za-z0-9_-]{1,64}$");

    /**
     * 引用占位符：{{...}}
     */
    private static final Pattern REFERENCE_PATTERN = Pattern.compile("\\{\\{([^{}]*)}}");
    /**
     * 引用表达式：节点编号.字段路径
     */
    private static final Pattern EXPRESSION_PATTERN = Pattern.compile(
            "^\\s*([\\w-]+)\\.([\\w-]+(?:\\.[\\w-]+)*)\\s*$");

    /**
     * 解析后的画布
     *
     * @param emptyDraft 是否为空图草稿，见 {@link #isEmptyDraft(JSONObject)}
     * @param nodeMap    结构合法的节点，key 为节点编号，按画布顺序
     * @param edgeList   两端节点都存在的边，按画布顺序
     * @param errors     结构错误；不是 JSON 对象时只有一条整图错误
     */
    // TODO @AI：jdk8 兼容性，其它类似都看看；
    record ParsedGraph(boolean emptyDraft, Map<String, Node> nodeMap, List<Edge> edgeList,
                       List<AiWorkflowGraphError> errors) {
    }

    /**
     * 引用
     *
     * @param text   原文，即 {{...}}
     * @param nodeId 节点编号；格式不正确时为空
     * @param path   字段路径，按 . 拆分；格式不正确时为空
     */
    // TODO @AI：jdk8 兼容性；
    record Reference(String text, String nodeId, List<String> path) {

        boolean isValid() {
            return nodeId != null;
        }

    }

    // ========== 画布 ==========

    /**
     * 解析画布：结构错误收集到结果中，不抛出异常
     *
     * @param graph 工作流图（JSON 文本），可为空
     * @return 解析结果
     */
    static ParsedGraph parse(String graph) {
        // 1. 必须是 JSON 对象
        JSONObject json = parseJson(graph);
        if (json == null) {
            return new ParsedGraph(false, Collections.emptyMap(), Collections.emptyList(),
                    List.of(AiWorkflowGraphError.ofGraph(null, GRAPH_NOT_JSON_MESSAGE)));
        }
        // 2. 解析节点、边
        List<AiWorkflowGraphError> errors = new ArrayList<>();
        Map<String, Node> nodeMap = parseNodeMap(json, errors);
        List<Edge> edgeList = parseEdgeList(json, nodeMap, errors);
        return new ParsedGraph(isEmptyDraft(json), nodeMap, edgeList, errors);
    }

    /**
     * @return JSON 对象；为空或不是 JSON 对象时返回 null
     */
    private static JSONObject parseJson(String graph) {
        try {
            return JSON.parseObject(graph);
        } catch (JSONException ex) {
            return null;
        }
    }

    /**
     * 是否为空图草稿：只允许空对象 {}，或只含 nodes、edges 且二者均为空数组（缺省视为空）
     *
     * 例如 {"nodes":"bad","edges":[]}、{"nodes":[],"edges":[{...}]}、带其它字段的对象，都不是空图草稿
     */
    private static boolean isEmptyDraft(JSONObject json) {
        for (Map.Entry<String, Object> entry : json.entrySet()) {
            if (!GRAPH_DRAFT_KEYS.contains(entry.getKey())
                    || !(entry.getValue() instanceof JSONArray array) || !array.isEmpty()) {
                return false;
            }
        }
        return true;
    }

    // TODO @AI：方法内注释；
    // TODO @AI：方法注释；
    private static Map<String, Node> parseNodeMap(JSONObject graph, List<AiWorkflowGraphError> errors) {
        Map<String, Node> nodeMap = new LinkedHashMap<>();
        if (!(graph.get(NODES_KEY) instanceof JSONArray nodes) || nodes.isEmpty()) {
            errors.add(AiWorkflowGraphError.ofGraph(NODES_KEY, "缺少节点"));
            return nodeMap;
        }
        for (int i = 0; i < nodes.size(); i++) {
            if (!(nodes.get(i) instanceof JSONObject nodeObj) || StrUtil.isBlank(nodeObj.getString("id"))) {
                errors.add(AiWorkflowGraphError.ofGraph("nodes[" + i + "].id", "第 " + (i + 1) + " 个节点缺少编号"));
                continue;
            }
            String id = nodeObj.getString("id");
            if (!ID_PATTERN.matcher(id).matches()) {
                errors.add(AiWorkflowGraphError.ofNode(id, "id", "节点编号(" + id + ")只能包含字母、数字、下划线、中划线，最长 64 个字符"));
                continue;
            }
            // LangGraph4j 的 Node 校验拒绝 "__" 开头的编号（保留给 __START__、__END__ 等），本系统的 __params__ 也在其中
            if (id.startsWith(RESERVED_ID_PREFIX)) {
                errors.add(AiWorkflowGraphError.ofNode(id, "id", "节点编号(" + id + ")不能以 " + RESERVED_ID_PREFIX + " 开头，该前缀为系统保留"));
                continue;
            }
            if (AiWorkflowRunGraph.STATE_PARAMS_KEY.equals(id) || nodeMap.containsKey(id)) {
                errors.add(AiWorkflowGraphError.ofNode(id, "id", "节点编号(" + id + ")重复或为保留值"));
                continue;
            }
            String type = nodeObj.getString("type");
            if (AiWorkflowNodeTypeEnum.valueOfType(type) == null) {
                errors.add(AiWorkflowGraphError.ofNode(id, "type", "节点(" + id + ")的类型(" + type + ")暂不支持"));
            }
            JSONObject data = nodeObj.get("data") instanceof JSONObject dataObj ? dataObj : null;
            Object config = data != null ? data.get("config") : null;
            if (config != null && !(config instanceof JSONObject)) {
                errors.add(AiWorkflowGraphError.ofNode(id, "data.config", "节点(" + id + ")的配置必须是对象"));
            }
            String name = data != null && data.get("name") instanceof String nameStr ? nameStr : null;
            nodeMap.put(id, new Node(id, type, name, config instanceof JSONObject configObj ? configObj : new JSONObject()));
        }
        return nodeMap;
    }

    // TODO @AI：方法内注释；
    // TODO @AI：方法注释；
    private static List<Edge> parseEdgeList(JSONObject graph, Map<String, Node> nodeMap, List<AiWorkflowGraphError> errors) {
        Object edgesValue = graph.get(EDGES_KEY);
        if (edgesValue == null) {
            return Collections.emptyList();
        }
        if (!(edgesValue instanceof JSONArray edges)) {
            errors.add(AiWorkflowGraphError.ofGraph(EDGES_KEY, "边必须是数组"));
            return Collections.emptyList();
        }
        List<Edge> edgeList = new ArrayList<>();
        for (int i = 0; i < edges.size(); i++) {
            if (!(edges.get(i) instanceof JSONObject edgeObj)) {
                errors.add(AiWorkflowGraphError.ofGraph("edges[" + i + "]", "第 " + (i + 1) + " 条边格式不正确"));
                continue;
            }
            String id = edgeObj.getString("id");
            String source = edgeObj.getString("source");
            String target = edgeObj.getString("target");
            if (!nodeMap.containsKey(source) || !nodeMap.containsKey(target)) {
                errors.add(AiWorkflowGraphError.ofEdge(id, nodeMap.containsKey(source) ? "target" : "source",
                        "边(" + source + " -> " + target + ")连接了不存在的节点"));
                continue;
            }
            edgeList.add(new Edge(id, source, target, StrUtil.emptyToNull(edgeObj.getString("sourceHandle"))));
        }
        return edgeList;
    }

    // ========== 引用 ==========

    /**
     * 解析文本中的全部引用
     *
     * @param text 文本，可为空
     * @return 引用列表，按出现顺序
     */
    static List<Reference> parseReferences(String text) {
        List<Reference> references = new ArrayList<>();
        if (text == null) {
            return references;
        }
        Matcher matcher = REFERENCE_PATTERN.matcher(text);
        while (matcher.find()) {
            references.add(parseReference(matcher));
        }
        return references;
    }

    /**
     * 解析当前匹配到的一个引用
     *
     * @param matcher 已匹配到 {{...}} 的 Matcher
     * @return 引用；表达式不是「节点编号.字段路径」时，节点编号、字段路径为空
     */
    private static Reference parseReference(Matcher matcher) {
        Matcher expressionMatcher = EXPRESSION_PATTERN.matcher(matcher.group(1));
        if (!expressionMatcher.matches()) {
            return new Reference(matcher.group(), null, null);
        }
        return new Reference(matcher.group(), expressionMatcher.group(1),
                List.of(expressionMatcher.group(2).split("\\.")));
    }

    /**
     * 渲染文本：每个引用替换为取到的值的文本（见 {@link #formatValue(Object)}），替换进来的内容不再解析
     *
     * @param text    文本，可为空
     * @param outputs 节点输出，key 为节点编号
     * @return 渲染结果；text 为空时返回空串
     */
    public static String render(String text, Map<String, Object> outputs) {
        if (text == null) {
            return "";
        }
        Matcher matcher = REFERENCE_PATTERN.matcher(text);
        StringBuilder result = new StringBuilder();
        while (matcher.find()) {
            // quoteReplacement：取到的值中的 $、\ 按原文替换
            Object value = resolve(parseReference(matcher), outputs);
            matcher.appendReplacement(result, Matcher.quoteReplacement(formatValue(value)));
        }
        matcher.appendTail(result);
        return result.toString();
    }

    /**
     * 计算值：整串只是一个引用时，保留取到的原始类型；否则按 {@link #render(String, Map)} 渲染为字符串
     *
     * @param text    文本，可为空
     * @param outputs 节点输出，key 为节点编号
     * @return 值；text 为空时返回 null
     */
    public static Object evaluate(String text, Map<String, Object> outputs) {
        if (text == null) {
            return null;
        }
        Matcher matcher = REFERENCE_PATTERN.matcher(text);
        if (matcher.matches()) {
            return resolve(parseReference(matcher), outputs);
        }
        return render(text, outputs);
    }

    /**
     * 取引用的值：从节点输出开始，按字段路径逐级取对象的键
     *
     * @param reference 引用
     * @param outputs   节点输出，key 为节点编号
     * @return 值；中途不是对象或键不存在时为 null；引用格式不正确时为原文
     */
    private static Object resolve(Reference reference, Map<String, Object> outputs) {
        if (!reference.isValid()) {
            // 校验阶段已拒绝格式不正确的引用，这里兜底按原文输出
            return reference.text();
        }
        Object current = outputs.get(reference.nodeId());
        for (String key : reference.path()) {
            if (!(current instanceof Map<?, ?> map)) {
                return null;
            }
            current = map.get(key);
        }
        return current;
    }

    /**
     * 把值格式化为文本
     *
     * @param value 值
     * @return null 为空串；字符串、数字、布尔原样；其它为紧凑 JSON
     */
    public static String formatValue(Object value) {
        if (value == null) {
            return "";
        }
        if (value instanceof CharSequence || value instanceof Number || value instanceof Boolean) {
            return value.toString();
        }
        return JSON.toJSONString(value);
    }

}
