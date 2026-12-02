package cn.iocoder.yudao.module.ai1.service.workflow.graph;

import cn.hutool.core.map.MapUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.ai1.enums.knowledge.AiKnowledgeRetrievalModeEnum;
import cn.iocoder.yudao.module.ai1.enums.workflow.AiWorkflowConditionOperatorEnum;
import cn.iocoder.yudao.module.ai1.enums.workflow.AiWorkflowNodeTypeEnum;
import cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowGraphParser.ParsedGraph;
import cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowRunGraph.Edge;
import cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowRunGraph.Node;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.Value;

import java.math.BigDecimal;
import java.util.ArrayDeque;
import java.util.Arrays;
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
import java.util.function.Function;

import static cn.iocoder.yudao.framework.common.util.collection.SetUtils.asSet;
import static cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowGraphParser.*;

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
 * 配置字段名、输出字段名见 {@link AiWorkflowGraphParser} 的 CONFIG_、OUTPUT_ 常量
 *
 * @author 芋道源码
 */
public class AiWorkflowRunGraphValidator {

    /**
     * 条件分支的逻辑：AND、OR
     */
    private static final Set<String> CONDITION_LOGICS = asSet(CONDITION_LOGIC_AND, CONDITION_LOGIC_OR);

    /**
     * 各类型节点可被引用的输出字段（第一级）；开始节点的字段为调用参数名，不限制
     */
    private static final Map<String, Set<String>> OUTPUT_FIELDS = MapUtil.<String, Set<String>>builder()
            .put(AiWorkflowNodeTypeEnum.TEMPLATE.getType(), asSet(OUTPUT_TEMPLATE))
            .put(AiWorkflowNodeTypeEnum.LLM.getType(), asSet(OUTPUT_TEXT, OUTPUT_USAGE))
            .put(AiWorkflowNodeTypeEnum.KNOWLEDGE.getType(), asSet(OUTPUT_TEXT, OUTPUT_CHUNKS, OUTPUT_DEGRADED))
            .put(AiWorkflowNodeTypeEnum.CONDITION.getType(), asSet(AiWorkflowRunGraph.CONDITION_OUTPUT_BRANCH_KEY))
            .build();

    /**
     * 可以放进并行分支的节点类型：开始、结束不能作分支；条件有条件边，LangGraph4j 的并行节点不支持
     */
    private static final Set<String> BRANCH_NODE_TYPES = asSet(AiWorkflowNodeTypeEnum.TEMPLATE.getType(),
            AiWorkflowNodeTypeEnum.LLM.getType(), AiWorkflowNodeTypeEnum.KNOWLEDGE.getType());

    /**
     * 完整校验的结果
     */
    @Value
    public static class Result {

        /**
         * 错误列表，通过时为空
         */
        List<AiWorkflowGraphError> errors;
        /**
         * 校验通过时的运行图；否则为空
         */
        AiWorkflowRunGraph graph;

    }

    /**
     * 结构校验，用于保存工作流定义：空图草稿不校验；其它只校验结构（完整校验的第 1 步），允许保存未完成的图
     *
     * @param graph 工作流图（JSON 文本）
     * @return 错误列表，通过时为空
     */
    public static List<AiWorkflowGraphError> validateStructure(String graph) {
        ParsedGraph parsedGraph = AiWorkflowGraphParser.parse(graph);
        if (parsedGraph.isEmptyDraft()) {
            return Collections.emptyList();
        }
        return parsedGraph.getErrors();
    }

    /**
     * 完整校验：结构 → 拓扑 → 配置，前一步有错误时直接返回该步的错误，不再继续
     *
     * @param graph 工作流图（JSON 文本）
     * @return 校验结果：通过时错误列表为空，并带上按拓扑顺序排列的运行图
     */
    public static Result validate(String graph) {
        // 1. 结构
        ParsedGraph parsedGraph = AiWorkflowGraphParser.parse(graph);
        if (!parsedGraph.getErrors().isEmpty()) {
            return new Result(parsedGraph.getErrors(), null);
        }
        Map<String, Node> nodeMap = parsedGraph.getNodeMap();
        List<AiWorkflowGraphError> errors = new ArrayList<>();

        // 2.1 建立出边、入边索引
        Map<String, List<Edge>> outgoingMap = new LinkedHashMap<>();
        Map<String, List<String>> incomingMap = new HashMap<>();
        nodeMap.keySet().forEach(id -> {
            outgoingMap.put(id, new ArrayList<>());
            incomingMap.put(id, new ArrayList<>());
        });
        parsedGraph.getEdgeList().forEach(edge -> {
            outgoingMap.get(edge.getSource()).add(edge);
            incomingMap.get(edge.getTarget()).add(edge.getSource());
        });
        // 2.2 开始、结束节点各一个
        String startId = validateSingleNode(nodeMap, AiWorkflowNodeTypeEnum.START, errors);
        String endId = validateSingleNode(nodeMap, AiWorkflowNodeTypeEnum.END, errors);
        if (startId == null || endId == null) {
            return new Result(errors, null);
        }
        // 2.3 拓扑：得到拓扑顺序
        List<String> orderedIds = validateTopology(nodeMap, outgoingMap, incomingMap, startId, endId, errors);
        if (!errors.isEmpty()) {
            return new Result(errors, null);
        }
        // 2.4 并行分叉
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

        // 4. 通过：节点按拓扑顺序排列，得到运行图
        Map<String, Node> orderedNodeMap = new LinkedHashMap<>();
        orderedIds.forEach(id -> orderedNodeMap.put(id, nodeMap.get(id)));
        return new Result(Collections.emptyList(),
                new AiWorkflowRunGraph(orderedNodeMap, outgoingMap, startId, endId, forkMap));
    }

    // ========== 2. 拓扑 ==========

    /**
     * 校验某类型的节点有且只有一个：开始、结束
     *
     * @param nodeMap 节点
     * @param type    节点类型
     * @param errors  错误，校验中追加
     * @return 唯一节点的编号；没有或有多个时为 null
     */
    private static String validateSingleNode(Map<String, Node> nodeMap, AiWorkflowNodeTypeEnum type,
                                             List<AiWorkflowGraphError> errors) {
        // 1. 唯一时返回
        List<String> ids = nodeMap.values().stream().filter(node -> type.getType().equals(node.getType()))
                .map(Node::getId).toList();
        if (ids.size() == 1) {
            return ids.get(0);
        }
        // 2. 没有时报整图错误；有多个时每个节点都报错，便于画布定位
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
            List<Edge> outgoing = outgoingMap.get(node.getId());
            if (!node.getId().equals(endId) && outgoing.isEmpty()) {
                errors.add(AiWorkflowGraphError.ofNode(node.getId(), null, "节点(" + node.getId() + ")没有连接下一个节点"));
            }
            Set<String> edgeKeys = new HashSet<>();
            for (Edge edge : outgoing) {
                if (!edgeKeys.add(edge.getTarget() + "#" + edge.getSourceHandle())) {
                    errors.add(AiWorkflowGraphError.ofEdge(edge.getId(), "target",
                            "节点(" + node.getId() + ")到节点(" + edge.getTarget() + ")的连线重复"));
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
        Set<String> reachableIds = traverse(startId, id -> outgoingMap.get(id).stream().map(Edge::getTarget).toList());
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

    /**
     * 拓扑排序（Kahn 算法）
     *
     * @param ids         节点编号
     * @param outgoingMap 出边
     * @param incomingMap 入边的起点
     * @return 拓扑顺序；有环时环上（及其下游）的节点不在结果中，数量少于 ids
     */
    private static List<String> topologicalSort(Set<String> ids, Map<String, List<Edge>> outgoingMap,
                                                Map<String, List<String>> incomingMap) {
        // 1. 入度为 0 的节点先入队
        Map<String, Integer> remainCountMap = new HashMap<>();
        Deque<String> queue = new ArrayDeque<>();
        for (String id : ids) {
            remainCountMap.put(id, incomingMap.get(id).size());
            if (incomingMap.get(id).isEmpty()) {
                queue.add(id);
            }
        }
        // 2. 依次出队，下游节点的剩余入度减为 0 时入队
        List<String> orderedIds = new ArrayList<>();
        while (!queue.isEmpty()) {
            String id = queue.poll();
            orderedIds.add(id);
            for (Edge edge : outgoingMap.get(id)) {
                if (remainCountMap.merge(edge.getTarget(), -1, Integer::sum) == 0) {
                    queue.add(edge.getTarget());
                }
            }
        }
        return orderedIds;
    }

    /**
     * 广度优先遍历
     *
     * @param fromId       起点节点编号
     * @param nextFunction 节点编号 → 下一批节点编号：沿出边为可达，沿入边为可到达
     * @return 遍历到的节点编号，含起点
     */
    private static Set<String> traverse(String fromId, Function<String, List<String>> nextFunction) {
        // 每个节点只访问一次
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
     * @param nodeMap     节点
     * @param outgoingMap 出边
     * @param incomingMap 入边的起点
     * @param errors      错误，校验中追加
     * @return 分叉节点编号 → 分叉
     */
    private static Map<String, AiWorkflowRunGraph.Fork> validateForks(Map<String, Node> nodeMap,
                                                                      Map<String, List<Edge>> outgoingMap,
                                                                      Map<String, List<String>> incomingMap,
                                                                      List<AiWorkflowGraphError> errors) {
        Map<String, AiWorkflowRunGraph.Fork> forkMap = new LinkedHashMap<>();
        for (Node node : nodeMap.values()) {
            // 只有一条出边、条件分支（出边按出口路由）不是分叉
            List<Edge> outgoing = outgoingMap.get(node.getId());
            if (outgoing.size() <= 1 || AiWorkflowNodeTypeEnum.CONDITION.getType().equals(node.getType())) {
                continue;
            }
            // 1. 沿每条出边走到第一个有多条入边的节点，即汇合节点
            List<List<String>> branches = new ArrayList<>();
            Set<String> joinIds = new LinkedHashSet<>();
            boolean valid = true;
            for (Edge edge : outgoing) {
                List<String> branch = new ArrayList<>();
                String id = edge.getTarget();
                while (valid && incomingMap.get(id).size() == 1) {
                    Node branchNode = nodeMap.get(id);
                    if (!BRANCH_NODE_TYPES.contains(branchNode.getType())) {
                        errors.add(AiWorkflowGraphError.ofNode(id, null, "节点(" + id + ")不能放进并行分支：分支内只能是内容模板、大模型、知识检索，"
                                + "并且所有分支必须先汇合到同一个节点"));
                        valid = false;
                    } else if (outgoingMap.get(id).size() != 1) {
                        errors.add(AiWorkflowGraphError.ofNode(id, null, "并行分支内的节点(" + id + ")不能再分叉，请先汇合"));
                        valid = false;
                    } else {
                        branch.add(id);
                        id = outgoingMap.get(id).get(0).getTarget();
                    }
                }
                if (!valid) {
                    break;
                }
                if (branch.isEmpty()) {
                    errors.add(AiWorkflowGraphError.ofEdge(edge.getId(), "target", "分叉节点(" + node.getId() + ")不能直接连到汇合节点("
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
                errors.add(AiWorkflowGraphError.ofNode(node.getId(), null, "分叉节点(" + node.getId() + ")的并行分支必须汇合到同一个节点，当前汇合到 "
                        + joinIds));
                continue;
            }
            String joinId = joinIds.iterator().next();
            if (incomingMap.get(joinId).size() != branches.size()) {
                errors.add(AiWorkflowGraphError.ofNode(joinId, null, "汇合节点(" + joinId + ")只能连接分叉节点(" + node.getId()
                        + ")的 " + branches.size() + " 个分支，不能再连接其它节点"));
                continue;
            }
            // 3. 通过
            forkMap.put(node.getId(), new AiWorkflowRunGraph.Fork(node.getId(), branches, joinId));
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
     *
     * @param orderedIds  拓扑顺序
     * @param incomingMap 入边的起点
     * @param forkMap     并行分叉
     * @return 节点编号 → 必然已执行完的节点编号
     */
    private static Map<String, Set<String>> buildExecutedBeforeMap(List<String> orderedIds,
                                                                   Map<String, List<String>> incomingMap,
                                                                   Map<String, AiWorkflowRunGraph.Fork> forkMap) {
        // 1. 并行汇合节点
        Set<String> joinIds = new HashSet<>();
        forkMap.values().forEach(fork -> joinIds.add(fork.getJoinNodeId()));
        // 2. 按拓扑顺序，由前驱的结果合并：汇合节点取并集，其它取交集；开始节点没有前驱，为空集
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

    /**
     * 按节点类型校验 data.config，字段见 {@link AiWorkflowGraphParser} 的 CONFIG_ 常量
     *
     * 数值范围是节点表单的取值范围（与前端一致），不是运行的资源上限
     *
     * @param node         节点
     * @param outgoing     节点的出边，条件分支按出口校验
     * @param referableIds 可以引用的节点编号
     * @param nodeMap      全部节点，用于校验引用的字段
     * @param errors       错误，校验中追加
     */
    private static void validateNodeConfig(Node node, List<Edge> outgoing, Set<String> referableIds,
                                           Map<String, Node> nodeMap, List<AiWorkflowGraphError> errors) {
        ConfigChecker checker = new ConfigChecker(node, referableIds, nodeMap, errors);
        switch (AiWorkflowNodeTypeEnum.valueOfType(node.getType())) {
            case START -> validateStartConfig(checker);
            case END -> validateEndConfig(checker);
            case TEMPLATE -> checker.references(CONFIG_TEMPLATE, checker.requireString(CONFIG_TEMPLATE, "模板内容", true));
            case LLM -> {
                checker.requirePositiveLong(CONFIG_MODEL_ID, "模型");
                checker.references(CONFIG_SYSTEM_PROMPT, checker.optionalString(CONFIG_SYSTEM_PROMPT, "系统提示词"));
                checker.references(CONFIG_USER_PROMPT, checker.requireString(CONFIG_USER_PROMPT, "用户提示词", false));
                checker.optionalNumber(CONFIG_TEMPERATURE, "温度", BigDecimal.ZERO, BigDecimal.valueOf(2), false);
                checker.optionalNumber(CONFIG_MAX_TOKENS, "最大 Token 数", BigDecimal.ONE, BigDecimal.valueOf(Integer.MAX_VALUE), true);
                checker.optionalNumber(CONFIG_TIMEOUT_SECONDS, "超时秒数", BigDecimal.ONE, BigDecimal.valueOf(300), true);
                checker.optionalNumber(CONFIG_MAX_RETRIES, "重试次数", BigDecimal.ZERO, BigDecimal.valueOf(2), true);
            }
            case KNOWLEDGE -> {
                checker.requirePositiveLong(CONFIG_KNOWLEDGE_ID, "知识库");
                checker.references(CONFIG_QUERY, checker.requireString(CONFIG_QUERY, "检索内容", false));
                checker.optionalNumber(CONFIG_TOP_K, "Top K", BigDecimal.ONE, BigDecimal.valueOf(20), true);
                checker.optionalNumber(CONFIG_SIMILARITY_THRESHOLD, "相似度阈值", BigDecimal.ZERO, BigDecimal.ONE, false);
                String retrievalMode = checker.optionalString(CONFIG_RETRIEVAL_MODE, "检索模式");
                if (StrUtil.isNotEmpty(retrievalMode) && AiKnowledgeRetrievalModeEnum.ofValue(retrievalMode) == null) {
                    checker.error(CONFIG_RETRIEVAL_MODE, "检索模式只能是 " + Arrays.toString(AiKnowledgeRetrievalModeEnum.ARRAYS));
                }
                checker.optionalNumber(CONFIG_TIMEOUT_SECONDS, "超时秒数", BigDecimal.ONE, BigDecimal.valueOf(60), true);
                checker.optionalNumber(CONFIG_MAX_RETRIES, "重试次数", BigDecimal.ZERO, BigDecimal.valueOf(2), true);
            }
            case CONDITION -> validateConditionConfig(checker, outgoing);
        }
    }

    /**
     * 校验开始节点：参数可以缺省；有参数时必须是数组，参数名非空且不重复
     *
     * @param checker 节点配置的校验辅助
     */
    private static void validateStartConfig(ConfigChecker checker) {
        // 1. 参数可以缺省，存在时必须是数组
        Object parameters = checker.getConfig().get(CONFIG_PARAMETERS);
        if (parameters == null) {
            return;
        }
        if (!(parameters instanceof JSONArray parameterArray)) {
            checker.error(CONFIG_PARAMETERS, "参数必须是数组");
            return;
        }
        // 2. 参数名非空、不重复
        Set<String> names = new HashSet<>();
        for (int i = 0; i < parameterArray.size(); i++) {
            String field = CONFIG_PARAMETERS + "[" + i + "]." + CONFIG_NAME;
            if (!(parameterArray.get(i) instanceof JSONObject parameter) || StrUtil.isBlank(parameter.getString(CONFIG_NAME))) {
                checker.error(field, "参数名不能为空");
            } else if (!names.add(parameter.getString(CONFIG_NAME))) {
                checker.error(field, "参数名(" + parameter.getString(CONFIG_NAME) + ")重复");
            }
        }
    }

    /**
     * 校验结束节点：至少一个输出，输出名称非空且不重复；值为文本时校验其中的引用
     *
     * @param checker 节点配置的校验辅助
     */
    private static void validateEndConfig(ConfigChecker checker) {
        // 1. 至少一个输出
        if (!(checker.getConfig().get(CONFIG_OUTPUTS) instanceof JSONArray outputs) || outputs.isEmpty()) {
            checker.error(CONFIG_OUTPUTS, "至少需要一个输出");
            return;
        }
        // 2. 逐个输出：名称非空、不重复，值中的引用合法
        Set<String> names = new HashSet<>();
        for (int i = 0; i < outputs.size(); i++) {
            String outputPath = CONFIG_OUTPUTS + "[" + i + "]";
            if (!(outputs.get(i) instanceof JSONObject output) || StrUtil.isBlank(output.getString(CONFIG_NAME))) {
                checker.error(outputPath + "." + CONFIG_NAME, "输出缺少名称");
                continue;
            }
            if (!names.add(output.getString(CONFIG_NAME))) {
                checker.error(outputPath + "." + CONFIG_NAME, "输出名称(" + output.getString(CONFIG_NAME) + ")重复");
            }
            if (output.get(CONFIG_VALUE) instanceof String value) {
                checker.references(outputPath + "." + CONFIG_VALUE, value);
            }
        }
    }

    /**
     * 校验条件分支：分支（编号、逻辑）、分支内的条件（左值、比较方式、右值），以及出边与分支一一对应
     *
     * @param checker  节点配置的校验辅助
     * @param outgoing 节点的出边
     */
    private static void validateConditionConfig(ConfigChecker checker, List<Edge> outgoing) {
        // 1.1 至少一个分支
        if (!(checker.getConfig().get(CONFIG_CASES) instanceof JSONArray cases) || cases.isEmpty()) {
            checker.error(CONFIG_CASES, "至少需要一个分支");
            return;
        }
        Set<String> handles = new LinkedHashSet<>();
        for (int i = 0; i < cases.size(); i++) {
            String casePath = CONFIG_CASES + "[" + i + "]";
            if (!(cases.get(i) instanceof JSONObject caseObj)) {
                checker.error(casePath, "分支格式不正确");
                continue;
            }
            // 1.2 分支编号：格式合法、不是 default、不重复；每个分支对应一个出口 case:分支编号
            String caseId = caseObj.getString(CONFIG_CASE_ID);
            if (StrUtil.isBlank(caseId) || !ID_PATTERN.matcher(caseId).matches()
                    || AiWorkflowRunGraph.CONDITION_HANDLE_DEFAULT.equals(caseId)) {
                checker.error(casePath + "." + CONFIG_CASE_ID, "分支编号只能包含字母、数字、下划线、中划线，且不能是 default");
            } else if (!handles.add(AiWorkflowRunGraph.CONDITION_HANDLE_CASE_PREFIX + caseId)) {
                checker.error(casePath + "." + CONFIG_CASE_ID, "分支编号(" + caseId + ")重复");
            }
            // 1.3 逻辑：缺省为 AND
            String logic = caseObj.getString(CONFIG_CASE_LOGIC);
            if (StrUtil.isNotEmpty(logic) && !CONDITION_LOGICS.contains(logic)) {
                checker.error(casePath + "." + CONFIG_CASE_LOGIC, "逻辑只能是 AND 或 OR");
            }
            // 2.1 至少一个条件
            if (!(caseObj.get(CONFIG_CASE_CONDITIONS) instanceof JSONArray conditions) || conditions.isEmpty()) {
                checker.error(casePath + "." + CONFIG_CASE_CONDITIONS, "分支至少需要一个条件");
                continue;
            }
            for (int j = 0; j < conditions.size(); j++) {
                String conditionPath = casePath + "." + CONFIG_CASE_CONDITIONS + "[" + j + "]";
                if (!(conditions.get(j) instanceof JSONObject condition)) {
                    checker.error(conditionPath, "条件格式不正确");
                    continue;
                }
                // 2.2 左值：非空，引用合法
                String left = condition.get(CONFIG_CONDITION_LEFT) instanceof String leftStr ? leftStr : null;
                if (StrUtil.isBlank(left)) {
                    checker.error(conditionPath + "." + CONFIG_CONDITION_LEFT, "条件的左值不能为空");
                }
                checker.references(conditionPath + "." + CONFIG_CONDITION_LEFT, left);
                // 2.3 比较方式：受支持；不是只比较左值时，右值必须是文本
                AiWorkflowConditionOperatorEnum operator = AiWorkflowConditionOperatorEnum.valueOfOperator(
                        condition.getString(CONFIG_CONDITION_OPERATOR));
                if (operator == null) {
                    checker.error(conditionPath + "." + CONFIG_CONDITION_OPERATOR, "比较方式不正确");
                } else if (!operator.isUnary() && !(condition.get(CONFIG_CONDITION_RIGHT) instanceof String)) {
                    checker.error(conditionPath + "." + CONFIG_CONDITION_RIGHT, "条件的右值不能为空");
                }
                // 2.4 右值：引用合法
                if (condition.get(CONFIG_CONDITION_RIGHT) instanceof String right) {
                    checker.references(conditionPath + "." + CONFIG_CONDITION_RIGHT, right);
                }
            }
        }
        handles.add(AiWorkflowRunGraph.CONDITION_HANDLE_DEFAULT);

        // 3. 出边：每个分支、默认分支恰好一条，不能有其它出口
        Map<String, Integer> handleCountMap = new HashMap<>();
        for (Edge edge : outgoing) {
            if (edge.getSourceHandle() == null || !handles.contains(edge.getSourceHandle())) {
                checker.getErrors().add(AiWorkflowGraphError.ofEdge(edge.getId(), "sourceHandle",
                        "条件分支(" + checker.getNode().getId() + ")的连线(" + edge.getId() + ")没有对应的分支"));
                continue;
            }
            handleCountMap.merge(edge.getSourceHandle(), 1, Integer::sum);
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
    @Getter
    @AllArgsConstructor
    private static class ConfigChecker {

        /**
         * 节点
         */
        private final Node node;
        /**
         * 可以引用的节点编号
         */
        private final Set<String> referableIds;
        /**
         * 全部节点
         */
        private final Map<String, Node> nodeMap;
        /**
         * 错误，校验中追加
         */
        private final List<AiWorkflowGraphError> errors;

        JSONObject getConfig() {
            return node.getConfig();
        }

        /**
         * 记录一个错误
         *
         * @param field   字段路径
         * @param message 错误信息，前面会加上「节点(编号)的」
         */
        void error(String field, String message) {
            errors.add(AiWorkflowGraphError.ofNode(node.getId(), field, "节点(" + node.getId() + ")的" + message));
        }

        /**
         * 校验必填文本
         *
         * @param field      字段
         * @param fieldName  字段名称，用于错误信息
         * @param allowBlank 是否允许空白文本
         * @return 文本；不合法时为 null
         */
        String requireString(String field, String fieldName, boolean allowBlank) {
            Object value = getConfig().get(field);
            if (!(value instanceof String text) || (!allowBlank && StrUtil.isBlank(text))) {
                error(field, fieldName + "不能为空");
                return null;
            }
            return text;
        }

        /**
         * 校验可选文本：缺省为 null，存在时必须是文本
         *
         * @return 文本；缺省或不合法时为 null
         */
        String optionalString(String field, String fieldName) {
            Object value = getConfig().get(field);
            if (value != null && !(value instanceof String)) {
                error(field, fieldName + "必须是文本");
                return null;
            }
            return (String) value;
        }

        /**
         * 校验必填的正整数编号（模型、知识库）
         */
        void requirePositiveLong(String field, String fieldName) {
            Object value = getConfig().get(field);
            if (!(value instanceof Number number) || new BigDecimal(number.toString()).signum() <= 0
                    || new BigDecimal(number.toString()).stripTrailingZeros().scale() > 0) {
                error(field, fieldName + "不能为空");
            }
        }

        /**
         * 校验可选数字：缺省时不校验；存在时必须是数字，integer 为 true 时必须是整数，并在 [min, max] 之间
         */
        void optionalNumber(String field, String fieldName, BigDecimal min, BigDecimal max, boolean integer) {
            Object value = getConfig().get(field);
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

        /**
         * 校验文本中的引用：格式合法、指向的节点存在且必然先执行完、第一级字段是该类型节点的输出字段
         *
         * @param field 字段路径
         * @param text  文本，可为空
         */
        void references(String field, String text) {
            for (AiWorkflowGraphParser.Reference reference : parseReferences(text)) {
                // 1. 格式：{{节点编号.字段路径}}
                if (!reference.isValid()) {
                    error(field, "引用" + reference.getText() + "格式不正确，应为 {{节点编号.字段}}");
                    continue;
                }
                // 2. 节点：存在，并且必然先执行完
                Node referenceNode = nodeMap.get(reference.getNodeId());
                if (referenceNode == null) {
                    error(field, "引用" + reference.getText() + "指向的节点不存在");
                } else if (!referableIds.contains(reference.getNodeId())) {
                    error(field, "引用" + reference.getText() + "指向的节点不一定先执行完：只能引用前序节点，"
                            + "不能引用条件分支内、汇合前的节点，也不能引用其它并行分支的节点");
                } else {
                    // 3. 字段：第一级必须是该类型节点的输出字段；开始节点为调用参数，不限制
                    Set<String> fields = OUTPUT_FIELDS.get(referenceNode.getType());
                    if (fields != null && !fields.contains(reference.getPath().get(0))) {
                        error(field, "引用" + reference.getText() + "的字段不存在，可用字段：" + fields);
                    }
                }
            }
        }

    }

}
