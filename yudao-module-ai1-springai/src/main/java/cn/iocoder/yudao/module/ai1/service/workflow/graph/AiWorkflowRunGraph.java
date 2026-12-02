package cn.iocoder.yudao.module.ai1.service.workflow.graph;

import com.alibaba.fastjson2.JSONObject;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * AI 工作流运行图：由 {@link AiWorkflowRunGraphValidator} 完整校验通过后得到，供编译为 LangGraph4j 图
 *
 * @param nodeMap      节点，key 为节点编号，按拓扑顺序排列
 * @param outgoingMap  每个节点的出边，key 为节点编号
 * @param startNodeId  开始节点编号
 * @param endNodeId    结束节点编号
 * @param forkMap      并行分叉，key 为分叉节点编号
 * @author 芋道源码
 */
// TODO @AI：record 改成 jdk8；
public record AiWorkflowRunGraph(Map<String, Node> nodeMap, Map<String, List<Edge>> outgoingMap,
                                 String startNodeId, String endNodeId, Map<String, Fork> forkMap) {

    /**
     * 状态中保存调用参数的 key，节点编号不能与之相同
     */
    public static final String STATE_PARAMS_KEY = "__params__";

    /**
     * 条件分支的默认出口
     */
    public static final String CONDITION_HANDLE_DEFAULT = "default";
    /**
     * 条件分支命中某个分支时的出口前缀：case:分支编号
     */
    public static final String CONDITION_HANDLE_CASE_PREFIX = "case:";
    /**
     * 条件分支的输出字段：命中的分支编号，或 default
     */
    public static final String CONDITION_OUTPUT_BRANCH_KEY = "branch";

    /**
     * 根据条件分支的输出，得到条件边的出口：case:分支编号 或 default
     *
     * @param output 条件分支的输出
     * @return 出口
     */
    public static String getConditionHandle(Object output) {
        Object branch = output instanceof Map<?, ?> map ? map.get(CONDITION_OUTPUT_BRANCH_KEY) : null;
        if (branch == null || CONDITION_HANDLE_DEFAULT.equals(branch)) {
            return CONDITION_HANDLE_DEFAULT;
        }
        return CONDITION_HANDLE_CASE_PREFIX + branch;
    }

    /**
     * @return 并行分支内的节点编号 → 所在分支（顺序链）
     */
    public Map<String, List<String>> getBranchMap() {
        Map<String, List<String>> branchMap = new HashMap<>();
        forkMap.values().forEach(fork -> fork.branches().forEach(branch ->
                branch.forEach(id -> branchMap.put(id, branch))));
        return branchMap;
    }

    /**
     * 并行分叉：分叉节点的每条出边是一个分支，分支是 1 个节点或一条顺序链，全部分支连到同一个汇合节点
     *
     * @param forkNodeId 分叉节点编号
     * @param branches   各分支的节点编号，按执行顺序
     * @param joinNodeId 汇合节点编号
     */
    public record Fork(String forkNodeId, List<List<String>> branches, String joinNodeId) {
    }

    /**
     * 节点
     *
     * @param id     节点编号
     * @param type   节点类型，见 {@link cn.iocoder.yudao.module.ai1.enums.workflow.AiWorkflowNodeTypeEnum}
     * @param name   节点名称，即 data.name，可为空
     * @param config 节点配置，即 data.config；缺省时为空对象
     */
    public record Node(String id, String type, String name, JSONObject config) {
    }

    /**
     * 边
     *
     * @param id           边编号
     * @param source       起点节点编号
     * @param target       终点节点编号
     * @param sourceHandle 起点的出口：条件分支为 case:分支编号 或 default，普通节点为空
     */
    public record Edge(String id, String source, String target, String sourceHandle) {
    }

}
