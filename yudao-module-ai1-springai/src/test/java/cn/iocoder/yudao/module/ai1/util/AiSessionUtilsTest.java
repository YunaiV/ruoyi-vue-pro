package cn.iocoder.yudao.module.ai1.util;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.ai1.dal.dataobject.session.AiSessionMessageDO;
import cn.iocoder.yudao.module.ai1.enums.session.AiSessionMessagePartTypeEnum;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link AiSessionUtils} 的单元测试类
 *
 * @author 芋道源码
 */
public class AiSessionUtilsTest {

    @Test
    public void testParseToolInput() {
        // 调用：普通字段、超长字符串、数字
        Map<String, Object> input = AiSessionUtils.parseToolInput(
                "{\"query\":\"退款\",\"long\":\"" + StrUtil.repeat("a", 300) + "\",\"limit\":5}");
        // 断言：普通字段、数字原样保留，超长字符串截断并以 ... 结尾
        assertEquals("退款", input.get("query"));
        assertEquals(5, input.get("limit"));
        assertEquals(StrUtil.repeat("a", AiSessionUtils.INPUT_STRING_MAX_LENGTH) + "...", input.get("long"));
        // 断言：非法 JSON 放在 _raw 中
        assertEquals("not json", AiSessionUtils.parseToolInput("not json").get("_raw"));
    }

    @Test
    @SuppressWarnings("unchecked")
    public void testParseToolInput_sensitive() {
        // 调用：敏感键、嵌套请求头、字符串里的 Bearer 令牌
        Map<String, Object> input = AiSessionUtils.parseToolInput("{\"query\":\"退款\",\"apiKey\":\"sk-123\","
                + "\"options\":{\"headers\":{\"X-Custom\":\"abc\"}},\"command\":\"curl -H 'Authorization: Bearer abc123'\"}");
        // 断言：凭据打码，普通字段原样保留
        assertEquals("退款", input.get("query"));
        assertEquals(AiSanitizerUtils.MASK, input.get("apiKey"));
        Map<String, Object> options = (Map<String, Object>) input.get("options");
        assertEquals(AiSanitizerUtils.MASK, ((Map<String, Object>) options.get("headers")).get("X-Custom"));
        assertFalse(((String) input.get("command")).contains("abc123"));
        // 断言：非法 JSON 的原文同样脱敏
        assertFalse(((String) AiSessionUtils.parseToolInput("token=abc123").get("_raw")).contains("abc123"));
    }

    @Test
    public void testGetText() {
        // 准备参数：思考、正文、工具、正文
        AiSessionMessageDO.Part reasoning = AiSessionMessageDO.Part.builder().id("p1")
                .type(AiSessionMessagePartTypeEnum.REASONING.getType()).text("思考").build();
        AiSessionMessageDO.Part text1 = AiSessionUtils.buildTextParts("第一段").get(0);
        AiSessionMessageDO.Part tool = AiSessionMessageDO.Part.builder().id("p3")
                .type(AiSessionMessagePartTypeEnum.TOOL.getType()).build();
        AiSessionMessageDO.Part text2 = AiSessionMessageDO.Part.builder().id("p4")
                .type(AiSessionMessagePartTypeEnum.TEXT.getType()).text("第二段").build();

        // 调用
        String result = AiSessionUtils.getText(Arrays.asList(reasoning, text1, tool, text2));
        // 断言：只拼接正文分块
        assertEquals("第一段\n\n第二段", result);
        assertEquals("", AiSessionUtils.getText(null));
    }

}
