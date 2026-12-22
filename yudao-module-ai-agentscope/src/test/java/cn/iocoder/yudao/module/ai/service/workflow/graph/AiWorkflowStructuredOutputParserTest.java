package cn.iocoder.yudao.module.ai.service.workflow.graph;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import com.alibaba.fastjson2.JSONObject;
import org.junit.jupiter.api.Test;

import static cn.iocoder.yudao.module.ai.enums.ErrorCodeConstants.WORKFLOW_NODE_OUTPUT_INVALID;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link AiWorkflowStructuredOutputParser} 的单元测试：Schema 校验、开关、提示词追加、回复解析与按 Schema 检查
 *
 * @author 芋道源码
 */
public class AiWorkflowStructuredOutputParserTest {

    private static final String SCHEMA = "{\"type\":\"object\",\"properties\":{\"city\":{\"type\":\"string\"},"
            + "\"days\":{\"type\":\"integer\"},\"tags\":{\"type\":\"array\"},\"extra\":{}},\"required\":[\"city\",\"days\"]}";

    @Test
    public void testValidateSchema() {
        assertNull(AiWorkflowStructuredOutputParser.validateSchema(SCHEMA));
        assertEquals("不能为空", AiWorkflowStructuredOutputParser.validateSchema(" "));
        assertEquals("不能为空", AiWorkflowStructuredOutputParser.validateSchema(new JSONObject()));
        assertEquals("不是合法的 JSON 对象", AiWorkflowStructuredOutputParser.validateSchema("[1]"));
        assertEquals("不是合法的 JSON 对象", AiWorkflowStructuredOutputParser.validateSchema("{\"type\":"));
        assertEquals("顶层的 type 必须是 object", AiWorkflowStructuredOutputParser.validateSchema("{\"type\":\"string\"}"));
        assertEquals("的属性(a)必须是对象", AiWorkflowStructuredOutputParser.validateSchema(
                "{\"type\":\"object\",\"properties\":{\"a\":\"string\"}}"));
        assertEquals("的 required 必须是数组", AiWorkflowStructuredOutputParser.validateSchema(
                "{\"type\":\"object\",\"properties\":{\"a\":{}},\"required\":\"a\"}"));
        assertEquals("最长 8000 个字符", AiWorkflowStructuredOutputParser.validateSchema("{" + StrUtil.repeat(" ", 8000) + "}"));
    }

    @Test
    public void testGetSchemaAndInstruction() {
        // 没有配置、没有开启：不启用
        assertNull(AiWorkflowStructuredOutputParser.getSchema(JSONObject.parseObject("{}")));
        assertNull(AiWorkflowStructuredOutputParser.getSchema(JSONObject.parseObject(
                "{\"structuredOutput\":{\"enabled\":false,\"schema\":\"{}\"}}")));
        // 开启：取 Schema
        JSONObject config = new JSONObject().fluentPut("structuredOutput",
                new JSONObject().fluentPut("enabled", true).fluentPut("schema", SCHEMA));
        assertEquals(SCHEMA, AiWorkflowStructuredOutputParser.getSchema(config));

        // 追加到系统提示词：没有 Schema 时原样返回；系统提示词为空时只有输出格式要求
        assertNull(AiWorkflowStructuredOutputParser.appendInstruction(null, null));
        assertEquals("你是助手", AiWorkflowStructuredOutputParser.appendInstruction("你是助手", null));
        String instruction = AiWorkflowStructuredOutputParser.appendInstruction(null, SCHEMA);
        assertTrue(instruction.startsWith("# 输出格式\n") && instruction.endsWith(SCHEMA), instruction);
        assertEquals("你是助手\n\n" + instruction, AiWorkflowStructuredOutputParser.appendInstruction("你是助手", SCHEMA));
    }

    @Test
    public void testParse() {
        // 整段是 JSON
        JSONObject result = AiWorkflowStructuredOutputParser.parse("{\"city\":\"杭州\",\"days\":3,\"tags\":[\"西湖\"],\"extra\":1}", SCHEMA);
        assertEquals("杭州", result.getString("city"));
        assertEquals(3, result.getIntValue("days"));
        // 带 Markdown 代码块、前后说明
        result = AiWorkflowStructuredOutputParser.parse("好的，结果如下：\n```json\n{\"city\":\"上海\",\"days\":2.0}\n```\n以上。", SCHEMA);
        assertEquals("上海", result.getString("city"));

        // 不是 JSON 对象
        ServiceException exception = assertThrows(ServiceException.class,
                () -> AiWorkflowStructuredOutputParser.parse("杭州三日游", SCHEMA));
        assertEquals(WORKFLOW_NODE_OUTPUT_INVALID.getCode(), exception.getCode()); // 可重试的模型输出错误
        assertEquals("模型回复不是 JSON 对象，无法按结构化输出解析：杭州三日游", exception.getMessage());
        exception = assertThrows(ServiceException.class, () -> AiWorkflowStructuredOutputParser.parse(null, SCHEMA));
        assertEquals(WORKFLOW_NODE_OUTPUT_INVALID.getCode(), exception.getCode());
        assertEquals("模型回复不是 JSON 对象，无法按结构化输出解析：", exception.getMessage());
        // 缺少必填属性
        exception = assertThrows(ServiceException.class, () -> AiWorkflowStructuredOutputParser.parse("{\"city\":\"杭州\"}", SCHEMA));
        assertEquals(WORKFLOW_NODE_OUTPUT_INVALID.getCode(), exception.getCode());
        assertEquals("结构化输出缺少必填属性(days)", exception.getMessage());
        // 类型不一致：整数给了小数、数组给了文本
        exception = assertThrows(ServiceException.class,
                () -> AiWorkflowStructuredOutputParser.parse("{\"city\":\"杭州\",\"days\":2.5}", SCHEMA));
        assertEquals(WORKFLOW_NODE_OUTPUT_INVALID.getCode(), exception.getCode());
        assertEquals("结构化输出的属性(days)应为 integer", exception.getMessage());
        exception = assertThrows(ServiceException.class,
                () -> AiWorkflowStructuredOutputParser.parse("{\"city\":\"杭州\",\"days\":2,\"tags\":\"西湖\"}", SCHEMA));
        assertEquals("结构化输出的属性(tags)应为 array", exception.getMessage());
    }

}
