package cn.iocoder.yudao.module.ai.service.knowledge.index.splitter;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link RegexChunkSplitter} 的单元测试：匹配位置开新段、保留匹配文字；Java 正则语法、零长度匹配不切分；校验长度、语法、空匹配、段数
 *
 * @author 芋道源码
 */
public class RegexChunkSplitterTest {

    @Test
    public void testSplit_keepMatchedText() {
        String text = "前言\n# 第一章\n内容一\n# 第二章\n内容二";
        List<String> pieces = RegexChunkSplitter.split(text, "(?m)^# ");
        // 匹配位置作为新段开头，标题不丢；开头没有匹配的前言单独成段
        assertEquals(List.of("前言", "# 第一章\n内容一", "# 第二章\n内容二"), pieces);
    }

    @Test
    public void testSplit_noMatch() {
        assertEquals(List.of("没有标题的文本"), RegexChunkSplitter.split("没有标题的文本", "(?m)^# "));
    }

    @Test
    public void testSplit_startsWithMatch() {
        List<String> pieces = RegexChunkSplitter.split("第1条 甲\n第2条 乙", "第\\d+条");
        assertEquals(List.of("第1条 甲", "第2条 乙"), pieces);
    }

    @Test
    public void testSplit_javaRegexSyntax() {
        // 后行断言 + 消耗字符：匹配到的“第N条”作为新段开头
        assertEquals(List.of("总则", "第1条 甲", "第2条 乙"),
                RegexChunkSplitter.split("总则\n第1条 甲\n第2条 乙", "(?<=\n)第\\d+条"));
        // 反向引用：成对的 ** 包裹的要点
        assertEquals(List.of("前言", "**要点一** 内容一", "**要点二** 内容二"),
                RegexChunkSplitter.split("前言\n**要点一** 内容一\n**要点二** 内容二", "(\\*\\*)[^*]+\\1"));
    }

    @Test
    public void testSplit_zeroLengthMatchIgnored() {
        String text = "前言\n# 第一章\n内容一";
        // 纯先行断言：能通过校验，但匹配不消耗字符，不作为切分点
        assertNull(RegexChunkSplitter.validate("(?m)(?=^# )"));
        assertEquals(List.of(text), RegexChunkSplitter.split(text, "(?m)(?=^# )"));
        // 断言 + 消耗字符：成为切分点
        assertEquals(List.of("前言", "# 第一章\n内容一"), RegexChunkSplitter.split(text, "(?m)^#(?= )"));
    }

    @Test
    public void testValidate() {
        assertNull(RegexChunkSplitter.validate("(?m)^#{1,3} "));
        // 空值、过长
        assertNotNull(RegexChunkSplitter.validate(""));
        assertNotNull(RegexChunkSplitter.validate("a".repeat(RegexChunkSplitter.MAX_REGEX_LENGTH + 1)));
        assertNull(RegexChunkSplitter.validate("a".repeat(RegexChunkSplitter.MAX_REGEX_LENGTH)));
        // 语法错误
        assertNotNull(RegexChunkSplitter.validate("(abc"));
        assertNotNull(RegexChunkSplitter.validate("[a-"));
        // 反向引用、前后断言：Java 正则支持
        assertNull(RegexChunkSplitter.validate("(a)\\1"));
        assertNull(RegexChunkSplitter.validate("(?=a)b"));
        assertNull(RegexChunkSplitter.validate("(?<!a)b"));
        // 能匹配空字符串
        assertNotNull(RegexChunkSplitter.validate("a*"));
        assertNotNull(RegexChunkSplitter.validate("^"));
    }

    @Test
    public void testSplit_invalidRegexThrows() {
        assertThrows(IllegalArgumentException.class, () -> RegexChunkSplitter.split("abc", "(abc"));
    }

    @Test
    public void testSplit_tooManyPieces() {
        String text = "x\n".repeat(RegexChunkSplitter.MAX_PIECE_COUNT + 10);
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, () -> RegexChunkSplitter.split(text, "x"));
        assertTrue(ex.getMessage().contains(String.valueOf(RegexChunkSplitter.MAX_PIECE_COUNT)));
    }

}
