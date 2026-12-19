package cn.iocoder.yudao.module.ai1.tool.mcp;

import cn.iocoder.yudao.module.ai1.tool.AiHarnessNativeTool;
import cn.iocoder.yudao.module.ai1.tool.AiToolContext;
import io.agentscope.core.tool.AgentTool;
import io.agentscope.core.tool.search.KeywordToolSearchStrategy;
import io.agentscope.core.tool.search.ToolSearchTool;

import java.util.Map;

/**
 * 原生工具检索 tool_search：MCP 工具达到阈值、登记为延迟加载时由 HarnessAgent 提供（ToolSearchMiddleware），
 * 调用按切换前的 mcp_tool_search 名称与标题落库展示
 *
 * 只检索本次请求已装配的工具（已按会话用户过滤），不执行任何工具；检索到的 MCP 工具执行时仍逐次复查授权
 *
 * @author 芋道源码
 */
public class AiMcpToolSearchNativeTool implements AiHarnessNativeTool {

    public static final AiMcpToolSearchNativeTool INSTANCE = new AiMcpToolSearchNativeTool();

    /**
     * 原生 tool_search 的定义：与 HarnessAgent 注册的同一实现，名称、描述、入参结构随请求发给模型，用于估算工具定义的占用
     */
    public static final AgentTool DEFINITION = new ToolSearchTool(new KeywordToolSearchStrategy());

    @Override
    public String getName() {
        return ToolSearchTool.NAME;
    }

    @Override
    public String getDisplayName() {
        return AiMcpToolProvider.NAME_TOOL_SEARCH;
    }

    @Override
    public String getTitle() {
        return AiMcpToolProvider.TITLE_TOOL_SEARCH;
    }

    @Override
    public void beforeCall(Map<String, Object> input, AiToolContext context) {
        // 只读检索已装配的工具，无需额外复核
    }

}
