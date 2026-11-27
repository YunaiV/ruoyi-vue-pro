package cn.iocoder.yudao.module.ai.service.knowledge.index.splitter;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link DelimiterChunkSplitter} 的单元测试：单个字面量分隔符，允许真实换行，丢弃空白段
 *
 * @author 芋道源码
 */
public class DelimiterChunkSplitterTest {

    @Test
    public void testSplit_literalDelimiter() {
        assertEquals(List.of("甲", "乙", "丙"), DelimiterChunkSplitter.split("甲---乙---丙", "---"));
    }

    @Test
    public void testSplit_newlineDelimiter_notTrimmed() {
        // 分隔符就是两个换行，不做 trim
        assertEquals(List.of("第一段\n仍是第一段", "第二段"), DelimiterChunkSplitter.split("第一段\n仍是第一段\n\n第二段", "\n\n"));
    }

    @Test
    public void testSplit_dropBlankPieces() {
        assertEquals(List.of("a", "b"), DelimiterChunkSplitter.split("|a||  |b|", "|"));
    }

    @Test
    public void testSplit_regexMetaCharsAreLiteral() {
        assertEquals(List.of("a", "b"), DelimiterChunkSplitter.split("a.*b".replace(".*", "(.*)"), "(.*)"));
    }

    @Test
    public void testSplit_empty() {
        assertTrue(DelimiterChunkSplitter.split("", "|").isEmpty());
        assertEquals(List.of("abc"), DelimiterChunkSplitter.split("abc", ""));
    }

}
