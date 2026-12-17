package cn.iocoder.yudao.module.ai1.service.knowledge.index.splitter;

import cn.hutool.core.util.StrUtil;
import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link AiKnowledgeRegexChunkSplitter} 的单元测试：匹配位置开新段、保留匹配文字；Java 正则语法、零长度匹配不切分；校验长度、语法、空匹配、段数
 *
 * @author 芋道源码
 */
public class AiKnowledgeRegexChunkSplitterTest {

    @Test
    public void testSplit_keepMatchedText() {
        String text = "前言\n# 第一章\n内容一\n# 第二章\n内容二";
        List<String> pieces = AiKnowledgeRegexChunkSplitter.split(text, "(?m)^# ");
        // 匹配位置作为新段开头，标题不丢；开头没有匹配的前言单独成段
        assertEquals(ImmutableList.of("前言", "# 第一章\n内容一", "# 第二章\n内容二"), pieces);
    }

    @Test
    public void testSplit_noMatch() {
        assertEquals(ImmutableList.of("没有标题的文本"), AiKnowledgeRegexChunkSplitter.split("没有标题的文本", "(?m)^# "));
    }

    @Test
    public void testSplit_startsWithMatch() {
        List<String> pieces = AiKnowledgeRegexChunkSplitter.split("第1条 甲\n第2条 乙", "第\\d+条");
        assertEquals(ImmutableList.of("第1条 甲", "第2条 乙"), pieces);
    }

    @Test
    public void testSplit_javaRegexSyntax() {
        // 后行断言 + 消耗字符：匹配到的“第N条”作为新段开头
        assertEquals(ImmutableList.of("总则", "第1条 甲", "第2条 乙"),
                AiKnowledgeRegexChunkSplitter.split("总则\n第1条 甲\n第2条 乙", "(?<=\n)第\\d+条"));
        // 反向引用：成对的 ** 包裹的要点
        assertEquals(ImmutableList.of("前言", "**要点一** 内容一", "**要点二** 内容二"),
                AiKnowledgeRegexChunkSplitter.split("前言\n**要点一** 内容一\n**要点二** 内容二", "(\\*\\*)[^*]+\\1"));
    }

    @Test
    public void testSplit_zeroLengthMatchIgnored() {
        String text = "前言\n# 第一章\n内容一";
        // 纯先行断言：能通过校验，但匹配不消耗字符，不作为切分点
        assertNull(AiKnowledgeRegexChunkSplitter.validate("(?m)(?=^# )"));
        assertEquals(ImmutableList.of(text), AiKnowledgeRegexChunkSplitter.split(text, "(?m)(?=^# )"));
        // 断言 + 消耗字符：成为切分点
        assertEquals(ImmutableList.of("前言", "# 第一章\n内容一"), AiKnowledgeRegexChunkSplitter.split(text, "(?m)^#(?= )"));
    }

    @Test
    public void testValidate() {
        assertNull(AiKnowledgeRegexChunkSplitter.validate("(?m)^#{1,3} "));
        // 空值、过长
        assertNotNull(AiKnowledgeRegexChunkSplitter.validate(""));
        assertNotNull(AiKnowledgeRegexChunkSplitter.validate(StrUtil.repeat("a", AiKnowledgeRegexChunkSplitter.MAX_REGEX_LENGTH + 1)));
        assertNull(AiKnowledgeRegexChunkSplitter.validate(StrUtil.repeat("a", AiKnowledgeRegexChunkSplitter.MAX_REGEX_LENGTH)));
        // 语法错误
        assertNotNull(AiKnowledgeRegexChunkSplitter.validate("(abc"));
        assertNotNull(AiKnowledgeRegexChunkSplitter.validate("[a-"));
        // 反向引用、前后断言：Java 正则支持
        assertNull(AiKnowledgeRegexChunkSplitter.validate("(a)\\1"));
        assertNull(AiKnowledgeRegexChunkSplitter.validate("(?=a)b"));
        assertNull(AiKnowledgeRegexChunkSplitter.validate("(?<!a)b"));
        // 能匹配空字符串
        assertNotNull(AiKnowledgeRegexChunkSplitter.validate("a*"));
        assertNotNull(AiKnowledgeRegexChunkSplitter.validate("^"));
    }

    @Test
    public void testSplit_invalidRegexThrows() {
        assertThrows(IllegalArgumentException.class, () -> AiKnowledgeRegexChunkSplitter.split("abc", "(abc"));
    }

    @Test
    public void testSplit_tooManyPieces() {
        String text = StrUtil.repeat("x\n", AiKnowledgeRegexChunkSplitter.MAX_PIECE_COUNT + 10);
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, () -> AiKnowledgeRegexChunkSplitter.split(text, "x"));
        assertTrue(ex.getMessage().contains(String.valueOf(AiKnowledgeRegexChunkSplitter.MAX_PIECE_COUNT)));
    }

}
