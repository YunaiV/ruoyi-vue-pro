package cn.iocoder.yudao.module.ai1.service.workflow.node;

import lombok.Value;

import java.util.Map;

/**
 * AI 工作流节点执行结果
 *
 * @author 芋道源码
 */
@Value
public class AiWorkflowNodeResult {

    /**
     * 执行后补充的输入快照（例如说条件分支的逐条求值结果）；为空时沿用 buildInputs 的结果
     */
    Map<String, Object> inputs;
    /**
     * 节点输出，供后续节点引用；只能包含字符串、数字、布尔、Map、List 等可 JSON 序列化的值
     */
    Map<String, Object> outputs;

    public static AiWorkflowNodeResult of(Map<String, Object> outputs) {
        return new AiWorkflowNodeResult(null, outputs);
    }

}
