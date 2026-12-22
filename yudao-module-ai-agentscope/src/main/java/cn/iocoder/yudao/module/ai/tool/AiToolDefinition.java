package cn.iocoder.yudao.module.ai.tool;

import lombok.Builder;
import lombok.Value;
import lombok.experimental.Accessors;

/**
 * AI 工具定义：对模型暴露的工具名、描述、入参 JSON Schema
 *
 * @param name        工具名
 * @param description 工具描述
 * @param inputSchema 入参 JSON Schema 的 JSON 字符串
 *
 * @author 芋道源码
 */
@Builder
@Value
@Accessors(fluent = true)
public class AiToolDefinition {

    String name;
    String description;
    String inputSchema;

}
