package cn.iocoder.yudao.module.ai.service.workflow.graph;

import cn.hutool.core.util.StrUtil;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONException;
import com.alibaba.fastjson2.JSONObject;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception0;
import static cn.iocoder.yudao.module.ai.enums.ErrorCodeConstants.WORKFLOW_NODE_OUTPUT_INVALID;
import static cn.iocoder.yudao.module.ai.service.workflow.graph.AiWorkflowGraphParser.CONFIG_ENABLED;
import static cn.iocoder.yudao.module.ai.service.workflow.graph.AiWorkflowGraphParser.CONFIG_SCHEMA;
import static cn.iocoder.yudao.module.ai.service.workflow.graph.AiWorkflowGraphParser.CONFIG_STRUCTURED_OUTPUT;

/**
 * AI 工作流「大模型」「Agent」节点的结构化输出解析器
 *
 * 做法与模型、框架无关：把 JSON Schema 追加到系统提示词，要求模型只输出一个 JSON 对象；
 * 再从回复里取出 JSON 对象，按 Schema 顶层的 required、properties 的 type 检查，不符合时节点失败（可以配合节点的重试）
 *
 * @author 芋道源码
 */
public class AiWorkflowStructuredOutputParser {

    /**
     * JSON Schema 文本的长度上限
     */
    public static final int SCHEMA_MAX_LENGTH = 8000;

    /**
     * JSON Schema 关键字：类型
     */
    private static final String KEY_TYPE = "type";
    /**
     * JSON Schema 关键字：属性定义
     */
    private static final String KEY_PROPERTIES = "properties";
    /**
     * JSON Schema 关键字：必填属性
     */
    private static final String KEY_REQUIRED = "required";

    /**
     * JSON Schema 类型：对象
     */
    private static final String TYPE_OBJECT = "object";
    /**
     * JSON Schema 类型：数组
     */
    private static final String TYPE_ARRAY = "array";
    /**
     * JSON Schema 类型：字符串
     */
    private static final String TYPE_STRING = "string";
    /**
     * JSON Schema 类型：数字
     */
    private static final String TYPE_NUMBER = "number";
    /**
     * JSON Schema 类型：整数
     */
    private static final String TYPE_INTEGER = "integer";
    /**
     * JSON Schema 类型：布尔
     */
    private static final String TYPE_BOOLEAN = "boolean";
    /**
     * 属性支持检查的类型；其它取值（含缺省、数组写法）不检查
     */
    private static final List<String> TYPES = Arrays.asList(TYPE_OBJECT, TYPE_ARRAY, TYPE_STRING, TYPE_NUMBER,
            TYPE_INTEGER, TYPE_BOOLEAN);

    /**
     * 校验 JSON Schema：非空文本、长度不超限，顶层是 object 且至少定义一个属性，required 里的属性都已定义
     *
     * @param schema 配置里的 JSON Schema
     * @return 错误信息；通过时为 null
     */
    public static String validateSchema(Object schema) {
        if (!(schema instanceof String) || StrUtil.isBlank(((String) schema))) {
            return "不能为空";
        }
        String schemaText = (String) schema;
        if (schemaText.length() > SCHEMA_MAX_LENGTH) {
            return "最长 " + SCHEMA_MAX_LENGTH + " 个字符";
        }
        JSONObject schemaObj = parseObject(schemaText);
        if (schemaObj == null) {
            return "不是合法的 JSON 对象";
        }
        if (!TYPE_OBJECT.equals(schemaObj.get(KEY_TYPE))) {
            return "顶层的 type 必须是 object";
        }
        if (!(schemaObj.get(KEY_PROPERTIES) instanceof JSONObject) || ((JSONObject) schemaObj.get(KEY_PROPERTIES)).isEmpty()) {
            return "的 properties 至少需要一个属性";
        }
        JSONObject properties = (JSONObject) schemaObj.get(KEY_PROPERTIES);
        for (String name : properties.keySet()) {
            if (!(properties.get(name) instanceof JSONObject)) {
                return "的属性(" + name + ")必须是对象";
            }
        }
        Object required = schemaObj.get(KEY_REQUIRED);
        if (required == null) {
            return null;
        }
        if (!(required instanceof JSONArray)) {
            return "的 required 必须是数组";
        }
        JSONArray requiredNames = (JSONArray) required;
        for (Object name : requiredNames) {
            if (!(name instanceof String) || !properties.containsKey(name)) {
                return "的 required 里的属性(" + name + ")没有在 properties 定义";
            }
        }
        return null;
    }

    /**
     * @param config 节点配置
     * @return 开启结构化输出时的 JSON Schema 文本；没有开启时为 null
     */
    public static String getSchema(JSONObject config) {
        if (!(config.get(CONFIG_STRUCTURED_OUTPUT) instanceof JSONObject)
                || !Boolean.TRUE.equals(((JSONObject) config.get(CONFIG_STRUCTURED_OUTPUT)).get(CONFIG_ENABLED))) {
            return null;
        }
        JSONObject structuredOutput = (JSONObject) config.get(CONFIG_STRUCTURED_OUTPUT);
        return structuredOutput.getString(CONFIG_SCHEMA);
    }

    /**
     * 生成追加到系统提示词末尾的输出格式要求
     *
     * @param schema JSON Schema 文本
     * @return 输出格式要求
     */
    public static String buildInstruction(String schema) {
        return "# 输出格式\n"
                + "只输出一个 JSON 对象，不要输出任何解释，不要使用 Markdown 代码块。JSON 对象必须符合下面的 JSON Schema：\n"
                + schema.trim();
    }

    /**
     * 把输出格式要求追加到系统提示词
     *
     * @param systemPrompt 系统提示词，可以为空
     * @param schema       JSON Schema 文本；为 null 时原样返回系统提示词
     * @return 系统提示词
     */
    public static String appendInstruction(String systemPrompt, String schema) {
        if (schema == null) {
            return systemPrompt;
        }
        return StrUtil.isBlank(systemPrompt) ? buildInstruction(schema) : systemPrompt + "\n\n" + buildInstruction(schema);
    }

    /**
     * 从模型回复里解析出 JSON 对象，并按 JSON Schema 顶层的 required、properties 的 type 检查
     *
     * 不符合时抛出 WORKFLOW_NODE_OUTPUT_INVALID 业务异常：重新调用模型可能成功，执行器按节点配置的重试次数重试
     *
     * @param text   模型回复
     * @param schema JSON Schema 文本
     * @return JSON 对象
     */
    public static JSONObject parse(String text, String schema) {
        // 1. 取出 JSON 对象：容忍前后的说明文字、Markdown 代码块
        JSONObject result = extractObject(text);
        if (result == null) {
            throw exception0(WORKFLOW_NODE_OUTPUT_INVALID.getCode(), "模型回复不是 JSON 对象，无法按结构化输出解析："
                    + StrUtil.maxLength(StrUtil.nullToEmpty(text), 200));
        }
        // 2. 按 Schema 检查：必填属性存在，属性类型一致
        JSONObject schemaObj = parseObject(schema);
        if (schemaObj == null) {
            return result;
        }
        if (schemaObj.get(KEY_REQUIRED) instanceof JSONArray) {
            JSONArray requiredNames = (JSONArray) schemaObj.get(KEY_REQUIRED);
            for (Object name : requiredNames) {
                if (result.get(String.valueOf(name)) == null) {
                    throw exception0(WORKFLOW_NODE_OUTPUT_INVALID.getCode(), "结构化输出缺少必填属性(" + name + ")");
                }
            }
        }
        if (schemaObj.get(KEY_PROPERTIES) instanceof JSONObject) {
            JSONObject properties = (JSONObject) schemaObj.get(KEY_PROPERTIES);
            for (String name : properties.keySet()) {
                Object value = result.get(name);
                Object type = properties.get(name) instanceof JSONObject ? ((JSONObject) properties.get(name)).get(KEY_TYPE) : null;
                if (value != null && type instanceof String && TYPES.contains(((String) type)) && !isType(value, ((String) type))) {
                    String typeText = (String) type;
                    throw exception0(WORKFLOW_NODE_OUTPUT_INVALID.getCode(), "结构化输出的属性(" + name + ")应为 " + typeText);
                }
            }
        }
        return result;
    }

    /**
     * 从文本里取出 JSON 对象：整段是 JSON 对象时直接解析，否则取第一个 { 到最后一个 } 之间的内容
     *
     * @param text 文本
     * @return JSON 对象；取不出时为 null
     */
    public static JSONObject extractObject(String text) {
        if (StrUtil.isBlank(text)) {
            return null;
        }
        JSONObject result = parseObject(text.trim());
        if (result != null) {
            return result;
        }
        int begin = text.indexOf('{');
        int end = text.lastIndexOf('}');
        return begin >= 0 && end > begin ? parseObject(text.substring(begin, end + 1)) : null;
    }

    /**
     * @param text 文本
     * @return JSON 对象；不是 JSON 对象时为 null
     */
    private static JSONObject parseObject(String text) {
        if (!StrUtil.startWith(StrUtil.trim(text), '{')) {
            return null;
        }
        try {
            return JSON.parseObject(text);
        } catch (JSONException ex) {
            return null;
        }
    }

    /**
     * @param value 值，不为 null
     * @param type  JSON Schema 的类型
     * @return 值是否是该类型
     */
    private static boolean isType(Object value, String type) {
        switch (type) {
            case TYPE_OBJECT:
                return value instanceof JSONObject;
            case TYPE_ARRAY:
                return value instanceof JSONArray;
            case TYPE_STRING:
                return value instanceof String;
            case TYPE_NUMBER:
                return value instanceof Number;
            case TYPE_INTEGER:
                return value instanceof Number && new BigDecimal(((Number) value).toString()).stripTrailingZeros().scale() <= 0;
            case TYPE_BOOLEAN:
                return value instanceof Boolean;
            default:
                return true;
        }
    }

}
