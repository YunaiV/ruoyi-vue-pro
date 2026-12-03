package cn.iocoder.yudao.module.ai1.service.workflow.node.impl;

import cn.hutool.core.util.StrUtil;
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
import static cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowGraphParser.CONFIG_NAME;
import static cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowGraphParser.CONFIG_PARAMETERS;
import static cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowGraphParser.CONFIG_REQUIRED;

/**
 * AI 工作流「开始」节点处理器：校验必填参数，输出即调用参数
 *
 * 配置：parameters [{name, required}]；输入快照 {"inputs": 调用参数}；输出：调用参数，后续节点按参数名引用。
 * 参数名以去掉首尾空格后的为准，与校验、前端提交的参数名一致
 *
 * @author 芋道源码
 */
@Component
public class AiWorkflowStartNodeHandler implements AiWorkflowNodeHandler {

    @Override
    public AiWorkflowNodeTypeEnum getType() {
        return AiWorkflowNodeTypeEnum.START;
    }

    @Override
    public Map<String, Object> buildInputs(AiWorkflowNodeContext context) {
        Map<String, Object> inputs = new LinkedHashMap<>();
        inputs.put("inputs", new LinkedHashMap<>(context.getParams()));
        return inputs;
    }

    @Override
    public AiWorkflowNodeResult execute(AiWorkflowNodeContext context, Map<String, Object> inputs) {
        // 1. 校验必填参数
        Map<String, Object> params = context.getParams();
        JSONArray parameters = context.getNode().getConfig().getJSONArray(CONFIG_PARAMETERS);
        if (parameters != null) {
            for (Object item : parameters) {
                if (!(item instanceof JSONObject) || !((JSONObject) item).getBooleanValue(CONFIG_REQUIRED)) {
                    continue;
                }
                String name = StrUtil.trim(((JSONObject) item).getString(CONFIG_NAME));
                if (params.get(name) == null) {
                    throw exception0(WORKFLOW_EXECUTE_FAIL.getCode(), "缺少必填参数(" + name + ")");
                }
            }
        }
        // 2. 输出：调用参数
        return AiWorkflowNodeResult.of(new LinkedHashMap<>(params));
    }

}
