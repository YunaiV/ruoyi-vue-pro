package cn.iocoder.yudao.module.ai1.service.workflow.node.impl;

import cn.iocoder.yudao.module.ai1.enums.workflow.AiWorkflowNodeTypeEnum;
import cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowGraphParser;
import cn.iocoder.yudao.module.ai1.service.workflow.node.AiWorkflowNodeContext;
import cn.iocoder.yudao.module.ai1.service.workflow.node.AiWorkflowNodeHandler;
import cn.iocoder.yudao.module.ai1.service.workflow.node.AiWorkflowNodeResult;
import com.alibaba.fastjson2.JSONObject;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * AI 工作流「结束」节点处理器：按 outputs 计算整个工作流的返回值
 *
 * 值整串只是一个引用时保留原始类型，否则渲染为字符串
 *
 * @author 芋道源码
 */
@Component
public class AiWorkflowEndNodeHandler implements AiWorkflowNodeHandler {

    @Override
    public String getType() {
        return AiWorkflowNodeTypeEnum.END.getType();
    }

    @Override
    public Map<String, Object> buildInput(AiWorkflowNodeContext context) {
        return null;
    }

    // TODO @AI：同别的 workflow handler
    @Override
    public AiWorkflowNodeResult execute(AiWorkflowNodeContext context, Map<String, Object> input) {
        Map<String, Object> result = new LinkedHashMap<>();
        for (Object item : context.node().config().getJSONArray("outputs")) {
            JSONObject output = (JSONObject) item;
            Object value = output.get("value");
            if (value instanceof String text) {
                value = AiWorkflowGraphParser.evaluate(text, context.state());
            }
            result.put(output.getString("name"), value);
        }
        return AiWorkflowNodeResult.of(result);
    }

}
