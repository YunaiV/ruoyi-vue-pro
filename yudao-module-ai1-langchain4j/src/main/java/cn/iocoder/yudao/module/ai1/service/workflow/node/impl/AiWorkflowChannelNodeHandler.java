package cn.iocoder.yudao.module.ai1.service.workflow.node.impl;

import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.ai1.enums.workflow.AiWorkflowNodeTypeEnum;
import cn.iocoder.yudao.module.ai1.service.channel.AiChannelService;
import cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowGraphParser;
import cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowRunGraph;
import cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowRunGraphValidator;
import cn.iocoder.yudao.module.ai1.service.workflow.node.AiWorkflowNodeContext;
import cn.iocoder.yudao.module.ai1.service.workflow.node.AiWorkflowNodeHandler;
import cn.iocoder.yudao.module.ai1.service.workflow.node.AiWorkflowNodeResult;
import com.alibaba.fastjson2.JSONObject;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception0;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.CHANNEL_NOT_EXISTS;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.WORKFLOW_EXECUTE_FAIL;
import static cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowGraphParser.CONFIG_CHANNEL_ID;
import static cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowGraphParser.CONFIG_CONTENT;
import static cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowGraphParser.CONFIG_TIMEOUT_SECONDS;
import static cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowGraphParser.CONFIG_TITLE;
import static cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowGraphParser.OUTPUT_SUCCESS;
import static cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowGraphParser.render;

/**
 * AI 工作流「消息推送」节点处理器：往消息渠道（飞书、钉钉、企业微信、邮件等）推送一条消息
 *
 * 配置：channelId、title、content、timeoutSeconds；
 * 输入快照：{"channelId": 渠道编号, "title": 渲染后的标题, "content": 渲染后的内容}；
 * 输出 {"success": true}；推送失败时节点失败
 *
 * 1. 渠道按发起用户校验：必须是发起用户自己的、已启用的渠道；没有发起用户时不允许使用
 * 2. 不重试：重复推送会打扰接收人
 *
 * @author 芋道源码
 */
@Component
public class AiWorkflowChannelNodeHandler implements AiWorkflowNodeHandler {

    @Resource
    private AiChannelService channelService;

    @Override
    public AiWorkflowNodeTypeEnum getType() {
        return AiWorkflowNodeTypeEnum.CHANNEL;
    }

    @Override
    public Map<String, Object> buildInputs(AiWorkflowNodeContext context) {
        JSONObject config = context.getNode().getConfig();
        Map<String, Object> inputs = new LinkedHashMap<>();
        inputs.put(CONFIG_CHANNEL_ID, config.getLong(CONFIG_CHANNEL_ID));
        inputs.put(CONFIG_TITLE, StrUtil.emptyToNull(AiWorkflowGraphParser.render(config.getString(CONFIG_TITLE), context.getState())));
        inputs.put(CONFIG_CONTENT, AiWorkflowGraphParser.render(config.getString(CONFIG_CONTENT), context.getState()));
        return inputs;
    }

    @Override
    public AiWorkflowNodeResult execute(AiWorkflowNodeContext context, Map<String, Object> inputs) {
        String content = (String) inputs.get(CONFIG_CONTENT);
        if (StrUtil.isBlank(content)) {
            throw exception0(WORKFLOW_EXECUTE_FAIL.getCode(), "消息内容渲染后为空");
        }
        // 1. 没有发起用户时不允许使用
        if (context.getUserId() == null) {
            throw exception(CHANNEL_NOT_EXISTS);
        }

        // 2. 推送：渠道不存在、不属于发起用户、已停用、推送失败时抛出业务异常
        channelService.sendChannelMessage((Long) inputs.get(CONFIG_CHANNEL_ID), context.getUserId(),
                (String) inputs.get(CONFIG_TITLE), content);

        // 3. 输出
        Map<String, Object> outputs = new LinkedHashMap<>();
        outputs.put(OUTPUT_SUCCESS, true);
        return AiWorkflowNodeResult.of(outputs);
    }

    @Override
    public Integer getTimeoutSeconds(AiWorkflowRunGraph.Node node) {
        // 运行前已完整校验；这里再按同一上下界归一，避免绕过校验的配置放大超时
        int timeoutSeconds = ObjUtil.defaultIfNull(node.getConfig().getInteger(CONFIG_TIMEOUT_SECONDS),
                AiWorkflowRunGraphValidator.CHANNEL_DEFAULT_TIMEOUT_SECONDS);
        return Math.min(Math.max(timeoutSeconds, 1), AiWorkflowRunGraphValidator.CHANNEL_MAX_TIMEOUT_SECONDS);
    }

}
