package cn.iocoder.yudao.module.ai1.service.workflow.node.impl;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowGraphParser;
import cn.iocoder.yudao.module.ai1.service.workflow.node.AiWorkflowNodeContext;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONException;
import com.alibaba.fastjson2.JSONObject;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception0;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.WORKFLOW_EXECUTE_FAIL;
import static cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowGraphParser.CONFIG_ARGUMENTS;
import static cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowGraphParser.CONFIG_NAME;
import static cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowGraphParser.CONFIG_VALUE;

// TODO @AI：如果共用 utils，可以放到 util 包，或者 graph？不然怕误解。。目前子包不太放utils；
/**
 * AI 工作流「MCP 工具」「工具」节点的公共逻辑：入参的求值与类型转换、结果的 JSON 解析
 *
 * @author 芋道源码
 */
class AiWorkflowToolNodeUtils {

    /**
     * 计算入参：配置 arguments [{name, value}]，value 整串只是一个引用时保留原始类型，否则为渲染后的文本
     *
     * @param context 节点上下文
     * @return 入参，key 为入参名
     */
    static Map<String, Object> buildArguments(AiWorkflowNodeContext context) {
        Map<String, Object> arguments = new LinkedHashMap<>();
        JSONArray items = context.getNode().getConfig().getJSONArray(CONFIG_ARGUMENTS);
        if (items == null) {
            return arguments;
        }
        for (Object item : items) {
            if (item instanceof JSONObject itemObj) {
                arguments.put(itemObj.getString(CONFIG_NAME),
                        AiWorkflowGraphParser.evaluate(itemObj.getString(CONFIG_VALUE), context.getState()));
            }
        }
        return arguments;
    }

    /**
     * 按工具的入参 JSON Schema 转换文本入参：属性的 type 为 number、integer、boolean、object、array 时，把文本转成对应类型；
     * 没有声明、已经是对应类型、Schema 不合法时保持原值
     *
     * @param arguments   入参
     * @param inputSchema 工具的入参 JSON Schema，可以为空
     * @return 转换后的入参
     */
    static Map<String, Object> convertArguments(Map<String, Object> arguments, String inputSchema) {
        JSONObject properties = parseProperties(inputSchema);
        if (properties == null) {
            return arguments;
        }
        Map<String, Object> result = new LinkedHashMap<>();
        arguments.forEach((name, value) -> {
            Object type = properties.get(name) instanceof JSONObject property ? property.get("type") : null;
            result.put(name, value instanceof String text && type instanceof String typeText
                    ? convertArgument(name, text, typeText) : value);
        });
        return result;
    }

    /**
     * @param inputSchema 入参 JSON Schema
     * @return Schema 的 properties；没有或不合法时为 null
     */
    private static JSONObject parseProperties(String inputSchema) {
        if (StrUtil.isBlank(inputSchema)) {
            return null;
        }
        try {
            return JSON.parseObject(inputSchema).getJSONObject("properties");
        } catch (JSONException | ClassCastException ex) {
            return null;
        }
    }

    /**
     * 把文本入参转成 Schema 声明的类型，转不了时节点失败
     */
    private static Object convertArgument(String name, String text, String type) {
        String trimmed = text.trim();
        try {
            switch (type) {
                case "number":
                    return new BigDecimal(trimmed);
                case "integer":
                    return new BigDecimal(trimmed).toBigIntegerExact().longValueExact();
                case "boolean":
                    if ("true".equals(trimmed) || "false".equals(trimmed)) {
                        return Boolean.valueOf(trimmed);
                    }
                    break;
                case "object":
                    if (trimmed.startsWith("{")) {
                        return JSON.parseObject(trimmed);
                    }
                    break;
                case "array":
                    if (trimmed.startsWith("[")) {
                        return JSON.parseArray(trimmed);
                    }
                    break;
                default:
                    return text;
            }
        } catch (JSONException | ArithmeticException | NumberFormatException ex) {
            // 统一按下面的错误处理
        }
        throw exception0(WORKFLOW_EXECUTE_FAIL.getCode(), "入参(" + name + ")应为 " + type + "，实际为("
                + StrUtil.maxLength(text, 50) + ")");
    }

    /**
     * @param text 工具返回的文本
     * @return 文本是 JSON 对象、数组时的解析结果；否则为 null
     */
    static Object parseJson(String text) {
        String trimmed = StrUtil.trim(text);
        if (StrUtil.isEmpty(trimmed) || (trimmed.charAt(0) != '{' && trimmed.charAt(0) != '[')) {
            return null;
        }
        try {
            return JSON.parse(trimmed);
        } catch (JSONException ex) {
            return null;
        }
    }

}
