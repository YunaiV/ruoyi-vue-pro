package cn.iocoder.yudao.module.ai1.service.workflow.graph;

import lombok.Value;

/**
 * AI 工作流图的校验错误
 *
 * @author 芋道源码
 */
@Value
public class AiWorkflowGraphError {

    /**
     * 出错的节点编号；与整图相关时为空
     */
    String nodeId;
    /**
     * 出错的边编号；不是边的错误时为空
     */
    String edgeId;
    /**
     * 出错的字段：节点的 id / type / data.config 内的配置路径（如 outputs[0].name），或边的 source / target
     */
    String field;
    /**
     * 错误信息
     */
    String message;

    public static AiWorkflowGraphError ofGraph(String field, String message) {
        return new AiWorkflowGraphError(null, null, field, message);
    }

    public static AiWorkflowGraphError ofNode(String nodeId, String field, String message) {
        return new AiWorkflowGraphError(nodeId, null, field, message);
    }

    public static AiWorkflowGraphError ofEdge(String edgeId, String field, String message) {
        return new AiWorkflowGraphError(null, edgeId, field, message);
    }

}
