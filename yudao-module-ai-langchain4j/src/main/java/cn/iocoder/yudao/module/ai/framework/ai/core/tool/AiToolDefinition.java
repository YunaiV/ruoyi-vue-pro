package cn.iocoder.yudao.module.ai.framework.ai.core.tool;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import com.fasterxml.jackson.core.type.TypeReference;
import dev.langchain4j.agent.tool.ToolSpecification;
import dev.langchain4j.internal.JsonSchemaElementJsonUtils;
import dev.langchain4j.model.chat.request.json.JsonObjectSchema;
import dev.langchain4j.model.chat.request.json.JsonSchemaElement;
import lombok.Value;
import lombok.experimental.Accessors;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * AI 工具定义：名称、描述、入参的 JSON Schema
 *
 * @param name        工具名
 * @param description 工具描述
 * @param inputSchema 入参的 JSON Schema，JSON 字符串
 *
 * @author 芋道源码
 */
@Value
@Accessors(fluent = true)
public class AiToolDefinition {

    /**
     * 没有入参时使用的 JSON Schema
     */
    private static final String EMPTY_INPUT_SCHEMA = "{\"type\":\"object\",\"properties\":{}}";

    String name;
    String description;
    String inputSchema;

    public AiToolDefinition(String name, String description, String inputSchema) {
        if (StrUtil.isBlank(name)) {
            throw new IllegalArgumentException("工具名不能为空");
        }
        this.name = name;
        this.description = description;
        this.inputSchema = StrUtil.blankToDefault(inputSchema, EMPTY_INPUT_SCHEMA);
    }

    public static Builder builder() {
        return new Builder();
    }

    /**
     * 转换为 LangChain4j 的工具规格
     *
     * 入参 Schema 的根节点必须是 object：properties 逐个转换，LangChain4j 强类型表达不了的属性原样透传（JsonRawSchema）；
     * 根节点上强类型表达不了的键（例如 $schema）不发送
     *
     * @return 工具规格
     */
    @SuppressWarnings("unchecked")
    public ToolSpecification toToolSpecification() {
        Map<String, Object> schema = JsonUtils.parseObject(inputSchema, new TypeReference<LinkedHashMap<String, Object>>() {});
        JsonObjectSchema.Builder parameters = JsonObjectSchema.builder();
        if (schema != null) {
            Object description = schema.get("description");
            if (description instanceof String) {
                parameters.description((String) description);
            }
            Object properties = schema.get("properties");
            if (properties instanceof Map) {
                Map<String, JsonSchemaElement> elements = new LinkedHashMap<>();
                ((Map<String, Object>) properties).forEach((key, value) -> {
                    if (value instanceof Map) {
                        elements.put(key, JsonSchemaElementJsonUtils.fromMap((Map<String, Object>) value));
                    }
                });
                parameters.addProperties(elements);
            }
            Object required = schema.get("required");
            if (required instanceof List) {
                List<String> names = new ArrayList<>();
                ((List<Object>) required).forEach(item -> names.add(String.valueOf(item)));
                parameters.required(names);
            }
            Object additionalProperties = schema.get("additionalProperties");
            if (additionalProperties instanceof Boolean) {
                parameters.additionalProperties((Boolean) additionalProperties);
            }
            Object definitions = schema.get("$defs");
            if (definitions instanceof Map) {
                Map<String, JsonSchemaElement> elements = new LinkedHashMap<>();
                ((Map<String, Object>) definitions).forEach((key, value) -> {
                    if (value instanceof Map) {
                        elements.put(key, JsonSchemaElementJsonUtils.fromMap((Map<String, Object>) value));
                    }
                });
                parameters.definitions(elements);
            }
        }
        return ToolSpecification.builder().name(name).description(description).parameters(parameters.build()).build();
    }

    /**
     * 工具定义的构建器
     */
    public static class Builder {

        private String name;
        private String description;
        private String inputSchema;

        public Builder name(String name) {
            this.name = name;
            return this;
        }

        public Builder description(String description) {
            this.description = description;
            return this;
        }

        public Builder inputSchema(String inputSchema) {
            this.inputSchema = inputSchema;
            return this;
        }

        public AiToolDefinition build() {
            return new AiToolDefinition(name, description, inputSchema);
        }

    }

}
