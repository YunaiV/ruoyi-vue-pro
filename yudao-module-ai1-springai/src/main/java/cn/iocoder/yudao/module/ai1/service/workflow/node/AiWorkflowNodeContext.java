package cn.iocoder.yudao.module.ai1.service.workflow.node;

import cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowRunGraph;

import java.util.Map;

/**
 * AI 工作流节点执行上下文
 *
 * @param runId    运行编号
 * @param tenantId 租户编号
 * @param userId   触发用户编号，可为空
 * @param node     节点
 * @param state    当前状态：key 为节点编号的是该节点的完整输出，{@link AiWorkflowRunGraph#STATE_PARAMS_KEY} 为调用参数
 * @author 芋道源码
 */
// TODO @AI：jdk8 兼容性，不要 record 噢；
public record AiWorkflowNodeContext(Long runId, Long tenantId, Long userId, AiWorkflowRunGraph.Node node,
                                    Map<String, Object> state) {

    /**
     * @return 调用参数
     */
    @SuppressWarnings("unchecked")
    public Map<String, Object> params() {
        Object params = state.get(AiWorkflowRunGraph.STATE_PARAMS_KEY);
        return params instanceof Map<?, ?> map ? (Map<String, Object>) map : Map.of();
    }

}
