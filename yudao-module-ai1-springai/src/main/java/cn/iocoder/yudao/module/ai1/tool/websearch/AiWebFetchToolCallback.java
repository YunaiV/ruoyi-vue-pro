package cn.iocoder.yudao.module.ai1.tool.websearch;

import cn.hutool.core.map.MapUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.ai1.tool.AiToolContext;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;

import java.util.Map;

/**
 * web_fetch 工具回调：解析入参 url，交给 {@link AiWebSearchToolProvider#fetch} 读取网页
 *
 * 只在联网搜索客户端支持读取网页时，由 {@link AiWebSearchToolProvider} 提供
 *
 * @author 芋道源码
 */
@RequiredArgsConstructor
public class AiWebFetchToolCallback implements ToolCallback {

    private static final String INPUT_SCHEMA = "{\n"
            + "  \"type\": \"object\",\n"
            + "  \"properties\": {\n"
            + "    \"url\": { \"type\": \"string\", \"description\": \"网页地址，必须是 http 或 https 开头的完整地址\" }\n"
            + "  },\n"
            + "  \"required\": [\"url\"]\n"
            + "}";

    private static final ToolDefinition TOOL_DEFINITION = ToolDefinition.builder().name(AiWebSearchToolProvider.FETCH_NAME)
            .description("读取指定网址的网页正文（只读，正文过长时截断）。用户给出网址，或需要查看某个搜索结果的完整内容时调用；"
                    + "读取后围绕用户的问题提取信息。")
            .inputSchema(INPUT_SCHEMA).build();

    /**
     * 联网搜索工具提供者：读取网页、登记引用、组装结果
     */
    private final AiWebSearchToolProvider provider;
    /**
     * 本轮回复的工具上下文：用于登记网页引用
     */
    private final AiToolContext context;

    @Override
    public ToolDefinition getToolDefinition() {
        return TOOL_DEFINITION;
    }

    @Override
    public String call(String toolInput, ToolContext toolContext) {
        return call(toolInput);
    }

    @Override
    public String call(String toolInput) {
        Map<String, Object> args = JsonUtils.parseMap(toolInput);
        return provider.fetch(context, args != null ? MapUtil.getStr(args, "url") : null);
    }

}
