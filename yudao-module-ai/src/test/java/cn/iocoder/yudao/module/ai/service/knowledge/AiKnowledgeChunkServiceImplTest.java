package cn.iocoder.yudao.module.ai.service.knowledge;

import cn.hutool.crypto.digest.DigestUtil;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.ai.controller.admin.knowledge.vo.chunk.AiKnowledgeChunkSaveReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.knowledge.vo.chunk.AiKnowledgeChunkUpdateStatusReqVO;
import cn.iocoder.yudao.module.ai.dal.dataobject.knowledge.AiKnowledgeChunkDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.knowledge.AiKnowledgeDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.knowledge.AiKnowledgeDocumentDO;
import cn.iocoder.yudao.module.ai.dal.mysql.knowledge.AiKnowledgeChunkMapper;
import cn.iocoder.yudao.module.ai.dal.mysql.knowledge.AiKnowledgeDocumentMapper;
import cn.iocoder.yudao.module.ai.enums.knowledge.AiKnowledgeChunkSourceEnum;
import cn.iocoder.yudao.module.ai.enums.knowledge.AiKnowledgeProcessStatusEnum;
import cn.iocoder.yudao.module.ai.enums.knowledge.AiKnowledgeRetrievalModeEnum;
import cn.iocoder.yudao.module.ai.service.knowledge.index.AiKnowledgeKeywordIndexer;
import cn.iocoder.yudao.module.ai.service.model.AiModelService;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.document.Document;
import org.springframework.ai.tokenizer.TokenCountEstimator;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.ArrayList;
import java.util.List;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.ai.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * {@link AiKnowledgeChunkServiceImpl} 的单元测试：分段增删改与启停、分段数维护、向量与全文索引同步、重新索引
 *
 * @author 芋道源码
 */
@Import(AiKnowledgeChunkServiceImpl.class)
public class AiKnowledgeChunkServiceImplTest extends BaseDbUnitTest {

    @Resource
    private AiKnowledgeChunkServiceImpl chunkService;
    @Resource
    private AiKnowledgeChunkMapper chunkMapper;
    @Resource
    private AiKnowledgeDocumentMapper documentMapper;

    @MockitoBean
    private AiKnowledgeService knowledgeService;
    @MockitoBean
    private AiModelService modelService;
    @MockitoBean
    private AiKnowledgeKeywordIndexer keywordIndexer;
    @MockitoBean
    private AiKnowledgeDocumentImageService documentImageService;
    @MockitoBean
    private TokenCountEstimator tokenCountEstimator;

    private final VectorStore vectorStore = mock(VectorStore.class);
    private AiKnowledgeDO knowledge;
    private AiKnowledgeDocumentDO document;

    @BeforeEach
    public void setUp() {
        knowledge = new AiKnowledgeDO().setId(1L).setName("库").setEmbeddingModelId(10L)
                .setRetrievalMode(AiKnowledgeRetrievalModeEnum.HYBRID.getValue());
        when(knowledgeService.validateKnowledgeExists(1L)).thenReturn(knowledge);
        when(knowledgeService.getKnowledge(1L)).thenReturn(knowledge);
        when(modelService.getOrCreateVectorStore(eq(10L), any())).thenReturn(vectorStore);
        when(tokenCountEstimator.estimate(anyString())).thenAnswer(invocation -> ((String) invocation.getArgument(0)).length());
        when(keywordIndexer.isAvailable()).thenReturn(true);
        when(keywordIndexer.indexChunks(any(), anyList())).thenReturn(true);

        document = new AiKnowledgeDocumentDO().setKnowledgeId(1L).setName("a.txt").setContentLength(0).setTokens(0)
                .setRetrievalCount(0).setChunkCount(0).setImageCount(0)
                .setProcessStatus(AiKnowledgeProcessStatusEnum.COMPLETED.getValue()).setChunkStrategy(1).setChunkMaxTokens(20)
                .setSource(10);
        documentMapper.insert(document);
    }

    private AiKnowledgeChunkDO insertChunk(String content, int sort, int status, String vectorId) {
        AiKnowledgeChunkDO chunk = new AiKnowledgeChunkDO().setKnowledgeId(1L).setDocumentId(document.getId())
                .setContent(content).setContentLength(content.length()).setTokens(content.length()).setVectorId(vectorId)
                .setRetrievalCount(0).setStatus(status).setSort(sort).setContentHash(DigestUtil.sha256Hex(content))
                .setSource(AiKnowledgeChunkSourceEnum.TEXT.getValue());
        chunkMapper.insert(chunk);
        return chunk;
    }

    // ========== 创建 ==========

    @Test
    public void testCreateKnowledgeChunk_vectorizedAndCounted() {
        insertChunk("已有", 3, 0, "");

        Long id = chunkService.createKnowledgeChunk(new AiKnowledgeChunkSaveReqVO().setDocumentId(document.getId()).setContent("新分段"));

        AiKnowledgeChunkDO chunk = chunkMapper.selectById(id);
        assertEquals(4, chunk.getSort()); // 追加在文档末尾
        assertEquals(AiKnowledgeChunkSourceEnum.TEXT.getValue(), chunk.getSource());
        assertEquals(DigestUtil.sha256Hex("新分段"), chunk.getContentHash());
        assertEquals(3, chunk.getContentLength());
        assertEquals(0, chunk.getStatus());
        assertFalse(chunk.getVectorId().isEmpty()); // 向量化后回写
        assertEquals(2, documentMapper.selectById(document.getId()).getChunkCount()); // 分段数含已有的
        // 向量元数据：knowledgeId、documentId、chunkId
        ArgumentCaptor<List<Document>> captor = ArgumentCaptor.forClass(List.class);
        verify(vectorStore).add(captor.capture());
        Document vector = captor.getValue().get(0);
        assertEquals(chunk.getVectorId(), vector.getId());
        assertEquals(String.valueOf(id), vector.getMetadata().get("chunkId"));
        assertEquals(String.valueOf(document.getId()), vector.getMetadata().get("documentId"));
        assertEquals("1", vector.getMetadata().get("knowledgeId"));
        // 全文索引同步
        verify(keywordIndexer).indexChunks(eq(knowledge), anyList());
    }

    @Test
    public void testCreateKnowledgeChunk_validations() {
        assertServiceException(() -> chunkService.createKnowledgeChunk(
                new AiKnowledgeChunkSaveReqVO().setDocumentId(document.getId()).setContent("x".repeat(21))),
                KNOWLEDGE_CHUNK_CONTENT_TOO_LONG, 21, 20);
        assertServiceException(() -> chunkService.createKnowledgeChunk(
                new AiKnowledgeChunkSaveReqVO().setDocumentId(9999L).setContent("x")), KNOWLEDGE_DOCUMENT_NOT_EXISTS);
        // 文档未处理完成不能手动新增分段
        documentMapper.updateById(new AiKnowledgeDocumentDO().setId(document.getId())
                .setProcessStatus(AiKnowledgeProcessStatusEnum.PROCESSING.getValue()));
        assertServiceException(() -> chunkService.createKnowledgeChunk(
                new AiKnowledgeChunkSaveReqVO().setDocumentId(document.getId()).setContent("x")), KNOWLEDGE_DOCUMENT_NOT_COMPLETED);
    }

    @Test
    public void testCreateKnowledgeChunk_keywordUnavailableDoesNotBreak() {
        when(keywordIndexer.isAvailable()).thenReturn(false);
        Long id = chunkService.createKnowledgeChunk(new AiKnowledgeChunkSaveReqVO().setDocumentId(document.getId()).setContent("内容"));
        assertNotNull(chunkMapper.selectById(id));
        verify(keywordIndexer, never()).indexChunks(any(), anyList());
        verify(vectorStore).add(anyList());
    }

    @Test
    public void testCreateChunks_sortAndCountAndSkipBlank() {
        insertChunk("已有", 1, 0, "");

        List<AiKnowledgeChunkDO> chunks = chunkService.createKnowledgeChunkList(document, List.of("甲", " ", "乙"), AiKnowledgeChunkSourceEnum.IMAGE.getValue());

        assertEquals(2, chunks.size()); // 空白内容被跳过
        assertEquals(2, chunks.get(0).getSort()); // 接着已有分段的序号
        assertEquals(3, chunks.get(1).getSort());
        assertEquals(AiKnowledgeChunkSourceEnum.IMAGE.getValue(), chunkMapper.selectById(chunks.get(0).getId()).getSource());
        assertEquals(3, documentMapper.selectById(document.getId()).getChunkCount()); // 同事务维护分段数
        assertTrue(chunkService.createKnowledgeChunkList(document, List.of(), 10).isEmpty());
    }

    // ========== 更新 ==========

    @Test
    public void testUpdateKnowledgeChunk_rewritesVector() {
        AiKnowledgeChunkDO chunk = insertChunk("旧内容", 1, 0, "old-vector");

        chunkService.updateKnowledgeChunk(new AiKnowledgeChunkSaveReqVO().setId(chunk.getId()).setContent("新内容更长"));

        AiKnowledgeChunkDO updated = chunkMapper.selectById(chunk.getId());
        assertEquals("新内容更长", updated.getContent());
        assertEquals(5, updated.getContentLength());
        assertEquals(5, updated.getTokens());
        assertEquals(DigestUtil.sha256Hex("新内容更长"), updated.getContentHash());
        assertNotEquals("old-vector", updated.getVectorId());
        verify(vectorStore).delete(List.of("old-vector"));
        verify(vectorStore).add(anyList());
        verify(keywordIndexer).indexChunks(eq(knowledge), anyList());
    }

    @Test
    public void testUpdateKnowledgeChunk_disabledNotVectorizedButIndexed() {
        AiKnowledgeChunkDO chunk = insertChunk("旧", 1, 1, "");

        chunkService.updateKnowledgeChunk(new AiKnowledgeChunkSaveReqVO().setId(chunk.getId()).setContent("新"));

        verify(vectorStore, never()).add(anyList());
        verify(keywordIndexer).indexChunks(eq(knowledge), anyList()); // 停用的分段带 status 写入全文索引
        assertServiceException(() -> chunkService.updateKnowledgeChunk(new AiKnowledgeChunkSaveReqVO().setId(chunk.getId()).setContent("x".repeat(30))),
                KNOWLEDGE_CHUNK_CONTENT_TOO_LONG, 30, 20);
    }

    @Test
    public void testUpdateKnowledgeChunkStatus_disableAndEnable() {
        AiKnowledgeChunkDO chunk = insertChunk("内容", 1, 0, "v1");

        chunkService.updateKnowledgeChunkStatus(new AiKnowledgeChunkUpdateStatusReqVO().setId(chunk.getId()).setStatus(1));
        assertEquals(1, chunkMapper.selectById(chunk.getId()).getStatus());
        assertEquals("", chunkMapper.selectById(chunk.getId()).getVectorId()); // 禁用即从向量库移除
        verify(vectorStore).delete(List.of("v1"));
        verify(keywordIndexer, times(1)).indexChunks(eq(knowledge), anyList());

        chunkService.updateKnowledgeChunkStatus(new AiKnowledgeChunkUpdateStatusReqVO().setId(chunk.getId()).setStatus(0));
        assertEquals(0, chunkMapper.selectById(chunk.getId()).getStatus());
        assertFalse(chunkMapper.selectById(chunk.getId()).getVectorId().isEmpty());
        verify(vectorStore, times(1)).add(anyList());
        // 启停不改变文档的分段数
        assertEquals(0, documentMapper.selectById(document.getId()).getChunkCount());
    }

    // ========== 删除 ==========

    @Test
    public void testDeleteKnowledgeChunk_refreshesCountAndIndexes() {
        AiKnowledgeChunkDO a = insertChunk("甲", 1, 0, "va");
        insertChunk("乙", 2, 0, "vb");
        documentMapper.updateById(new AiKnowledgeDocumentDO().setId(document.getId()).setChunkCount(2));

        chunkService.deleteKnowledgeChunk(a.getId());

        assertNull(chunkMapper.selectById(a.getId()));
        assertEquals(1, documentMapper.selectById(document.getId()).getChunkCount());
        verify(vectorStore).delete(List.of("va"));
        verify(keywordIndexer).deleteChunks(eq(1L), eq(List.of(a.getId())));
        verify(documentImageService).clearKnowledgeDocumentImageChunkIdByChunkIds(List.of(a.getId()));
        assertServiceException(() -> chunkService.deleteKnowledgeChunk(a.getId()), KNOWLEDGE_CHUNK_NOT_EXISTS);
    }

    @Test
    public void testDeleteKnowledgeChunkByDocumentId() {
        AiKnowledgeChunkDO a = insertChunk("甲", 1, 0, "va");
        AiKnowledgeChunkDO b = insertChunk("乙", 2, 1, ""); // 禁用的没有向量

        chunkService.deleteKnowledgeChunkByDocumentId(document.getId());

        assertEquals(0L, chunkMapper.selectCount());
        verify(vectorStore).delete(List.of("va"));
        verify(keywordIndexer).deleteChunks(eq(1L), anyCollection());
        verify(documentImageService).clearKnowledgeDocumentImageChunkIdByChunkIds(List.of(a.getId(), b.getId()));
        chunkService.deleteKnowledgeChunkByDocumentId(document.getId()); // 没有分段：空操作
    }

    // ========== 索引 ==========

    @Test
    public void testIndexChunks_onlyEnabledAndBatched() {
        List<AiKnowledgeChunkDO> chunks = new ArrayList<>();
        for (int i = 1; i <= 25; i++) {
            chunks.add(insertChunk("内容" + i, i, 0, ""));
        }
        AiKnowledgeChunkDO disabled = insertChunk("停用", 26, 1, "");
        chunks.add(disabled);

        chunkService.indexKnowledgeChunkList(knowledge, chunks);

        verify(vectorStore, times(3)).add(anyList()); // 25 条启用的，每批 10 条
        assertEquals("", chunkMapper.selectById(disabled.getId()).getVectorId()); // 停用的不向量化
        assertFalse(chunkMapper.selectById(chunks.get(24).getId()).getVectorId().isEmpty());
        verify(keywordIndexer).indexChunks(eq(knowledge), anyList()); // 全文索引含停用的
    }

    @Test
    public void testReindex_cleansOldModelVectorsAndRebuildsKeyword() {
        VectorStore oldStore = mock(VectorStore.class);
        when(modelService.getOrCreateVectorStore(eq(5L), any())).thenReturn(oldStore);
        insertChunk("甲", 1, 0, "old-a");
        insertChunk("乙", 2, 1, "");

        chunkService.reindexKnowledgeChunkByKnowledgeId(1L, 5L);

        verify(oldStore).delete(List.of("old-a")); // 旧向量模型下的向量被清理
        verify(vectorStore, times(1)).add(anyList()); // 只重写启用的
        verify(keywordIndexer).rebuild(1L);
    }

    @Test
    public void testReindex_sameModelNoOldStoreCleanup() {
        insertChunk("甲", 1, 0, "va");
        chunkService.reindexKnowledgeChunkByKnowledgeId(1L, null);
        verify(modelService, never()).getOrCreateVectorStore(eq(5L), any());
        verify(vectorStore).delete(List.of("va"));
        verify(vectorStore).add(anyList());
    }

    // ========== 全文索引：按检索模式 ==========

    @Test
    public void testIndexChunks_vectorModeDoesNotWriteKeywordIndex() {
        knowledge.setRetrievalMode(AiKnowledgeRetrievalModeEnum.VECTOR.getValue());

        Long id = chunkService.createKnowledgeChunk(new AiKnowledgeChunkSaveReqVO().setDocumentId(document.getId()).setContent("内容"));

        assertNotNull(chunkMapper.selectById(id));
        verify(vectorStore).add(anyList());
        verify(keywordIndexer, never()).indexChunks(any(), anyList()); // 向量模式不写，也就不会误报写入失败
    }

    @Test
    public void testReindex_vectorModeSkipsKeywordRebuild() {
        knowledge.setRetrievalMode(AiKnowledgeRetrievalModeEnum.VECTOR.getValue());
        insertChunk("甲", 1, 0, "va");

        chunkService.reindexKnowledgeChunkByKnowledgeId(1L, null);

        verify(keywordIndexer, never()).rebuild(any());
    }

}
