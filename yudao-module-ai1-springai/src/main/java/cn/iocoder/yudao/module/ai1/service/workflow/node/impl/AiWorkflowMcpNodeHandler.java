package cn.iocoder.yudao.module.ai1.service.workflow.node.impl;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.ai1.dal.dataobject.mcp.AiMcpDO;
import cn.iocoder.yudao.module.ai1.enums.workflow.AiWorkflowNodeTypeEnum;
import cn.iocoder.yudao.module.ai1.service.mcp.AiMcpService;
import cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowRunGraph;
import cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowRunGraphValidator;
import cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowToolNodeParser;
import cn.iocoder.yudao.module.ai1.service.workflow.node.AiWorkflowNodeContext;
import cn.iocoder.yudao.module.ai1.service.workflow.node.AiWorkflowNodeHandler;
import cn.iocoder.yudao.module.ai1.service.workflow.node.AiWorkflowNodeResult;
import com.alibaba.fastjson2.JSONObject;
import io.modelcontextprotocol.spec.McpSchema;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception0;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.AGENT_RESOURCE_NOT_ACCESSIBLE;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.MCP_TOOL_NOT_CALLABLE;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.WORKFLOW_EXECUTE_FAIL;
import static cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowGraphParser.CONFIG_ARGUMENTS;
import static cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowGraphParser.CONFIG_MCP_ID;
import static cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowGraphParser.CONFIG_TIMEOUT_SECONDS;
import static cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowGraphParser.CONFIG_TOOL_NAME;
import static cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowGraphParser.OUTPUT_JSON;
import static cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowGraphParser.OUTPUT_TEXT;

/**
 * AI 工作流「MCP 工具」节点处理器：直接调用 MCP 服务的一个工具，不经过模型
 *
 * 配置：mcpId、toolName、arguments [{name, value}]、timeoutSeconds；
 * 输入快照：{"mcpId": MCP 编号, "toolName": 工具名称, "arguments": {入参名: 值}}；
 * 输出 {"text": 结果文本, "json": 结果是 JSON 对象、数组时的解析结果，否则为 null}
 *
 * 1. 按发起用户复核 MCP 可用（启用，且属于该用户或已公开），工具必须在 MCP 的允许清单内；没有发起用户时不允许使用；
 *    调用前需要用户确认的工具（confirmTools）节点失败，工作流里没有用户可以确认
 * 2. 文本入参按工具的入参 JSON Schema 转成数字、布尔、对象、数组
 * 3. 工具返回错误结果（isError）时节点失败
 * 4. 不重试：工具可能有副作用
 *
 * @author 芋道源码
 */
@Component
public class AiWorkflowMcpNodeHandler implements AiWorkflowNodeHandler {

    @Resource
    private AiMcpService mcpService;

    @Override
    public AiWorkflowNodeTypeEnum getType() {
        return AiWorkflowNodeTypeEnum.MCP;
    }

    @Override
    public Map<String, Object> buildInputs(AiWorkflowNodeContext context) {
        JSONObject config = context.getNode().getConfig();
        Map<String, Object> inputs = new LinkedHashMap<>();
        inputs.put(CONFIG_MCP_ID, config.getLong(CONFIG_MCP_ID));
        inputs.put(CONFIG_TOOL_NAME, config.getString(CONFIG_TOOL_NAME));
        inputs.put(CONFIG_ARGUMENTS, AiWorkflowToolNodeParser.buildArguments(config, context.getState()));
        return inputs;
    }

    @Override
    @SuppressWarnings("unchecked")
    public AiWorkflowNodeResult execute(AiWorkflowNodeContext context, Map<String, Object> inputs) {
        // 1.1 按发起用户复核 MCP 可用：没有发起用户时不允许使用
        Long mcpId = (Long) inputs.get(CONFIG_MCP_ID);
        String toolName = (String) inputs.get(CONFIG_TOOL_NAME);
        if (context.getUserId() == null) {
            throw exception(AGENT_RESOURCE_NOT_ACCESSIBLE, "MCP", mcpId);
        }
        mcpService.validateMcpListUsable(Collections.singleton(mcpId), context.getUserId());
        AiMcpDO mcp = mcpService.getMcp(mcpId);
        // 1.2 工具必须在允许清单内
        if (!CollUtil.contains(mcp.getAllowedTools(), toolName)) {
            throw exception(MCP_TOOL_NOT_CALLABLE, toolName, "工具不在允许清单内");
        }
        // 1.3 需要用户确认的工具不能执行：工作流里没有用户可以确认
        if (CollUtil.contains(mcp.getConfirmTools(), toolName)) {
            throw exception0(WORKFLOW_EXECUTE_FAIL.getCode(), "MCP 工具(" + toolName + ")调用前需要用户确认，不能在工作流里直接执行");
        }

        // 2. 入参：按工具的入参 Schema 转换类型；列举不到工具时不转换，由 MCP 服务自行校验
        McpSchema.Tool tool = CollUtil.findOne(mcpService.getMcpToolList(mcp), item -> toolName.equals(item.name()));
        Map<String, Object> arguments = AiWorkflowToolNodeParser.convertArguments((Map<String, Object>) inputs.get(CONFIG_ARGUMENTS),
                tool != null && tool.inputSchema() != null ? JsonUtils.toJsonString(tool.inputSchema()) : null);
        Map<String, Object> resultInputs = new LinkedHashMap<>(inputs);
        resultInputs.put(CONFIG_ARGUMENTS, arguments);

        // 3. 调用：工具返回错误结果时节点失败；连接等异常的失败信息统一脱敏
        String text;
        try {
            text = StrUtil.nullToEmpty(mcpService.callMcpToolOrThrow(mcp, toolName, arguments));
        } catch (ServiceException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            throw exception0(WORKFLOW_EXECUTE_FAIL.getCode(), "MCP 工具(" + toolName + ")调用失败：" + mcpService.describeMcpFailure(mcp, ex));
        }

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
                AiWorkflowRunGraphValidator.MCP_DEFAULT_TIMEOUT_SECONDS);
        return Math.min(Math.max(timeoutSeconds, 1), AiWorkflowRunGraphValidator.MCP_MAX_TIMEOUT_SECONDS);
    }

}
