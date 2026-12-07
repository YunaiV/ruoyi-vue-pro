package cn.iocoder.yudao.module.report.service.ajreport.dataset;

import cn.iocoder.yudao.module.report.service.ajreport.dataset.bo.AjDataSetDefinitionBO;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link AjDataSetDefinitionUtils} 的单元测试类
 *
 * @author 芋道源码
 */
public class AjDataSetDefinitionUtilsTest {

    @Test
    public void testParseDataSetDefinitions_empty() throws IOException {
        // 内容为空或只有空白时是空列表；内容为 JSON 的 null 时是 null，由调用方区分处理
        assertTrue(AjDataSetDefinitionUtils.parseDataSetDefinitions(null).isEmpty());
        assertTrue(AjDataSetDefinitionUtils.parseDataSetDefinitions(new byte[0]).isEmpty());
        assertTrue(AjDataSetDefinitionUtils.parseDataSetDefinitions(bytes(" \n\t ")).isEmpty());
        assertNull(AjDataSetDefinitionUtils.parseDataSetDefinitions(bytes("null")));
    }

    @Test
    public void testParseDataSetDefinitions() throws IOException {
        // 文本逐字保留，多余的字段忽略
        List<AjDataSetDefinitionBO> definitions = AjDataSetDefinitionUtils.parseDataSetDefinitions(bytes(
                "[{\"code\":\"ds1\",\"query\":\"select '<b>' from t\",\"cacheTime\":60,\"unknown\":1}]"));
        assertEquals(1, definitions.size());
        assertEquals("ds1", definitions.get(0).getCode());
        assertEquals("select '<b>' from t", definitions.get(0).getQuery());
        assertEquals(60, definitions.get(0).getCacheTime());
    }

    @Test
    public void testParseDataSetDefinitions_invalid() {
        // 不是数组、元素不是对象、字符串字段给数字、整数字段给小数、末尾有多余内容时整体拒绝
        for (String json : new String[]{"{\"code\":\"ds1\"}", "[1]", "[{\"code\":1}]", "[{\"cacheTime\":1.5}]",
                "[{\"code\":\"ds1\"}] []", "[{\"code\":\"ds1\"}"}) {
            assertThrows(IOException.class, () -> AjDataSetDefinitionUtils.parseDataSetDefinitions(bytes(json)), json);
        }
    }

    private static byte[] bytes(String content) {
        return content.getBytes(StandardCharsets.UTF_8);
    }

}
