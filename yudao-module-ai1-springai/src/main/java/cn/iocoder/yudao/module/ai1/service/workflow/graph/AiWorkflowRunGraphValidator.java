package cn.iocoder.yudao.module.ai1.service.workflow.graph;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.ai1.enums.workflow.AiWorkflowNodeTypeEnum;
import cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowGraphParser.ParsedGraph;
import cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowRunGraph.Edge;
import cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowRunGraph.Node;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;

import java.math.BigDecimal;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * AI 工作流图校验器：基于 {@link AiWorkflowGraphParser} 的解析结果校验，返回带定位的错误列表；完整校验通过时得到 {@link AiWorkflowRunGraph}
 *
 * 两种校验，每次只解析一次图：
 * 1. 结构校验 {@link #validateStructure(String)}：保存工作流定义时使用，允许保存空图草稿、缺少开始/结束节点、未连线、配置未填完的图
 * 2. 完整校验 {@link #validate(String)}：校验接口与运行前使用。支持的节点：开始、结束、内容模板、大模型、知识检索、条件分支。
 *    分三步，前一步有错误时不再继续：
 *    2.1 结构：必须是 JSON 对象；节点编号合法且唯一、类型受支持、data.config 为对象；边为对象且两端节点存在
 *    2.2 拓扑：开始、结束节点各一个；开始节点没有入边，结束节点没有出边；无环；没有重复连线；所有节点从开始节点可达，并且能到达结束节点；
 *        条件分支的出边在第 3 步按分支校验；条件分支的各出口可以汇合到同一节点；
 *        普通节点有多条出边即为并行分叉，按 LangGraph4j 并行节点的要求校验，见 {@link #validateForks}
 *    2.3 配置：按拓扑顺序校验 data.config；引用只能指向必然先执行完的节点，见 {@link #buildExecutedBeforeMap}
 *
 * @author 芋道源码
 */
public class AiWorkflowRunGraphValidator {

    // TODO @AI：注释；
    private static final Set<String> CONDITION_OPERATORS = Set.of("EQ", "NE", "GT", "GTE", "LT", "LTE",
            "CONTAINS", "NOT_CONTAINS", "STARTS_WITH", "ENDS_WITH", "EMPTY", "NOT_EMPTY");
    // TODO @AI：注释；
    private static final Set<String> CONDITION_UNARY_OPERATORS = Set.of("EMPTY", "NOT_EMPTY");
    // TODO @AI：注释；
    private static final Set<String> CONDITION_LOGICS = Set.of("AND", "OR");
    // TODO @AI：注释；
    private static final Set<String> RETRIEVAL_MODES = Set.of("VECTOR", "KEYWORD", "HYBRID");

    /**
     * 内容模板最大长度（字符）
     */
    // TODO @AI：要不不限制；简化下；扩大下字段；
    private static final int TEMPLATE_MAX_LENGTH = 65536;

    /**
     * 各类型节点可被引用的输出字段（第一级）；开始节点的字段为调用参数名，不限制
     */
    // TODO @AI：jdk8 兼容性；
    private static final Map<String, Set<String>> OUTPUT_FIELDS = Map.of(
            AiWorkflowNodeTypeEnum.TEMPLATE.getType(), Set.of("output"),
            AiWorkflowNodeTypeEnum.LLM.getType(), Set.of("text", "usage"),
            AiWorkflowNodeTypeEnum.KNOWLEDGE.getType(), Set.of("text", "chunks", "degraded"),
            AiWorkflowNodeTypeEnum.CONDITION.getType(), Set.of(AiWorkflowRunGraph.CONDITION_OUTPUT_BRANCH_KEY));

    /**
     * 可以放进并行分支的节点类型：开始、结束不能作分支；条件有条件边，LangGraph4j 的并行节点不支持
     */
    private static final Set<String> BRANCH_NODE_TYPES = Set.of(AiWorkflowNodeTypeEnum.TEMPLATE.getType(),
            AiWorkflowNodeTypeEnum.LLM.getType(), AiWorkflowNodeTypeEnum.KNOWLEDGE.getType());

    /**
     * 完整校验的结果
     *
     * @param errors 错误列表
     * @param graph  校验通过时的运行图；否则为空
     */
    // TODO @AI：jdk8 兼容性；
    public record Result(List<AiWorkflowGraphError> errors, AiWorkflowRunGraph graph) {
    }

    /**
     * 结构校验，用于保存工作流定义：空图草稿不校验；其它只校验结构（完整校验的第 1 步），允许保存未完成的图
     *
     * @param graph 工作流图（JSON 文本）
     * @return 错误列表，通过时为空
     */
    public static List<AiWorkflowGraphError> validateStructure(String graph) {
        ParsedGraph parsedGraph = AiWorkflowGraphParser.parse(graph);
        if (parsedGraph.emptyDraft()) {
            return Collections.emptyList();
        }
        return parsedGraph.errors();
    }

    /**
     * 完整校验
     *
     * @param graph 工作流图（JSON 文本）
     * @return 校验结果
     */
    // TODO @AI：方法内注释；
    // TODO @AI：方法注释；
    public static Result validate(String graph) {
        // 1. 结构
        ParsedGraph parsedGraph = AiWorkflowGraphParser.parse(graph);
        if (!parsedGraph.errors().isEmpty()) {
            return new Result(parsedGraph.errors(), null);
        }
        Map<String, Node> nodeMap = parsedGraph.nodeMap();
        List<AiWorkflowGraphError> errors = new ArrayList<>();

        // 2. 拓扑，得到拓扑顺序
        Map<String, List<Edge>> outgoingMap = new LinkedHashMap<>();
        Map<String, List<String>> incomingMap = new HashMap<>();
        nodeMap.keySet().forEach(id -> {
            outgoingMap.put(id, new ArrayList<>());
            incomingMap.put(id, new ArrayList<>());
        });
        parsedGraph.edgeList().forEach(edge -> {
            outgoingMap.get(edge.source()).add(edge);
            incomingMap.get(edge.target()).add(edge.source());
        });
        String startId = validateSingleNode(nodeMap, AiWorkflowNodeTypeEnum.START, errors);
        String endId = validateSingleNode(nodeMap, AiWorkflowNodeTypeEnum.END, errors);
        if (startId == null || endId == null) {
            return new Result(errors, null);
        }
        List<String> orderedIds = validateTopology(nodeMap, outgoingMap, incomingMap, startId, endId, errors);
        if (!errors.isEmpty()) {
            return new Result(errors, null);
        }
        Map<String, AiWorkflowRunGraph.Fork> forkMap = validateForks(nodeMap, outgoingMap, incomingMap, errors);
        if (!errors.isEmpty()) {
            return new Result(errors, null);
        }

        // 3. 配置：按拓扑顺序，引用只能指向必然先执行完的节点
        Map<String, Set<String>> executedBeforeMap = buildExecutedBeforeMap(orderedIds, incomingMap, forkMap);
        for (String id : orderedIds) {
            validateNodeConfig(nodeMap.get(id), outgoingMap.get(id), executedBeforeMap.get(id), nodeMap, errors);
        }
        if (!errors.isEmpty()) {
            return new Result(errors, null);
        }
        Map<String, Node> orderedNodeMap = new LinkedHashMap<>();
        orderedIds.forEach(id -> orderedNodeMap.put(id, nodeMap.get(id)));
        return new Result(Collections.emptyList(),
                new AiWorkflowRunGraph(orderedNodeMap, outgoingMap, startId, endId, forkMap));
    }

    // ========== 2. 拓扑 ==========

    // TODO @AI：方法内注释；
    // TODO @AI：方法注释；
    private static String validateSingleNode(Map<String, Node> nodeMap, AiWorkflowNodeTypeEnum type,
                                             List<AiWorkflowGraphError> errors) {
        List<String> ids = nodeMap.values().stream().filter(node -> type.getType().equals(node.type()))
                .map(Node::id).toList();
        if (ids.size() == 1) {
            return ids.get(0);
        }
        String message = "必须有且只有一个" + type.getName() + "节点";
        if (ids.isEmpty()) {
            errors.add(AiWorkflowGraphError.ofGraph("nodes", message));
        } else {
            ids.forEach(id -> errors.add(AiWorkflowGraphError.ofNode(id, "type", message)));
        }
        return null;
    }

    /**
     * 校验拓扑
     *
     * @return 通过时的拓扑顺序；否则为空
     */
    private static List<String> validateTopology(Map<String, Node> nodeMap, Map<String, List<Edge>> outgoingMap,
                                                 Map<String, List<String>> incomingMap, String startId, String endId,
                                                 List<AiWorkflowGraphError> errors) {
        // 1. 开始节点没有入边，结束节点没有出边
        if (!incomingMap.get(startId).isEmpty()) {
            errors.add(AiWorkflowGraphError.ofNode(startId, null, "开始节点(" + startId + ")不能有入边"));
        }
        if (!outgoingMap.get(endId).isEmpty()) {
            errors.add(AiWorkflowGraphError.ofNode(endId, null, "结束节点(" + endId + ")不能有出边"));
        }

        // 2. 除结束节点外至少一条出边（条件分支按出口的校验在配置阶段，并行分叉的校验在拓扑之后）；不能有重复连线
        for (Node node : nodeMap.values()) {
            List<Edge> outgoing = outgoingMap.get(node.id());
            if (!node.id().equals(endId) && outgoing.isEmpty()) {
                errors.add(AiWorkflowGraphError.ofNode(node.id(), null, "节点(" + node.id() + ")没有连接下一个节点"));
            }
            Set<String> edgeKeys = new HashSet<>();
            for (Edge edge : outgoing) {
                if (!edgeKeys.add(edge.target() + "#" + edge.sourceHandle())) {
                    errors.add(AiWorkflowGraphError.ofEdge(edge.id(), "target",
                            "节点(" + node.id() + ")到节点(" + edge.target() + ")的连线重复"));
                }
            }
        }

        // 3. 无环，得到拓扑顺序
        List<String> orderedIds = topologicalSort(nodeMap.keySet(), outgoingMap, incomingMap);
        if (orderedIds.size() != nodeMap.size()) {
            errors.add(AiWorkflowGraphError.ofGraph("edges", "节点之间存在环"));
            return Collections.emptyList();
        }

        // 4. 所有节点从开始节点可达，并且能到达结束节点
        Set<String> reachableIds = traverse(startId, id -> outgoingMap.get(id).stream().map(Edge::target).toList());
        Set<String> toEndIds = traverse(endId, incomingMap::get);
        for (String id : nodeMap.keySet()) {
            if (!reachableIds.contains(id)) {
                errors.add(AiWorkflowGraphError.ofNode(id, null, "节点(" + id + ")无法从开始节点到达"));
            } else if (!toEndIds.contains(id)) {
                errors.add(AiWorkflowGraphError.ofNode(id, null, "节点(" + id + ")无法到达结束节点"));
            }
        }
        return errors.isEmpty() ? orderedIds : Collections.emptyList();
    }

    // TODO @AI：方法内注释；
    // TODO @AI：方法注释；
    private static List<String> topologicalSort(Set<String> ids, Map<String, List<Edge>> outgoingMap,
                                                Map<String, List<String>> incomingMap) {
        Map<String, Integer> remainCountMap = new HashMap<>();
        Deque<String> queue = new ArrayDeque<>();
        for (String id : ids) {
            remainCountMap.put(id, incomingMap.get(id).size());
            if (incomingMap.get(id).isEmpty()) {
                queue.add(id);
            }
        }
        List<String> orderedIds = new ArrayList<>();
        while (!queue.isEmpty()) {
            String id = queue.poll();
            orderedIds.add(id);
            for (Edge edge : outgoingMap.get(id)) {
                if (remainCountMap.merge(edge.target(), -1, Integer::sum) == 0) {
                    queue.add(edge.target());
                }
            }
        }
        return orderedIds;
    }

    // TODO @AI：方法内注释；
    // TODO @AI：方法注释；
    private static Set<String> traverse(String fromId, java.util.function.Function<String, List<String>> nextFunction) {
        Set<String> visitedIds = new HashSet<>();
        Deque<String> queue = new ArrayDeque<>(List.of(fromId));
        while (!queue.isEmpty()) {
            String id = queue.poll();
            if (visitedIds.add(id)) {
                queue.addAll(nextFunction.apply(id));
            }
        }
        return visitedIds;
    }

    /**
     * 校验并识别并行分叉：普通节点（非条件分支）有多条出边即为分叉，形状必须满足 LangGraph4j 并行节点的要求
     *
     * 1. 每条出边是一个分支：1 个节点，或一条顺序链（链上每个节点恰好一条入边、一条出边），编译时顺序链编成子图
     * 2. 分支内只能是内容模板、大模型、知识检索；不能再分叉，也不能与其它节点交叉连线
     * 3. 全部分支连到同一个汇合节点，汇合节点的入边只能来自这些分支；分叉节点不能直接连到汇合节点
     *
     * @return 分叉节点编号 → 分叉
     */
    // TODO @AI：方法内注释；
    // TODO @AI：方法注释；
    private static Map<String, AiWorkflowRunGraph.Fork> validateForks(Map<String, Node> nodeMap,
                                                                      Map<String, List<Edge>> outgoingMap,
                                                                      Map<String, List<String>> incomingMap,
                                                                      List<AiWorkflowGraphError> errors) {
        Map<String, AiWorkflowRunGraph.Fork> forkMap = new LinkedHashMap<>();
        for (Node node : nodeMap.values()) {
            List<Edge> outgoing = outgoingMap.get(node.id());
            if (outgoing.size() <= 1 || AiWorkflowNodeTypeEnum.CONDITION.getType().equals(node.type())) {
                continue;
            }
            // 1. 沿每条出边走到第一个有多条入边的节点，即汇合节点
            List<List<String>> branches = new ArrayList<>();
            Set<String> joinIds = new LinkedHashSet<>();
            boolean valid = true;
            for (Edge edge : outgoing) {
                List<String> branch = new ArrayList<>();
                String id = edge.target();
                while (valid && incomingMap.get(id).size() == 1) {
                    Node branchNode = nodeMap.get(id);
                    if (!BRANCH_NODE_TYPES.contains(branchNode.type())) {
                        errors.add(AiWorkflowGraphError.ofNode(id, null, "节点(" + id + ")不能放进并行分支：分支内只能是内容模板、大模型、知识检索，"
                                + "并且所有分支必须先汇合到同一个节点"));
                        valid = false;
                    } else if (outgoingMap.get(id).size() != 1) {
                        errors.add(AiWorkflowGraphError.ofNode(id, null, "并行分支内的节点(" + id + ")不能再分叉，请先汇合"));
                        valid = false;
                    } else {
                        branch.add(id);
                        id = outgoingMap.get(id).get(0).target();
                    }
                }
                if (!valid) {
                    break;
                }
                if (branch.isEmpty()) {
                    errors.add(AiWorkflowGraphError.ofEdge(edge.id(), "target", "分叉节点(" + node.id() + ")不能直接连到汇合节点("
                            + id + ")：每个并行分支至少需要一个节点"));
                    valid = false;
                    break;
                }
                branches.add(branch);
                joinIds.add(id);
            }
            if (!valid) {
                continue;
            }
            // 2. 汇合到同一个节点，且汇合节点只连接这些分支
            if (joinIds.size() > 1) {
                errors.add(AiWorkflowGraphError.ofNode(node.id(), null, "分叉节点(" + node.id() + ")的并行分支必须汇合到同一个节点，当前汇合到 "
                        + joinIds));
                continue;
            }
            String joinId = joinIds.iterator().next();
            if (incomingMap.get(joinId).size() != branches.size()) {
                errors.add(AiWorkflowGraphError.ofNode(joinId, null, "汇合节点(" + joinId + ")只能连接分叉节点(" + node.id()
                        + ")的 " + branches.size() + " 个分支，不能再连接其它节点"));
                continue;
            }
            forkMap.put(node.id(), new AiWorkflowRunGraph.Fork(node.id(), branches, joinId));
        }
        return forkMap;
    }

    /**
     * 计算每个节点开始前必然已执行完的节点（不含自身），即可以引用的节点
     *
     * 图无环，按拓扑顺序一次计算：
     * 1. 并行汇合节点：全部分支都执行完才执行，取各分支末尾节点的并集：⋃ (before(t) ∪ {t})
     * 2. 其它节点（含条件分支汇合）：只有一条路径被执行，取各前驱的交集：⋂ (before(p) ∪ {p})
     *
     * 因此分支内只能引用分叉前的节点和本分支内的前序节点，不能引用其它并行分支的节点
     */
    // TODO @AI：方法内注释；
    // TODO @AI：方法注释；
    private static Map<String, Set<String>> buildExecutedBeforeMap(List<String> orderedIds,
                                                                   Map<String, List<String>> incomingMap,
                                                                   Map<String, AiWorkflowRunGraph.Fork> forkMap) {
        Set<String> joinIds = new HashSet<>();
        forkMap.values().forEach(fork -> joinIds.add(fork.joinNodeId()));
        Map<String, Set<String>> executedBeforeMap = new HashMap<>();
        for (String id : orderedIds) {
            boolean join = joinIds.contains(id);
            Set<String> executedBefore = null;
            for (String previousId : incomingMap.get(id)) {
                Set<String> previous = new LinkedHashSet<>(executedBeforeMap.get(previousId));
                previous.add(previousId);
                if (executedBefore == null) {
                    executedBefore = previous;
                } else if (join) {
                    executedBefore.addAll(previous);
                } else {
                    executedBefore.retainAll(previous);
                }
            }
            executedBeforeMap.put(id, executedBefore != null ? executedBefore : new LinkedHashSet<>());
        }
        return executedBeforeMap;
    }

    // ========== 3. 配置 ==========

    // TODO @AI：方法内注释；
    // TODO @AI：方法注释；
    private static void validateNodeConfig(Node node, List<Edge> outgoing, Set<String> referableIds,
                                           Map<String, Node> nodeMap, List<AiWorkflowGraphError> errors) {
        ConfigChecker checker = new ConfigChecker(node, referableIds, nodeMap, errors);
        switch (AiWorkflowNodeTypeEnum.valueOfType(node.type())) {
            case START -> validateStartConfig(checker);
            case END -> validateEndConfig(checker);
            case TEMPLATE -> {
                String template = checker.requireString("template", "模板内容", true);
                if (template != null && template.length() > TEMPLATE_MAX_LENGTH) {
                    checker.error("template", "模板内容不能超过 " + TEMPLATE_MAX_LENGTH + " 个字符");
                }
                checker.references("template", template);
            }
            case LLM -> {
                checker.requirePositiveLong("modelId", "模型");
                checker.references("systemPrompt", checker.optionalString("systemPrompt", "系统提示词"));
                checker.references("userPrompt", checker.requireString("userPrompt", "用户提示词", false));
                checker.optionalNumber("temperature", "温度", BigDecimal.ZERO, BigDecimal.valueOf(2), false);
                checker.optionalNumber("maxTokens", "最大 Token 数", BigDecimal.ONE, BigDecimal.valueOf(Integer.MAX_VALUE), true);
                checker.optionalNumber("timeoutSeconds", "超时秒数", BigDecimal.ONE, BigDecimal.valueOf(300), true);
                checker.optionalNumber("maxRetries", "重试次数", BigDecimal.ZERO, BigDecimal.valueOf(2), true);
            }
            case KNOWLEDGE -> {
                checker.requirePositiveLong("knowledgeId", "知识库");
                checker.references("query", checker.requireString("query", "检索内容", false));
                checker.optionalNumber("topK", "Top K", BigDecimal.ONE, BigDecimal.valueOf(20), true);
                checker.optionalNumber("similarityThreshold", "相似度阈值", BigDecimal.ZERO, BigDecimal.ONE, false);
                String retrievalMode = checker.optionalString("retrievalMode", "检索模式");
                if (StrUtil.isNotEmpty(retrievalMode) && !RETRIEVAL_MODES.contains(retrievalMode)) {
                    checker.error("retrievalMode", "检索模式只能是 " + RETRIEVAL_MODES);
                }
                checker.optionalNumber("timeoutSeconds", "超时秒数", BigDecimal.ONE, BigDecimal.valueOf(60), true);
                checker.optionalNumber("maxRetries", "重试次数", BigDecimal.ZERO, BigDecimal.valueOf(2), true);
            }
            case CONDITION -> validateConditionConfig(checker, outgoing);
        }
    }

    // TODO @AI：方法内注释；
    // TODO @AI：方法注释；
    private static void validateStartConfig(ConfigChecker checker) {
        Object parameters = checker.config().get("parameters");
        if (parameters == null) {
            return;
        }
        if (!(parameters instanceof JSONArray parameterArray)) {
            checker.error("parameters", "参数必须是数组");
            return;
        }
        Set<String> names = new HashSet<>();
        for (int i = 0; i < parameterArray.size(); i++) {
            String field = "parameters[" + i + "].name";
            if (!(parameterArray.get(i) instanceof JSONObject parameter) || StrUtil.isBlank(parameter.getString("name"))) {
                checker.error(field, "参数名不能为空");
            } else if (!names.add(parameter.getString("name"))) {
                checker.error(field, "参数名(" + parameter.getString("name") + ")重复");
            }
        }
    }

    // TODO @AI：方法内注释；
    // TODO @AI：方法注释；
    private static void validateEndConfig(ConfigChecker checker) {
        if (!(checker.config().get("outputs") instanceof JSONArray outputs) || outputs.isEmpty()) {
            checker.error("outputs", "至少需要一个输出");
            return;
        }
        Set<String> names = new HashSet<>();
        for (int i = 0; i < outputs.size(); i++) {
            if (!(outputs.get(i) instanceof JSONObject output) || StrUtil.isBlank(output.getString("name"))) {
                checker.error("outputs[" + i + "].name", "输出缺少名称");
                continue;
            }
            if (!names.add(output.getString("name"))) {
                checker.error("outputs[" + i + "].name", "输出名称(" + output.getString("name") + ")重复");
            }
            if (output.get("value") instanceof String value) {
                checker.references("outputs[" + i + "].value", value);
            }
        }
    }

    // TODO @AI：方法内注释；
    // TODO @AI：方法注释；
    private static void validateConditionConfig(ConfigChecker checker, List<Edge> outgoing) {
        // 1. 分支
        if (!(checker.config().get("cases") instanceof JSONArray cases) || cases.isEmpty()) {
            checker.error("cases", "至少需要一个分支");
            return;
        }
        Set<String> handles = new LinkedHashSet<>();
        for (int i = 0; i < cases.size(); i++) {
            String casePath = "cases[" + i + "]";
            if (!(cases.get(i) instanceof JSONObject caseObj)) {
                checker.error(casePath, "分支格式不正确");
                continue;
            }
            String caseId = caseObj.getString("id");
            if (StrUtil.isBlank(caseId) || !AiWorkflowGraphParser.ID_PATTERN.matcher(caseId).matches()
                    || AiWorkflowRunGraph.CONDITION_HANDLE_DEFAULT.equals(caseId)) {
                checker.error(casePath + ".id", "分支编号只能包含字母、数字、下划线、中划线，且不能是 default");
            } else if (!handles.add(AiWorkflowRunGraph.CONDITION_HANDLE_CASE_PREFIX + caseId)) {
                checker.error(casePath + ".id", "分支编号(" + caseId + ")重复");
            }
            String logic = caseObj.getString("logic");
            if (StrUtil.isNotEmpty(logic) && !CONDITION_LOGICS.contains(logic)) {
                checker.error(casePath + ".logic", "逻辑只能是 AND 或 OR");
            }
            // 2. 条件
            if (!(caseObj.get("conditions") instanceof JSONArray conditions) || conditions.isEmpty()) {
                checker.error(casePath + ".conditions", "分支至少需要一个条件");
                continue;
            }
            for (int j = 0; j < conditions.size(); j++) {
                String conditionPath = casePath + ".conditions[" + j + "]";
                if (!(conditions.get(j) instanceof JSONObject condition)) {
                    checker.error(conditionPath, "条件格式不正确");
                    continue;
                }
                String left = condition.get("left") instanceof String leftStr ? leftStr : null;
                if (StrUtil.isBlank(left)) {
                    checker.error(conditionPath + ".left", "条件的左值不能为空");
                }
                checker.references(conditionPath + ".left", left);
                String operator = condition.getString("operator");
                if (!CONDITION_OPERATORS.contains(operator)) {
                    checker.error(conditionPath + ".operator", "比较方式不正确");
                } else if (!CONDITION_UNARY_OPERATORS.contains(operator) && !(condition.get("right") instanceof String)) {
                    checker.error(conditionPath + ".right", "条件的右值不能为空");
                }
                if (condition.get("right") instanceof String right) {
                    checker.references(conditionPath + ".right", right);
                }
            }
        }
        handles.add(AiWorkflowRunGraph.CONDITION_HANDLE_DEFAULT);

        // 3. 出边：每个分支、默认分支恰好一条，不能有其它出口
        Map<String, Integer> handleCountMap = new HashMap<>();
        for (Edge edge : outgoing) {
            if (edge.sourceHandle() == null || !handles.contains(edge.sourceHandle())) {
                checker.errors().add(AiWorkflowGraphError.ofEdge(edge.id(), "sourceHandle",
                        "条件分支(" + checker.node().id() + ")的连线(" + edge.id() + ")没有对应的分支"));
                continue;
            }
            handleCountMap.merge(edge.sourceHandle(), 1, Integer::sum);
        }
        for (String handle : handles) {
            int count = handleCountMap.getOrDefault(handle, 0);
            String handleName = AiWorkflowRunGraph.CONDITION_HANDLE_DEFAULT.equals(handle) ? "默认分支"
                    : "分支(" + handle.substring(AiWorkflowRunGraph.CONDITION_HANDLE_CASE_PREFIX.length()) + ")";
            if (count == 0) {
                checker.error(handle, handleName + "未连线");
            } else if (count > 1) {
                checker.error(handle, handleName + "只能连接一个节点");
            }
        }
    }

    /**
     * 节点配置的校验辅助：错误统一带上节点编号与字段路径
     */
    // TODO @AI：方法内注释；
    // TODO @AI：方法注释；
    private record ConfigChecker(Node node, Set<String> referableIds, Map<String, Node> nodeMap,
                                 List<AiWorkflowGraphError> errors) {

        JSONObject config() {
            return node.config();
        }

        void error(String field, String message) {
            errors.add(AiWorkflowGraphError.ofNode(node.id(), field, "节点(" + node.id() + ")的" + message));
        }

        String requireString(String field, String fieldName, boolean allowBlank) {
            Object value = config().get(field);
            if (!(value instanceof String text) || (!allowBlank && StrUtil.isBlank(text))) {
                error(field, fieldName + "不能为空");
                return null;
            }
            return text;
        }

        String optionalString(String field, String fieldName) {
            Object value = config().get(field);
            if (value != null && !(value instanceof String)) {
                error(field, fieldName + "必须是文本");
                return null;
            }
            return (String) value;
        }

        void requirePositiveLong(String field, String fieldName) {
            Object value = config().get(field);
            if (!(value instanceof Number number) || new BigDecimal(number.toString()).signum() <= 0
                    || new BigDecimal(number.toString()).stripTrailingZeros().scale() > 0) {
                error(field, fieldName + "不能为空");
            }
        }

        void optionalNumber(String field, String fieldName, BigDecimal min, BigDecimal max, boolean integer) {
            Object value = config().get(field);
            if (value == null) {
                return;
            }
            if (!(value instanceof Number number)) {
                error(field, fieldName + "必须是数字");
                return;
            }
            BigDecimal decimal = new BigDecimal(number.toString());
            if (integer && decimal.stripTrailingZeros().scale() > 0) {
                error(field, fieldName + "必须是整数");
            } else if (decimal.compareTo(min) < 0 || decimal.compareTo(max) > 0) {
                error(field, fieldName + "必须在 " + min.toPlainString() + " ~ " + max.toPlainString() + " 之间");
            }
        }

        void references(String field, String text) {
            for (AiWorkflowGraphParser.Reference reference : AiWorkflowGraphParser.parseReferences(text)) {
                if (!reference.isValid()) {
                    error(field, "引用" + reference.text() + "格式不正确，应为 {{节点编号.字段}}");
                    continue;
                }
                Node referenceNode = nodeMap.get(reference.nodeId());
                if (referenceNode == null) {
                    error(field, "引用" + reference.text() + "指向的节点不存在");
                } else if (!referableIds.contains(reference.nodeId())) {
                    error(field, "引用" + reference.text() + "指向的节点不一定先执行完：只能引用前序节点，"
                            + "不能引用条件分支内、汇合前的节点，也不能引用其它并行分支的节点");
                } else {
                    Set<String> fields = OUTPUT_FIELDS.get(referenceNode.type());
                    if (fields != null && !fields.contains(reference.path().get(0))) {
                        error(field, "引用" + reference.text() + "的字段不存在，可用字段：" + fields);
                    }
                }
            }
        }

    }

}
