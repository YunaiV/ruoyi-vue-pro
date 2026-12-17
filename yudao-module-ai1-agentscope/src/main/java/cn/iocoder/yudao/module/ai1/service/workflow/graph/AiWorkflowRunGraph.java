package cn.iocoder.yudao.module.ai1.service.workflow.graph;

import cn.iocoder.yudao.module.ai1.enums.workflow.AiWorkflowNodeTypeEnum;
import com.alibaba.fastjson2.JSONObject;
import lombok.AllArgsConstructor;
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
     * 状态中保存循环进度的 key 前缀，完整 key 为 __loop__:循环节点编号；节点编号不能以 __ 开头，不会冲突
     */
    public static final String STATE_LOOP_KEY_PREFIX = "__loop__:";
    /**
     * 状态中保存人工确认提交内容的 key：恢复执行时写入，确认节点读取
     */
    public static final String STATE_CONFIRM_KEY = "__confirm__";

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
     * 循环，key 为循环节点编号；循环体内的节点也在 {@link #nodeMap}、{@link #outgoingMap} 中
     */
    Map<String, Loop> loopMap;

    /**
     * @param type 节点类型
     * @return 是否按出口路由的节点：条件分支、意图识别。它们的多条出边不是并行分叉，由输出的 branch 决定走哪个出口
     */
    public static boolean isRouteNode(String type) {
        return AiWorkflowNodeTypeEnum.CONDITION.getType().equals(type) || AiWorkflowNodeTypeEnum.INTENT.getType().equals(type);
    }

    /**
     * 根据条件分支、意图识别的输出，得到条件边的出口：case:分支编号（意图编号） 或 default
     *
     * @param output 条件分支、意图识别的输出
     * @return 出口
     */
    public static String getConditionHandle(Object output) {
        Object branch = output instanceof Map<?, ?> ? ((Map<?, ?>) output).get(CONDITION_OUTPUT_BRANCH_KEY) : null;
        if (branch == null || CONDITION_HANDLE_DEFAULT.equals(branch)) {
            return CONDITION_HANDLE_DEFAULT;
        }
        return CONDITION_HANDLE_CASE_PREFIX + branch;
    }

    /**
     * @param loopNodeId 循环节点编号
     * @return 状态中保存该循环进度的 key
     */
    public static String getLoopStateKey(String loopNodeId) {
        return STATE_LOOP_KEY_PREFIX + loopNodeId;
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
     * 循环：循环节点是容器，循环体内的节点在容器内（{@link Node#getParentId()} 为循环节点编号），只能在体内连线
     *
     * 编译为 LangGraph4j 的原生回边：循环节点 → 入口节点 → … → 出口节点 → 循环节点，循环节点按轮次决定进入循环体或离开
     */
    @Value
    public static class Loop {

        /**
         * 循环节点编号
         */
        String loopNodeId;
        /**
         * 循环体内的节点编号，按拓扑顺序
         */
        List<String> bodyNodeIds;
        /**
         * 循环体的入口节点编号：体内唯一没有入边的节点
         */
        String entryNodeId;
        /**
         * 循环体的出口节点编号：体内没有出边的节点，执行完回到循环节点
         */
        List<String> exitNodeIds;
        /**
         * 循环结束后的下一个节点编号
         */
        String nextNodeId;
        /**
         * 最大轮数
         */
        int maxIterations;

    }

    /**
     * 节点
     */
    @Value
    @AllArgsConstructor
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
        /**
         * 所在循环节点的编号，即 Vue Flow 的 parentNode；不在循环体内时为空
         */
        String parentId;

        public Node(String id, String type, String name, JSONObject config) {
            this(id, type, name, config, null);
        }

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
