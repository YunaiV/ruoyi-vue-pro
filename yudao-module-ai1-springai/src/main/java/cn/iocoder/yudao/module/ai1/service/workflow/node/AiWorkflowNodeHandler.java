package cn.iocoder.yudao.module.ai1.service.workflow.node;

import cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowRunGraph;

import java.util.Map;

/**
 * AI 工作流节点处理器：每种节点类型一个实现
 *
 * 执行分两步，便于失败时也能记录输入快照：
 * 1. {@link #buildInput(AiWorkflowNodeContext)}：在运行线程中解析引用，得到本次输入
 * 2. {@link #execute(AiWorkflowNodeContext, Map)}：执行节点；{@link #getTimeoutSeconds(AiWorkflowRunGraph.Node)} 不为空时，
 *    在节点线程中带超时执行，并按 {@link #getMaxRetries(AiWorkflowRunGraph.Node)} 重试
 *
 * @author 芋道源码
 */
public interface AiWorkflowNodeHandler {

    // TODO @AI：能不能直接使用 AiWorkflowNodeTypeEnum 噢？
    /**
     * @return 节点类型，见 {@link cn.iocoder.yudao.module.ai1.enums.workflow.AiWorkflowNodeTypeEnum}
     */
    String getType();

    /**
     * 解析引用，得到本次输入；同时作为节点运行的输入快照
     *
     * @param context 上下文
     * @return 输入，可为空
     */
    Map<String, Object> buildInput(AiWorkflowNodeContext context);

    // TODO @AI：输入 input 统一改成 inputs？output 统一改成 outputs；如果和后端 DO 相关的；这样更好理解一点；
    /**
     * 执行节点
     *
     * @param context 上下文
     * @param input   {@link #buildInput(AiWorkflowNodeContext)} 的结果
     * @return 执行结果
     */
    AiWorkflowNodeResult execute(AiWorkflowNodeContext context, Map<String, Object> input);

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
