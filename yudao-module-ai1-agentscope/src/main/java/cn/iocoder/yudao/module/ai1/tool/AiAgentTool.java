package cn.iocoder.yudao.module.ai1.tool;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import com.fasterxml.jackson.core.type.TypeReference;
import io.agentscope.core.message.ToolResultBlock;
import io.agentscope.core.message.ToolUseBlock;
import io.agentscope.core.tool.AgentTool;
import io.agentscope.core.tool.ToolCallParam;
import reactor.core.publisher.Mono;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 平台自有工具的基类：把“工具定义 + 同步执行”适配为 AgentScope 的 {@link AgentTool}
 *
 * 1. 子类只提供 {@link #getToolDefinition()} 与 {@link #call(String)}，入参是模型给出的原始 JSON 字符串，返回值是发给模型的文本
 * 2. 工具在 AgentScope 的工具线程（boundedElastic）中同步执行，没有租户与登录上下文，所需信息从 {@link AiToolContext} 获取
 *
 * @author 芋道源码
 */
public abstract class AiAgentTool implements AgentTool {

    /**
     * 获得工具定义
     *
     * @return 工具定义
     */
    public abstract AiToolDefinition getToolDefinition();

    /**
     * 执行工具
     *
     * @param toolInput 模型给出的入参 JSON 字符串
     * @return 发给模型的结果文本
     */
    public abstract String call(String toolInput);

    @Override
    public String getName() {
        return getToolDefinition().name();
    }

    @Override
    public String getDescription() {
        return getToolDefinition().description();
    }

    @Override
    public Map<String, Object> getParameters() {
        return parseInputSchema(getToolDefinition().inputSchema());
    }

    @Override
    public boolean isTimeoutManaged() {
        // 工具自行控制超时（例如同步子 Agent、沙箱命令），不使用 AgentScope 默认的 5 分钟工具超时
        return true;
    }

    @Override
    public Mono<ToolResultBlock> callAsync(ToolCallParam param) {
        return Mono.fromCallable(() -> ToolResultBlock.text(StrUtil.nullToEmpty(call(getToolInput(param)))));
    }

    /**
     * 取模型给出的原始入参：优先用流式聚合的原始 JSON 字符串，没有时把入参 Map 序列化
     *
     * @param param 工具调用参数
     * @return 入参 JSON 字符串
     */
    public static String getToolInput(ToolCallParam param) {
        ToolUseBlock toolUse = param.getToolUseBlock();
        if (toolUse != null && StrUtil.isNotBlank(toolUse.getContent())) {
            return toolUse.getContent();
        }
        Map<String, Object> input = param.getInput() != null ? param.getInput()
                : toolUse != null ? toolUse.getInput() : null;
        return JsonUtils.toJsonString(input != null ? input : new LinkedHashMap<>());
    }

    /**
     * 把入参 JSON Schema 字符串解析为 Map；为空时返回没有参数的对象 schema
     *
     * @param inputSchema 入参 JSON Schema
     * @return schema Map
     */
    public static Map<String, Object> parseInputSchema(String inputSchema) {
        if (StrUtil.isBlank(inputSchema)) {
            Map<String, Object> schema = new LinkedHashMap<>();
            schema.put("type", "object");
            schema.put("properties", new LinkedHashMap<>());
            return schema;
        }
        return JsonUtils.parseObject(inputSchema, new TypeReference<LinkedHashMap<String, Object>>() {});
    }

}
