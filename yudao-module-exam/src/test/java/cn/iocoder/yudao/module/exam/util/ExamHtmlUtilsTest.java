package cn.iocoder.yudao.module.exam.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * {@link ExamHtmlUtils} 的单元测试
 *
 * @author 芋道源码
 */
public class ExamHtmlUtilsTest {

    @Test
    public void testFromText_escapeAndNormalizeNewlines() {
        // 准备参数
        String text = "a < b\r\nc\rd\ne";

        // 调用
        String html = ExamHtmlUtils.fromText(text);
        // 断言
        assertEquals("a &lt; b<br>c<br>d<br>e", html);
    }

    @Test
    public void testToText_nbspAndImageOnly() {
        // 调用，并断言：纯图带 &nbsp; 段落返回“[图片]”，纯 &nbsp; 返回空串
        assertEquals("[图片]", ExamHtmlUtils.toText("<p>&nbsp;<img src=\"https://example.com/1.png\"></p>"));
        assertEquals("[图片]", ExamHtmlUtils.toText("<p><img src=\"https://example.com/1.png\"></p><p>&nbsp;</p>"));
        assertEquals("", ExamHtmlUtils.toText("<p>&nbsp;</p>"));
        assertEquals("示例题干", ExamHtmlUtils.toText("<p>&nbsp;示例题干\u3000</p>"));
    }

    @Test
    public void testToCompareText_ignoreWhitespaceAndIncludeImageSrc() {
        // 调用，并断言
        assertEquals("abchttps://example.com/1.png",
                ExamHtmlUtils.toCompareText("<p> A B\tC </p><img src=\"https://example.com/1.png\">"));
        assertEquals("", ExamHtmlUtils.toCompareText("   "));
    }

}
