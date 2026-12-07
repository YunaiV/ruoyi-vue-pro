package cn.iocoder.yudao.module.ai1.service.workflow.node.impl;

import cn.iocoder.yudao.module.ai1.enums.workflow.AiWorkflowNodeTypeEnum;
import cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowGraphParser;
import cn.iocoder.yudao.module.ai1.service.workflow.node.AiWorkflowNodeContext;
import cn.iocoder.yudao.module.ai1.service.workflow.node.AiWorkflowNodeHandler;
import cn.iocoder.yudao.module.ai1.service.workflow.node.AiWorkflowNodeResult;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

import static cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowGraphParser.CONFIG_TEMPLATE;
import static cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowGraphParser.OUTPUT_TEMPLATE;

/**
 * AI 工作流「内容模板」节点处理器：只做变量替换
 *
 * 配置：template；输入快照 {"template": 模板原文}；输出 {"output": 渲染结果}，渲染结果不限制长度
 *
 * @author 芋道源码
 */
@Component
public class AiWorkflowTemplateNodeHandler implements AiWorkflowNodeHandler {

    @Override
    public AiWorkflowNodeTypeEnum getType() {
        return AiWorkflowNodeTypeEnum.TEMPLATE;
    }

    @Override
    public Map<String, Object> buildInputs(AiWorkflowNodeContext context) {
        Map<String, Object> inputs = new LinkedHashMap<>();
        inputs.put(CONFIG_TEMPLATE, context.getNode().getConfig().getString(CONFIG_TEMPLATE));
        return inputs;
    }

    @Override
    public AiWorkflowNodeResult execute(AiWorkflowNodeContext context, Map<String, Object> inputs) {
        String output = AiWorkflowGraphParser.render((String) inputs.get(CONFIG_TEMPLATE), context.getState());
        Map<String, Object> outputs = new LinkedHashMap<>();
        outputs.put(OUTPUT_TEMPLATE, output);
        return AiWorkflowNodeResult.of(outputs);
    }

}
