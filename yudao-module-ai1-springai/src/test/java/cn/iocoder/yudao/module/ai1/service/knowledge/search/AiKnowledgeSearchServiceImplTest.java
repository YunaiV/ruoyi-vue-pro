package cn.iocoder.yudao.module.ai1.service.knowledge.search;

import cn.hutool.core.io.IoUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.ai1.controller.admin.knowledge.vo.chunk.AiKnowledgeChunkSearchRespVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.knowledge.AiKnowledgeChunkDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.knowledge.AiKnowledgeDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.knowledge.AiKnowledgeDocumentDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.knowledge.AiKnowledgeDocumentImageDO;
import cn.iocoder.yudao.module.ai1.dal.mysql.knowledge.AiKnowledgeChunkMapper;
import cn.iocoder.yudao.module.ai1.dal.mysql.knowledge.AiKnowledgeDocumentMapper;
import cn.iocoder.yudao.module.ai1.enums.knowledge.AiKnowledgeChunkSourceEnum;
import cn.iocoder.yudao.module.ai1.enums.knowledge.AiKnowledgeFusionStrategyEnum;
import cn.iocoder.yudao.module.ai1.enums.knowledge.AiKnowledgeProcessStatusEnum;
import cn.iocoder.yudao.module.ai1.enums.model.AiModelTypeEnum;
import cn.iocoder.yudao.module.ai1.enums.model.AiPlatformEnum;
import cn.iocoder.yudao.module.ai1.framework.ai.core.rerank.CompatibleRerankModel;
import cn.iocoder.yudao.module.ai1.framework.ai.core.rerank.tongyi.TongYiRerankModel;
import cn.iocoder.yudao.module.ai1.framework.ai.config.YudaoAiProperties;
import cn.iocoder.yudao.module.ai1.service.knowledge.AiKnowledgeChunkService;
import cn.iocoder.yudao.module.ai1.service.knowledge.AiKnowledgeDocumentImageService;
import cn.iocoder.yudao.module.ai1.service.knowledge.AiKnowledgeDocumentService;
import cn.iocoder.yudao.module.ai1.service.knowledge.AiKnowledgeService;
import cn.iocoder.yudao.module.ai1.service.knowledge.index.elasticsearch.AiKnowledgeKeywordIndexer;
import cn.iocoder.yudao.module.ai1.service.knowledge.search.bo.AiKnowledgeChunkSearchReqBO;
import cn.iocoder.yudao.module.ai1.service.knowledge.search.bo.AiKnowledgeKeywordHitBO;
import cn.iocoder.yudao.module.ai1.service.knowledge.search.bo.AiKnowledgeRerankRespBO;
import cn.iocoder.yudao.module.ai1.service.model.AiModelService;
import cn.iocoder.yudao.module.ai1.util.AiKnowledgeUtils;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.KNOWLEDGE_KEYWORD_INDEX_UNAVAILABLE;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.KNOWLEDGE_SEARCH_FAIL;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.MODEL_USE_TYPE_ERROR;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * {@link AiKnowledgeSearchServiceImpl} 的单元测试：召回参数逐字段回落、向量 / 全文 / 混合路由与降级、失效命中过滤、
 * 重排与回退、邻近扩展、图片证据、召回次数；以及经重排模型（{@link TongYiRerankModel}、{@link CompatibleRerankModel}）调用重排服务时的分段编号映射与降级
 *
 * 全文索引 {@link AiKnowledgeKeywordIndexer} 为 mock：可用性、命中、失败都在它上面打桩；检索服务保留 spy 用于重排断言。
 * 重排服务由本地 HttpServer 模拟
 *
 * @author 芋道源码
 */
@Import(AiKnowledgeSearchServiceImpl.class)
public class AiKnowledgeSearchServiceImplTest extends BaseDbUnitTest {

    @MockitoSpyBean
    private AiKnowledgeSearchServiceImpl searchService;
    @Resource
    private AiKnowledgeChunkMapper chunkMapper;
    @Resource
    private AiKnowledgeDocumentMapper documentMapper;

    @MockitoBean
    private AiKnowledgeService knowledgeService;
    @MockitoBean
    private AiModelService modelService;
    @MockitoBean
    private AiKnowledgeDocumentImageService documentImageService;
    @MockitoBean
    private AiKnowledgeKeywordIndexer keywordIndexer;
    @MockitoBean
    private AiKnowledgeChunkService chunkService;
    @MockitoBean
    private AiKnowledgeDocumentService documentService;

    private static final Long RERANK_MODEL_ID = 66L;

    private final VectorStore vectorStore = mock(VectorStore.class);
    private AiKnowledgeDO knowledge;
    private AiKnowledgeDocumentDO document;
    private final List<Document> vectorResults = new ArrayList<>();

    /**
     * 模拟的重排服务：只在调用重排服务的用例里启动，见 {@link #rerankBaseUrl()}
     */
    private HttpServer rerankServer;
    private volatile String rerankLastPath;
    private volatile String rerankLastAuthorization;
    private volatile String rerankLastBody;
    private volatile int rerankStatus = 200;
    private volatile String rerankResponseBody;

    /**
     * 分段、文档的 Service 委托给真实 Mapper：检索读写的仍是 H2 里的数据
     */
    private void mockChunkAndDocumentService() {
        when(chunkService.getKnowledgeChunkList(any())).thenAnswer(invocation -> {
            Collection<Long> ids = invocation.getArgument(0);
            return ids.isEmpty() ? new ArrayList<>() : chunkMapper.selectByIds(ids);
        });
        when(chunkService.getKnowledgeChunkListByVectorIds(any())).thenAnswer(invocation -> {
            Collection<String> vectorIds = invocation.getArgument(0);
            return vectorIds.isEmpty() ? new ArrayList<>() : chunkMapper.selectListByVectorIds(vectorIds);
        });
        when(chunkService.getKnowledgeChunkNeighborList(any(), any(), any())).thenAnswer(invocation ->
                chunkMapper.selectListNeighbor(invocation.getArgument(0), invocation.getArgument(1), invocation.getArgument(2),
                        AiKnowledgeChunkSourceEnum.TEXT.getValue(), CommonStatusEnum.ENABLE.getStatus()));
        doAnswer(invocation -> {
            chunkMapper.updateRetrievalCountIncrByIds(invocation.getArgument(0));
            return null;
        }).when(chunkService).updateKnowledgeChunkRetrievalCountIncr(any());
        when(documentService.getKnowledgeDocumentList(any())).thenAnswer(invocation -> {
            Collection<Long> ids = invocation.getArgument(0);
            return ids.isEmpty() ? new ArrayList<>() : documentMapper.selectByIds(ids);
        });
        when(documentService.getKnowledgeDocumentMap(any())).thenAnswer(invocation -> {
            Collection<Long> ids = invocation.getArgument(0);
            return ids.isEmpty() ? ImmutableMap.of() : convertMap(documentMapper.selectByIds(ids), AiKnowledgeDocumentDO::getId);
        });
        doAnswer(invocation -> {
            documentMapper.updateRetrievalCountIncrByIds(invocation.getArgument(0));
            return null;
        }).when(documentService).updateKnowledgeDocumentRetrievalCountIncr(any());
    }

    @BeforeEach
    public void setUp() {
        knowledge = new AiKnowledgeDO().setId(1L).setName("库").setEmbeddingModelId(10L).setRetrievalMode("VECTOR")
                .setSearchConfig(new AiKnowledgeDO.SearchConfig().setTopK(3).setSimilarityThreshold(0.5D));
        when(knowledgeService.validateKnowledgeExists(1L)).thenReturn(knowledge);
        mockChunkAndDocumentService();
        when(modelService.getOrCreateVectorStore(eq(10L), anyMap())).thenReturn(vectorStore);
        when(vectorStore.similaritySearch(any(SearchRequest.class))).thenAnswer(invocation -> new ArrayList<>(vectorResults));
        when(keywordIndexer.isAvailable()).thenReturn(true);
        document = insertDocument("手册.pdf", AiKnowledgeProcessStatusEnum.COMPLETED.getValue(), 1L);
    }

    @AfterEach
    public void tearDown() {
        if (rerankServer != null) {
            rerankServer.stop(0);
        }
    }

    private AiKnowledgeDocumentDO insertDocument(String name, Integer processStatus, Long knowledgeId) {
        AiKnowledgeDocumentDO doc = new AiKnowledgeDocumentDO().setKnowledgeId(knowledgeId).setName(name).setContentLength(0)
                .setTokens(0).setRetrievalCount(0).setChunkCount(0).setImageCount(0).setProcessStatus(processStatus)
                .setChunkStrategy(1).setChunkMaxTokens(800).setSource(10);
        documentMapper.insert(doc);
        return doc;
    }

    private AiKnowledgeChunkDO insertChunk(AiKnowledgeDocumentDO doc, String content, int sort, int status, int source, Long knowledgeId) {
        AiKnowledgeChunkDO chunk = new AiKnowledgeChunkDO().setKnowledgeId(knowledgeId).setDocumentId(doc.getId())
                .setContent(content).setContentLength(content.length()).setTokens(content.length())
                .setVectorId("vec-" + content).setRetrievalCount(0).setStatus(status).setSort(sort)
                .setContentHash(StrUtil.repeat("h", 64)).setSource(source);
        chunkMapper.insert(chunk);
        return chunk;
    }

    private AiKnowledgeChunkDO textChunk(String content, int sort) {
        return insertChunk(document, content, sort, 0, AiKnowledgeChunkSourceEnum.TEXT.getValue(), 1L);
    }

    private void vectorHit(AiKnowledgeChunkDO chunk, double score) {
        vectorResults.add(Document.builder().id(chunk.getVectorId()).text(chunk.getContent()).score(score).build());
    }

    private static AiKnowledgeChunkSearchReqBO req(String query) {
        return new AiKnowledgeChunkSearchReqBO().setKnowledgeId(1L).setContent(query);
    }

    private static AiKnowledgeKeywordHitBO keywordHit(AiKnowledgeChunkDO chunk, double score) {
        return new AiKnowledgeKeywordHitBO().setChunkId(chunk.getId()).setDocumentId(chunk.getDocumentId()).setScore(score);
    }

    // ========== 参数回落 ==========

    @Test
    public void testResolveSearchConfig_fieldByFieldFallback() {
        // 库配置：topK 3、阈值 0.5；其余缺省补全
        AiKnowledgeDO.SearchConfig base = searchService.resolveSearchConfig(knowledge, null);
        assertEquals(3, base.getTopK());
        assertEquals(0.5D, base.getSimilarityThreshold());
        assertEquals(0, base.getNeighborChunkCount());
        assertEquals(AiKnowledgeFusionStrategyEnum.RRF.getValue(), base.getFusionStrategy());
        assertEquals(60, base.getRrfK());
        assertEquals(0.5D, base.getDenseWeight());

        // 只覆盖 topK：其余字段回落到库配置
        AiKnowledgeDO.SearchConfig topKOnly = searchService.resolveSearchConfig(knowledge, new AiKnowledgeDO.SearchConfig().setTopK(8));
        assertEquals(8, topKOnly.getTopK());
        assertEquals(0.5D, topKOnly.getSimilarityThreshold());

        // 阈值三态：空 = 用库值；0 = 本次不过滤；> 0 = 用该值
        assertEquals(0D, searchService.resolveSearchConfig(knowledge, new AiKnowledgeDO.SearchConfig().setSimilarityThreshold(0D)).getSimilarityThreshold());
        assertEquals(0.9D, searchService.resolveSearchConfig(knowledge, new AiKnowledgeDO.SearchConfig().setSimilarityThreshold(0.9D)).getSimilarityThreshold());

        // 候选数不得小于 Top K
        AiKnowledgeDO.SearchConfig candidates = searchService.resolveSearchConfig(knowledge,
                new AiKnowledgeDO.SearchConfig().setRecallCandidateCount(1).setRerankCandidateCount(2));
        assertEquals(3, candidates.getRecallCandidateCount());
        assertEquals(3, candidates.getRerankCandidateCount());

        // 库没有任何配置：全部取缺省
        AiKnowledgeDO empty = new AiKnowledgeDO().setId(2L);
        assertEquals(AiKnowledgeUtils.DEFAULT_TOP_K, searchService.resolveSearchConfig(empty, null).getTopK());
        assertEquals(0D, searchService.resolveSearchConfig(empty, null).getSimilarityThreshold());
    }

    @Test
    public void testSearch_requestOverridesPassedToVectorStore() {
        searchService.searchKnowledgeChunk(req("问题").setSearchConfig(new AiKnowledgeDO.SearchConfig().setTopK(2).setSimilarityThreshold(0D)));

        ArgumentCaptor<SearchRequest> captor = ArgumentCaptor.forClass(SearchRequest.class);
        verify(vectorStore).similaritySearch(captor.capture());
        assertEquals(2, captor.getValue().getTopK()); // 只向量、不重排：召回数 = topK
        assertEquals(0D, captor.getValue().getSimilarityThreshold()); // 本次不过滤
        assertEquals("问题", captor.getValue().getQuery());
    }

    @Test
    public void testSearch_response_effectiveParams() {
        AiKnowledgeChunkSearchRespVO resp = searchService.searchKnowledgeChunk(req("问题").setRerankModelId(null));
        assertEquals("VECTOR", resp.getMode());
        assertFalse(resp.getDegraded());
        assertEquals(3, resp.getEffective().getSearchConfig().getTopK());
        assertNull(resp.getEffective().getRerankModelId());
        assertTrue(resp.getList().isEmpty());
    }

    // ========== 向量检索与失效过滤 ==========

    @Test
    public void testSearch_vector_filtersInvalidHitsAndSorts() {
        AiKnowledgeChunkDO good = textChunk("甲", 1);
        AiKnowledgeChunkDO better = textChunk("乙", 2);
        AiKnowledgeChunkDO disabled = insertChunk(document, "丙", 3, 1, 10, 1L); // 分段停用
        AiKnowledgeDocumentDO failedDoc = insertDocument("坏.pdf", AiKnowledgeProcessStatusEnum.FAILED.getValue(), 1L);
        AiKnowledgeChunkDO ofFailedDoc = insertChunk(failedDoc, "丁", 1, 0, 10, 1L); // 文档未处理完成，不参与召回
        AiKnowledgeChunkDO otherKnowledge = insertChunk(document, "戊", 4, 0, 10, 2L); // 其他知识库
        vectorHit(good, 0.7);
        vectorHit(disabled, 0.99);
        vectorHit(ofFailedDoc, 0.98);
        vectorHit(otherKnowledge, 0.97);
        vectorHit(better, 0.9);

        AiKnowledgeChunkSearchRespVO resp = searchService.searchKnowledgeChunk(req("问题"));

        assertEquals(ImmutableList.of(better.getId(), good.getId()), resp.getList().stream().map(AiKnowledgeChunkSearchRespVO.Item::getChunkId).collect(Collectors.toList()));
        AiKnowledgeChunkSearchRespVO.Item first = resp.getList().get(0);
        assertEquals(0.9D, first.getScore());
        assertEquals(0.9D, first.getVectorScore());
        assertNull(first.getKeywordScore());
        assertNull(first.getRerankScore());
        assertEquals("VECTOR", first.getRoute());
        assertEquals("手册.pdf", first.getDocumentName());
        assertEquals(2, first.getSort());
        assertEquals(2, resp.getDiagnostics().getVectorCount()); // 失效命中不计入
        verify(keywordIndexer, never()).search(any(), anyString(), anyInt());
    }

    @Test
    public void testSearch_truncatesToTopK() {
        for (int i = 1; i <= 5; i++) {
            vectorHit(textChunk("内容" + i, i), 0.9 - i * 0.1);
        }
        AiKnowledgeChunkSearchRespVO resp = searchService.searchKnowledgeChunk(req("问题"));
        assertEquals(3, resp.getList().size()); // 库配置 topK = 3
        assertEquals("内容1", resp.getList().get(0).getContent());
    }

    @Test
    public void testSearch_incrementsRetrievalCount() {
        AiKnowledgeChunkDO chunk = textChunk("甲", 1);
        textChunk("未命中", 2);
        vectorHit(chunk, 0.8);

        searchService.searchKnowledgeChunk(req("问题"));
        searchService.searchKnowledgeChunk(req("问题"));

        assertEquals(2, chunkMapper.selectById(chunk.getId()).getRetrievalCount());
        assertEquals(2, documentMapper.selectById(document.getId()).getRetrievalCount());
    }

    // ========== 全文与混合 ==========

    @Test
    public void testSearch_hybrid_fusesBothRoutes() {
        knowledge.setRetrievalMode("HYBRID");
        AiKnowledgeChunkDO onlyVector = textChunk("只向量", 1);
        AiKnowledgeChunkDO both = textChunk("两路", 2);
        AiKnowledgeChunkDO onlyKeyword = textChunk("只全文", 3);
        vectorHit(onlyVector, 0.9);
        vectorHit(both, 0.8);
        doReturn(ImmutableList.of(keywordHit(both, 12.5), keywordHit(onlyKeyword, 8.0)))
                .when(keywordIndexer).search(eq(knowledge), eq("E1001"), anyInt());

        AiKnowledgeChunkSearchRespVO resp = searchService.searchKnowledgeChunk(req("E1001"));

        assertEquals("HYBRID", resp.getMode());
        assertFalse(resp.getDegraded());
        assertEquals(3, resp.getList().size());
        // 两路都命中的分段 RRF 分最高
        AiKnowledgeChunkSearchRespVO.Item top = resp.getList().get(0);
        assertEquals(both.getId(), top.getChunkId());
        assertEquals("BOTH", top.getRoute());
        assertEquals(0.8D, top.getVectorScore());
        assertEquals(12.5D, top.getKeywordScore());
        assertNotNull(top.getFusedScore());
        assertEquals(top.getFusedScore(), top.getScore()); // 没有重排：排序分 = 融合分
        assertEquals("KEYWORD", resp.getList().stream().filter(i -> i.getChunkId().equals(onlyKeyword.getId())).findFirst().get().getRoute());
        assertEquals(2, resp.getDiagnostics().getVectorCount());
        assertEquals(2, resp.getDiagnostics().getKeywordCount());
        assertEquals(3, resp.getDiagnostics().getFusedCount());
        // 混合模式每路召回候选 = topK * 4
        ArgumentCaptor<SearchRequest> captor = ArgumentCaptor.forClass(SearchRequest.class);
        verify(vectorStore).similaritySearch(captor.capture());
        assertEquals(12, captor.getValue().getTopK());
    }

    @Test
    public void testSearch_hybrid_keywordUnavailableDegradesToVector() {
        knowledge.setRetrievalMode("HYBRID");
        when(keywordIndexer.isAvailable()).thenReturn(false);
        vectorHit(textChunk("甲", 1), 0.8);

        AiKnowledgeChunkSearchRespVO resp = searchService.searchKnowledgeChunk(req("问题"));

        assertEquals("VECTOR", resp.getMode());
        assertTrue(resp.getDegraded());
        assertEquals(1, resp.getDegradeReasons().size());
        assertTrue(resp.getDegradeReasons().get(0).contains("仅返回向量检索结果"));
        assertEquals(1, resp.getList().size());
        verify(keywordIndexer, never()).search(any(), anyString(), anyInt());
    }

    @Test
    public void testSearch_hybrid_keywordFailureDegradesToVector() {
        knowledge.setRetrievalMode("HYBRID");
        doThrow(new IllegalStateException("ES 超时")).when(keywordIndexer).search(any(), anyString(), anyInt());
        vectorHit(textChunk("甲", 1), 0.8);

        AiKnowledgeChunkSearchRespVO resp = searchService.searchKnowledgeChunk(req("问题"));

        assertEquals("VECTOR", resp.getMode());
        assertTrue(resp.getDegraded());
        assertTrue(resp.getDegradeReasons().get(0).contains("ES 超时"));
        assertEquals(1, resp.getList().size());
    }

    @Test
    public void testSearch_hybrid_keywordFailureWithoutMessage_showsExceptionClassName() {
        knowledge.setRetrievalMode("HYBRID");
        vectorHit(textChunk("甲", 1), 0.8);

        // 全文路的异常没有消息：降级原因用异常类名，不能出现 null
        doThrow(new IllegalStateException()).when(keywordIndexer).search(any(), anyString(), anyInt());
        AiKnowledgeChunkSearchRespVO resp = searchService.searchKnowledgeChunk(req("问题"));
        assertEquals("VECTOR", resp.getMode());
        assertEquals(ImmutableList.of("全文检索失败，本次仅返回向量检索结果：IllegalStateException"), resp.getDegradeReasons());
        assertEquals(1, resp.getList().size());

        // 消息为空白：同样用异常类名
        doThrow(new IllegalStateException("  ")).when(keywordIndexer).search(any(), anyString(), anyInt());
        resp = searchService.searchKnowledgeChunk(req("问题"));
        assertEquals(ImmutableList.of("全文检索失败，本次仅返回向量检索结果：IllegalStateException"), resp.getDegradeReasons());
    }

    @Test
    public void testSearch_keywordMode_skipsVectorWhenKeywordWorks() {
        knowledge.setRetrievalMode("KEYWORD");
        AiKnowledgeChunkDO chunk = textChunk("错误码 E1001", 1);
        doReturn(ImmutableList.of(keywordHit(chunk, 9.0))).when(keywordIndexer).search(any(), anyString(), anyInt());

        AiKnowledgeChunkSearchRespVO resp = searchService.searchKnowledgeChunk(req("E1001"));

        assertEquals("KEYWORD", resp.getMode());
        assertFalse(resp.getDegraded());
        assertEquals(9.0D, resp.getList().get(0).getScore());
        verifyNoInteractions(vectorStore);
    }

    @Test
    public void testSearch_keywordMode_unavailableFailsWithoutFallback() {
        knowledge.setRetrievalMode("KEYWORD");
        when(keywordIndexer.isAvailable()).thenReturn(false);
        vectorHit(textChunk("甲", 1), 0.8);

        // 全文模式严格执行：引擎不可用直接报错，不回退向量
        assertServiceException(() -> searchService.searchKnowledgeChunk(req("问题")), KNOWLEDGE_KEYWORD_INDEX_UNAVAILABLE);
        verifyNoInteractions(vectorStore);
    }

    @Test
    public void testSearch_vectorMode_failureDoesNotFallBackToKeyword() {
        when(vectorStore.similaritySearch(any(SearchRequest.class))).thenThrow(new IllegalArgumentException("向量库异常"));

        assertServiceException(() -> searchService.searchKnowledgeChunk(req("问题")), KNOWLEDGE_SEARCH_FAIL, "向量库异常");
        verify(keywordIndexer, never()).search(any(), anyString(), anyInt());
    }

    @Test
    public void testSearch_hybrid_vectorFailureReturnsKeywordAndMarksDegraded() {
        knowledge.setRetrievalMode("HYBRID");
        when(vectorStore.similaritySearch(any(SearchRequest.class))).thenThrow(new IllegalArgumentException("向量库异常"));
        AiKnowledgeChunkDO chunk = textChunk("错误码 E1001", 1);
        doReturn(ImmutableList.of(keywordHit(chunk, 9.0))).when(keywordIndexer).search(any(), anyString(), anyInt());

        AiKnowledgeChunkSearchRespVO resp = searchService.searchKnowledgeChunk(req("E1001"));

        assertEquals("KEYWORD", resp.getMode());
        assertEquals("HYBRID", resp.getEffective().getRetrievalMode());
        assertTrue(resp.getDegraded());
        assertEquals(1, resp.getDegradeReasons().size());
        assertTrue(resp.getDegradeReasons().get(0).contains("向量检索失败，本次仅返回全文检索结果"));
        assertTrue(resp.getDegradeReasons().get(0).contains("向量库异常"));
        assertEquals(ImmutableList.of(chunk.getId()), resp.getList().stream().map(AiKnowledgeChunkSearchRespVO.Item::getChunkId).collect(Collectors.toList()));
    }

    @Test
    public void testSearch_hybrid_bothRoutesFailThrows() {
        knowledge.setRetrievalMode("HYBRID");
        when(vectorStore.similaritySearch(any(SearchRequest.class))).thenThrow(new IllegalArgumentException("向量库异常"));
        when(keywordIndexer.isAvailable()).thenReturn(false);

        ServiceException ex = assertThrows(ServiceException.class, () -> searchService.searchKnowledgeChunk(req("问题")));
        assertEquals(KNOWLEDGE_SEARCH_FAIL.getCode(), ex.getCode());
        assertTrue(ex.getMessage().contains("向量库异常"));
        assertTrue(ex.getMessage().contains("Elasticsearch"));
    }

    @Test
    public void testSearch_requestModeOverride_onlyAffectsThisRequest() {
        // 库配置为向量模式，本次请求覆盖为混合：两路都执行，库配置不变、不写库
        AiKnowledgeChunkDO both = textChunk("两路", 1);
        vectorHit(both, 0.8);
        doReturn(ImmutableList.of(keywordHit(both, 5.0))).when(keywordIndexer).search(any(), anyString(), anyInt());

        AiKnowledgeChunkSearchRespVO resp = searchService.searchKnowledgeChunk(req("两路").setRetrievalMode("HYBRID"));

        assertEquals("HYBRID", resp.getMode());
        assertEquals("HYBRID", resp.getEffective().getRetrievalMode());
        assertEquals("VECTOR", knowledge.getRetrievalMode());
        verify(knowledgeService).validateKnowledgeExists(1L);
        verifyNoMoreInteractions(knowledgeService);

        // 不带覆盖的下一次请求，仍按库配置的向量模式执行
        clearInvocations(searchService, keywordIndexer);
        AiKnowledgeChunkSearchRespVO next = searchService.searchKnowledgeChunk(req("两路"));
        assertEquals("VECTOR", next.getMode());
        assertEquals("VECTOR", next.getEffective().getRetrievalMode());
        verify(keywordIndexer, never()).search(any(), anyString(), anyInt());
    }

    @Test
    public void testSearch_keywordHitsOfInvalidChunksFiltered() {
        knowledge.setRetrievalMode("KEYWORD");
        AiKnowledgeChunkDO disabled = insertChunk(document, "停用", 1, 1, 10, 1L);
        AiKnowledgeChunkDO good = textChunk("好", 2);
        doReturn(ImmutableList.of(keywordHit(disabled, 9.0), keywordHit(good, 5.0))).when(keywordIndexer).search(any(), anyString(), anyInt());

        AiKnowledgeChunkSearchRespVO resp = searchService.searchKnowledgeChunk(req("问题"));

        assertEquals(1, resp.getList().size()); // 索引里残留的失效命中，返回前再过滤
        assertEquals(good.getId(), resp.getList().get(0).getChunkId());
    }

    @Test
    public void testSearch_keywordMode_noHitReturnsEmptyWithoutDegrade() {
        knowledge.setRetrievalMode("KEYWORD");
        textChunk("甲", 1);

        // 全文索引可用但没有命中（mock 缺省返回空列表）：正常的空结果，不是降级，也不回退向量
        AiKnowledgeChunkSearchRespVO resp = searchService.searchKnowledgeChunk(req("问题"));

        assertEquals("KEYWORD", resp.getMode());
        assertFalse(resp.getDegraded());
        assertTrue(resp.getList().isEmpty());
        verify(keywordIndexer).search(eq(knowledge), eq("问题"), anyInt());
        verifyNoInteractions(vectorStore);
    }

    @Test
    public void testSearch_keywordMode_blankQueryAndUnavailable_stillFails() {
        knowledge.setRetrievalMode("KEYWORD");
        when(keywordIndexer.isAvailable()).thenReturn(false);

        // 管理端只校验非空，纯空格能进入：先判断可用性，不可用时报错，而不是当作“没有命中”
        assertServiceException(() -> searchService.searchKnowledgeChunk(req("  ")), KNOWLEDGE_KEYWORD_INDEX_UNAVAILABLE);
        verify(keywordIndexer, never()).search(any(), anyString(), anyInt());
    }

    @Test
    public void testSearch_hybrid_blankQueryAndUnavailable_degradesToVector() {
        knowledge.setRetrievalMode("HYBRID");
        when(keywordIndexer.isAvailable()).thenReturn(false);
        vectorHit(textChunk("甲", 1), 0.8);

        AiKnowledgeChunkSearchRespVO resp = searchService.searchKnowledgeChunk(req("  "));

        assertEquals("VECTOR", resp.getMode());
        assertTrue(resp.getDegraded());
        assertTrue(resp.getDegradeReasons().get(0).contains("仅返回向量检索结果"));
        assertEquals(1, resp.getList().size());
        verify(keywordIndexer, never()).search(any(), anyString(), anyInt());
    }

    @Test
    public void testSearch_keywordMode_blankQueryAndAvailable_emptyResult() {
        knowledge.setRetrievalMode("KEYWORD");

        // 可用时空白查询交给全文索引，由它返回空列表
        AiKnowledgeChunkSearchRespVO resp = searchService.searchKnowledgeChunk(req("  "));

        assertFalse(resp.getDegraded());
        assertTrue(resp.getList().isEmpty());
        verify(keywordIndexer).search(eq(knowledge), eq("  "), anyInt());
    }

    /**
     * 不使用 mock 的全文索引：门面的可用性检查在前，全文索引内部的“空白查询返回空”在后
     */
    @Test
    public void testSearch_keywordMode_blankQueryAndEsDisabled_realIndexerStillFails() {
        knowledge.setRetrievalMode("KEYWORD");
        YudaoAiProperties properties = new YudaoAiProperties();
        properties.getKnowledge().getElasticsearch().setEnabled(false);
        AiKnowledgeKeywordIndexer realIndexer = new AiKnowledgeKeywordIndexer();
        ReflectionTestUtils.setField(realIndexer, "aiProperties", properties);
        AiKnowledgeSearchServiceImpl realService = new AiKnowledgeSearchServiceImpl();
        ReflectionTestUtils.setField(realService, "knowledgeService", knowledgeService);
        ReflectionTestUtils.setField(realService, "knowledgeKeywordIndexer", realIndexer);

        // 全文索引单独调用：空白查询直接返回空，不判断可用性
        assertTrue(realIndexer.search(knowledge, "  ", 5).isEmpty());
        // 经过门面：先判断可用性，报错
        assertServiceException(() -> realService.searchKnowledgeChunk(req("  ")), KNOWLEDGE_KEYWORD_INDEX_UNAVAILABLE);
        assertServiceException(() -> realService.searchKnowledgeChunk(req("问题")), KNOWLEDGE_KEYWORD_INDEX_UNAVAILABLE);
    }

    // ========== 重排 ==========

    @Test
    public void testSearch_rerank_reordersAndScores() {
        knowledge.setRerankModelId(20L);
        AiKnowledgeChunkDO a = textChunk("甲", 1);
        AiKnowledgeChunkDO b = textChunk("乙", 2);
        vectorHit(a, 0.9);
        vectorHit(b, 0.8);
        AiKnowledgeRerankRespBO rerankResult = new AiKnowledgeRerankRespBO().setDegraded(false).setHits(ImmutableList.of(
                new AiKnowledgeRerankRespBO.Hit().setChunkId(b.getId()).setScore(0.95),
                new AiKnowledgeRerankRespBO.Hit().setChunkId(a.getId()).setScore(0.4)));
        doReturn(rerankResult).when(searchService).rerank(eq(20L), eq("问题"), anyMap(), eq(3));

        AiKnowledgeChunkSearchRespVO resp = searchService.searchKnowledgeChunk(req("问题"));

        assertEquals(ImmutableList.of(b.getId(), a.getId()), resp.getList().stream().map(AiKnowledgeChunkSearchRespVO.Item::getChunkId).collect(Collectors.toList()));
        assertEquals(0.95D, resp.getList().get(0).getRerankScore());
        assertEquals(0.95D, resp.getList().get(0).getScore()); // 排序分取重排分
        assertEquals(0.8D, resp.getList().get(0).getVectorScore()); // 原始分数保留用于诊断
        assertEquals(20L, resp.getEffective().getRerankModelId());
        // 有重排：向量召回候选 = topK * 4
        ArgumentCaptor<SearchRequest> captor = ArgumentCaptor.forClass(SearchRequest.class);
        verify(vectorStore).similaritySearch(captor.capture());
        assertEquals(12, captor.getValue().getTopK());
        // 候选内容按融合顺序传入
        ArgumentCaptor<Map<Long, String>> candidates = ArgumentCaptor.forClass(Map.class);
        verify(searchService).rerank(eq(20L), eq("问题"), candidates.capture(), eq(3));
        assertEquals(ImmutableList.of(a.getId(), b.getId()), new ArrayList<>(candidates.getValue().keySet()));
    }

    @Test
    public void testSearch_rerank_requestModelOverridesKnowledge() {
        knowledge.setRerankModelId(20L);
        vectorHit(textChunk("甲", 1), 0.9);
        doReturn(new AiKnowledgeRerankRespBO().setDegraded(true).setDegradeReason("x"))
                .when(searchService).rerank(anyLong(), anyString(), anyMap(), anyInt());

        AiKnowledgeChunkSearchRespVO resp = searchService.searchKnowledgeChunk(req("问题").setRerankModelId(21L));

        assertEquals(21L, resp.getEffective().getRerankModelId());
        verify(searchService).rerank(eq(21L), anyString(), anyMap(), anyInt());
        verify(searchService, never()).rerank(eq(20L), anyString(), anyMap(), anyInt());
    }

    @Test
    public void testSearch_rerank_failureFallsBackAndMarksDegraded() {
        knowledge.setRerankModelId(20L);
        AiKnowledgeChunkDO a = textChunk("甲", 1);
        vectorHit(a, 0.9);
        doReturn(new AiKnowledgeRerankRespBO().setDegraded(true).setDegradeReason("服务超时"))
                .when(searchService).rerank(anyLong(), anyString(), anyMap(), anyInt());

        AiKnowledgeChunkSearchRespVO resp = searchService.searchKnowledgeChunk(req("问题"));

        assertTrue(resp.getDegraded());
        assertTrue(resp.getDegradeReasons().get(0).contains("服务超时"));
        assertEquals(1, resp.getList().size());
        assertNull(resp.getList().get(0).getRerankScore());
        assertEquals(0.9D, resp.getList().get(0).getScore()); // 回退为召回结果的顺序与分数
    }

    // ========== 重排：调用重排服务 ==========

    /**
     * 模拟的重排服务地址：首次使用时启动本地 HttpServer
     */
    private String rerankBaseUrl() {
        if (rerankServer == null) {
            try {
                rerankServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            } catch (IOException ex) {
                throw new UncheckedIOException(ex);
            }
            rerankServer.createContext("/", this::handleRerank);
            rerankServer.start();
        }
        return "http://127.0.0.1:" + rerankServer.getAddress().getPort();
    }

    private void handleRerank(HttpExchange exchange) throws IOException {
        rerankLastPath = exchange.getRequestURI().getPath();
        rerankLastAuthorization = exchange.getRequestHeaders().getFirst("Authorization");
        rerankLastBody = new String(IoUtil.readBytes(exchange.getRequestBody(), false), StandardCharsets.UTF_8);
        byte[] bytes = rerankResponseBody.getBytes(StandardCharsets.UTF_8);
        exchange.sendResponseHeaders(rerankStatus, bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }

    /**
     * 模型 Service 返回指向本地重排服务的重排模型；非重排类型的模型，按模型 Service 的行为抛出类型错误
     */
    private void givenRerankModel(AiPlatformEnum platform, String providerUrl, int modelType) {
        if (ObjUtil.notEqual(modelType, AiModelTypeEnum.RERANK.getType())) {
            when(modelService.getRerankModel(RERANK_MODEL_ID)).thenThrow(new ServiceException(MODEL_USE_TYPE_ERROR));
            return;
        }
        // 与模型工厂一致：阿里云用 TongYiRerankModel，其它平台用通用协议的 CompatibleRerankModel
        when(modelService.getRerankModel(RERANK_MODEL_ID)).thenReturn(platform == AiPlatformEnum.ALIBABA
                ? new TongYiRerankModel("sk-test", providerUrl, null, "rerank-model")
                : new CompatibleRerankModel("sk-test", providerUrl, null, "rerank-model"));
    }

    private static Map<Long, String> rerankCandidates() {
        Map<Long, String> map = new LinkedHashMap<>();
        map.put(101L, "第一段");
        map.put(102L, "第二段");
        map.put(103L, "第三段");
        return map;
    }

    private static List<Long> rerankIds(AiKnowledgeRerankRespBO result) {
        return result.getHits().stream().map(AiKnowledgeRerankRespBO.Hit::getChunkId).collect(Collectors.toList());
    }

    @Test
    public void testRerank_openAiCompatible_reordersByScore() {
        givenRerankModel(AiPlatformEnum.SILICONFLOW, rerankBaseUrl() + "/v1", AiModelTypeEnum.RERANK.getType());
        rerankResponseBody = "{\"results\":[{\"index\":2,\"relevance_score\":0.91},{\"index\":0,\"relevance_score\":0.33},{\"index\":1,\"relevance_score\":0.05}]}";

        AiKnowledgeRerankRespBO result = searchService.rerank(RERANK_MODEL_ID, "查询", rerankCandidates(), 2);

        assertFalse(result.isDegraded());
        assertEquals(Arrays.asList(103L, 101L), rerankIds(result)); // 按分数降序并截断到 topN
        assertEquals(0.91, result.getHits().get(0).getScore());
        assertEquals("/v1/rerank", rerankLastPath);
        assertEquals("Bearer sk-test", rerankLastAuthorization);
        Map<String, Object> body = JsonUtils.parseObject(rerankLastBody, Map.class);
        assertEquals("rerank-model", body.get("model"));
        assertEquals("查询", body.get("query"));
        assertEquals(2, body.get("top_n"));
        assertEquals(Arrays.asList("第一段", "第二段", "第三段"), body.get("documents"));
    }

    @Test
    public void testRerank_dashScope_nativeProtocol() {
        givenRerankModel(AiPlatformEnum.ALIBABA, rerankBaseUrl() + "/api/v1/services/rerank/text-rerank/text-rerank",
                AiModelTypeEnum.RERANK.getType());
        rerankResponseBody = "{\"output\":{\"results\":[{\"index\":1,\"relevance_score\":0.8},{\"index\":0,\"relevance_score\":0.2}]}}";

        AiKnowledgeRerankRespBO result = searchService.rerank(RERANK_MODEL_ID, "查询", rerankCandidates(), 5);

        assertFalse(result.isDegraded());
        assertEquals(Arrays.asList(102L, 101L), rerankIds(result));
        assertEquals("/api/v1/services/rerank/text-rerank/text-rerank", rerankLastPath);
        Map<?, ?> body = JsonUtils.parseObject(rerankLastBody, Map.class);
        assertEquals("查询", ((Map<?, ?>) body.get("input")).get("query"));
        assertEquals(3, ((Map<?, ?>) body.get("parameters")).get("top_n")); // topN 不超过候选数
    }

    @Test
    public void testRerank_noModelId_degradesKeepingOrder() {
        AiKnowledgeRerankRespBO result = searchService.rerank(null, "查询", rerankCandidates(), 2);

        assertTrue(result.isDegraded());
        assertEquals(Arrays.asList(101L, 102L), rerankIds(result));
        assertNull(result.getHits().get(0).getScore());
        assertNotNull(result.getDegradeReason());
        verifyNoInteractions(modelService);
    }

    @Test
    public void testRerank_notRerankModel_degrades() {
        givenRerankModel(AiPlatformEnum.SILICONFLOW, rerankBaseUrl() + "/v1", AiModelTypeEnum.CHAT.getType());

        AiKnowledgeRerankRespBO result = searchService.rerank(RERANK_MODEL_ID, "查询", rerankCandidates(), 3);

        assertTrue(result.isDegraded());
        assertEquals("所选模型不是重排序模型", result.getDegradeReason());
        assertEquals(Arrays.asList(101L, 102L, 103L), rerankIds(result));
    }

    @Test
    public void testRerank_modelDisabled_degradesWithoutThrowing() {
        when(modelService.getRerankModel(RERANK_MODEL_ID)).thenThrow(new IllegalStateException("模型已禁用"));

        AiKnowledgeRerankRespBO result = searchService.rerank(RERANK_MODEL_ID, "查询", rerankCandidates(), 3);

        assertTrue(result.isDegraded());
        assertEquals(3, result.getHits().size());
    }

    @Test
    public void testRerank_httpError_degrades_withoutLeakingBody() {
        givenRerankModel(AiPlatformEnum.SILICONFLOW, rerankBaseUrl() + "/v1", AiModelTypeEnum.RERANK.getType());
        rerankStatus = 500;
        rerankResponseBody = "{\"error\":\"internal secret details\"}";

        AiKnowledgeRerankRespBO result = searchService.rerank(RERANK_MODEL_ID, "查询", rerankCandidates(), 3);

        assertTrue(result.isDegraded());
        assertEquals("重排服务返回 HTTP 500", result.getDegradeReason());
        assertFalse(result.getDegradeReason().contains("secret"));
    }

    @Test
    public void testRerank_malformedOrEmptyResults_degrades() {
        givenRerankModel(AiPlatformEnum.SILICONFLOW, rerankBaseUrl() + "/v1", AiModelTypeEnum.RERANK.getType());

        rerankResponseBody = "{\"results\":[]}";
        AiKnowledgeRerankRespBO empty = searchService.rerank(RERANK_MODEL_ID, "查询", rerankCandidates(), 3);
        assertTrue(empty.isDegraded());
        assertEquals("重排服务没有返回结果", empty.getDegradeReason());

        rerankResponseBody = "not json";
        AiKnowledgeRerankRespBO malformed = searchService.rerank(RERANK_MODEL_ID, "查询", rerankCandidates(), 3);
        assertTrue(malformed.isDegraded());
        assertEquals("重排失败", malformed.getDegradeReason());

        rerankResponseBody = "{\"results\":[{\"index\":99,\"relevance_score\":1.0}]}"; // 下标越界
        assertTrue(searchService.rerank(RERANK_MODEL_ID, "查询", rerankCandidates(), 3).isDegraded());
    }

    @Test
    public void testRerank_serverDown_degrades() {
        givenRerankModel(AiPlatformEnum.SILICONFLOW, rerankBaseUrl() + "/v1", AiModelTypeEnum.RERANK.getType());
        rerankServer.stop(0);

        AiKnowledgeRerankRespBO result = searchService.rerank(RERANK_MODEL_ID, "查询", rerankCandidates(), 3);

        assertTrue(result.isDegraded());
        assertEquals("重排服务不可达或超时", result.getDegradeReason());
        assertEquals(3, result.getHits().size());
    }

    @Test
    public void testRerank_emptyCandidates() {
        AiKnowledgeRerankRespBO result = searchService.rerank(RERANK_MODEL_ID, "查询", new LinkedHashMap<>(), 3);

        assertFalse(result.isDegraded());
        assertTrue(result.getHits().isEmpty());
    }

    // ========== 邻近扩展 ==========

    @Test
    public void testSearch_neighborExpansion() {
        knowledge.setSearchConfig(knowledge.getSearchConfig().setNeighborChunkCount(1));
        AiKnowledgeChunkDO c1 = textChunk("前一段", 1);
        AiKnowledgeChunkDO c2 = textChunk("命中段", 2);
        AiKnowledgeChunkDO c3 = textChunk("后一段", 3);
        textChunk("太远", 5);
        vectorHit(c2, 0.9);

        AiKnowledgeChunkSearchRespVO.Item item = searchService.searchKnowledgeChunk(req("问题")).getList().get(0);

        assertEquals(c2.getId(), item.getChunkId());
        assertEquals(ImmutableList.of("前一段"), item.getNeighborBefore().stream().map(AiKnowledgeChunkSearchRespVO.Neighbor::getContent).collect(Collectors.toList()));
        assertEquals(ImmutableList.of("后一段"), item.getNeighborAfter().stream().map(AiKnowledgeChunkSearchRespVO.Neighbor::getContent).collect(Collectors.toList()));
        assertEquals(c1.getId(), item.getNeighborBefore().get(0).getChunkId());
        assertEquals(c3.getId(), item.getNeighborAfter().get(0).getChunkId());
    }

    @Test
    public void testSearch_neighborExpansion_skipsDisabledImageAndOtherHits() {
        AiKnowledgeChunkDO before = insertChunk(document, "停用的前文", 1, 1, 10, 1L); // 停用
        AiKnowledgeChunkDO hit = textChunk("命中", 2);
        AiKnowledgeChunkDO imageChunk = insertChunk(document, "图片分段", 3, 0, AiKnowledgeChunkSourceEnum.IMAGE.getValue(), 1L); // 图片不作为邻近正文
        AiKnowledgeChunkDO anotherHit = textChunk("另一个命中", 4);
        vectorHit(hit, 0.9);
        vectorHit(anotherHit, 0.8);

        // 请求覆盖邻近数为 2：库配置为 0
        AiKnowledgeChunkSearchRespVO resp = searchService.searchKnowledgeChunk(req("问题")
                .setSearchConfig(new AiKnowledgeDO.SearchConfig().setNeighborChunkCount(2)));

        AiKnowledgeChunkSearchRespVO.Item item = resp.getList().get(0);
        assertTrue(item.getNeighborBefore().isEmpty());
        assertTrue(item.getNeighborAfter().isEmpty()); // 已经作为独立命中返回的分段，不再作为邻近重复
        assertNotNull(before);
        assertNotNull(imageChunk);
    }

    @Test
    public void testSearch_neighborExpansion_defaultOff() {
        textChunk("前", 1);
        AiKnowledgeChunkDO hit = textChunk("命中", 2);
        vectorHit(hit, 0.9);
        AiKnowledgeChunkSearchRespVO.Item item = searchService.searchKnowledgeChunk(req("问题")).getList().get(0);
        assertTrue(item.getNeighborBefore().isEmpty());
        assertTrue(item.getNeighborAfter().isEmpty());
    }

    // ========== 图片证据 ==========

    @Test
    public void testSearch_imageEvidenceForImageChunks() {
        AiKnowledgeChunkDO imageChunk = insertChunk(document, "图 5 合格证列表", 1, 0, AiKnowledgeChunkSourceEnum.IMAGE.getValue(), 1L);
        AiKnowledgeChunkDO textChunk = textChunk("普通文本", 2);
        vectorHit(imageChunk, 0.9);
        vectorHit(textChunk, 0.8);
        AiKnowledgeDocumentImageDO image = new AiKnowledgeDocumentImageDO().setId(7L).setChunkId(imageChunk.getId()).setPageNo(3)
                .setUrl("https://oss/tmp/7.png").setCaption("图 5 合格证列表").setFigureNo("图 5")
                .setFigureTitle("合格证列表").setSectionTitle("2.3").setOcrText("OCR");
        when(documentImageService.getKnowledgeDocumentImageListByChunkIds(any())).thenReturn(ImmutableList.of(image));

        AiKnowledgeChunkSearchRespVO resp = searchService.searchKnowledgeChunk(req("合格证"));

        AiKnowledgeChunkSearchRespVO.Item imageItem = resp.getList().get(0);
        assertEquals(1, imageItem.getImages().size());
        AiKnowledgeChunkSearchRespVO.Image vo = imageItem.getImages().get(0);
        assertEquals(7L, vo.getId());
        assertEquals("https://oss/tmp/7.png", vo.getUrl());
        assertEquals(3, vo.getPageNo());
        assertEquals("图 5", vo.getFigureNo());
        assertEquals("合格证列表", vo.getFigureTitle());
        assertEquals("2.3", vo.getSectionTitle());
        assertEquals("OCR", vo.getOcrText());
        assertTrue(resp.getList().get(1).getImages().isEmpty());
    }

    @Test
    public void testSearch_diagnosticsCostPresent() {
        vectorHit(textChunk("甲", 1), 0.9);
        AiKnowledgeChunkSearchRespVO resp = searchService.searchKnowledgeChunk(req("问题"));
        Map<String, Long> cost = resp.getDiagnostics().getCostMs();
        assertTrue(cost.containsKey("embeddingAndVector"));
        assertTrue(cost.containsKey("fusion"));
        assertTrue(cost.containsKey("rerank"));
        assertTrue(cost.containsKey("neighbor"));
        assertTrue(cost.containsKey("total"));
        assertNotNull(new LinkedHashMap<>(cost));
    }

}
