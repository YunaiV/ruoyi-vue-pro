package cn.iocoder.yudao.module.ai1.service.workflow.node;

import cn.iocoder.yudao.module.ai1.enums.workflow.AiWorkflowNodeTypeEnum;
import cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowRunGraph;

import java.util.Map;

/**
 * AI 工作流节点处理器：每种节点类型一个实现
 *
 * 执行分两步，便于失败时也能记录输入快照：
 * 1. {@link #buildInputs(AiWorkflowNodeContext)}：在运行线程中解析引用，得到本次输入
 * 2. {@link #execute(AiWorkflowNodeContext, Map)}：执行节点；{@link #getTimeoutSeconds(AiWorkflowRunGraph.Node)} 不为空时，
 *    在节点线程中带超时执行，并按 {@link #getMaxRetries(AiWorkflowRunGraph.Node)} 重试
 *
 * 输入、输出与节点运行 {@link cn.iocoder.yudao.module.ai1.dal.dataobject.workflow.AiWorkflowNodeRunDO} 的 inputs、outputs 对应；
 * 配置、输出的字段名见 {@link cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowGraphParser} 的 CONFIG_、OUTPUT_ 常量
 *
 * @author 芋道源码
 */
public interface AiWorkflowNodeHandler {

    /**
     * @return 节点类型
     */
    AiWorkflowNodeTypeEnum getType();

    /**
     * 解析引用，得到本次输入；同时作为节点运行的输入快照
     *
     * @param context 上下文
     * @return 输入，可为空
     */
    Map<String, Object> buildInputs(AiWorkflowNodeContext context);

    /**
     * 执行节点
     *
     * @param context 上下文
     * @param inputs  {@link #buildInputs(AiWorkflowNodeContext)} 的结果
     * @return 执行结果
     */
    AiWorkflowNodeResult execute(AiWorkflowNodeContext context, Map<String, Object> inputs);

    /**
     * @param node 节点
     * @return 超时秒数；为空时不单独计时，直接在运行线程中执行
     */
    default Integer getTimeoutSeconds(AiWorkflowRunGraph.Node node) {
        return null;
    }

    /**
     * @param node 节点
     * @return 失败后的最大重试次数
     */
    default int getMaxRetries(AiWorkflowRunGraph.Node node) {
        return 0;
    }

}
