package cn.iocoder.yudao.module.ai1.service.workflow.node;

import java.util.Map;

// TODO @AI：jdk8 兼容性，不要 record 噢；
/**
 * AI 工作流节点执行结果
 *
 * @param input  执行后补充的输入快照（例如说条件分支的逐条求值结果）；为空时沿用 buildInput 的结果
 * @param output 节点输出，供后续节点引用；只能包含字符串、数字、布尔、Map、List 等可 JSON 序列化的值
 * @author 芋道源码
 */
public record AiWorkflowNodeResult(Map<String, Object> input, Map<String, Object> output) {

    public static AiWorkflowNodeResult of(Map<String, Object> output) {
        return new AiWorkflowNodeResult(null, output);
    }

}
