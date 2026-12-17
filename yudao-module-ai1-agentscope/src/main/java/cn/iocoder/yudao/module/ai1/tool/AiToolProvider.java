package cn.iocoder.yudao.module.ai1.tool;

import io.agentscope.core.tool.AgentTool;

import java.util.List;

/**
 * AI 工具提供方：按 Agent 绑定与会话用户，返回本次回复可用的工具
 *
 * 1. 运行时只依赖本接口装配工具，不直接调用具体的工具实现，便于 Skills、MCP、知识库、联网各自演进
 * 2. 每个提供方在调用时需要按会话用户复核资源可用性（下架、停用、无权时跳过），不能只依赖保存时的校验
 * 3. 返回 AgentScope 的 {@link AgentTool}，由运行时注册到本次回复的 Toolkit
 *
 * @author 芋道源码
 */
public interface AiToolProvider {

    /**
     * 获得本次回复的工具
     *
     * @param context 工具上下文
     * @return 工具列表；不可用时返回空列表，不抛出异常
     */
    List<AgentTool> getToolCallbacks(AiToolContext context);

    /**
     * 获得追加到系统指令末尾的说明，例如说可用技能清单
     *
     * @param context       工具上下文
     * @param toolCallbacks 本提供方返回的工具
     * @return 系统指令片段；为空时不追加
     */
    default String getSystemPrompt(AiToolContext context, List<AgentTool> toolCallbacks) {
        return null;
    }

}
