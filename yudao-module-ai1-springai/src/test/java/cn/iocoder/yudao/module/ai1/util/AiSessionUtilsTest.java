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
    public void testSanitizeToolInput() {
        // 调用：敏感字段、超长字符串、非法 JSON
        Map<String, Object> input = AiSessionUtils.sanitizeToolInput(
                "{\"query\":\"退款\",\"password\":\"123456\",\"long\":\"" + StrUtil.repeat("a", 300) + "\"}");
        // 断言：敏感字段打码，超长截断
        assertEquals("退款", input.get("query"));
        assertNotEquals("123456", input.get("password"));
        assertTrue(((String) input.get("long")).length() < 300);
        // 断言：非法 JSON 也返回对象
        assertNotNull(AiSessionUtils.sanitizeToolInput("not json"));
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

        // 调用，并断言：只拼接正文分块
        assertEquals("第一段\n\n第二段", AiSessionUtils.getText(Arrays.asList(reasoning, text1, tool, text2)));
        assertEquals("", AiSessionUtils.getText(null));
    }

}
