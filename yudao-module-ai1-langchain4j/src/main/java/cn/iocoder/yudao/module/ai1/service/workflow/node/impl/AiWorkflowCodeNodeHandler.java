package cn.iocoder.yudao.module.ai1.service.workflow.node.impl;

import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.ai1.enums.workflow.AiWorkflowNodeTypeEnum;
import cn.iocoder.yudao.module.ai1.framework.ai.config.YudaoAiProperties;
import cn.iocoder.yudao.module.ai1.framework.ai.core.script.javascript.AiJavaScriptExecutor;
import cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowGraphParser;
import cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowRunGraph;
import cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowRunGraphValidator;
import cn.iocoder.yudao.module.ai1.service.workflow.node.AiWorkflowNodeContext;
import cn.iocoder.yudao.module.ai1.service.workflow.node.AiWorkflowNodeHandler;
import cn.iocoder.yudao.module.ai1.service.workflow.node.AiWorkflowNodeResult;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception0;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.WORKFLOW_EXECUTE_FAIL;
import static cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowGraphParser.*;

/**
 * AI 工作流「JS 代码」节点处理器：由 {@link AiJavaScriptExecutor} 在 Rhino 中执行 function main(input)，只做 JSON 数据转换
 *
 * 配置：inputs（{name, value}，值整串只是一个引用时保留原始类型）、code、timeoutSeconds；
 * 输入快照：各输入变量的值；输出：main 返回的对象（字段由脚本决定）。
 * 不重试；超时、指令上限、栈深、返回值长度见 yudao.ai1.workflow.code 配置
 *
 * @author 芋道源码
 */
@Component
public class AiWorkflowCodeNodeHandler implements AiWorkflowNodeHandler {

    // TODO DONE @AI：这个可以放到 ai properties 里；另外，也检查下，还有什么其它的，适合也这么搞的；（默认超时、指令上限、栈深、返回值长度移到 yudao.ai1.workflow.code；
    //  Agent 的工具调用次数已在 yudao.ai1.session.tool；各节点的默认超时只是节点未填时的兜底，节点上可配置，未移）
    @Resource
    private YudaoAiProperties aiProperties;

    @Override
    public AiWorkflowNodeTypeEnum getType() {
        return AiWorkflowNodeTypeEnum.CODE;
    }

    @Override
    public Map<String, Object> buildInputs(AiWorkflowNodeContext context) {
        Map<String, Object> inputs = new LinkedHashMap<>();
        JSONArray items = context.getNode().getConfig().getJSONArray(CONFIG_INPUTS);
        if (items == null) {
            return inputs;
        }
        for (Object item : items) {
            if (item instanceof JSONObject) {
                JSONObject itemObj = (JSONObject) item;
                inputs.put(itemObj.getString(CONFIG_NAME),
                        AiWorkflowGraphParser.evaluate(itemObj.getString(CONFIG_VALUE), context.getState()));
            }
        }
        return inputs;
    }

    @Override
    public AiWorkflowNodeResult execute(AiWorkflowNodeContext context, Map<String, Object> inputs) {
        // 1. 执行：输入只以 JSON 文本传入；失败统一按工作流执行失败返回
        String code = context.getNode().getConfig().getString(CONFIG_CODE);
        YudaoAiProperties.Workflow.Code limits = aiProperties.getWorkflow().getCode();
        String result;
        try {
            result = AiJavaScriptExecutor.execute(code, JSON.toJSONString(inputs),
                    getTimeoutSeconds(context.getNode()) * 1000L,
                    limits.getMaxInstructions(), limits.getMaxStackDepth(), limits.getMaxResultLength());
        } catch (ServiceException ex) {
            throw exception0(WORKFLOW_EXECUTE_FAIL.getCode(), ex.getMessage());
        }

        // 2. 输出：必须是对象
        Object output = JSON.parse(result);
        if (!(output instanceof JSONObject)) {
            throw exception0(WORKFLOW_EXECUTE_FAIL.getCode(), "JS 代码的 main 必须返回对象，例如 return { result: ... }");
        }
        return AiWorkflowNodeResult.of((JSONObject) output);
    }

    @Override
    public Integer getTimeoutSeconds(AiWorkflowRunGraph.Node node) {
        // 运行前已完整校验；这里再按同一上下界归一，脚本的时间预算也取这个值
        int timeoutSeconds = ObjUtil.defaultIfNull(node.getConfig().getInteger(CONFIG_TIMEOUT_SECONDS),
                aiProperties.getWorkflow().getCode().getTimeoutSeconds());
        return Math.min(Math.max(timeoutSeconds, 1), AiWorkflowRunGraphValidator.CODE_MAX_TIMEOUT_SECONDS);
    }

}
