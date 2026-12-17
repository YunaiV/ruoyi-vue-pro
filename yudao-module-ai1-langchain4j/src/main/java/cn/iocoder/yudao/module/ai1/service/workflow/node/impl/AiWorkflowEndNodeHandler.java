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

import static cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowGraphParser.CONFIG_NAME;
import static cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowGraphParser.CONFIG_OUTPUTS;
import static cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowGraphParser.CONFIG_VALUE;

/**
 * AI 工作流「结束」节点处理器：按 outputs 计算整个工作流的返回值
 *
 * 配置：outputs [{name, value}]；不记录输入快照；输出：{输出名称: 值}，即运行的输出。
 * 值整串只是一个引用时保留原始类型，否则渲染为字符串，见 {@link AiWorkflowGraphParser#evaluate(String, Map)}
 *
 * @author 芋道源码
 */
@Component
public class AiWorkflowEndNodeHandler implements AiWorkflowNodeHandler {

    @Override
    public AiWorkflowNodeTypeEnum getType() {
        return AiWorkflowNodeTypeEnum.END;
    }

    @Override
    public Map<String, Object> buildInputs(AiWorkflowNodeContext context) {
        // 输出即运行的输出，另行保存在运行上，不再重复记录输入快照
        return null;
    }

    @Override
    public AiWorkflowNodeResult execute(AiWorkflowNodeContext context, Map<String, Object> inputs) {
        // 逐个计算输出的值：文本按引用求值，其它（数字、布尔等常量）原样输出；配置已由完整校验保证为对象数组
        Map<String, Object> outputs = new LinkedHashMap<>();
        for (Object item : context.getNode().getConfig().getJSONArray(CONFIG_OUTPUTS)) {
            JSONObject output = (JSONObject) item;
            Object value = output.get(CONFIG_VALUE);
            if (value instanceof String) {
                String text = (String) value;
                value = AiWorkflowGraphParser.evaluate(text, context.getState());
            }
            outputs.put(output.getString(CONFIG_NAME), value);
        }
        return AiWorkflowNodeResult.of(outputs);
    }

}
