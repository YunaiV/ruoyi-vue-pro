package cn.iocoder.yudao.module.ai1.service.knowledge.index.splitter;

import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link AiKnowledgeDelimiterChunkSplitter} 的单元测试：单个字面量分隔符，允许真实换行，丢弃空白段
 *
 * @author 芋道源码
 */
public class AiKnowledgeDelimiterChunkSplitterTest {

    @Test
    public void testSplit_literalDelimiter() {
        assertEquals(ImmutableList.of("甲", "乙", "丙"), AiKnowledgeDelimiterChunkSplitter.split("甲---乙---丙", "---"));
    }

    @Test
    public void testSplit_newlineDelimiter_notTrimmed() {
        // 分隔符就是两个换行，不做 trim
        assertEquals(ImmutableList.of("第一段\n仍是第一段", "第二段"), AiKnowledgeDelimiterChunkSplitter.split("第一段\n仍是第一段\n\n第二段", "\n\n"));
    }

    @Test
    public void testSplit_dropBlankPieces() {
        assertEquals(ImmutableList.of("a", "b"), AiKnowledgeDelimiterChunkSplitter.split("|a||  |b|", "|"));
    }

    @Test
    public void testSplit_regexMetaCharsAreLiteral() {
        assertEquals(ImmutableList.of("a", "b"), AiKnowledgeDelimiterChunkSplitter.split("a.*b".replace(".*", "(.*)"), "(.*)"));
    }

    @Test
    public void testSplit_empty() {
        assertTrue(AiKnowledgeDelimiterChunkSplitter.split("", "|").isEmpty());
        assertEquals(ImmutableList.of("abc"), AiKnowledgeDelimiterChunkSplitter.split("abc", ""));
    }

}
