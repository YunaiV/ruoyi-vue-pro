package cn.iocoder.yudao.module.ai.hook.builtin;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.ai.hook.AiAgentHook;
import cn.iocoder.yudao.module.ai.hook.AiHookContext;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * 内置 Hook：把模型执行、工具调用记录到服务日志，便于排查某个 Agent 的执行过程
 *
 * 只记录长度与工具名，不记录用户输入、回复、工具入参与结果的内容
 *
 * @author 芋道源码
 */
@Component
@Slf4j
public class AiLogAgentHook implements AiAgentHook {

    @Override
    public String getDescription() {
        return "把模型执行、工具调用记录到服务日志（只记录工具名与内容长度）";
    }

    @Override
    public void beforeModel(AiHookContext context) {
        log.info("[beforeModel][Agent({}) 会话({}) 助手消息({}) 系统指令字数({}) 用户输入字数({})]", context.getAgentId(),
                context.getSessionId(), context.getMessageId(), StrUtil.length(context.getSystemPrompt()),
                StrUtil.length(context.getUserText()));
    }

    @Override
    public void afterModel(AiHookContext context) {
        log.info("[afterModel][Agent({}) 会话({}) 助手消息({}) 回复字数({})]", context.getAgentId(),
                context.getSessionId(), context.getMessageId(), StrUtil.length(context.getResponseText()));
    }

    @Override
    public void beforeTool(AiHookContext context) {
        log.info("[beforeTool][Agent({}) 会话({}) 助手消息({}) 工具({}) 入参字数({})]", context.getAgentId(),
                context.getSessionId(), context.getMessageId(), context.getToolName(), StrUtil.length(context.getToolInput()));
    }

    @Override
    public void afterTool(AiHookContext context) {
        log.info("[afterTool][Agent({}) 会话({}) 助手消息({}) 工具({}) 结果字数({})]", context.getAgentId(),
                context.getSessionId(), context.getMessageId(), context.getToolName(), StrUtil.length(context.getToolResult()));
    }

}
