package cn.iocoder.yudao.module.ai1.service.workflow.graph;

import cn.hutool.core.map.MapUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.ai1.enums.creation.video.AiVideoInputRoleEnum;
import cn.iocoder.yudao.module.ai1.enums.creation.video.AiVideoModeEnum;
import cn.iocoder.yudao.module.ai1.enums.knowledge.AiKnowledgeRetrievalModeEnum;
import cn.iocoder.yudao.module.ai1.enums.workflow.AiWorkflowConditionOperatorEnum;
import cn.iocoder.yudao.module.ai1.enums.workflow.AiWorkflowNodeTypeEnum;
import cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowGraphParser.ParsedGraph;
import cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowRunGraph.Edge;
import cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowRunGraph.Node;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import com.google.common.collect.ImmutableList;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.Value;

import java.math.BigDecimal;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.util.collection.SetUtils.asSet;
import static cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowGraphParser.*;

/**
 * AI 工作流图校验器：基于 {@link AiWorkflowGraphParser} 的解析结果校验，返回带定位的错误列表；完整校验通过时得到 {@link AiWorkflowRunGraph}
 *
 * 两种校验，每次只解析一次图：
 * 1. 结构校验 {@link #validateStructure(String)}：保存工作流定义时使用，允许保存空图草稿、缺少开始/结束节点、未连线、配置未填完的图
 * 2. 完整校验 {@link #validate(String)}：校验接口与运行前使用。支持的节点：开始、结束、内容模板、大模型、知识检索、条件分支、
 *    HTTP 请求、JS 代码、Agent、联网搜索、循环、人工确认、生图、文字识别、语音识别、语音合成、生成视频、生成音乐、思维导图。
 *    分三步，前一步有错误时不再继续：
 *    2.1 结构：必须是 JSON 对象；节点编号合法且唯一、类型受支持、data.config 为对象；边为对象且两端节点存在
 *    2.2 拓扑：开始、结束节点各一个；开始节点没有入边，结束节点没有出边；无环；没有重复连线；所有节点从开始节点可达，并且能到达结束节点；
 *        条件分支的出边在第 3 步按分支校验；条件分支的各出口可以汇合到同一节点；
 *        普通节点有多条出边即为并行分叉，按 LangGraph4j 并行节点的要求校验，见 {@link #validateForks}
 *    2.3 循环：循环是容器，体内节点只能在体内连线，见 {@link #validateLoopContainers}、{@link #validateLoopBody}；
 *        主图（循环体外的节点）按上面的规则校验，循环节点在主图中是普通节点
 *    2.4 配置：按拓扑顺序校验 data.config；引用只能指向必然先执行完的节点，见 {@link #buildExecutedBeforeMap}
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
            .put(AiWorkflowNodeTypeEnum.LLM.getType(), asSet(OUTPUT_TEXT, OUTPUT_USAGE, OUTPUT_STRUCTURED))
            .put(AiWorkflowNodeTypeEnum.KNOWLEDGE.getType(), asSet(OUTPUT_TEXT, OUTPUT_CHUNKS, OUTPUT_DEGRADED))
            .put(AiWorkflowNodeTypeEnum.CONDITION.getType(), asSet(AiWorkflowRunGraph.CONDITION_OUTPUT_BRANCH_KEY))
            .put(AiWorkflowNodeTypeEnum.HTTP.getType(), asSet(OUTPUT_STATUS_CODE, OUTPUT_CONTENT_TYPE, OUTPUT_BODY))
            .put(AiWorkflowNodeTypeEnum.AGENT.getType(), asSet(OUTPUT_TEXT, OUTPUT_USAGE, OUTPUT_STRUCTURED))
            .put(AiWorkflowNodeTypeEnum.SEARCH.getType(), asSet(OUTPUT_TOTAL, OUTPUT_RESULTS, OUTPUT_TEXT))
            .put(AiWorkflowNodeTypeEnum.IMAGE.getType(), asSet(OUTPUT_IMAGE_ID, OUTPUT_URL, OUTPUT_URLS, OUTPUT_WIDTH, OUTPUT_HEIGHT))
            .put(AiWorkflowNodeTypeEnum.OCR.getType(), asSet(OUTPUT_OCR_ID, OUTPUT_TEXT))
            .put(AiWorkflowNodeTypeEnum.ASR.getType(), asSet(OUTPUT_ASR_ID, OUTPUT_TEXT))
            .put(AiWorkflowNodeTypeEnum.SPEECH.getType(), asSet(OUTPUT_SPEECH_ID, OUTPUT_URL, OUTPUT_FORMAT))
            .put(AiWorkflowNodeTypeEnum.VIDEO.getType(), asSet(OUTPUT_VIDEO_ID, OUTPUT_URL, OUTPUT_DURATION))
            .put(AiWorkflowNodeTypeEnum.MUSIC.getType(), asSet(OUTPUT_MUSIC_ID, OUTPUT_MUSIC_IDS, OUTPUT_URL, OUTPUT_URLS,
                    OUTPUT_TITLE, OUTPUT_COVER_URL, OUTPUT_DURATION))
            .put(AiWorkflowNodeTypeEnum.MIND_MAP.getType(), asSet(OUTPUT_MIND_MAP_ID, OUTPUT_TEXT, OUTPUT_USAGE))
            .put(AiWorkflowNodeTypeEnum.MCP.getType(), asSet(OUTPUT_TEXT, OUTPUT_JSON))
            .put(AiWorkflowNodeTypeEnum.TOOL.getType(), asSet(OUTPUT_TEXT, OUTPUT_JSON))
            .put(AiWorkflowNodeTypeEnum.INTENT.getType(), asSet(AiWorkflowRunGraph.CONDITION_OUTPUT_BRANCH_KEY,
                    OUTPUT_INTENT, OUTPUT_REASON, OUTPUT_USAGE))
            .put(AiWorkflowNodeTypeEnum.CHANNEL.getType(), asSet(OUTPUT_SUCCESS))
            // JS 代码：输出为 main 返回的对象，字段由脚本决定，不限制
            // 循环、人工确认：字段与配置有关，见 ConfigChecker#getOutputFields
            .build();

    /**
     * 可以放进并行分支的节点类型：开始、结束不能作分支；条件分支、意图识别有条件边，LangGraph4j 的并行节点不支持
     */
    private static final Set<String> BRANCH_NODE_TYPES = asSet(AiWorkflowNodeTypeEnum.TEMPLATE.getType(),
            AiWorkflowNodeTypeEnum.LLM.getType(), AiWorkflowNodeTypeEnum.KNOWLEDGE.getType(),
            AiWorkflowNodeTypeEnum.HTTP.getType(), AiWorkflowNodeTypeEnum.CODE.getType(), AiWorkflowNodeTypeEnum.AGENT.getType(),
            AiWorkflowNodeTypeEnum.SEARCH.getType(), AiWorkflowNodeTypeEnum.IMAGE.getType(),
            AiWorkflowNodeTypeEnum.OCR.getType(), AiWorkflowNodeTypeEnum.ASR.getType(), AiWorkflowNodeTypeEnum.SPEECH.getType(),
            AiWorkflowNodeTypeEnum.VIDEO.getType(), AiWorkflowNodeTypeEnum.MUSIC.getType(), AiWorkflowNodeTypeEnum.MIND_MAP.getType(),
            AiWorkflowNodeTypeEnum.MCP.getType(), AiWorkflowNodeTypeEnum.TOOL.getType(), AiWorkflowNodeTypeEnum.CHANNEL.getType());
    /**
     * 不能放进循环体的节点类型：开始、结束；循环不能嵌套
     */
    private static final Set<String> LOOP_FORBIDDEN_NODE_TYPES = asSet(AiWorkflowNodeTypeEnum.START.getType(),
            AiWorkflowNodeTypeEnum.END.getType(), AiWorkflowNodeTypeEnum.LOOP.getType());

    /**
     * 大模型：超时秒数上限
     */
    public static final int LLM_MAX_TIMEOUT_SECONDS = 300;
    /**
     * 知识库检索：超时秒数上限
     */
    public static final int KNOWLEDGE_MAX_TIMEOUT_SECONDS = 60;
    /**
     * HTTP 请求：超时秒数上限
     */
    public static final int HTTP_MAX_TIMEOUT_SECONDS = 30;
    /**
     * JS 代码：超时秒数上限
     */
    public static final int CODE_MAX_TIMEOUT_SECONDS = 5;
    /**
     * Agent：超时秒数上限
     */
    public static final int AGENT_MAX_TIMEOUT_SECONDS = 300;
    /**
     * 失败重试次数上限
     */
    public static final int MAX_RETRIES = 2;
    /**
     * 联网搜索：超时秒数上限
     */
    public static final int SEARCH_MAX_TIMEOUT_SECONDS = 30;
    /**
     * 联网搜索：返回结果条数上限
     */
    public static final int SEARCH_MAX_COUNT = 10;
    /**
     * 循环：最大轮数的上限
     */
    public static final int LOOP_MAX_ITERATIONS = 100;
    /**
     * 循环：最大轮数的默认值
     */
    public static final int LOOP_DEFAULT_MAX_ITERATIONS = 20;
    /**
     * 循环：循环体内节点数上限
     */
    public static final int LOOP_MAX_BODY_NODES = 20;
    /**
     * 循环：循环体内节点数 × 最大轮数的上限，即一个循环最多执行的节点次数
     */
    public static final int LOOP_MAX_NODE_EXECUTIONS = 1000;
    /**
     * 人工确认：表单字段数上限
     */
    public static final int CONFIRM_MAX_FIELDS = 20;
    /**
     * 人工确认：等待确认的超时小时数上限
     */
    public static final int CONFIRM_MAX_TIMEOUT_HOURS = 720;
    /**
     * 生图：超时秒数上限
     */
    public static final int IMAGE_MAX_TIMEOUT_SECONDS = 600;
    /**
     * 生图：MJ 支持的生成方式：文生图、图生图、一致性，见 {@link cn.iocoder.yudao.module.ai1.enums.creation.image.AiImageModeEnum}
     */
    public static final Set<Integer> IMAGE_MIDJOURNEY_MODES = asSet(20, 21, 24);
    /**
     * 文字识别、语音识别：超时秒数的默认值、上限；识别为同步调用，超时只中断等待，记录仍由识别服务写入
     */
    public static final int RECOGNIZE_DEFAULT_TIMEOUT_SECONDS = 120;
    public static final int RECOGNIZE_MAX_TIMEOUT_SECONDS = 600;
    /**
     * 语音合成：超时秒数的默认值、上限
     */
    public static final int SPEECH_DEFAULT_TIMEOUT_SECONDS = 300;
    public static final int SPEECH_MAX_TIMEOUT_SECONDS = 1800;
    /**
     * 生成视频：超时秒数的默认值、上限；上限与视频生成的超时（AiVideoServiceImpl.TIMEOUT_MINUTES）一致
     */
    public static final int VIDEO_DEFAULT_TIMEOUT_SECONDS = 1800;
    public static final int VIDEO_MAX_TIMEOUT_SECONDS = 3600;
    /**
     * 生成视频：创作类型，见 {@link cn.iocoder.yudao.module.ai1.enums.creation.video.AiVideoTypeEnum}
     */
    public static final Set<Integer> VIDEO_TYPES = asSet(1, 2, 3);
    /**
     * 生成音乐：超时秒数的默认值、上限；上限与音乐生成的超时（AiMusicServiceImpl.TIMEOUT_MINUTES）一致
     */
    public static final int MUSIC_DEFAULT_TIMEOUT_SECONDS = 600;
    public static final int MUSIC_MAX_TIMEOUT_SECONDS = 1800;
    /**
     * 生成音乐：生成模式，见 {@link cn.iocoder.yudao.module.ai1.enums.creation.music.AiMusicGenerateModeEnum}，只支持灵感、自定义
     */
    public static final Set<Integer> MUSIC_GENERATE_MODES = asSet(1, 2);
    /**
     * 思维导图：超时秒数的默认值、上限，与大模型节点一致
     */
    public static final int MIND_MAP_DEFAULT_TIMEOUT_SECONDS = 120;
    public static final int MIND_MAP_MAX_TIMEOUT_SECONDS = 300;
    /**
     * MCP 工具：超时秒数的默认值、上限
     */
    public static final int MCP_DEFAULT_TIMEOUT_SECONDS = 60;
    public static final int MCP_MAX_TIMEOUT_SECONDS = 120;
    /**
     * 工具：超时秒数的默认值、上限
     */
    public static final int TOOL_DEFAULT_TIMEOUT_SECONDS = 30;
    public static final int TOOL_MAX_TIMEOUT_SECONDS = 60;
    /**
     * 消息推送：超时秒数的默认值、上限
     */
    public static final int CHANNEL_DEFAULT_TIMEOUT_SECONDS = 30;
    public static final int CHANNEL_MAX_TIMEOUT_SECONDS = 60;
    /**
     * 意图识别：超时秒数的默认值、上限，与大模型节点一致
     */
    public static final int INTENT_DEFAULT_TIMEOUT_SECONDS = 120;
    public static final int INTENT_MAX_TIMEOUT_SECONDS = 300;
    /**
     * 意图识别：意图个数上限
     */
    public static final int INTENT_MAX_COUNT = 20;
    /**
     * 意图识别：意图名称、说明的长度上限
     */
    public static final int INTENT_NAME_MAX_LENGTH = 64;
    public static final int INTENT_DESCRIPTION_MAX_LENGTH = 500;
    /**
     * MCP 工具、工具：入参名的长度上限
     */
    public static final int ARGUMENT_NAME_MAX_LENGTH = 64;

    /**
     * HTTP 请求：不允许配置的请求头（小写），连接控制类由 HTTP 客户端管理
     */
    private static final Set<String> HTTP_FORBIDDEN_HEADERS = asSet(
            "host", "connection", "content-length", "expect", "upgrade", "transfer-encoding", "te", "trailer", "keep-alive");
    /**
     * HTTP 请求头名称：RFC 7230 token
     */
    private static final Pattern HTTP_HEADER_NAME_PATTERN = Pattern.compile("^[!#$%&'*+.^_`|~0-9A-Za-z-]+$");
    /**
     * HTTP 请求的地址：协议、主机（含端口）必须是字面值，不能由引用决定；不能带用户信息（user:pass@）
     */
    private static final Pattern HTTP_URL_PREFIX_PATTERN = Pattern.compile("^(?i)https?://[^{}/?#@\\\\\\s]+(?:[/?#]|$)");
    /**
     * JS 代码：输入变量名为 JS 标识符
     */
    private static final Pattern CODE_INPUT_NAME_PATTERN = Pattern.compile("^[A-Za-z_$][A-Za-z0-9_$]{0,63}$");
    /**
     * 循环的输出名、人工确认的字段名：字母、数字、下划线，不能以数字开头，可以作为引用的字段
     */
    private static final Pattern FIELD_NAME_PATTERN = Pattern.compile("^[A-Za-z_][A-Za-z0-9_]{0,63}$");
    /**
     * 开始节点的参数名：与引用表达式的字段（[\w-]+）、前端 WORKFLOW_START_PARAMETER_NAME_PATTERN 一致，字母、数字、下划线、中划线
     */
    private static final Pattern START_PARAMETER_NAME_PATTERN = Pattern.compile("^[A-Za-z0-9_-]+$");
    /**
     * JS 代码：须定义 main 函数
     */
    private static final Pattern CODE_MAIN_PATTERN = Pattern.compile("function\\s+main\\s*\\(");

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
        Map<String, Node> allNodeMap = parsedGraph.getNodeMap();
        List<AiWorkflowGraphError> errors = new ArrayList<>();

        // 2.0 循环容器：体内节点按所在循环分组，连线不能跨容器；主图为循环体外的节点
        Map<String, List<String>> bodyIdsMap = validateLoopContainers(allNodeMap, parsedGraph.getEdgeList(), errors);
        if (!errors.isEmpty()) {
            return new Result(errors, null);
        }
        Map<String, Node> nodeMap = new LinkedHashMap<>();
        for (Node node : allNodeMap.values()) {
            if (node.getParentId() == null) {
                nodeMap.put(node.getId(), node);
            }
        }

        // 2.1 建立出边、入边索引：连线不跨容器，主图节点的出边、入边只连主图节点
        Map<String, List<Edge>> outgoingMap = new LinkedHashMap<>();
        Map<String, List<String>> incomingMap = new HashMap<>();
        allNodeMap.keySet().forEach(id -> {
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
        // 2.5 循环体
        Map<String, AiWorkflowRunGraph.Loop> loopMap = new LinkedHashMap<>();
        for (Map.Entry<String, List<String>> entry : bodyIdsMap.entrySet()) {
            AiWorkflowRunGraph.Loop loop = validateLoopBody(allNodeMap.get(entry.getKey()), entry.getValue(), allNodeMap,
                    outgoingMap, incomingMap, errors);
            if (loop != null) {
                loopMap.put(loop.getLoopNodeId(), loop);
            }
        }
        if (!errors.isEmpty()) {
            return new Result(errors, null);
        }

        // 3.1 配置：按拓扑顺序，引用只能指向必然先执行完的节点
        Map<String, Set<String>> executedBeforeMap = buildExecutedBeforeMap(orderedIds, incomingMap, forkMap, Collections.emptySet());
        for (String id : orderedIds) {
            validateNodeConfig(nodeMap.get(id), outgoingMap.get(id), executedBeforeMap.get(id), allNodeMap, errors);
        }
        // 3.2 循环体内的节点：入口可以引用循环之前的节点与循环本身（item、index），体内按拓扑顺序
        for (AiWorkflowRunGraph.Loop loop : loopMap.values()) {
            Set<String> loopBefore = new LinkedHashSet<>(executedBeforeMap.get(loop.getLoopNodeId()));
            loopBefore.add(loop.getLoopNodeId());
            Map<String, Set<String>> bodyExecutedBeforeMap = buildExecutedBeforeMap(loop.getBodyNodeIds(), incomingMap,
                    Collections.emptyMap(), loopBefore);
            for (String id : loop.getBodyNodeIds()) {
                validateNodeConfig(allNodeMap.get(id), outgoingMap.get(id), bodyExecutedBeforeMap.get(id), allNodeMap, errors);
            }
            // 循环的输出在每轮结束时计算：可以引用循环之前的节点、循环本身与循环体内的节点
            Set<String> outputReferableIds = new LinkedHashSet<>(loopBefore);
            outputReferableIds.addAll(loop.getBodyNodeIds());
            validateLoopOutputs(new ConfigChecker(allNodeMap.get(loop.getLoopNodeId()), outputReferableIds, allNodeMap, errors));
        }
        if (!errors.isEmpty()) {
            return new Result(errors, null);
        }

        // 4. 通过：节点按拓扑顺序排列（循环体内的节点紧跟在循环节点之后），得到运行图
        Map<String, Node> orderedNodeMap = new LinkedHashMap<>();
        for (String id : orderedIds) {
            orderedNodeMap.put(id, nodeMap.get(id));
            AiWorkflowRunGraph.Loop loop = loopMap.get(id);
            if (loop != null) {
                loop.getBodyNodeIds().forEach(bodyId -> orderedNodeMap.put(bodyId, allNodeMap.get(bodyId)));
            }
        }
        return new Result(Collections.emptyList(),
                new AiWorkflowRunGraph(orderedNodeMap, outgoingMap, startId, endId, forkMap, loopMap));
    }

    /**
     * 单节点配置校验，用于单节点试跑：节点自身的配置与完整校验同一口径（必填项、取值范围、结构化输出等）
     *
     * 不要求整图连通、其它节点有效：不校验连线与出口；引用只校验格式，上游输出由试跑时手填。
     * 循环、人工确认依赖运行中的状态，不支持单节点试跑，也不在这里校验
     *
     * @param node 节点，类型已确认有效
     * @return 错误列表，通过时为空
     */
    public static List<AiWorkflowGraphError> validateNodeConfig(Node node) {
        List<AiWorkflowGraphError> errors = new ArrayList<>();
        validateNodeConfig(node, null, null, null, errors);
        return errors;
    }

    // ========== 2.0 循环容器 ==========

    /**
     * 校验循环容器：体内节点所在的循环存在、是循环节点；循环不能嵌套，开始、结束节点不能放进循环；连线不能跨容器
     *
     * @param nodeMap  全部节点
     * @param edgeList 全部边
     * @param errors   错误，校验中追加
     * @return 循环节点编号 → 体内节点编号（按画布顺序）；每个循环节点都有，体内没有节点时为空列表
     */
    private static Map<String, List<String>> validateLoopContainers(Map<String, Node> nodeMap, List<Edge> edgeList,
                                                                    List<AiWorkflowGraphError> errors) {
        // 1. 每个循环节点一组
        Map<String, List<String>> bodyIdsMap = new LinkedHashMap<>();
        for (Node node : nodeMap.values()) {
            if (AiWorkflowNodeTypeEnum.LOOP.getType().equals(node.getType())) {
                bodyIdsMap.put(node.getId(), new ArrayList<String>());
            }
        }
        // 2. 体内节点：所在的循环存在且是循环节点；类型可以放进循环
        for (Node node : nodeMap.values()) {
            String parentId = node.getParentId();
            if (parentId == null) {
                continue;
            }
            if (!bodyIdsMap.containsKey(parentId)) {
                errors.add(AiWorkflowGraphError.ofNode(node.getId(), "parentNode", "节点(" + node.getId() + ")所在的容器("
                        + parentId + ")不存在或不是循环节点"));
            } else if (LOOP_FORBIDDEN_NODE_TYPES.contains(node.getType())) {
                errors.add(AiWorkflowGraphError.ofNode(node.getId(), "parentNode", "节点(" + node.getId()
                        + ")不能放进循环：循环不能嵌套，开始、结束节点不能放进循环"));
            } else {
                bodyIdsMap.get(parentId).add(node.getId());
            }
        }
        // 3. 连线不能跨容器：两端在同一个循环体内，或都在循环体外
        for (Edge edge : edgeList) {
            String sourceParentId = nodeMap.get(edge.getSource()).getParentId();
            String targetParentId = nodeMap.get(edge.getTarget()).getParentId();
            if (ObjUtil.notEqual(sourceParentId, targetParentId)) {
                errors.add(AiWorkflowGraphError.ofEdge(edge.getId(), "target", "连线(" + edge.getSource() + " -> " + edge.getTarget()
                        + ")不能跨越循环容器：循环体内的节点只能与同一循环体内的节点连线，循环通过自身连接前后节点"));
            }
        }
        return bodyIdsMap;
    }

    /**
     * 校验循环体：至少 1 个节点、不超过 {@link #LOOP_MAX_BODY_NODES} 个；有且只有 1 个入口（没有入边的节点）；无环；
     * 不能并行分叉（条件分支除外）；没有出边的节点为出口，执行完回到循环节点。循环节点在主图中只能连接一个下一个节点
     *
     * @param loopNode    循环节点
     * @param bodyIds     体内节点编号
     * @param nodeMap     全部节点
     * @param outgoingMap 出边
     * @param incomingMap 入边的起点
     * @param errors      错误，校验中追加
     * @return 循环；不通过时为 null
     */
    private static AiWorkflowRunGraph.Loop validateLoopBody(Node loopNode, List<String> bodyIds, Map<String, Node> nodeMap,
                                                            Map<String, List<Edge>> outgoingMap,
                                                            Map<String, List<String>> incomingMap,
                                                            List<AiWorkflowGraphError> errors) {
        String loopId = loopNode.getId();
        int errorCount = errors.size();
        // 1. 节点数
        if (bodyIds.isEmpty()) {
            errors.add(AiWorkflowGraphError.ofNode(loopId, null, "循环(" + loopId + ")内至少需要一个节点"));
            return null;
        }
        if (bodyIds.size() > LOOP_MAX_BODY_NODES) {
            errors.add(AiWorkflowGraphError.ofNode(loopId, null, "循环(" + loopId + ")内最多 " + LOOP_MAX_BODY_NODES + " 个节点"));
        }
        // 2. 入口：有且只有一个没有入边的节点
        List<String> entryIds = new ArrayList<>();
        for (String id : bodyIds) {
            if (incomingMap.get(id).isEmpty()) {
                entryIds.add(id);
            }
        }
        if (entryIds.size() != 1) {
            errors.add(AiWorkflowGraphError.ofNode(loopId, null, "循环(" + loopId + ")内必须有且只有一个入口节点（没有入边的节点），当前："
                    + entryIds));
        }
        // 3. 不能并行分叉：条件分支、意图识别按出口路由，不是分叉
        for (String id : bodyIds) {
            if (outgoingMap.get(id).size() > 1 && !AiWorkflowRunGraph.isRouteNode(nodeMap.get(id).getType())) {
                errors.add(AiWorkflowGraphError.ofNode(id, null, "循环体内的节点(" + id + ")不能并行分叉"));
            }
        }
        // 4. 无环：只有一个入口且无环时，体内节点都从入口可达
        List<String> orderedIds = topologicalSort(new LinkedHashSet<>(bodyIds), outgoingMap, incomingMap);
        if (orderedIds.size() != bodyIds.size()) {
            errors.add(AiWorkflowGraphError.ofNode(loopId, null, "循环(" + loopId + ")内的节点之间存在环"));
        }
        // 5. 循环节点只能连接一个下一个节点（多条出边会被当作并行分叉）
        List<Edge> loopOutgoing = outgoingMap.get(loopId);
        if (loopOutgoing.size() != 1) {
            errors.add(AiWorkflowGraphError.ofNode(loopId, null, "循环(" + loopId + ")只能连接一个下一个节点"));
        }
        if (errors.size() > errorCount) {
            return null;
        }
        // 6. 通过：出口为体内没有出边的节点
        List<String> exitIds = new ArrayList<>();
        for (String id : orderedIds) {
            if (outgoingMap.get(id).isEmpty()) {
                exitIds.add(id);
            }
        }
        int maxIterations = getLoopMaxIterations(loopNode.getConfig());
        return new AiWorkflowRunGraph.Loop(loopId, orderedIds, entryIds.get(0), exitIds,
                loopOutgoing.get(0).getTarget(), maxIterations);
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
                .map(Node::getId).collect(Collectors.toList());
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
        Set<String> reachableIds = traverse(startId, id -> outgoingMap.get(id).stream().map(Edge::getTarget).collect(Collectors.toList()));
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
        Deque<String> queue = new ArrayDeque<>(ImmutableList.of(fromId));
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
     * 2. 分支内只能是内容模板、大模型、知识检索、HTTP 请求、JS 代码、Agent、联网搜索、生图；不能再分叉，也不能与其它节点交叉连线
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
            // 只有一条出边、条件分支与意图识别（出边按出口路由）不是分叉
            List<Edge> outgoing = outgoingMap.get(node.getId());
            if (outgoing.size() <= 1 || AiWorkflowRunGraph.isRouteNode(node.getType())
                    || AiWorkflowNodeTypeEnum.LOOP.getType().equals(node.getType())) {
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
                        errors.add(AiWorkflowGraphError.ofNode(id, null, "节点(" + id + ")不能放进并行分支：分支内只能是内容模板、大模型、知识检索、HTTP 请求、JS 代码、Agent、联网搜索、生图，"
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
     * @param orderedIds   拓扑顺序
     * @param incomingMap  入边的起点
     * @param forkMap      并行分叉
     * @param sourceBefore 没有前驱的节点（开始节点、循环体的入口）开始前已执行完的节点
     * @return 节点编号 → 必然已执行完的节点编号
     */
    private static Map<String, Set<String>> buildExecutedBeforeMap(List<String> orderedIds,
                                                                   Map<String, List<String>> incomingMap,
                                                                   Map<String, AiWorkflowRunGraph.Fork> forkMap,
                                                                   Set<String> sourceBefore) {
        // 1. 并行汇合节点
        Set<String> joinIds = new HashSet<>();
        forkMap.values().forEach(fork -> joinIds.add(fork.getJoinNodeId()));
        // 2. 按拓扑顺序，由前驱的结果合并：汇合节点取并集，其它取交集；没有前驱的节点为 sourceBefore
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
            executedBeforeMap.put(id, executedBefore != null ? executedBefore : new LinkedHashSet<>(sourceBefore));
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
     * @param outgoing     节点的出边，条件分支按出口校验；为 null 时不校验出口（单节点校验）
     * @param referableIds 可以引用的节点编号；为 null 时引用只校验格式（单节点校验）
     * @param nodeMap      全部节点，用于校验引用的字段；为 null 时引用只校验格式（单节点校验）
     * @param errors       错误，校验中追加
     */
    private static void validateNodeConfig(Node node, List<Edge> outgoing, Set<String> referableIds,
                                           Map<String, Node> nodeMap, List<AiWorkflowGraphError> errors) {
        ConfigChecker checker = new ConfigChecker(node, referableIds, nodeMap, errors);
        switch (AiWorkflowNodeTypeEnum.valueOfType(node.getType())) {
            case START:
                validateStartConfig(checker);
                break;
            case END:
                validateEndConfig(checker);
                break;
            case TEMPLATE:
                checker.requireReferences(CONFIG_TEMPLATE, "模板内容", true);
                break;
            case LLM:
                checker.requirePositiveLong(CONFIG_MODEL_ID, "模型")
                        .optionalReferences(CONFIG_SYSTEM_PROMPT, "系统提示词")
                        .requireReferences(CONFIG_USER_PROMPT, "用户提示词", false)
                        .optionalNumber(CONFIG_TEMPERATURE, "温度", BigDecimal.ZERO, BigDecimal.valueOf(2), false)
                        .optionalNumber(CONFIG_MAX_TOKENS, "最大 Token 数", BigDecimal.ONE, BigDecimal.valueOf(Integer.MAX_VALUE), true)
                        .optionalNumber(CONFIG_TIMEOUT_SECONDS, "超时秒数", BigDecimal.ONE, BigDecimal.valueOf(LLM_MAX_TIMEOUT_SECONDS), true)
                        .optionalNumber(CONFIG_MAX_RETRIES, "重试次数", BigDecimal.ZERO, BigDecimal.valueOf(MAX_RETRIES), true);
                validateStructuredOutputConfig(checker);
                break;
            case KNOWLEDGE: {
                checker.requirePositiveLong(CONFIG_KNOWLEDGE_ID, "知识库")
                        .requireReferences(CONFIG_QUERY, "检索内容", false)
                        .optionalNumber(CONFIG_TOP_K, "Top K", BigDecimal.ONE, BigDecimal.valueOf(20), true)
                        .optionalNumber(CONFIG_SIMILARITY_THRESHOLD, "相似度阈值", BigDecimal.ZERO, BigDecimal.ONE, false);
                String retrievalMode = checker.optionalString(CONFIG_RETRIEVAL_MODE, "检索模式");
                if (StrUtil.isNotEmpty(retrievalMode) && AiKnowledgeRetrievalModeEnum.ofValue(retrievalMode) == null) {
                    checker.error(CONFIG_RETRIEVAL_MODE, "检索模式只能是 " + Arrays.toString(AiKnowledgeRetrievalModeEnum.ARRAYS));
                }
                checker.optionalNumber(CONFIG_TIMEOUT_SECONDS, "超时秒数", BigDecimal.ONE, BigDecimal.valueOf(KNOWLEDGE_MAX_TIMEOUT_SECONDS), true)
                        .optionalNumber(CONFIG_MAX_RETRIES, "重试次数", BigDecimal.ZERO, BigDecimal.valueOf(MAX_RETRIES), true);
                break;
            }
            case CONDITION:
                validateConditionConfig(checker, outgoing);
                break;
            case INTENT:
                validateIntentConfig(checker, outgoing);
                break;
        }
        // HTTP 请求、JS 代码、Agent、联网搜索、循环、人工确认、生图，创作类节点，以及 MCP 工具、工具、消息推送
        validateExtNodeConfig(checker);
    }

    /**
     * 校验 HTTP 请求、JS 代码、Agent、联网搜索、循环、人工确认、生图，以及文字识别、语音识别、语音合成、生成视频、生成音乐、思维导图的配置；其它类型不处理
     *
     * 使用 if 判断而不是上面的 switch 分支：新增代码保持 JDK8 可编译的写法
     *
     * @param checker 节点配置的校验辅助
     */
    private static void validateExtNodeConfig(ConfigChecker checker) {
        AiWorkflowNodeTypeEnum type = AiWorkflowNodeTypeEnum.valueOfType(checker.getNode().getType());
        if (type == AiWorkflowNodeTypeEnum.HTTP) {
            validateHttpConfig(checker);
        } else if (type == AiWorkflowNodeTypeEnum.CODE) {
            String code = checker.requireString(CONFIG_CODE, "代码", false);
            if (code != null && !CODE_MAIN_PATTERN.matcher(code).find()) {
                checker.error(CONFIG_CODE, "代码必须定义 function main(input)");
            }
            validateNameValueList(checker, CONFIG_INPUTS, "输入变量", name -> CODE_INPUT_NAME_PATTERN.matcher(name).matches()
                    ? null : "只能包含字母、数字、下划线、$，不能以数字开头，最长 64 个字符");
            checker.optionalNumber(CONFIG_TIMEOUT_SECONDS, "超时秒数", BigDecimal.ONE, BigDecimal.valueOf(CODE_MAX_TIMEOUT_SECONDS), true);
        } else if (type == AiWorkflowNodeTypeEnum.AGENT) {
            checker.requirePositiveLong(CONFIG_AGENT_ID, "Agent")
                    .requireReferences(CONFIG_PROMPT, "输入提示", false)
                    .optionalNumber(CONFIG_TIMEOUT_SECONDS, "超时秒数", BigDecimal.ONE, BigDecimal.valueOf(AGENT_MAX_TIMEOUT_SECONDS), true);
            validateStructuredOutputConfig(checker);
        } else if (type == AiWorkflowNodeTypeEnum.SEARCH) {
            checker.requireReferences(CONFIG_QUERY, "搜索内容", false)
                    .optionalNumber(CONFIG_COUNT, "结果条数", BigDecimal.ONE, BigDecimal.valueOf(SEARCH_MAX_COUNT), true)
                    .optionalBoolean(CONFIG_SUMMARY, "是否返回摘要")
                    .optionalNumber(CONFIG_TIMEOUT_SECONDS, "超时秒数", BigDecimal.ONE, BigDecimal.valueOf(SEARCH_MAX_TIMEOUT_SECONDS), true)
                    .optionalNumber(CONFIG_MAX_RETRIES, "重试次数", BigDecimal.ZERO, BigDecimal.valueOf(MAX_RETRIES), true);
        } else if (type == AiWorkflowNodeTypeEnum.LOOP) {
            validateLoopConfig(checker);
        } else if (type == AiWorkflowNodeTypeEnum.CONFIRM) {
            validateConfirmConfig(checker);
        } else if (type == AiWorkflowNodeTypeEnum.IMAGE) {
            validateImageConfig(checker);
        } else if (type == AiWorkflowNodeTypeEnum.OCR || type == AiWorkflowNodeTypeEnum.ASR) {
            checker.requirePositiveLong(CONFIG_MODEL_ID, "模型")
                    .requireReferences(CONFIG_FILE_URL, "文件地址", false)
                    .optionalNumber(CONFIG_TIMEOUT_SECONDS, "超时秒数", BigDecimal.ONE, BigDecimal.valueOf(RECOGNIZE_MAX_TIMEOUT_SECONDS), true);
        } else if (type == AiWorkflowNodeTypeEnum.SPEECH) {
            checker.requirePositiveLong(CONFIG_MODEL_ID, "模型")
                    .requireReferences(CONFIG_INPUT_TEXT, "朗读文本", false);
            checker.requireString(CONFIG_VOICE, "音色", false);
            checker.requireString(CONFIG_FORMAT, "音频格式", false);
            checker.optionalNumber(CONFIG_SPEED, "语速", BigDecimal.ZERO, BigDecimal.TEN, false)
                    .optionalNumber(CONFIG_TIMEOUT_SECONDS, "超时秒数", BigDecimal.ONE, BigDecimal.valueOf(SPEECH_MAX_TIMEOUT_SECONDS), true);
        } else if (type == AiWorkflowNodeTypeEnum.VIDEO) {
            validateVideoConfig(checker);
        } else if (type == AiWorkflowNodeTypeEnum.MUSIC) {
            validateMusicConfig(checker);
        } else if (type == AiWorkflowNodeTypeEnum.MIND_MAP) {
            checker.requirePositiveLong(CONFIG_MODEL_ID, "模型")
                    .requireReferences(CONFIG_PROMPT, "生成需求", false)
                    .optionalNumber(CONFIG_TIMEOUT_SECONDS, "超时秒数", BigDecimal.ONE, BigDecimal.valueOf(MIND_MAP_MAX_TIMEOUT_SECONDS), true);
        } else if (type == AiWorkflowNodeTypeEnum.MCP) {
            checker.requirePositiveLong(CONFIG_MCP_ID, "MCP 服务");
            checker.requireString(CONFIG_TOOL_NAME, "工具名称", false);
            validateNameValueList(checker, CONFIG_ARGUMENTS, "入参", AiWorkflowRunGraphValidator::validateArgumentName);
            checker.optionalNumber(CONFIG_TIMEOUT_SECONDS, "超时秒数", BigDecimal.ONE, BigDecimal.valueOf(MCP_MAX_TIMEOUT_SECONDS), true);
        } else if (type == AiWorkflowNodeTypeEnum.TOOL) {
            checker.requirePositiveLong(CONFIG_TOOL_ID, "工具");
            validateNameValueList(checker, CONFIG_ARGUMENTS, "入参", AiWorkflowRunGraphValidator::validateArgumentName);
            checker.optionalNumber(CONFIG_TIMEOUT_SECONDS, "超时秒数", BigDecimal.ONE, BigDecimal.valueOf(TOOL_MAX_TIMEOUT_SECONDS), true);
        } else if (type == AiWorkflowNodeTypeEnum.CHANNEL) {
            checker.requirePositiveLong(CONFIG_CHANNEL_ID, "消息渠道")
                    .optionalReferences(CONFIG_TITLE, "标题")
                    .requireReferences(CONFIG_CONTENT, "消息内容", false)
                    .optionalNumber(CONFIG_TIMEOUT_SECONDS, "超时秒数", BigDecimal.ONE, BigDecimal.valueOf(CHANNEL_MAX_TIMEOUT_SECONDS), true);
        }
    }

    /**
     * 校验 MCP 工具、工具的入参名
     *
     * @param name 入参名
     * @return 错误信息；通过时为 null
     */
    private static String validateArgumentName(String name) {
        return name.length() > ARGUMENT_NAME_MAX_LENGTH ? "最长 " + ARGUMENT_NAME_MAX_LENGTH + " 个字符" : null;
    }

    /**
     * 校验大模型、Agent 的结构化输出：可以缺省；开启时 JSON Schema 必须合法
     *
     * @param checker 节点配置的校验辅助
     */
    private static void validateStructuredOutputConfig(ConfigChecker checker) {
        Object value = checker.getConfig().get(CONFIG_STRUCTURED_OUTPUT);
        if (value == null) {
            return;
        }
        if (!(value instanceof JSONObject)) {
            checker.error(CONFIG_STRUCTURED_OUTPUT, "结构化输出格式不正确");
            return;
        }
        JSONObject structuredOutput = (JSONObject) value;
        Object enabled = structuredOutput.get(CONFIG_ENABLED);
        if (enabled != null && !(enabled instanceof Boolean)) {
            checker.error(CONFIG_STRUCTURED_OUTPUT + "." + CONFIG_ENABLED, "结构化输出的开关必须是布尔值");
            return;
        }
        if (!Boolean.TRUE.equals(enabled)) {
            return;
        }
        String error = AiWorkflowStructuredOutputParser.validateSchema(structuredOutput.get(CONFIG_SCHEMA));
        if (error != null) {
            checker.error(CONFIG_STRUCTURED_OUTPUT + "." + CONFIG_SCHEMA, "结构化输出的 JSON Schema " + error);
        }
    }

    /**
     * 校验意图识别：模型、识别内容、补充说明、超时与重试；意图的编号、名称、说明；每个意图与默认出口恰好连一条线
     *
     * @param checker  节点配置的校验辅助
     * @param outgoing 节点的出边
     */
    private static void validateIntentConfig(ConfigChecker checker, List<Edge> outgoing) {
        // 1. 模型、识别内容等
        checker.requirePositiveLong(CONFIG_MODEL_ID, "模型")
                .requireReferences(CONFIG_QUERY, "识别内容", false)
                .optionalReferences(CONFIG_INSTRUCTION, "补充说明")
                .optionalNumber(CONFIG_TIMEOUT_SECONDS, "超时秒数", BigDecimal.ONE, BigDecimal.valueOf(INTENT_MAX_TIMEOUT_SECONDS), true)
                .optionalNumber(CONFIG_MAX_RETRIES, "重试次数", BigDecimal.ZERO, BigDecimal.valueOf(MAX_RETRIES), true);
        // 2.1 至少一个意图
        if (!(checker.getConfig().get(CONFIG_INTENTS) instanceof JSONArray) || ((JSONArray) checker.getConfig().get(CONFIG_INTENTS)).isEmpty()) {
            checker.error(CONFIG_INTENTS, "至少需要一个意图");
            return;
        }
        JSONArray intents = (JSONArray) checker.getConfig().get(CONFIG_INTENTS);
        if (intents.size() > INTENT_MAX_COUNT) {
            checker.error(CONFIG_INTENTS, "意图最多 " + INTENT_MAX_COUNT + " 个");
            return;
        }
        Set<String> handles = new LinkedHashSet<>();
        Set<String> names = new HashSet<>();
        for (int i = 0; i < intents.size(); i++) {
            String intentPath = CONFIG_INTENTS + "[" + i + "]";
            if (!(intents.get(i) instanceof JSONObject)) {
                checker.error(intentPath, "意图格式不正确");
                continue;
            }
            JSONObject intent = (JSONObject) intents.get(i);
            // 2.2 意图编号：格式合法、不是 default、不重复；每个意图对应一个出口 case:意图编号
            String intentId = intent.get(CONFIG_CASE_ID) instanceof String ? ((String) intent.get(CONFIG_CASE_ID)) : null;
            if (StrUtil.isBlank(intentId) || !ID_PATTERN.matcher(intentId).matches()
                    || AiWorkflowRunGraph.CONDITION_HANDLE_DEFAULT.equals(intentId)) {
                checker.error(intentPath + "." + CONFIG_CASE_ID, "意图编号只能包含字母、数字、下划线、中划线，且不能是 default");
            } else if (!handles.add(AiWorkflowRunGraph.CONDITION_HANDLE_CASE_PREFIX + intentId)) {
                checker.error(intentPath + "." + CONFIG_CASE_ID, "意图编号(" + intentId + ")重复");
            }
            // 2.3 意图名称：非空、不超长、不重复
            String name = intent.get(CONFIG_NAME) instanceof String ? ((String) intent.get(CONFIG_NAME)).trim() : null;
            if (StrUtil.isEmpty(name)) {
                checker.error(intentPath + "." + CONFIG_NAME, "意图名称不能为空");
            } else if (name.length() > INTENT_NAME_MAX_LENGTH) {
                checker.error(intentPath + "." + CONFIG_NAME, "意图名称最长 " + INTENT_NAME_MAX_LENGTH + " 个字符");
            } else if (!names.add(name)) {
                checker.error(intentPath + "." + CONFIG_NAME, "意图名称(" + name + ")重复");
            }
            // 2.4 意图说明：可以缺省，不超长
            Object description = intent.get(CONFIG_DESCRIPTION);
            if (description != null && !(description instanceof String)) {
                checker.error(intentPath + "." + CONFIG_DESCRIPTION, "意图说明必须是文本");
            } else if (StrUtil.length((String) description) > INTENT_DESCRIPTION_MAX_LENGTH) {
                checker.error(intentPath + "." + CONFIG_DESCRIPTION, "意图说明最长 " + INTENT_DESCRIPTION_MAX_LENGTH + " 个字符");
            }
        }
        handles.add(AiWorkflowRunGraph.CONDITION_HANDLE_DEFAULT);

        // 3. 出边：每个意图、默认出口恰好一条，不能有其它出口
        validateRouteEdges(checker, outgoing, handles, "意图识别", "意图", "其它意图");
    }

    /**
     * 校验生成视频：模型、创作类型、生成方式、提示词、输入文件、超时；分辨率、时长等其它参数在运行时按视频页的请求与模型校验
     *
     * @param checker 节点配置的校验辅助
     */
    private static void validateVideoConfig(ConfigChecker checker) {
        // 1. 模型、创作类型、生成方式、提示词
        checker.requirePositiveLong(CONFIG_MODEL_ID, "模型");
        Object videoType = checker.getConfig().get(CONFIG_TYPE);
        if (videoType != null && (!(videoType instanceof Number) || !VIDEO_TYPES.contains(((Number) videoType).intValue()))) {
            checker.error(CONFIG_TYPE, "创作类型只能是视频生成(1)、数字人口播(2)、动作模仿(3)");
        }
        String mode = checker.optionalString(CONFIG_MODE, "生成方式");
        if (StrUtil.isNotEmpty(mode) && AiVideoModeEnum.of(mode) == null) {
            checker.error(CONFIG_MODE, "生成方式只能是 " + Arrays.toString(AiVideoModeEnum.ARRAYS));
        }
        checker.optionalReferences(CONFIG_PROMPT, "提示词");
        // 2. 输入文件：可以缺省，存在时为「角色 → 文本数组」
        Object inputUrls = checker.getConfig().get(CONFIG_INPUT_URLS);
        if (inputUrls != null && !(inputUrls instanceof JSONObject)) {
            checker.error(CONFIG_INPUT_URLS, "输入文件必须是对象");
        } else if (inputUrls != null) {
            for (Map.Entry<String, Object> entry : ((JSONObject) inputUrls).entrySet()) {
                String path = CONFIG_INPUT_URLS + "." + entry.getKey();
                if (!Arrays.asList(AiVideoInputRoleEnum.ARRAYS).contains(entry.getKey())) {
                    checker.error(path, "输入文件的角色(" + entry.getKey() + ")不支持");
                    continue;
                }
                validateUrlArray(checker, path, entry.getValue(), "输入文件");
            }
        }
        checker.optionalNumber(CONFIG_TIMEOUT_SECONDS, "超时秒数", BigDecimal.ONE, BigDecimal.valueOf(VIDEO_MAX_TIMEOUT_SECONDS), true);
    }

    /**
     * 校验生成音乐：模型、生成模式、描述、歌词、风格、名称、是否纯音乐、超时；各模式的必填项在运行时按音乐页的请求校验
     *
     * @param checker 节点配置的校验辅助
     */
    private static void validateMusicConfig(ConfigChecker checker) {
        checker.requirePositiveLong(CONFIG_MODEL_ID, "模型");
        Object generateMode = checker.getConfig().get(CONFIG_GENERATE_MODE);
        if (!(generateMode instanceof Number) || !MUSIC_GENERATE_MODES.contains(((Number) generateMode).intValue())) {
            checker.error(CONFIG_GENERATE_MODE, "生成模式只能是灵感模式(1)、自定义模式(2)");
        }
        checker.optionalReferences(CONFIG_PROMPT, "歌曲描述")
                .optionalReferences(CONFIG_LYRIC, "歌词")
                .optionalReferences(CONFIG_TAGS, "音乐风格")
                .optionalReferences(CONFIG_TITLE, "歌曲名称")
                .optionalBoolean(CONFIG_MAKE_INSTRUMENTAL, "是否纯音乐")
                .optionalNumber(CONFIG_TIMEOUT_SECONDS, "超时秒数", BigDecimal.ONE, BigDecimal.valueOf(MUSIC_MAX_TIMEOUT_SECONDS), true);
    }

    /**
     * 校验地址数组：必须是数组，元素为文本，可以包含引用
     *
     * @param checker   节点配置的校验辅助
     * @param path      字段路径
     * @param value     值
     * @param fieldName 字段名称，用于错误信息
     */
    private static void validateUrlArray(ConfigChecker checker, String path, Object value, String fieldName) {
        if (!(value instanceof JSONArray)) {
            checker.error(path, fieldName + "必须是数组");
            return;
        }
        JSONArray urls = (JSONArray) value;
        for (int i = 0; i < urls.size(); i++) {
            if (!(urls.get(i) instanceof String)) {
                checker.error(path + "[" + i + "]", fieldName + "必须是文本");
            } else {
                checker.references(path + "[" + i + "]", (String) urls.get(i));
            }
        }
    }

    /**
     * 校验循环：模式（ARRAY 遍历数组、COUNT 固定次数）、最大轮数，以及体内节点数 × 最大轮数的上限；
     * 输出在 {@link #validateLoopOutputs} 中按循环体校验
     *
     * @param checker 节点配置的校验辅助，可引用循环之前的节点
     */
    private static void validateLoopConfig(ConfigChecker checker) {
        // 1. 最大轮数；体内节点数 × 最大轮数不超过上限
        checker.optionalNumber(CONFIG_MAX_ITERATIONS, "最大轮数", BigDecimal.ONE, BigDecimal.valueOf(LOOP_MAX_ITERATIONS), true);
        int maxIterations = getLoopMaxIterations(checker.getConfig());
        long bodySize = 0;
        // 单节点校验没有全部节点：不统计循环体
        Collection<Node> nodes = checker.getNodeMap() != null ? checker.getNodeMap().values() : Collections.emptyList();
        for (Node node : nodes) {
            if (checker.getNode().getId().equals(node.getParentId())) {
                bodySize++;
            }
        }
        if (bodySize * maxIterations > LOOP_MAX_NODE_EXECUTIONS) {
            checker.error(CONFIG_MAX_ITERATIONS, "循环体内节点数(" + bodySize + ") × 最大轮数(" + maxIterations + ")不能超过 "
                    + LOOP_MAX_NODE_EXECUTIONS);
        }
        // 2. 模式：ARRAY 遍历的数组可以引用；COUNT 为固定次数，不超过最大轮数
        String mode = checker.requireString(CONFIG_MODE, "循环模式", false);
        if (LOOP_MODE_ARRAY.equals(mode)) {
            checker.requireReferences(CONFIG_ITEMS, "循环数组", false);
        } else if (LOOP_MODE_COUNT.equals(mode)) {
            Object count = checker.getConfig().get(CONFIG_COUNT);
            if (count == null) {
                checker.error(CONFIG_COUNT, "循环次数不能为空");
            } else {
                checker.optionalNumber(CONFIG_COUNT, "循环次数", BigDecimal.ONE, BigDecimal.valueOf(maxIterations), true);
            }
        } else if (mode != null) {
            checker.error(CONFIG_MODE, "循环模式只能是 " + LOOP_MODE_ARRAY + " 或 " + LOOP_MODE_COUNT);
        }
    }

    /**
     * 校验循环的输出：每轮结束时计算，逐轮收集为数组；名称合法、不重复、不能与 item、index、count 同名，值必填且其中的引用合法
     *
     * @param checker 节点配置的校验辅助，可引用循环之前的节点、循环本身与循环体内的节点
     */
    private static void validateLoopOutputs(ConfigChecker checker) {
        validateNameValueList(checker, CONFIG_OUTPUTS, "输出", AiWorkflowRunGraphValidator::validateLoopOutputName);
        // 值必填：值为空时每轮只会收集到 null，下游拿到全是 null 的数组；名称为空、值不是文本的已在上面报错
        if (!(checker.getConfig().get(CONFIG_OUTPUTS) instanceof JSONArray)) {
            return;
        }
        JSONArray outputs = (JSONArray) checker.getConfig().get(CONFIG_OUTPUTS);
        for (int i = 0; i < outputs.size(); i++) {
            if (!(outputs.get(i) instanceof JSONObject) || StrUtil.isBlank(((JSONObject) outputs.get(i)).getString(CONFIG_NAME))) {
                continue;
            }
            JSONObject output = (JSONObject) outputs.get(i);
            Object value = output.get(CONFIG_VALUE);
            if (value == null || (value instanceof String && StrUtil.isBlank(((String) value)))) {
                checker.error(CONFIG_OUTPUTS + "[" + i + "]." + CONFIG_VALUE, "输出(" + output.getString(CONFIG_NAME) + ")的值不能为空");
            }
        }
    }

    /**
     * 校验循环的输出名
     *
     * @param name 输出名
     * @return 错误信息；通过时为 null
     */
    private static String validateLoopOutputName(String name) {
        if (!FIELD_NAME_PATTERN.matcher(name).matches()) {
            return "只能包含字母、数字、下划线，不能以数字开头，最长 64 个字符";
        }
        return OUTPUT_ITEM.equals(name) || OUTPUT_INDEX.equals(name) || OUTPUT_COUNT.equals(name)
                ? "不能是 item、index、count" : null;
    }

    /**
     * @param config 循环节点的配置
     * @return 最大轮数；未配置时为默认值
     */
    private static int getLoopMaxIterations(JSONObject config) {
        Object maxIterations = config.get(CONFIG_MAX_ITERATIONS);
        return maxIterations instanceof Number ? ((Number) maxIterations).intValue() : LOOP_DEFAULT_MAX_ITERATIONS;
    }

    /**
     * 校验人工确认：提示内容、表单字段（名称、类型、单选的选项）、超时小时数
     *
     * @param checker 节点配置的校验辅助
     */
    private static void validateConfirmConfig(ConfigChecker checker) {
        // 1. 提示内容、超时
        checker.requireReferences(CONFIG_MESSAGE, "确认提示", false)
                .optionalNumber(CONFIG_TIMEOUT_HOURS, "超时小时数", BigDecimal.ONE, BigDecimal.valueOf(CONFIRM_MAX_TIMEOUT_HOURS), true);
        // 2. 表单字段：可以缺省，存在时必须是数组，不超过上限
        Object value = checker.getConfig().get(CONFIG_FIELDS);
        if (value == null) {
            return;
        }
        if (!(value instanceof JSONArray)) {
            checker.error(CONFIG_FIELDS, "表单字段必须是数组");
            return;
        }
        JSONArray fields = (JSONArray) value;
        if (fields.size() > CONFIRM_MAX_FIELDS) {
            checker.error(CONFIG_FIELDS, "表单字段最多 " + CONFIRM_MAX_FIELDS + " 个");
        }
        // 3. 逐个字段：名称合法、不重复、不与确认人、确认时间同名；类型受支持；单选至少一个选项
        Set<String> names = new HashSet<>();
        for (int i = 0; i < fields.size(); i++) {
            String fieldPath = CONFIG_FIELDS + "[" + i + "]";
            JSONObject field = fields.get(i) instanceof JSONObject ? (JSONObject) fields.get(i) : null;
            if (field == null || StrUtil.isBlank(field.getString(CONFIG_NAME))) {
                checker.error(fieldPath + "." + CONFIG_NAME, "表单字段的名称不能为空");
                continue;
            }
            String name = field.getString(CONFIG_NAME);
            if (!FIELD_NAME_PATTERN.matcher(name).matches()) {
                checker.error(fieldPath + "." + CONFIG_NAME, "表单字段(" + name + ")的名称只能包含字母、数字、下划线，不能以数字开头");
            } else if (OUTPUT_CONFIRM_USER_ID.equals(name) || OUTPUT_CONFIRM_TIME.equals(name)) {
                checker.error(fieldPath + "." + CONFIG_NAME, "表单字段(" + name + ")不能与确认人、确认时间同名");
            } else if (!names.add(name)) {
                checker.error(fieldPath + "." + CONFIG_NAME, "表单字段(" + name + ")重复");
            }
            String type = field.getString(CONFIG_TYPE);
            if (!CONFIRM_FIELD_TYPES.contains(type)) {
                checker.error(fieldPath + "." + CONFIG_TYPE, "表单字段(" + name + ")的类型只能是 " + CONFIRM_FIELD_TYPES);
            } else if (CONFIRM_FIELD_TYPE_SELECT.equals(type) && !isValidOptions(field.get(CONFIG_OPTIONS))) {
                checker.error(fieldPath + "." + CONFIG_OPTIONS, "表单字段(" + name + ")是单选，至少需要一个选项，选项不能为空");
            }
        }
    }

    /**
     * @param options 单选字段的选项
     * @return 是否为非空数组，并且每个选项都是非空文本
     */
    private static boolean isValidOptions(Object options) {
        if (!(options instanceof JSONArray) || ((JSONArray) options).isEmpty()) {
            return false;
        }
        for (Object option : (JSONArray) options) {
            if (!(option instanceof String) || StrUtil.isBlank((String) option)) {
                return false;
            }
        }
        return true;
    }

    /**
     * 校验生图：模型、提示词、参考图、超时；其它参数（尺寸、MJ 版本等）在运行时按画图页的请求校验，与绘画同一份规则
     *
     * @param checker 节点配置的校验辅助
     */
    private static void validateImageConfig(ConfigChecker checker) {
        // 1. 模型、提示词
        checker.requirePositiveLong(CONFIG_MODEL_ID, "模型")
                .requireReferences(CONFIG_PROMPT, "提示词", false)
                .optionalReferences(CONFIG_NEGATIVE_PROMPT, "不希望出现的内容");
        // 2. 参考图：可以缺省，存在时必须是文本数组
        Object urls = checker.getConfig().get(CONFIG_REFERENCE_IMAGE_URLS);
        if (urls != null) {
            if (!(urls instanceof JSONArray)) {
                checker.error(CONFIG_REFERENCE_IMAGE_URLS, "参考图必须是数组");
            } else {
                JSONArray urlArray = (JSONArray) urls;
                for (int i = 0; i < urlArray.size(); i++) {
                    if (!(urlArray.get(i) instanceof String)) {
                        checker.error(CONFIG_REFERENCE_IMAGE_URLS + "[" + i + "]", "参考图必须是文本");
                    } else {
                        checker.references(CONFIG_REFERENCE_IMAGE_URLS + "[" + i + "]", (String) urlArray.get(i));
                    }
                }
            }
        }
        checker.optionalReferences(CONFIG_CREF_URL, "角色参考图")
                .optionalReferences(CONFIG_SREF_URL, "风格参考图");
        // 3. MJ 生成方式、超时
        Object mode = checker.getConfig().get(CONFIG_MODE);
        if (mode != null && (!(mode instanceof Number) || !IMAGE_MIDJOURNEY_MODES.contains(((Number) mode).intValue()))) {
            checker.error(CONFIG_MODE, "MJ 生成方式只能是文生图(20)、图生图(21)、一致性(24)");
        }
        checker.optionalNumber(CONFIG_TIMEOUT_SECONDS, "超时秒数", BigDecimal.ONE, BigDecimal.valueOf(IMAGE_MAX_TIMEOUT_SECONDS), true);
    }

    /**
     * 校验 HTTP 请求：方法、地址、查询参数、请求头（不允许连接控制类）、请求体、超时与重试（只有 GET 可以重试）
     *
     * @param checker 节点配置的校验辅助
     */
    private static void validateHttpConfig(ConfigChecker checker) {
        // 1. 方法
        String method = checker.requireString(CONFIG_METHOD, "请求方法", false);
        if (method != null && !HTTP_METHODS.contains(method)) {
            checker.error(CONFIG_METHOD, "请求方法只能是 " + HTTP_METHODS);
            method = null;
        }
        // 2. 地址：协议、主机开头必须是字面值
        String url = checker.requireString(CONFIG_URL, "请求地址", false);
        if (url != null && !HTTP_URL_PREFIX_PATTERN.matcher(url.trim()).find()) {
            checker.error(CONFIG_URL, "请求地址必须以 http:// 或 https:// 开头，协议与主机不能使用引用，也不能带用户名密码");
        }
        checker.references(CONFIG_URL, url);
        // 3. 查询参数、请求头
        validateNameValueList(checker, CONFIG_PARAMS, "查询参数", name -> null);
        validateNameValueList(checker, CONFIG_HEADERS, "请求头", AiWorkflowRunGraphValidator::validateHttpHeaderName);
        // 4. 请求体：GET 不带请求体
        String bodyType = checker.optionalString(CONFIG_BODY_TYPE, "请求体类型");
        if (bodyType == null || bodyType.isEmpty()) {
            bodyType = HTTP_BODY_TYPE_NONE;
        } else if (!HTTP_BODY_TYPES.contains(bodyType)) {
            checker.error(CONFIG_BODY_TYPE, "请求体类型只能是 " + HTTP_BODY_TYPES);
            bodyType = HTTP_BODY_TYPE_NONE;
        }
        if ("GET".equals(method) && !HTTP_BODY_TYPE_NONE.equals(bodyType)) {
            checker.error(CONFIG_BODY_TYPE, "GET 请求不能带请求体");
        }
        if (HTTP_BODY_TYPE_JSON.equals(bodyType)) {
            String body = checker.requireString(CONFIG_BODY, "JSON 请求体", false);
            checker.references(CONFIG_BODY, body);
            // 引用按 JSON 值替换，以 null 代入后必须是合法 JSON
            if (body != null && !JSON.isValid(renderJson(body, null))) {
                checker.error(CONFIG_BODY, "JSON 请求体格式不正确：引用会按 JSON 值替换，例如 {\"q\": {{start.query}}}，不要再加引号");
            }
        } else if (HTTP_BODY_TYPE_TEXT.equals(bodyType)) {
            checker.optionalReferences(CONFIG_BODY, "文本请求体");
        } else if (HTTP_BODY_TYPE_FORM.equals(bodyType)) {
            validateNameValueList(checker, CONFIG_FORM, "表单字段", name -> null);
        }
        // 5. 超时、重试：重试只对 GET 生效，其它方法可能有副作用
        checker.optionalNumber(CONFIG_TIMEOUT_SECONDS, "超时秒数", BigDecimal.ONE, BigDecimal.valueOf(HTTP_MAX_TIMEOUT_SECONDS), true)
                .optionalNumber(CONFIG_MAX_RETRIES, "重试次数", BigDecimal.ZERO, BigDecimal.valueOf(MAX_RETRIES), true);
        Object retries = checker.getConfig().get(CONFIG_MAX_RETRIES);
        if (method != null && !"GET".equals(method) && retries instanceof Number && ((Number) retries).intValue() > 0) {
            checker.error(CONFIG_MAX_RETRIES, "重试只支持 GET 请求，其它方法可能有副作用");
        }
    }

    /**
     * 校验 HTTP 请求头名称
     *
     * @param name 请求头名称
     * @return 错误信息（拼在「请求头(名称)」之后）；通过时为 null
     */
    private static String validateHttpHeaderName(String name) {
        if (name == null || !HTTP_HEADER_NAME_PATTERN.matcher(name).matches()) {
            return "名称不合法";
        }
        String lowerName = name.toLowerCase(Locale.ROOT);
        if (HTTP_FORBIDDEN_HEADERS.contains(lowerName)) {
            return "不允许配置：连接控制类请求头由 HTTP 客户端管理";
        }
        return null;
    }

    /**
     * 校验 {name, value} 列表：可以缺省；存在时必须是数组，名称非空、合法、不重复，值为文本时校验其中的引用
     *
     * @param checker       节点配置的校验辅助
     * @param field         字段
     * @param fieldName     字段名称，用于错误信息
     * @param nameValidator 名称的额外校验：返回错误信息，通过时返回 null
     */
    private static void validateNameValueList(ConfigChecker checker, String field, String fieldName,
                                              Function<String, String> nameValidator) {
        // 1. 可以缺省，存在时必须是数组
        Object value = checker.getConfig().get(field);
        if (value == null) {
            return;
        }
        if (!(value instanceof JSONArray)) {
            checker.error(field, fieldName + "必须是数组");
            return;
        }
        JSONArray array = (JSONArray) value;
        // 2. 逐项：名称非空、合法、不重复；值必须是文本（可为空串）
        Set<String> names = new HashSet<>();
        for (int i = 0; i < array.size(); i++) {
            String itemPath = field + "[" + i + "]";
            JSONObject item = array.get(i) instanceof JSONObject ? (JSONObject) array.get(i) : null;
            if (item == null || StrUtil.isBlank(item.getString(CONFIG_NAME))) {
                checker.error(itemPath + "." + CONFIG_NAME, fieldName + "的名称不能为空");
                continue;
            }
            String name = item.getString(CONFIG_NAME);
            String nameError = nameValidator.apply(name);
            if (nameError != null) {
                checker.error(itemPath + "." + CONFIG_NAME, fieldName + "(" + name + ")" + nameError);
            } else if (!names.add(name)) {
                checker.error(itemPath + "." + CONFIG_NAME, fieldName + "(" + name + ")重复");
            }
            Object itemValue = item.get(CONFIG_VALUE);
            if (itemValue != null && !(itemValue instanceof String)) {
                checker.error(itemPath + "." + CONFIG_VALUE, fieldName + "(" + name + ")的值必须是文本");
            } else {
                checker.references(itemPath + "." + CONFIG_VALUE, (String) itemValue);
            }
        }
    }

    /**
     * 校验开始节点：参数可以缺省；有参数时必须是数组，参数名非空、可被引用且不重复
     * （都按去掉首尾空格后的名称，与运行时、前端一致）
     *
     * @param checker 节点配置的校验辅助
     */
    private static void validateStartConfig(ConfigChecker checker) {
        // 1. 参数可以缺省，存在时必须是数组
        Object parameters = checker.getConfig().get(CONFIG_PARAMETERS);
        if (parameters == null) {
            return;
        }
        if (!(parameters instanceof JSONArray)) {
            checker.error(CONFIG_PARAMETERS, "参数必须是数组");
            return;
        }
        // 2. 参数名非空、符合引用的字段规则、不重复
        JSONArray parameterArray = (JSONArray) parameters;
        Set<String> names = new HashSet<>();
        for (int i = 0; i < parameterArray.size(); i++) {
            String field = CONFIG_PARAMETERS + "[" + i + "]." + CONFIG_NAME;
            Object parameter = parameterArray.get(i);
            String name = parameter instanceof JSONObject ? StrUtil.trim(((JSONObject) parameter).getString(CONFIG_NAME)) : null;
            if (StrUtil.isEmpty(name)) {
                checker.error(field, "参数名不能为空");
            } else if (!START_PARAMETER_NAME_PATTERN.matcher(name).matches()) {
                checker.error(field, "参数名(" + name + ")只能包含字母、数字、下划线、中划线");
            } else if (!names.add(name)) {
                checker.error(field, "参数名(" + name + ")重复");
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
        if (!(checker.getConfig().get(CONFIG_OUTPUTS) instanceof JSONArray) || ((JSONArray) checker.getConfig().get(CONFIG_OUTPUTS)).isEmpty()) {
            checker.error(CONFIG_OUTPUTS, "至少需要一个输出");
            return;
        }
        JSONArray outputs = (JSONArray) checker.getConfig().get(CONFIG_OUTPUTS);
        // 2. 逐个输出：名称非空、不重复，值中的引用合法
        Set<String> names = new HashSet<>();
        for (int i = 0; i < outputs.size(); i++) {
            String outputPath = CONFIG_OUTPUTS + "[" + i + "]";
            if (!(outputs.get(i) instanceof JSONObject) || StrUtil.isBlank(((JSONObject) outputs.get(i)).getString(CONFIG_NAME))) {
                checker.error(outputPath + "." + CONFIG_NAME, "输出缺少名称");
                continue;
            }
            JSONObject output = (JSONObject) outputs.get(i);
            if (!names.add(output.getString(CONFIG_NAME))) {
                checker.error(outputPath + "." + CONFIG_NAME, "输出名称(" + output.getString(CONFIG_NAME) + ")重复");
            }
            if (output.get(CONFIG_VALUE) instanceof String) {
                String value = (String) output.get(CONFIG_VALUE);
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
        if (!(checker.getConfig().get(CONFIG_CASES) instanceof JSONArray) || ((JSONArray) checker.getConfig().get(CONFIG_CASES)).isEmpty()) {
            checker.error(CONFIG_CASES, "至少需要一个分支");
            return;
        }
        JSONArray cases = (JSONArray) checker.getConfig().get(CONFIG_CASES);
        Set<String> handles = new LinkedHashSet<>();
        for (int i = 0; i < cases.size(); i++) {
            String casePath = CONFIG_CASES + "[" + i + "]";
            if (!(cases.get(i) instanceof JSONObject)) {
                checker.error(casePath, "分支格式不正确");
                continue;
            }
            JSONObject caseObj = (JSONObject) cases.get(i);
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
            if (!(caseObj.get(CONFIG_CASE_CONDITIONS) instanceof JSONArray) || ((JSONArray) caseObj.get(CONFIG_CASE_CONDITIONS)).isEmpty()) {
                checker.error(casePath + "." + CONFIG_CASE_CONDITIONS, "分支至少需要一个条件");
                continue;
            }
            JSONArray conditions = (JSONArray) caseObj.get(CONFIG_CASE_CONDITIONS);
            for (int j = 0; j < conditions.size(); j++) {
                String conditionPath = casePath + "." + CONFIG_CASE_CONDITIONS + "[" + j + "]";
                if (!(conditions.get(j) instanceof JSONObject)) {
                    checker.error(conditionPath, "条件格式不正确");
                    continue;
                }
                JSONObject condition = (JSONObject) conditions.get(j);
                // 2.2 左值：非空，引用合法
                String left = condition.get(CONFIG_CONDITION_LEFT) instanceof String ? ((String) condition.get(CONFIG_CONDITION_LEFT)) : null;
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
                if (condition.get(CONFIG_CONDITION_RIGHT) instanceof String) {
                    String right = (String) condition.get(CONFIG_CONDITION_RIGHT);
                    checker.references(conditionPath + "." + CONFIG_CONDITION_RIGHT, right);
                }
            }
        }
        handles.add(AiWorkflowRunGraph.CONDITION_HANDLE_DEFAULT);

        // 3. 出边：每个分支、默认分支恰好一条，不能有其它出口
        validateRouteEdges(checker, outgoing, handles, "条件分支", "分支", "默认分支");
    }

    /**
     * 校验按出口路由的节点（条件分支、意图识别）的出边：每个出口恰好一条，不能有其它出口
     *
     * @param checker     节点配置的校验辅助
     * @param outgoing    节点的出边
     * @param handles     全部出口：case:编号、default
     * @param typeName    节点类型名称，用于错误信息
     * @param caseName    出口名称，用于错误信息
     * @param defaultName 默认出口名称，用于错误信息
     */
    private static void validateRouteEdges(ConfigChecker checker, List<Edge> outgoing, Set<String> handles,
                                           String typeName, String caseName, String defaultName) {
        // 单节点校验：不校验连线
        if (outgoing == null) {
            return;
        }
        Map<String, Integer> handleCountMap = new HashMap<>();
        for (Edge edge : outgoing) {
            if (edge.getSourceHandle() == null || !handles.contains(edge.getSourceHandle())) {
                checker.getErrors().add(AiWorkflowGraphError.ofEdge(edge.getId(), "sourceHandle",
                        typeName + "(" + checker.getNode().getId() + ")的连线(" + edge.getId() + ")没有对应的" + caseName));
                continue;
            }
            handleCountMap.merge(edge.getSourceHandle(), 1, Integer::sum);
        }
        for (String handle : handles) {
            int count = handleCountMap.getOrDefault(handle, 0);
            String handleName = AiWorkflowRunGraph.CONDITION_HANDLE_DEFAULT.equals(handle) ? defaultName
                    : caseName + "(" + handle.substring(AiWorkflowRunGraph.CONDITION_HANDLE_CASE_PREFIX.length()) + ")";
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
         * 可以引用的节点编号；单节点校验时为 null
         */
        private final Set<String> referableIds;
        /**
         * 全部节点；单节点校验时为 null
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
            if (!(value instanceof String) || (!allowBlank && StrUtil.isBlank(((String) value)))) {
                error(field, fieldName + "不能为空");
                return null;
            }
            String text = (String) value;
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
         * 校验必填文本，并校验其中的引用
         *
         * @param field      字段
         * @param fieldName  字段名称，用于错误信息
         * @param allowBlank 是否允许空白文本
         */
        ConfigChecker requireReferences(String field, String fieldName, boolean allowBlank) {
            return references(field, requireString(field, fieldName, allowBlank));
        }

        /**
         * 校验可选文本，并校验其中的引用
         *
         * @param field     字段
         * @param fieldName 字段名称，用于错误信息
         */
        ConfigChecker optionalReferences(String field, String fieldName) {
            return references(field, optionalString(field, fieldName));
        }

        /**
         * 校验必填的正整数编号（模型、知识库）
         */
        ConfigChecker requirePositiveLong(String field, String fieldName) {
            Object value = getConfig().get(field);
            if (!(value instanceof Number) || new BigDecimal(((Number) value).toString()).signum() <= 0
                    || new BigDecimal(((Number) value).toString()).stripTrailingZeros().scale() > 0) {
                error(field, fieldName + "不能为空");
            }
            return this;
        }

        /**
         * 校验可选数字：缺省时不校验；存在时必须是数字，integer 为 true 时必须是整数，并在 [min, max] 之间
         */
        ConfigChecker optionalNumber(String field, String fieldName, BigDecimal min, BigDecimal max, boolean integer) {
            Object value = getConfig().get(field);
            if (value == null) {
                return this;
            }
            if (!(value instanceof Number)) {
                error(field, fieldName + "必须是数字");
                return this;
            }
            Number number = (Number) value;
            BigDecimal decimal = new BigDecimal(number.toString());
            if (integer && decimal.stripTrailingZeros().scale() > 0) {
                error(field, fieldName + "必须是整数");
            } else if (decimal.compareTo(min) < 0 || decimal.compareTo(max) > 0) {
                error(field, fieldName + "必须在 " + min.toPlainString() + " ~ " + max.toPlainString() + " 之间");
            }
            return this;
        }

        /**
         * 校验可选布尔：缺省时不校验，存在时必须是布尔
         */
        ConfigChecker optionalBoolean(String field, String fieldName) {
            Object value = getConfig().get(field);
            if (value != null && !(value instanceof Boolean)) {
                error(field, fieldName + "必须是布尔值");
            }
            return this;
        }

        /**
         * 获得被引用节点可以引用的输出字段（第一级）
         *
         * @param referenceNode 被引用的节点
         * @return 字段；为 null 时不限制（开始节点、JS 代码）
         */
        Set<String> getOutputFields(Node referenceNode) {
            // 1. 循环：循环体内（以及循环的输出）引用当前元素、轮次；循环之后引用轮数与各收集数组
            if (AiWorkflowNodeTypeEnum.LOOP.getType().equals(referenceNode.getType())) {
                if (referenceNode.getId().equals(node.getParentId()) || referenceNode.getId().equals(node.getId())) {
                    return asSet(OUTPUT_ITEM, OUTPUT_INDEX);
                }
                return buildNameSet(referenceNode.getConfig().get(CONFIG_OUTPUTS), OUTPUT_COUNT);
            }
            // 2. 人工确认：表单字段、确认人、确认时间
            if (AiWorkflowNodeTypeEnum.CONFIRM.getType().equals(referenceNode.getType())) {
                return buildNameSet(referenceNode.getConfig().get(CONFIG_FIELDS), OUTPUT_CONFIRM_USER_ID, OUTPUT_CONFIRM_TIME);
            }
            // 3. 其它：按类型固定
            return OUTPUT_FIELDS.get(referenceNode.getType());
        }

        /**
         * @param items      {name, ...} 数组，不是数组时忽略
         * @param fixedNames 固定的字段
         * @return 固定的字段 + 数组中的名称
         */
        private static Set<String> buildNameSet(Object items, String... fixedNames) {
            Set<String> names = new LinkedHashSet<>(Arrays.asList(fixedNames));
            if (!(items instanceof JSONArray)) {
                return names;
            }
            for (Object item : (JSONArray) items) {
                if (item instanceof JSONObject && StrUtil.isNotBlank(((JSONObject) item).getString(CONFIG_NAME))) {
                    names.add(((JSONObject) item).getString(CONFIG_NAME));
                }
            }
            return names;
        }

        /**
         * 校验文本中的引用：格式合法、指向的节点存在且必然先执行完、第一级字段是该类型节点的输出字段
         *
         * @param field 字段路径
         * @param text  文本，可为空
         */
        ConfigChecker references(String field, String text) {
            for (AiWorkflowGraphParser.Reference reference : parseReferences(text)) {
                // 1. 格式：{{节点编号.字段路径}}
                if (!reference.isValid()) {
                    error(field, "引用" + reference.getText() + "格式不正确，应为 {{节点编号.字段}}");
                    continue;
                }
                // 单节点校验：只校验格式，上游输出由试跑时手填
                if (nodeMap == null || referableIds == null) {
                    continue;
                }
                // 2. 节点：存在，并且必然先执行完
                Node referenceNode = nodeMap.get(reference.getNodeId());
                if (referenceNode == null) {
                    error(field, "引用" + reference.getText() + "指向的节点不存在");
                } else if (!referableIds.contains(reference.getNodeId())) {
                    error(field, "引用" + reference.getText() + "指向的节点不一定先执行完：只能引用前序节点，"
                            + "不能引用条件分支内、汇合前的节点，不能引用其它并行分支的节点，循环之后也不能引用循环体内的节点");
                } else {
                    // 3. 字段：第一级必须是该类型节点的输出字段；开始节点为调用参数，不限制
                    Set<String> fields = getOutputFields(referenceNode);
                    if (fields != null && !fields.contains(reference.getPath().get(0))) {
                        error(field, "引用" + reference.getText() + "的字段不存在，可用字段：" + fields);
                    }
                }
            }
            return this;
        }

    }

}
