package cn.iocoder.yudao.module.ai1.service.workflow.node.impl;

import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.ai1.dal.dataobject.tool.AiToolDO;
import cn.iocoder.yudao.module.ai1.enums.workflow.AiWorkflowNodeTypeEnum;
import cn.iocoder.yudao.module.ai1.service.tool.AiToolService;
import cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowRunGraph;
import cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowRunGraphValidator;
import cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowToolNodeParser;
import cn.iocoder.yudao.module.ai1.service.workflow.node.AiWorkflowNodeContext;
import cn.iocoder.yudao.module.ai1.service.workflow.node.AiWorkflowNodeHandler;
import cn.iocoder.yudao.module.ai1.service.workflow.node.AiWorkflowNodeResult;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception0;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.AGENT_RESOURCE_NOT_ACCESSIBLE;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.WORKFLOW_EXECUTE_FAIL;
import static cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowGraphParser.CONFIG_ARGUMENTS;
import static cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowGraphParser.CONFIG_TIMEOUT_SECONDS;
import static cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowGraphParser.CONFIG_TOOL_ID;
import static cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowGraphParser.OUTPUT_JSON;
import static cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowGraphParser.OUTPUT_TEXT;

/**
 * AI 工作流「工具」节点处理器：直接执行工具管理里的一个工具（内置或自定义脚本），不经过模型
 *
 * 配置：toolId、arguments [{name, value}]、timeoutSeconds；
 * 输入快照：{"toolId": 工具编号, "arguments": {入参名: 值}}；
 * 输出 {"text": 结果文本, "json": 结果是 JSON 对象、数组时的解析结果，否则为 null}
 *
 * 1. 按发起用户复核工具可用（启用，且属于该用户或已公开）；没有发起用户时不允许使用
 * 2. 调用前需要用户确认的工具不能执行：节点没有确认通道，需要人工把关时在前面加「人工确认」节点，并改用不需要确认的工具
 * 3. 文本入参按工具的入参 JSON Schema 转成数字、布尔、对象、数组
 * 4. 不重试：工具可能有副作用
 *
 * @author 芋道源码
 */
@Component
public class AiWorkflowToolNodeHandler implements AiWorkflowNodeHandler {

    @Resource
    private AiToolService toolService;

    @Override
    public AiWorkflowNodeTypeEnum getType() {
        return AiWorkflowNodeTypeEnum.TOOL;
    }

    @Override
    public Map<String, Object> buildInputs(AiWorkflowNodeContext context) {
        Map<String, Object> inputs = new LinkedHashMap<>();
        inputs.put(CONFIG_TOOL_ID, context.getNode().getConfig().getLong(CONFIG_TOOL_ID));
        inputs.put(CONFIG_ARGUMENTS, AiWorkflowToolNodeParser.buildArguments(context.getNode().getConfig(), context.getState()));
        return inputs;
    }

    @Override
    @SuppressWarnings("unchecked")
    public AiWorkflowNodeResult execute(AiWorkflowNodeContext context, Map<String, Object> inputs) {
        // 1.1 按发起用户复核工具可用：没有发起用户时不允许使用
        Long toolId = (Long) inputs.get(CONFIG_TOOL_ID);
        if (context.getUserId() == null) {
            throw exception(AGENT_RESOURCE_NOT_ACCESSIBLE, "工具", toolId);
        }
        toolService.validateToolListUsable(Collections.singleton(toolId), context.getUserId());
        AiToolDO tool = toolService.getTool(toolId);
        // 1.2 需要用户确认的工具不能执行
        if (Boolean.TRUE.equals(tool.getNeedConfirm())) {
            throw exception0(WORKFLOW_EXECUTE_FAIL.getCode(), "工具(" + tool.getName() + ")调用前需要用户确认，不能在工作流里直接执行");
        }

        // 2. 入参：按工具的入参 Schema 转换类型
        Map<String, Object> arguments = AiWorkflowToolNodeParser.convertArguments(
                (Map<String, Object>) inputs.get(CONFIG_ARGUMENTS), tool.getInputSchema());
        Map<String, Object> resultInputs = new LinkedHashMap<>(inputs);
        resultInputs.put(CONFIG_ARGUMENTS, arguments);

        // 3. 执行
        String text = StrUtil.nullToEmpty(toolService.executeTool(tool, JsonUtils.toJsonString(arguments)));

        // 4. 输出
        Map<String, Object> outputs = new LinkedHashMap<>();
        outputs.put(OUTPUT_TEXT, text);
        outputs.put(OUTPUT_JSON, AiWorkflowToolNodeParser.parseJson(text));
        return new AiWorkflowNodeResult(resultInputs, outputs);
    }

    @Override
    public Integer getTimeoutSeconds(AiWorkflowRunGraph.Node node) {
        // 运行前已完整校验；这里再按同一上下界归一，避免绕过校验的配置放大超时
        int timeoutSeconds = ObjUtil.defaultIfNull(node.getConfig().getInteger(CONFIG_TIMEOUT_SECONDS),
                AiWorkflowRunGraphValidator.TOOL_DEFAULT_TIMEOUT_SECONDS);
        return Math.min(Math.max(timeoutSeconds, 1), AiWorkflowRunGraphValidator.TOOL_MAX_TIMEOUT_SECONDS);
    }

}
