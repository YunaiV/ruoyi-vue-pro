package cn.iocoder.yudao.module.ai1.service.workflow.node;

import cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowRunGraph;
import lombok.Value;

import java.util.Collections;
import java.util.Map;

/**
 * AI 工作流节点执行上下文
 *
 * @author 芋道源码
 */
@Value
public class AiWorkflowNodeContext {

    /**
     * 运行编号
     */
    Long runId;
    /**
     * 租户编号
     */
    Long tenantId;
    /**
     * 触发用户编号，可为空
     */
    Long userId;
    /**
     * 节点
     */
    AiWorkflowRunGraph.Node node;
    /**
     * 当前状态：key 为节点编号的是该节点的完整输出，{@link AiWorkflowRunGraph#STATE_PARAMS_KEY} 为调用参数
     */
    Map<String, Object> state;

    /**
     * @return 调用参数；没有时为空 Map
     */
    @SuppressWarnings("unchecked")
    public Map<String, Object> getParams() {
        Object params = state.get(AiWorkflowRunGraph.STATE_PARAMS_KEY);
        return params instanceof Map<?, ?> ? (Map<String, Object>) ((Map<?, ?>) params) : Collections.emptyMap();
    }

}
