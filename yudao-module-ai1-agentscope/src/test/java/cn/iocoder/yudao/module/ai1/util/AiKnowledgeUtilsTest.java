package cn.iocoder.yudao.module.ai1.util;

import cn.iocoder.yudao.module.ai1.dal.dataobject.knowledge.AiKnowledgeDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.knowledge.AiKnowledgeDocumentDO;
import cn.iocoder.yudao.module.ai1.enums.knowledge.AiKnowledgeDedupActionEnum;
import cn.iocoder.yudao.module.ai1.enums.knowledge.AiKnowledgeDedupStrategyEnum;
import cn.iocoder.yudao.module.ai1.enums.knowledge.AiKnowledgeFusionStrategyEnum;
import cn.iocoder.yudao.module.ai1.enums.knowledge.AiKnowledgeParseEngineEnum;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link AiKnowledgeUtils} 的单元测试：检索配置的合并（只有 null 不覆盖、不修改入参）与缺省值，
 * 解析配置按引擎的缺省值，去重配置的缺省值
 *
 * @author 芋道源码
 */
public class AiKnowledgeUtilsTest {

    @Test
    public void testMergeSearchConfig() {
        // 准备参数：覆盖参数的 0 是有效值，null 不覆盖
        AiKnowledgeDO.SearchConfig base = new AiKnowledgeDO.SearchConfig().setTopK(8).setSimilarityThreshold(0.5)
                .setNeighborChunkCount(2);
        AiKnowledgeDO.SearchConfig override = new AiKnowledgeDO.SearchConfig().setTopK(3).setSimilarityThreshold(0D);

        // 调用
        AiKnowledgeDO.SearchConfig result = AiKnowledgeUtils.mergeSearchConfig(base, override);
        // 断言：覆盖非空字段，返回新对象，入参不变
        assertEquals(3, result.getTopK());
        assertEquals(0D, result.getSimilarityThreshold());
        assertEquals(2, result.getNeighborChunkCount());
        assertNotSame(base, result);
        assertEquals(8, base.getTopK());
        assertEquals(0.5, base.getSimilarityThreshold());
    }

    @Test
    public void testMergeSearchConfig_null() {
        assertNull(AiKnowledgeUtils.mergeSearchConfig(null, null).getTopK());
        assertEquals(3, AiKnowledgeUtils.mergeSearchConfig(null, new AiKnowledgeDO.SearchConfig().setTopK(3)).getTopK());
    }

    @Test
    public void testFillSearchConfig() {
        // 准备参数：只配置了 Top K、重排候选数
        AiKnowledgeDO.SearchConfig config = new AiKnowledgeDO.SearchConfig().setTopK(10).setRerankCandidateCount(30);

        // 调用
        AiKnowledgeDO.SearchConfig result = AiKnowledgeUtils.fillSearchConfig(config);
        // 断言：已配置的保留，其它补缺省值；召回候选数保持为空，入参不变
        assertEquals(10, result.getTopK());
        assertEquals(30, result.getRerankCandidateCount());
        assertEquals(AiKnowledgeUtils.DEFAULT_SIMILARITY_THRESHOLD, result.getSimilarityThreshold());
        assertEquals(AiKnowledgeUtils.DEFAULT_NEIGHBOR_CHUNK_COUNT, result.getNeighborChunkCount());
        assertEquals(AiKnowledgeFusionStrategyEnum.RRF.getValue(), result.getFusionStrategy());
        assertEquals(AiKnowledgeUtils.DEFAULT_RRF_K, result.getRrfK());
        assertEquals(AiKnowledgeUtils.DEFAULT_DENSE_WEIGHT, result.getDenseWeight());
        assertNull(result.getRecallCandidateCount());
        assertNull(config.getFusionStrategy());
        // 断言：为空时全部取缺省值
        assertEquals(AiKnowledgeUtils.DEFAULT_TOP_K, AiKnowledgeUtils.fillSearchConfig(null).getTopK());
    }

    @Test
    public void testFillParseConfig() {
        // 为空：内置解析，不支持扫描页 OCR、表格结构识别；提取图片、不识别图片文字
        AiKnowledgeDO.ParseConfig builtin = AiKnowledgeUtils.fillParseConfig(null);
        assertEquals(AiKnowledgeParseEngineEnum.BUILTIN.getValue(), builtin.getEngine());
        assertFalse(builtin.getOcrEnabled());
        assertFalse(builtin.getTableStructureEnabled());
        assertTrue(builtin.getImageExtractEnabled());
        assertFalse(builtin.getImageOcrEnabled());
        // 内置解析：开启的 OCR、表格结构识别也改为 false
        AiKnowledgeDO.ParseConfig builtinEnabled = AiKnowledgeUtils.fillParseConfig(new AiKnowledgeDO.ParseConfig()
                .setOcrEnabled(true).setTableStructureEnabled(true).setImageExtractEnabled(false).setImageOcrEnabled(true));
        assertFalse(builtinEnabled.getOcrEnabled());
        assertFalse(builtinEnabled.getTableStructureEnabled());
        assertFalse(builtinEnabled.getImageExtractEnabled());
        assertTrue(builtinEnabled.getImageOcrEnabled());
        // Docling：为空时缺省 true，配置的 false 保留
        AiKnowledgeDO.ParseConfig docling = AiKnowledgeUtils.fillParseConfig(new AiKnowledgeDO.ParseConfig()
                .setEngine(AiKnowledgeParseEngineEnum.DOCLING.getValue()).setTableStructureEnabled(false));
        assertEquals(AiKnowledgeParseEngineEnum.DOCLING.getValue(), docling.getEngine());
        assertTrue(docling.getOcrEnabled());
        assertFalse(docling.getTableStructureEnabled());
    }

    @Test
    public void testFillDedupConfig() {
        // 为空：按内容去重 + 拒绝
        AiKnowledgeDO.DedupConfig empty = AiKnowledgeUtils.fillDedupConfig(null);
        assertEquals(AiKnowledgeDedupStrategyEnum.BY_CONTENT.getValue(), empty.getStrategy());
        assertEquals(AiKnowledgeDedupActionEnum.REJECT.getValue(), empty.getAction());
        // 已配置：保留，「不判重」0 是有效值
        AiKnowledgeDO.DedupConfig config = AiKnowledgeUtils.fillDedupConfig(new AiKnowledgeDO.DedupConfig()
                .setStrategy(AiKnowledgeDedupStrategyEnum.NONE.getValue()).setAction(AiKnowledgeDedupActionEnum.OVERWRITE.getValue()));
        assertEquals(AiKnowledgeDedupStrategyEnum.NONE.getValue(), config.getStrategy());
        assertEquals(AiKnowledgeDedupActionEnum.OVERWRITE.getValue(), config.getAction());
    }

    @Test
    public void testGetDocumentFileName() {
        // 文档名带扩展名：直接使用
        assertEquals("a.pdf", AiKnowledgeUtils.getDocumentFileName(new AiKnowledgeDocumentDO()
                .setName("a.pdf").setUrl("https://x.com/b.docx").setFileType("txt")));
        // 文档名不带扩展名：取 URL 路径的扩展名，忽略查询参数
        assertEquals("a.docx", AiKnowledgeUtils.getDocumentFileName(new AiKnowledgeDocumentDO()
                .setName("a").setUrl("https://x.com/b.DOCX?v=1.png").setFileType("txt")));
        // URL 也没有：取 fileType
        assertEquals("a.txt", AiKnowledgeUtils.getDocumentFileName(new AiKnowledgeDocumentDO()
                .setName("a").setUrl("https://x.com/b").setFileType("txt")));
        // 都没有：文档名为空时缺省 document
        assertEquals("document", AiKnowledgeUtils.getDocumentFileName(new AiKnowledgeDocumentDO()));
    }

}
