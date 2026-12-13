package cn.iocoder.yudao.module.ai1.service.knowledge.index.splitter;

import cn.hutool.core.util.StrUtil;
import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link AiKnowledgeSmartChunkSplitter} 的单元测试：用桩模型覆盖正常、越界、乱序、无法解析、拼接还原、分窗
 *
 * @author 芋道源码
 */
public class AiKnowledgeSmartChunkSplitterTest {

    private static final String CONTENT = "第一行\n第二行\n第三行\n第四行\n第五行";

    @Test
    public void testToUnits_contiguousAndRestorable() {
        List<AiKnowledgeSmartChunkSplitter.Unit> units = AiKnowledgeSmartChunkSplitter.buildUnitList(CONTENT);
        assertEquals(5, units.size());
        StringBuilder sb = new StringBuilder();
        int expectedStart = 0;
        for (AiKnowledgeSmartChunkSplitter.Unit unit : units) {
            assertEquals(expectedStart, unit.getStart());
            sb.append(CONTENT, unit.getStart(), unit.getEnd());
            expectedStart = unit.getEnd();
        }
        assertEquals(CONTENT, sb.toString());
    }

    @Test
    public void testToUnits_longLineSplitAtSentenceEnd() {
        String sentence = "这是一个比较长的句子，用来测试按句末标点切分的逻辑是否正常工作。";
        String content = StrUtil.repeat(sentence, 30); // 一行，远超 300 字
        List<AiKnowledgeSmartChunkSplitter.Unit> units = AiKnowledgeSmartChunkSplitter.buildUnitList(content);
        assertTrue(units.size() > 1);
        assertEquals(content.length(), units.get(units.size() - 1).getEnd());
    }

    @Test
    public void testRequestBoundariesAndToPieces() {
        List<AiKnowledgeSmartChunkSplitter.Unit> units = AiKnowledgeSmartChunkSplitter.buildUnitList(CONTENT);
        List<Integer> boundaries = AiKnowledgeSmartChunkSplitter.requestBoundaryList(CONTENT, units, (system, user) -> "[0, 2, 4]");
        assertEquals(ImmutableList.of(0, 2, 4), boundaries);
        // 正文全部从原文截取，各段拼接还原全文
        assertEquals(ImmutableList.of("第一行\n第二行", "第三行\n第四行", "第五行"), AiKnowledgeSmartChunkSplitter.buildPieceList(CONTENT, units, boundaries));
    }

    @Test
    public void testRequestBoundaries_objectFormAndCodeFence() {
        List<AiKnowledgeSmartChunkSplitter.Unit> units = AiKnowledgeSmartChunkSplitter.buildUnitList(CONTENT);
        List<Integer> boundaries = AiKnowledgeSmartChunkSplitter.requestBoundaryList(CONTENT, units, (system, user) ->
                "```json\n[{\"start\":0,\"title\":\"A\"},{\"start\":3,\"title\":\"B\"}]\n```");
        assertEquals(ImmutableList.of(0, 3), boundaries);
    }

    @Test
    public void testRequestBoundaries_firstBoundaryAlwaysWindowStart() {
        List<AiKnowledgeSmartChunkSplitter.Unit> units = AiKnowledgeSmartChunkSplitter.buildUnitList(CONTENT);
        // 模型没有声明起点 0，也没有给任何边界：窗口起点自动补入
        assertEquals(ImmutableList.of(0), AiKnowledgeSmartChunkSplitter.requestBoundaryList(CONTENT, units, (system, user) -> "[]"));
        assertEquals(ImmutableList.of(0, 2), AiKnowledgeSmartChunkSplitter.requestBoundaryList(CONTENT, units, (system, user) -> "[2]"));
    }

    @Test
    public void testRequestBoundaries_outOfRange() {
        List<AiKnowledgeSmartChunkSplitter.Unit> units = AiKnowledgeSmartChunkSplitter.buildUnitList(CONTENT);
        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> AiKnowledgeSmartChunkSplitter.requestBoundaryList(CONTENT, units, (system, user) -> "[0, 9]"));
        assertTrue(ex.getMessage().contains("超出范围"));
        assertThrows(IllegalStateException.class,
                () -> AiKnowledgeSmartChunkSplitter.requestBoundaryList(CONTENT, units, (system, user) -> "[-1]"));
    }

    @Test
    public void testRequestBoundaries_notIncreasing() {
        List<AiKnowledgeSmartChunkSplitter.Unit> units = AiKnowledgeSmartChunkSplitter.buildUnitList(CONTENT);
        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> AiKnowledgeSmartChunkSplitter.requestBoundaryList(CONTENT, units, (system, user) -> "[0, 3, 2]"));
        assertTrue(ex.getMessage().contains("严格递增"));
        assertThrows(IllegalStateException.class,
                () -> AiKnowledgeSmartChunkSplitter.requestBoundaryList(CONTENT, units, (system, user) -> "[0, 2, 2]"));
    }

    @Test
    public void testRequestBoundaries_unparsable() {
        List<AiKnowledgeSmartChunkSplitter.Unit> units = AiKnowledgeSmartChunkSplitter.buildUnitList(CONTENT);
        assertThrows(IllegalStateException.class, () -> AiKnowledgeSmartChunkSplitter.requestBoundaryList(CONTENT, units, (system, user) -> null));
        assertThrows(IllegalStateException.class, () -> AiKnowledgeSmartChunkSplitter.requestBoundaryList(CONTENT, units, (system, user) -> "我不知道"));
        assertThrows(IllegalStateException.class, () -> AiKnowledgeSmartChunkSplitter.requestBoundaryList(CONTENT, units, (system, user) -> "[\"a\"]"));
    }

    @Test
    public void testToPieces_invalidBoundaries() {
        List<AiKnowledgeSmartChunkSplitter.Unit> units = AiKnowledgeSmartChunkSplitter.buildUnitList(CONTENT);
        assertThrows(IllegalStateException.class, () -> AiKnowledgeSmartChunkSplitter.buildPieceList(CONTENT, units, ImmutableList.of(1, 2)));
        assertThrows(IllegalStateException.class, () -> AiKnowledgeSmartChunkSplitter.buildPieceList(CONTENT, units, ImmutableList.of(0, 5)));
    }

    @Test
    public void testWindows_multipleCallsAndWindowStartIsBoundary() {
        // 每行 1000 字，约 8 行一个窗口
        String line = StrUtil.repeat("字", 999) + "\n";
        String content = StrUtil.repeat(line, 20);
        List<AiKnowledgeSmartChunkSplitter.Unit> units = AiKnowledgeSmartChunkSplitter.buildUnitList(content);
        int expectedCalls = AiKnowledgeSmartChunkSplitter.estimateCalls(content);
        assertTrue(expectedCalls >= 2);
        int[] calls = {0};
        List<Integer> boundaries = AiKnowledgeSmartChunkSplitter.requestBoundaryList(content, units, (system, user) -> {
            calls[0]++;
            return "[]"; // 每个窗口一段
        });
        assertEquals(expectedCalls, calls[0]);
        // 每个窗口的起点一定是边界
        assertEquals(expectedCalls, boundaries.size());
        assertEquals(0, boundaries.get(0));
        // 拼接仍可还原全文
        assertEquals(expectedCalls, AiKnowledgeSmartChunkSplitter.buildPieceList(content, units, boundaries).size());
    }

}
