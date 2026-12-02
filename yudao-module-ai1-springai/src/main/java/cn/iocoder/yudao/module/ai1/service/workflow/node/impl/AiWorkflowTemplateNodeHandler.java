package cn.iocoder.yudao.module.ai1.service.workflow.node.impl;

import cn.iocoder.yudao.module.ai1.enums.workflow.AiWorkflowNodeTypeEnum;
import cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowGraphParser;
import cn.iocoder.yudao.module.ai1.service.workflow.node.AiWorkflowNodeContext;
import cn.iocoder.yudao.module.ai1.service.workflow.node.AiWorkflowNodeHandler;
import cn.iocoder.yudao.module.ai1.service.workflow.node.AiWorkflowNodeResult;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception0;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.WORKFLOW_EXECUTE_FAIL;

// TODO @AI：同别的 workflow handler
/**
 * AI 工作流「内容模板」节点处理器：只做变量替换，输出 {"output": 渲染结果}
 *
 * @author 芋道源码
 */
@Component
public class AiWorkflowTemplateNodeHandler implements AiWorkflowNodeHandler {

    /**
     * 输出字段
     */
    public static final String OUTPUT_KEY = "output";

    /**
     * 渲染结果最大长度（字符）
     */
    // TODO @AI：是不是不限制噢？！
    private static final int OUTPUT_MAX_LENGTH = 1024 * 1024;

    @Override
    public String getType() {
        return AiWorkflowNodeTypeEnum.TEMPLATE.getType();
    }

    @Override
    public Map<String, Object> buildInput(AiWorkflowNodeContext context) {
        Map<String, Object> input = new LinkedHashMap<>();
        input.put("template", context.node().config().getString("template"));
        return input;
    }

    @Override
    public AiWorkflowNodeResult execute(AiWorkflowNodeContext context, Map<String, Object> input) {
        String output = AiWorkflowGraphParser.render((String) input.get("template"), context.state());
        if (output.length() > OUTPUT_MAX_LENGTH) {
            throw exception0(WORKFLOW_EXECUTE_FAIL.getCode(), "渲染结果超过 " + OUTPUT_MAX_LENGTH + " 个字符");
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put(OUTPUT_KEY, output);
        return AiWorkflowNodeResult.of(result);
    }

}
