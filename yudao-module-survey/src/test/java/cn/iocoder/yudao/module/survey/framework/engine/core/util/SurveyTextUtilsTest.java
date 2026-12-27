package cn.iocoder.yudao.module.survey.framework.engine.core.util;

import cn.hutool.core.util.StrUtil;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link SurveyTextUtils} 的单元测试类
 *
 * @author 芋道源码
 */
public class SurveyTextUtilsTest {

    @Test
    public void testTruncate() {
        // 调用，并断言
        assertNull(SurveyTextUtils.truncate(null, 2));
        assertEquals("", SurveyTextUtils.truncate("", 2));
        assertEquals("问卷", SurveyTextUtils.truncate("问卷", 2));
        assertEquals("问😀…", SurveyTextUtils.truncate("问😀卷", 2));
    }

    @Test
    public void testTrimBlank() {
        // 调用，并断言：只去首尾的空白字符，其它控制字符保留
        assertEquals("a \t b", SurveyTextUtils.trimBlank(" \t\n\r\f\u000B\u00A0\u3000a \t b\u3000\u00A0 "));
        assertEquals("\u200Ba", SurveyTextUtils.trimBlank("\u200Ba"));
        assertEquals("", SurveyTextUtils.trimBlank(" \u3000 "));
        assertEquals("", SurveyTextUtils.trimBlank(""));
    }

    @Test
    public void testStripTags() {
        // 调用，并断言：标签与注释
        assertEquals("问卷标题", SurveyTextUtils.stripTags("<p class=\"a\">问卷<!-- <b> -->标题</p><br/>"));
        assertEquals("ab", SurveyTextUtils.stripTags("a<!-- 1 -->b<i>"));

        // 调用，并断言：去掉注释后重新组成的标签
        assertEquals("a", SurveyTextUtils.stripTags("<b<!-- x -->>a"));

        // 调用，并断言：不是标签，或没有闭合
        assertEquals("1 < 2 > 0", SurveyTextUtils.stripTags("1 < 2 > 0"));
        assertEquals("<<3></>", SurveyTextUtils.stripTags("<<3></>"));
        assertEquals("a<!-- b", SurveyTextUtils.stripTags("a<!-- b"));
        assertEquals("a<b", SurveyTextUtils.stripTags("a<b"));
        assertEquals("a<", SurveyTextUtils.stripTags("a<"));
    }

    @Test
    public void testStripTags_longText() {
        // 准备参数：大量没有闭合的标签、注释与中间的空白
        String tags = StrUtil.repeat("<a", 50000);
        String comments = StrUtil.repeat("<!--", 50000);
        String blanks = "a" + StrUtil.repeat(' ', 50000) + "b";

        // 调用，并断言
        assertTimeoutPreemptively(Duration.ofSeconds(1), () -> {
            assertEquals(tags, SurveyTextUtils.stripTags(tags));
            assertEquals(comments, SurveyTextUtils.stripTags(comments));
            assertEquals(blanks, SurveyTextUtils.trimBlank(blanks));
        });
    }

    @Test
    public void testToPlainText_entity() {
        // 调用，并断言
        assertEquals("<A>&😀", SurveyTextUtils.toPlainText("&lt;&#65;&gt;&amp;&#x1F600;&nbsp;"));

        // 调用，并断言：代理码位与超出范围的码位保留原文
        assertEquals("&#xD800;&#57343;&#0;&#x110000;", SurveyTextUtils.toPlainText("&#xD800;&#57343;&#0;&#x110000;"));
        assertEquals("\uD7FF\uE000", SurveyTextUtils.toPlainText("&#xD7FF;&#xE000;"));
    }

    @Test
    public void testEscapeHtml() {
        // 准备参数
        String text = "<a href=\"x\">It's & 'b'</a>";

        // 调用，并断言
        String html = SurveyTextUtils.escapeHtml(text);
        assertEquals("&lt;a href=&quot;x&quot;&gt;It&#039;s &amp; &#039;b&#039;&lt;/a&gt;", html);
        assertEquals(text, SurveyTextUtils.toPlainText(html));
    }

}
