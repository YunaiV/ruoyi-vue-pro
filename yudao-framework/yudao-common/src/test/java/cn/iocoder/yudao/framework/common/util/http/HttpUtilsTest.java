package cn.iocoder.yudao.framework.common.util.http;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link HttpUtils} 的单元测试
 */
public class HttpUtilsTest {

    @Test
    public void testIsHttpUrl() {
        // 调用，并断言：合法地址
        assertTrue(HttpUtils.isHttpUrl("http://www.iocoder.cn"));
        assertTrue(HttpUtils.isHttpUrl("https://www.iocoder.cn:8080/path?a=1&b=中文#top"));

        // 调用，并断言：为空、缺少主机、其它协议、相对地址
        assertFalse(HttpUtils.isHttpUrl(null));
        assertFalse(HttpUtils.isHttpUrl(""));
        assertFalse(HttpUtils.isHttpUrl("https://"));
        assertFalse(HttpUtils.isHttpUrl("ftp://www.iocoder.cn"));
        assertFalse(HttpUtils.isHttpUrl("javascript:alert(1)"));
        assertFalse(HttpUtils.isHttpUrl("/path"));

        // 调用，并断言：包含空白、引号、尖括号、反斜杠
        for (String text : new String[]{" ", "\n", "\"", "'", "<", ">", "\\"}) {
            assertFalse(HttpUtils.isHttpUrl("https://www.iocoder.cn/" + text), text);
        }
    }

    @Test
    public void testIsHttpOrRelativeUrl() {
        // 调用，并断言：合法地址
        assertTrue(HttpUtils.isHttpOrRelativeUrl("https://www.iocoder.cn/a.png"));
        assertTrue(HttpUtils.isHttpOrRelativeUrl("/"));
        assertTrue(HttpUtils.isHttpOrRelativeUrl("/admin-api/infra/file/a.png?v=1"));

        // 调用，并断言：为空、协议相对地址、伪协议、没有 / 开头的相对地址
        assertFalse(HttpUtils.isHttpOrRelativeUrl(null));
        assertFalse(HttpUtils.isHttpOrRelativeUrl(""));
        assertFalse(HttpUtils.isHttpOrRelativeUrl("//www.iocoder.cn/a.png"));
        assertFalse(HttpUtils.isHttpOrRelativeUrl("javascript:alert(1)"));
        assertFalse(HttpUtils.isHttpOrRelativeUrl("a.png"));

        // 调用，并断言：包含空白、引号、尖括号、反斜杠
        for (String text : new String[]{" ", "\n", "\"", "'", "<", ">", "\\"}) {
            assertFalse(HttpUtils.isHttpOrRelativeUrl("/a" + text), text);
        }
    }

    @Test
    public void testEncodeUrlPath() {
        // 准备参数
        String path = "avatar/中文 100%+文件.jpg";

        // 调用
        String result = HttpUtils.encodeUrlPath(path);
        // 断言
        assertEquals("avatar/%E4%B8%AD%E6%96%87%20100%25+%E6%96%87%E4%BB%B6.jpg", result);
    }

    @Test
    public void testDecodeUrlPath() {
        // 准备参数：+ 是路径字符，不应该按 query parameter 语义解码为空格
        String path = "avatar/%E4%B8%AD%E6%96%87%20100%25+%E6%96%87%E4%BB%B6.jpg";

        // 调用
        String result = HttpUtils.decodeUrlPath(path);
        // 断言
        assertEquals("avatar/中文 100%+文件.jpg", result);
    }

    @Test
    public void testRemoveUrlPathQueryAndFragment() {
        assertEquals("avatar/test.jpg", HttpUtils.removeUrlPathQueryAndFragment("avatar/test.jpg?token=1#preview"));
        assertEquals("avatar/test.jpg", HttpUtils.removeUrlPathQueryAndFragment("avatar/test.jpg#preview?token=1"));
    }

    @Test
    public void testReplaceUrlQuery_replace() {
        // 准备参数
        String url = "https://www.iocoder.cn/path?a=1&b=2";

        // 调用
        String result = HttpUtils.replaceUrlQuery(url, "a", "3");
        // 断言：被替换的 key 会移到末尾，原顺序的其它参数保留
        assertEquals("https://www.iocoder.cn/path?b=2&a=3", result);
    }

    @Test
    public void testReplaceUrlQuery_add() {
        // 准备参数
        String url = "https://www.iocoder.cn/path?a=1";

        // 调用
        String result = HttpUtils.replaceUrlQuery(url, "b", "2");
        // 断言
        assertEquals("https://www.iocoder.cn/path?a=1&b=2", result);
    }

    @Test
    public void testReplaceUrlQuery_noQuery() {
        // 准备参数：原 URL 没有 query
        String url = "https://www.iocoder.cn/path";

        // 调用
        String result = HttpUtils.replaceUrlQuery(url, "a", "1");
        // 断言
        assertEquals("https://www.iocoder.cn/path?a=1", result);
    }

    @Test
    public void testReplaceUrlQuery_emptyValue() {
        // 准备参数：value 为空字符串
        String url = "https://www.iocoder.cn/path?a=1";

        // 调用
        String result = HttpUtils.replaceUrlQuery(url, "a", "");
        // 断言：保留 key，value 为空
        assertEquals("https://www.iocoder.cn/path?a=", result);
    }

}
