package cn.iocoder.yudao.module.ai1.service.workflow.graph;

import com.alibaba.fastjson2.JSONObject;
import lombok.Value;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * AI 工作流运行图：由 {@link AiWorkflowRunGraphValidator} 完整校验通过后得到，供编译为 LangGraph4j 图
 *
 * @author 芋道源码
 */
@Value
public class AiWorkflowRunGraph {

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
     * 节点，key 为节点编号，按拓扑顺序排列
     */
    Map<String, Node> nodeMap;
    /**
     * 每个节点的出边，key 为节点编号
     */
    Map<String, List<Edge>> outgoingMap;
    /**
     * 开始节点编号
     */
    String startNodeId;
    /**
     * 结束节点编号
     */
    String endNodeId;
    /**
     * 并行分叉，key 为分叉节点编号
     */
    Map<String, Fork> forkMap;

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
        forkMap.values().forEach(fork -> fork.getBranches().forEach(branch ->
                branch.forEach(id -> branchMap.put(id, branch))));
        return branchMap;
    }

    /**
     * 并行分叉：分叉节点的每条出边是一个分支，分支是 1 个节点或一条顺序链，全部分支连到同一个汇合节点
     */
    @Value
    public static class Fork {

        /**
         * 分叉节点编号
         */
        String forkNodeId;
        /**
         * 各分支的节点编号，按执行顺序
         */
        List<List<String>> branches;
        /**
         * 汇合节点编号
         */
        String joinNodeId;

    }

    /**
     * 节点
     */
    @Value
    public static class Node {

        /**
         * 节点编号
         */
        String id;
        /**
         * 节点类型，见 {@link cn.iocoder.yudao.module.ai1.enums.workflow.AiWorkflowNodeTypeEnum}
         */
        String type;
        /**
         * 节点名称，即 data.name，可为空
         */
        String name;
        /**
         * 节点配置，即 data.config；缺省时为空对象。字段见 {@link AiWorkflowGraphParser} 的 CONFIG_ 常量
         */
        JSONObject config;

    }

    /**
     * 边
     */
    @Value
    public static class Edge {

        /**
         * 边编号
         */
        String id;
        /**
         * 起点节点编号
         */
        String source;
        /**
         * 终点节点编号
         */
        String target;
        /**
         * 起点的出口：条件分支为 case:分支编号 或 default，普通节点为空
         */
        String sourceHandle;

    }

}
