package cn.iocoder.yudao.module.ai1.service.knowledge;

import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.digest.DigestUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.ai1.controller.admin.knowledge.vo.chunk.AiKnowledgeChunkSaveReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.knowledge.vo.chunk.AiKnowledgeChunkUpdateStatusReqVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.knowledge.AiKnowledgeChunkDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.knowledge.AiKnowledgeDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.knowledge.AiKnowledgeDocumentDO;
import cn.iocoder.yudao.module.ai1.dal.mysql.knowledge.AiKnowledgeChunkMapper;
import cn.iocoder.yudao.module.ai1.dal.mysql.knowledge.AiKnowledgeDocumentMapper;
import cn.iocoder.yudao.module.ai1.enums.knowledge.AiKnowledgeChunkSourceEnum;
import cn.iocoder.yudao.module.ai1.enums.knowledge.AiKnowledgeProcessStatusEnum;
import cn.iocoder.yudao.module.ai1.enums.knowledge.AiKnowledgeRetrievalModeEnum;
import cn.iocoder.yudao.module.ai1.service.knowledge.index.AiKnowledgeIndexService;
import com.google.common.collect.ImmutableList;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.ai.tokenizer.TokenCountEstimator;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.ArrayList;
import java.util.List;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * {@link AiKnowledgeChunkServiceImpl} 的单元测试：分段增删改与启停、分段数维护，以及在什么时机调用索引 Service
 *
 * 向量、全文索引的写入与删除本身见 AiKnowledgeIndexServiceImplTest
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
    private AiKnowledgeIndexService indexService;
    @MockitoBean
    private AiKnowledgeDocumentImageService documentImageService;
    @MockitoBean
    private TokenCountEstimator tokenCountEstimator;

    private AiKnowledgeDO knowledge;
    private AiKnowledgeDocumentDO document;

    @BeforeEach
    public void setUp() {
        knowledge = new AiKnowledgeDO().setId(1L).setName("库").setEmbeddingModelId(10L)
                .setRetrievalMode(AiKnowledgeRetrievalModeEnum.HYBRID.getValue());
        when(knowledgeService.validateKnowledgeExists(1L)).thenReturn(knowledge);
        when(tokenCountEstimator.estimate(anyString())).thenAnswer(invocation -> ((String) invocation.getArgument(0)).length());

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
    public void testCreateKnowledgeChunk_savedCountedAndIndexed() {
        insertChunk("已有", 3, 0, "");

        Long id = chunkService.createKnowledgeChunk(new AiKnowledgeChunkSaveReqVO().setDocumentId(document.getId()).setContent("新分段"));

        AiKnowledgeChunkDO chunk = chunkMapper.selectById(id);
        assertEquals(4, chunk.getSort()); // 追加在文档末尾
        assertEquals(AiKnowledgeChunkSourceEnum.TEXT.getValue(), chunk.getSource());
        assertEquals(DigestUtil.sha256Hex("新分段"), chunk.getContentHash());
        assertEquals(3, chunk.getContentLength());
        assertEquals(0, chunk.getStatus());
        assertEquals(AiKnowledgeChunkDO.VECTOR_ID_EMPTY, chunk.getVectorId()); // 入库时没有向量，由索引 Service 回写
        assertEquals(2, documentMapper.selectById(document.getId()).getChunkCount()); // 分段数含已有的
        // 入库后交给索引 Service：向量化 + 全文索引
        ArgumentCaptor<List<AiKnowledgeChunkDO>> captor = ArgumentCaptor.forClass(List.class);
        verify(indexService).indexKnowledgeChunkList(eq(knowledge), captor.capture());
        assertEquals(ImmutableList.of(id), convertList(captor.getValue(), AiKnowledgeChunkDO::getId));
    }

    @Test
    public void testCreateKnowledgeChunk_validations() {
        assertServiceException(() -> chunkService.createKnowledgeChunk(
                new AiKnowledgeChunkSaveReqVO().setDocumentId(document.getId()).setContent(StrUtil.repeat("x", 21))),
                KNOWLEDGE_CHUNK_CONTENT_TOO_LONG, 21, 20);
        assertServiceException(() -> chunkService.createKnowledgeChunk(
                new AiKnowledgeChunkSaveReqVO().setDocumentId(9999L).setContent("x")), KNOWLEDGE_DOCUMENT_NOT_EXISTS);
        // 文档未处理完成不能手动新增分段
        documentMapper.updateById(new AiKnowledgeDocumentDO().setId(document.getId())
                .setProcessStatus(AiKnowledgeProcessStatusEnum.PROCESSING.getValue()));
        assertServiceException(() -> chunkService.createKnowledgeChunk(
                new AiKnowledgeChunkSaveReqVO().setDocumentId(document.getId()).setContent("x")), KNOWLEDGE_DOCUMENT_NOT_COMPLETED);
        verifyNoInteractions(indexService);
    }

    @Test
    public void testCreateChunks_sortAndCountAndSkipBlank() {
        insertChunk("已有", 1, 0, "");

        List<AiKnowledgeChunkDO> chunks = chunkService.createKnowledgeChunkList(document, ImmutableList.of("甲", " ", "乙"), AiKnowledgeChunkSourceEnum.IMAGE.getValue());

        assertEquals(2, chunks.size()); // 空白内容被跳过
        assertEquals(2, chunks.get(0).getSort()); // 接着已有分段的序号
        assertEquals(3, chunks.get(1).getSort());
        assertEquals(AiKnowledgeChunkSourceEnum.IMAGE.getValue(), chunkMapper.selectById(chunks.get(0).getId()).getSource());
        assertEquals(3, documentMapper.selectById(document.getId()).getChunkCount()); // 同事务维护分段数
        assertTrue(chunkService.createKnowledgeChunkList(document, ImmutableList.of(), 10).isEmpty());
        verifyNoInteractions(indexService); // 只入库，索引由调用方（文档处理）触发
    }

    // ========== 更新 ==========

    @Test
    public void testUpdateKnowledgeChunk_deletesOldVectorBeforeSaveThenReindexes() {
        AiKnowledgeChunkDO chunk = insertChunk("旧内容", 1, 0, "old-vector");
        // 记录两次调用索引 Service 时，库里的分段内容
        List<String> contents = new ArrayList<>();
        doAnswer(invocation -> contents.add(chunkMapper.selectById(chunk.getId()).getContent()))
                .when(indexService).deleteKnowledgeChunkVectorList(any(), anyList());
        doAnswer(invocation -> contents.add(chunkMapper.selectById(chunk.getId()).getContent()))
                .when(indexService).reindexKnowledgeChunk(any(), any());

        chunkService.updateKnowledgeChunk(new AiKnowledgeChunkSaveReqVO().setId(chunk.getId()).setContent("新内容更长"));

        AiKnowledgeChunkDO updated = chunkMapper.selectById(chunk.getId());
        assertEquals("新内容更长", updated.getContent());
        assertEquals(5, updated.getContentLength());
        assertEquals(5, updated.getTokens());
        assertEquals(DigestUtil.sha256Hex("新内容更长"), updated.getContentHash());
        // 先删旧向量（此时还是旧内容），保存后再重新索引（此时已是新内容）
        assertEquals(ImmutableList.of("旧内容", "新内容更长"), contents);
        ArgumentCaptor<List<AiKnowledgeChunkDO>> deleted = ArgumentCaptor.forClass(List.class);
        ArgumentCaptor<AiKnowledgeChunkDO> reindexed = ArgumentCaptor.forClass(AiKnowledgeChunkDO.class);
        InOrder inOrder = inOrder(indexService);
        inOrder.verify(indexService).deleteKnowledgeChunkVectorList(eq(knowledge), deleted.capture());
        inOrder.verify(indexService).reindexKnowledgeChunk(eq(knowledge), reindexed.capture());
        assertEquals("old-vector", deleted.getValue().get(0).getVectorId());
        assertEquals(chunk.getId(), reindexed.getValue().getId());
        verify(indexService, never()).indexKnowledgeChunkList(any(), anyList()); // 更新不走“新分段”的入口
    }

    @Test
    public void testUpdateKnowledgeChunk_contentTooLong() {
        AiKnowledgeChunkDO chunk = insertChunk("旧", 1, 1, "");

        assertServiceException(() -> chunkService.updateKnowledgeChunk(new AiKnowledgeChunkSaveReqVO().setId(chunk.getId()).setContent(StrUtil.repeat("x", 30))),
                KNOWLEDGE_CHUNK_CONTENT_TOO_LONG, 30, 20);

        assertEquals("旧", chunkMapper.selectById(chunk.getId()).getContent());
        verifyNoInteractions(indexService);
    }

    @Test
    public void testUpdateKnowledgeChunkStatus_validatesVectorStoreThenReindexes() {
        AiKnowledgeChunkDO chunk = insertChunk("内容", 1, 0, "v1");
        // 记录调用索引 Service 时，库里的分段状态
        List<Integer> statuses = new ArrayList<>();
        doAnswer(invocation -> statuses.add(chunkMapper.selectById(chunk.getId()).getStatus()))
                .when(indexService).validateKnowledgeVectorStore(any());
        doAnswer(invocation -> statuses.add(chunkMapper.selectById(chunk.getId()).getStatus()))
                .when(indexService).reindexKnowledgeChunk(any(), any());

        chunkService.updateKnowledgeChunkStatus(new AiKnowledgeChunkUpdateStatusReqVO().setId(chunk.getId()).setStatus(1));

        assertEquals(1, chunkMapper.selectById(chunk.getId()).getStatus());
        // 校验向量库时还是旧状态，重新索引时已是新状态；传入的是修改前的分段（带旧向量编号）
        assertEquals(ImmutableList.of(0, 1), statuses);
        ArgumentCaptor<AiKnowledgeChunkDO> reindexed = ArgumentCaptor.forClass(AiKnowledgeChunkDO.class);
        InOrder inOrder = inOrder(indexService);
        inOrder.verify(indexService).validateKnowledgeVectorStore(knowledge);
        inOrder.verify(indexService).reindexKnowledgeChunk(eq(knowledge), reindexed.capture());
        assertEquals("v1", reindexed.getValue().getVectorId());
        // 启停不改变文档的分段数
        assertEquals(0, documentMapper.selectById(document.getId()).getChunkCount());
    }

    @Test
    public void testUpdateKnowledgeChunkStatus_vectorStoreUnavailableKeepsStatus() {
        AiKnowledgeChunkDO chunk = insertChunk("内容", 1, 0, "v1");
        doThrow(new ServiceException(MODEL_NOT_EXISTS)).when(indexService).validateKnowledgeVectorStore(knowledge);

        assertServiceException(() -> chunkService.updateKnowledgeChunkStatus(
                new AiKnowledgeChunkUpdateStatusReqVO().setId(chunk.getId()).setStatus(1)), MODEL_NOT_EXISTS);

        assertEquals(0, chunkMapper.selectById(chunk.getId()).getStatus()); // 状态没有更新
        verify(indexService, never()).reindexKnowledgeChunk(any(), any());
    }

    // ========== 删除 ==========

    @Test
    public void testDeleteKnowledgeChunk_refreshesCountAndDeletesIndex() {
        AiKnowledgeChunkDO a = insertChunk("甲", 1, 0, "va");
        insertChunk("乙", 2, 0, "vb");
        documentMapper.updateById(new AiKnowledgeDocumentDO().setId(document.getId()).setChunkCount(2));

        chunkService.deleteKnowledgeChunk(a.getId());

        assertNull(chunkMapper.selectById(a.getId()));
        assertEquals(1, documentMapper.selectById(document.getId()).getChunkCount());
        ArgumentCaptor<List<AiKnowledgeChunkDO>> deleted = ArgumentCaptor.forClass(List.class);
        verify(indexService).deleteKnowledgeChunkIndexList(eq(1L), deleted.capture());
        assertEquals(ImmutableList.of(a.getId()), convertList(deleted.getValue(), AiKnowledgeChunkDO::getId));
        assertEquals("va", deleted.getValue().get(0).getVectorId());
        verify(documentImageService).updateKnowledgeDocumentImageListChunkIdToNullByChunkIds(ImmutableList.of(a.getId()));
        assertServiceException(() -> chunkService.deleteKnowledgeChunk(a.getId()), KNOWLEDGE_CHUNK_NOT_EXISTS);
    }

    @Test
    public void testDeleteKnowledgeChunkListByDocumentId() {
        AiKnowledgeChunkDO a = insertChunk("甲", 1, 0, "va");
        AiKnowledgeChunkDO b = insertChunk("乙", 2, 1, ""); // 禁用的没有向量

        chunkService.deleteKnowledgeChunkListByDocumentId(document.getId());

        assertEquals(0L, chunkMapper.selectCount());
        ArgumentCaptor<List<AiKnowledgeChunkDO>> deleted = ArgumentCaptor.forClass(List.class);
        verify(indexService).deleteKnowledgeChunkIndexList(eq(1L), deleted.capture());
        assertEquals(ImmutableList.of(a.getId(), b.getId()), convertList(deleted.getValue(), AiKnowledgeChunkDO::getId));
        verify(documentImageService).updateKnowledgeDocumentImageListChunkIdToNullByChunkIds(ImmutableList.of(a.getId(), b.getId()));
        verify(knowledgeService, never()).getKnowledge(any()); // 知识库是否还在由索引 Service 判断，不影响删除
        chunkService.deleteKnowledgeChunkListByDocumentId(document.getId()); // 没有分段：空操作
        verify(indexService, times(1)).deleteKnowledgeChunkIndexList(any(), anyList());
    }

}
