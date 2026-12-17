package cn.iocoder.yudao.module.ai1.service.knowledge;

import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.ai1.controller.admin.knowledge.vo.chunk.AiKnowledgeChunkSaveReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.knowledge.vo.chunk.AiKnowledgeChunkSearchRespVO;
import cn.iocoder.yudao.module.ai1.controller.admin.knowledge.vo.chunk.AiKnowledgeChunkUpdateStatusReqVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.knowledge.AiKnowledgeChunkDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.knowledge.AiKnowledgeDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.knowledge.AiKnowledgeDocumentDO;
import cn.iocoder.yudao.module.ai1.dal.mysql.knowledge.AiKnowledgeChunkMapper;
import cn.iocoder.yudao.module.ai1.dal.mysql.knowledge.AiKnowledgeDocumentMapper;
import cn.iocoder.yudao.module.ai1.enums.knowledge.AiKnowledgeChunkSourceEnum;
import cn.iocoder.yudao.module.ai1.enums.knowledge.AiKnowledgeProcessStatusEnum;
import cn.iocoder.yudao.module.ai1.framework.ai.config.YudaoAiProperties;
import cn.iocoder.yudao.module.ai1.service.knowledge.index.AiKnowledgeIndexServiceImpl;
import cn.iocoder.yudao.module.ai1.service.knowledge.index.elasticsearch.AiKnowledgeKeywordIndexer;
import cn.iocoder.yudao.module.ai1.service.knowledge.index.parse.AiKnowledgeParseCache;
import cn.iocoder.yudao.module.ai1.service.knowledge.index.splitter.AiKnowledgeChunkSplitter;
import cn.iocoder.yudao.module.ai1.service.knowledge.search.AiKnowledgeSearchServiceImpl;
import cn.iocoder.yudao.module.ai1.service.knowledge.search.bo.AiKnowledgeChunkSearchReqBO;
import cn.iocoder.yudao.module.ai1.service.model.AiModelProviderService;
import cn.iocoder.yudao.module.ai1.service.model.AiModelService;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.Embedding;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;
import org.springframework.ai.tokenizer.TokenCountEstimator;
import org.springframework.ai.vectorstore.SimpleVectorStore;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.when;

/**
 * 知识库向量链路的集成测试：真实的分段服务、索引服务、检索服务 + Spring AI 的 {@link SimpleVectorStore} + 确定性的假向量模型，
 * 验证“写入向量 → 按知识库元数据过滤 → 阈值 → 启停/删除后不再召回”的端到端行为（不依赖外部向量库与模型）
 *
 * @author 芋道源码
 */
@Import({AiKnowledgeChunkServiceImpl.class, AiKnowledgeIndexServiceImpl.class, AiKnowledgeSearchServiceImpl.class,
        AiKnowledgeKeywordIndexer.class, YudaoAiProperties.class})
public class AiKnowledgeVectorFlowTest extends BaseDbUnitTest {

    @Resource
    private AiKnowledgeChunkServiceImpl chunkService;
    @Resource
    private AiKnowledgeIndexServiceImpl indexService;
    @Resource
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
    private AiModelProviderService modelProviderService;
    @MockitoBean
    private AiKnowledgeDocumentImageService documentImageService;
    @MockitoBean
    private TokenCountEstimator tokenCountEstimator;
    @MockitoBean
    private AiKnowledgeDocumentService documentService;
    @MockitoBean
    private AiKnowledgeParseCache parseCache;
    @MockitoBean
    private AiKnowledgeChunkSplitter chunkSplitter;

    private AiKnowledgeDO knowledge1;
    private AiKnowledgeDO knowledge2;
    private AiKnowledgeDocumentDO document1;
    private AiKnowledgeDocumentDO document2;

    @BeforeEach
    public void setUp() {
        VectorStore vectorStore = SimpleVectorStore.builder(new FakeEmbeddingModel()).build();
        when(modelService.getOrCreateVectorStore(eq(10L), anyMap())).thenReturn(vectorStore);
        when(tokenCountEstimator.estimate(anyString())).thenReturn(5);
        // 文档 Service 委托给真实 Mapper：检索读写的仍是 H2 里的数据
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

        knowledge1 = new AiKnowledgeDO().setId(1L).setName("库1").setEmbeddingModelId(10L).setRetrievalMode("VECTOR")
                .setSearchConfig(new AiKnowledgeDO.SearchConfig().setTopK(3));
        knowledge2 = new AiKnowledgeDO().setId(2L).setName("库2").setEmbeddingModelId(10L).setRetrievalMode("VECTOR")
                .setSearchConfig(new AiKnowledgeDO.SearchConfig().setTopK(3));
        when(knowledgeService.validateKnowledgeExists(1L)).thenReturn(knowledge1);
        when(knowledgeService.validateKnowledgeExists(2L)).thenReturn(knowledge2);
        when(knowledgeService.getKnowledge(1L)).thenReturn(knowledge1);
        when(knowledgeService.getKnowledge(2L)).thenReturn(knowledge2);
        document1 = insertDocument(1L);
        document2 = insertDocument(2L);
    }

    private AiKnowledgeDocumentDO insertDocument(Long knowledgeId) {
        AiKnowledgeDocumentDO document = new AiKnowledgeDocumentDO().setKnowledgeId(knowledgeId).setName("文档" + knowledgeId)
                .setContentLength(0).setTokens(0).setRetrievalCount(0).setChunkCount(0).setImageCount(0)
                .setProcessStatus(AiKnowledgeProcessStatusEnum.COMPLETED.getValue()).setChunkStrategy(1)
                .setChunkMaxTokens(500).setSource(10);
        documentMapper.insert(document);
        return document;
    }

    private List<AiKnowledgeChunkDO> index(AiKnowledgeDO knowledge, AiKnowledgeDocumentDO document, String... contents) {
        List<AiKnowledgeChunkDO> chunks = chunkService.createKnowledgeChunkList(document, ImmutableList.copyOf(contents), AiKnowledgeChunkSourceEnum.TEXT.getValue());
        indexService.indexKnowledgeChunkList(knowledge, chunks);
        return chunks;
    }

    private List<String> search(Long knowledgeId, String query, AiKnowledgeDO.SearchConfig override) {
        AiKnowledgeChunkSearchRespVO resp = searchService.searchKnowledgeChunk(new AiKnowledgeChunkSearchReqBO()
                .setKnowledgeId(knowledgeId).setContent(query).setSearchConfig(override));
        return resp.getList().stream().map(AiKnowledgeChunkSearchRespVO.Item::getContent).collect(Collectors.toList());
    }

    @Test
    public void testWriteThenSearch_isolatedByKnowledge() {
        index(knowledge1, document1, "aaaa bbbb", "cccc dddd");
        index(knowledge2, document2, "aaaa bbbb"); // 内容相同，但属于另一个知识库

        List<String> hits = search(1L, "aaaa bbbb", new AiKnowledgeDO.SearchConfig().setTopK(5));

        assertEquals("aaaa bbbb", hits.get(0)); // 最相似的在前
        assertEquals(2, hits.size()); // 只含知识库 1 的分段，不会混入知识库 2
        assertEquals(ImmutableList.of("aaaa bbbb"), search(2L, "aaaa bbbb", new AiKnowledgeDO.SearchConfig().setTopK(5)));
        // 回写了向量编号，且分段数已维护
        assertTrue(chunkMapper.selectListByKnowledgeId(1L).stream().allMatch(chunk -> !chunk.getVectorId().isEmpty()));
        assertEquals(2, documentMapper.selectById(document1.getId()).getChunkCount());
    }

    @Test
    public void testSimilarityThresholdFiltersVectorRoute() {
        index(knowledge1, document1, "aaaa bbbb", "hhhh kkkk");

        // 阈值 0：本次不过滤，两条都返回
        assertEquals(2, search(1L, "aaaa bbbb", new AiKnowledgeDO.SearchConfig().setSimilarityThreshold(0D)).size());
        // 较高阈值：只留下足够相似的
        List<String> filtered = search(1L, "aaaa bbbb", new AiKnowledgeDO.SearchConfig().setSimilarityThreshold(0.95D));
        assertEquals(ImmutableList.of("aaaa bbbb"), filtered);
    }

    @Test
    public void testTopKLimit() {
        index(knowledge1, document1, "aaaa", "aaab", "aaac", "aaad");
        assertEquals(2, search(1L, "aaaa", new AiKnowledgeDO.SearchConfig().setTopK(2)).size());
        assertEquals(3, search(1L, "aaaa", null).size()); // 库配置 topK = 3
    }

    @Test
    public void testDisabledChunkNotRecalledUntilEnabledAgain() {
        List<AiKnowledgeChunkDO> chunks = index(knowledge1, document1, "aaaa bbbb", "cccc dddd");
        AiKnowledgeChunkDO target = chunks.get(0);

        chunkService.updateKnowledgeChunkStatus(new AiKnowledgeChunkUpdateStatusReqVO().setId(target.getId()).setStatus(1));
        assertFalse(search(1L, "aaaa bbbb", new AiKnowledgeDO.SearchConfig().setSimilarityThreshold(0D)).contains("aaaa bbbb"));
        assertEquals("", chunkMapper.selectById(target.getId()).getVectorId());

        chunkService.updateKnowledgeChunkStatus(new AiKnowledgeChunkUpdateStatusReqVO().setId(target.getId()).setStatus(0));
        assertEquals("aaaa bbbb", search(1L, "aaaa bbbb", null).get(0));
    }

    @Test
    public void testUpdateContentReplacesVector() {
        AiKnowledgeChunkDO chunk = index(knowledge1, document1, "aaaa bbbb").get(0);

        chunkService.updateKnowledgeChunk(new AiKnowledgeChunkSaveReqVO().setId(chunk.getId()).setContent("hhhh kkkk"));

        List<String> hits = search(1L, "hhhh kkkk", new AiKnowledgeDO.SearchConfig().setSimilarityThreshold(0.95D));
        assertEquals(ImmutableList.of("hhhh kkkk"), hits);
        assertEquals(1, search(1L, "aaaa bbbb", new AiKnowledgeDO.SearchConfig().setSimilarityThreshold(0D)).size()); // 旧向量已被删除，不会重复
    }

    @Test
    public void testDeletedAndDocumentNotCompletedNotRecalled() {
        List<AiKnowledgeChunkDO> chunks = index(knowledge1, document1, "aaaa bbbb", "cccc dddd");

        chunkService.deleteKnowledgeChunk(chunks.get(0).getId());
        assertFalse(search(1L, "aaaa bbbb", new AiKnowledgeDO.SearchConfig().setSimilarityThreshold(0D)).contains("aaaa bbbb"));
        assertEquals(1, documentMapper.selectById(document1.getId()).getChunkCount());

        // 文档重新处理中：不参与召回
        documentMapper.updateById(new AiKnowledgeDocumentDO().setId(document1.getId())
                .setProcessStatus(AiKnowledgeProcessStatusEnum.PROCESSING.getValue()));
        assertTrue(search(1L, "cccc dddd", new AiKnowledgeDO.SearchConfig().setSimilarityThreshold(0D)).isEmpty());
    }

    @Test
    public void testDeleteByDocumentRemovesVectors() {
        index(knowledge1, document1, "aaaa bbbb");
        chunkService.deleteKnowledgeChunkListByDocumentId(document1.getId());
        assertTrue(search(1L, "aaaa bbbb", new AiKnowledgeDO.SearchConfig().setSimilarityThreshold(0D)).isEmpty());
    }

    @Test
    public void testReindexRebuildsVectorsAfterModelChange() {
        index(knowledge1, document1, "aaaa bbbb");
        // 换了向量模型 20：新模型对应一个全新的（空）向量库；重新索引后，新库里才有向量
        VectorStore newStore = SimpleVectorStore.builder(new FakeEmbeddingModel()).build();
        when(modelService.getOrCreateVectorStore(eq(20L), anyMap())).thenReturn(newStore);
        knowledge1.setEmbeddingModelId(20L);
        assertTrue(search(1L, "aaaa bbbb", new AiKnowledgeDO.SearchConfig().setSimilarityThreshold(0D)).isEmpty());

        indexService.reindexKnowledgeChunkByKnowledgeId(1L, 10L);

        assertEquals(ImmutableList.of("aaaa bbbb"), search(1L, "aaaa bbbb", null));
    }

    /**
     * 确定性的假向量模型：按字符统计成 8 维向量，相同文本向量相同，相似文本余弦相似度高
     */
    private static class FakeEmbeddingModel implements EmbeddingModel {

        @Override
        public EmbeddingResponse call(EmbeddingRequest request) {
            List<Embedding> embeddings = new ArrayList<>();
            int index = 0;
            for (String text : request.getInstructions()) {
                embeddings.add(new Embedding(embed(text), index++));
            }
            return new EmbeddingResponse(embeddings);
        }

        @Override
        public float[] embed(Document document) {
            return embed(document.getText());
        }

        @Override
        public float[] embed(String text) {
            float[] vector = new float[8];
            for (char c : text.toCharArray()) {
                vector[c % 8] += 1;
            }
            return vector;
        }

        @Override
        public int dimensions() {
            return 8;
        }

    }

}
