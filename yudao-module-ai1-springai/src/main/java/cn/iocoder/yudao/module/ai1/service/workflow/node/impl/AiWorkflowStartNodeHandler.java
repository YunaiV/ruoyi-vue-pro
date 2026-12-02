package cn.iocoder.yudao.module.ai1.service.workflow.node.impl;

import cn.iocoder.yudao.module.ai1.enums.workflow.AiWorkflowNodeTypeEnum;
import cn.iocoder.yudao.module.ai1.service.workflow.node.AiWorkflowNodeContext;
import cn.iocoder.yudao.module.ai1.service.workflow.node.AiWorkflowNodeHandler;
import cn.iocoder.yudao.module.ai1.service.workflow.node.AiWorkflowNodeResult;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception0;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.WORKFLOW_EXECUTE_FAIL;

// TODO @AI：同别的 workflow handler
/**
 * AI 工作流「开始」节点处理器：校验必填参数，输出即调用参数
 *
 * @author 芋道源码
 */
@Component
public class AiWorkflowStartNodeHandler implements AiWorkflowNodeHandler {

    @Override
    public String getType() {
        return AiWorkflowNodeTypeEnum.START.getType();
    }

    @Override
    public Map<String, Object> buildInput(AiWorkflowNodeContext context) {
        Map<String, Object> input = new LinkedHashMap<>();
        input.put("inputs", new LinkedHashMap<>(context.params()));
        return input;
    }

    @Override
    public AiWorkflowNodeResult execute(AiWorkflowNodeContext context, Map<String, Object> input) {
        Map<String, Object> params = context.params();
        JSONArray parameters = context.node().config().getJSONArray("parameters");
        if (parameters != null) {
            for (Object item : parameters) {
                if (item instanceof JSONObject parameter && parameter.getBooleanValue("required")
                        && params.get(parameter.getString("name")) == null) {
                    throw exception0(WORKFLOW_EXECUTE_FAIL.getCode(), "缺少必填参数(" + parameter.getString("name") + ")");
                }
            }
        }
        return AiWorkflowNodeResult.of(new LinkedHashMap<>(params));
    }

}
