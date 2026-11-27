package cn.iocoder.yudao.module.ai.service.knowledge.search;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.thread.ThreadUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.ai.controller.admin.knowledge.vo.chunk.AiKnowledgeChunkSearchRespVO;
import cn.iocoder.yudao.module.ai.dal.dataobject.knowledge.AiKnowledgeChunkDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.knowledge.AiKnowledgeDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.knowledge.AiKnowledgeDocumentDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.knowledge.AiKnowledgeDocumentImageDO;
import cn.iocoder.yudao.module.ai.enums.knowledge.AiKnowledgeChunkSourceEnum;
import cn.iocoder.yudao.module.ai.enums.knowledge.AiKnowledgeProcessStatusEnum;
import cn.iocoder.yudao.module.ai.enums.knowledge.AiKnowledgeRetrievalModeEnum;
import cn.iocoder.yudao.module.ai.framework.ai.core.rerank.AiRerankException;
import cn.iocoder.yudao.module.ai.framework.ai.core.rerank.AiRerankOptions;
import cn.iocoder.yudao.module.ai.service.knowledge.AiKnowledgeChunkService;
import cn.iocoder.yudao.module.ai.service.knowledge.AiKnowledgeDocumentImageService;
import cn.iocoder.yudao.module.ai.service.knowledge.AiKnowledgeDocumentService;
import cn.iocoder.yudao.module.ai.service.knowledge.AiKnowledgeService;
import cn.iocoder.yudao.module.ai.service.knowledge.index.elasticsearch.AiKnowledgeKeywordIndexer;
import cn.iocoder.yudao.module.ai.service.knowledge.search.bo.AiKnowledgeChunkSearchReqBO;
import cn.iocoder.yudao.module.ai.service.knowledge.search.bo.AiKnowledgeFusionHitBO;
import cn.iocoder.yudao.module.ai.service.knowledge.search.bo.AiKnowledgeKeywordHitBO;
import cn.iocoder.yudao.module.ai.service.knowledge.search.bo.AiKnowledgeRerankRespBO;
import cn.iocoder.yudao.module.ai.service.knowledge.search.bo.AiKnowledgeVectorHitBO;
import cn.iocoder.yudao.module.ai.service.knowledge.search.fusion.AiKnowledgeRankFusion;
import cn.iocoder.yudao.module.ai.service.model.AiModelService;
import cn.iocoder.yudao.module.ai.util.AiKnowledgeUtils;
import com.alibaba.cloud.ai.model.RerankModel;
import com.alibaba.cloud.ai.model.RerankRequest;
import com.alibaba.cloud.ai.model.RerankResponse;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.concurrent.*;
import java.util.function.Supplier;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.filterList;
import static cn.iocoder.yudao.module.ai.enums.ErrorCodeConstants.KNOWLEDGE_KEYWORD_INDEX_UNAVAILABLE;
import static cn.iocoder.yudao.module.ai.enums.ErrorCodeConstants.KNOWLEDGE_SEARCH_FAIL;
import static cn.iocoder.yudao.module.ai.enums.ErrorCodeConstants.MODEL_USE_TYPE_ERROR;
import static cn.iocoder.yudao.module.ai.service.knowledge.index.AiKnowledgeIndexServiceImpl.VECTOR_STORE_METADATA_KNOWLEDGE_ID;
import static cn.iocoder.yudao.module.ai.service.knowledge.index.AiKnowledgeIndexServiceImpl.VECTOR_STORE_METADATA_TYPES;

/**
 * AI 知识库检索 Service 实现类：向量召回 → 全文召回 → 融合 → 重排 → 阈值 → 邻近扩展
 *
 * 管理端“召回测试”与 knowledge_search 工具共用本服务。只有“处理完成”的文档、“启用”的分段参与召回。
 *
 * 重排：按 rerank_model_id 从模型 Service 获取重排模型（{@link RerankModel}）调用，本类只负责分段编号的映射；
 * 任何失败都降级为保持输入顺序，原因写入结果，不抛异常。
 *
 * 全文召回：先判断 {@link AiKnowledgeKeywordIndexer} 是否可用，再由它做 Elasticsearch BM25 检索；不可用时抛出业务异常，
 * 由召回编排降级为纯向量检索。分段的全文索引写入、删除与整库重建不在本类，由 AiKnowledgeIndexService 负责。
 *
 * @author 芋道源码
 */
@Service
@Slf4j
public class AiKnowledgeSearchServiceImpl implements AiKnowledgeSearchService {

    /**
     * 重排候选数的缺省倍数：Top K 的倍数
     */
    private static final int RERANK_CANDIDATE_FACTOR = 4;
    /**
     * 每路召回候选数的缺省倍数：混合或重排时，Top K 的倍数
     */
    private static final int RECALL_CANDIDATE_FACTOR = 4;
    /**
     * 单个命中的邻近上下文总字数上限
     */
    private static final int NEIGHBOR_MAX_CHARS = 2000;
    /**
     * 混合检索时并行执行全文路的线程池：满载时由调用线程执行（退化为串行），不排队
     */
    private static final ExecutorService RECALL_EXECUTOR = new ThreadPoolExecutor(0, 32, 60L, TimeUnit.SECONDS,
            new SynchronousQueue<>(), ThreadUtil.newNamedThreadFactory("ai-knowledge-recall-", true),
            new ThreadPoolExecutor.CallerRunsPolicy());

    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private AiKnowledgeChunkService knowledgeChunkService;
    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private AiKnowledgeDocumentService knowledgeDocumentService;

    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private AiKnowledgeService knowledgeService;
    @Resource
    private AiModelService modelService;
    @Resource
    private AiKnowledgeDocumentImageService knowledgeDocumentImageService;
    @Resource
    private AiKnowledgeKeywordIndexer knowledgeKeywordIndexer;

    @Override
    public AiKnowledgeDO.SearchConfig resolveSearchConfig(AiKnowledgeDO knowledge, AiKnowledgeDO.SearchConfig override) {
        AiKnowledgeDO.SearchConfig config = AiKnowledgeUtils.mergeSearchConfig(
                AiKnowledgeUtils.fillSearchConfig(knowledge.getSearchConfig()), override);
        // 候选数不得小于 Top K
        if (config.getRecallCandidateCount() != null && config.getRecallCandidateCount() < config.getTopK()) {
            config.setRecallCandidateCount(config.getTopK());
        }
        if (config.getRerankCandidateCount() != null && config.getRerankCandidateCount() < config.getTopK()) {
            config.setRerankCandidateCount(config.getTopK());
        }
        return config;
    }

    // TODO @AI：这个方法的注释，步骤这么多，需要部分整合成小编号么？1.1 1.2 这种？这样好理解点。稍微有个层次感。
    @Override
    public AiKnowledgeChunkSearchRespVO searchKnowledgeChunk(AiKnowledgeChunkSearchReqBO reqBO) {
        long totalStart = System.currentTimeMillis();
        // 1. 解析参数
        AiKnowledgeDO knowledge = knowledgeService.validateKnowledgeExists(reqBO.getKnowledgeId());
        AiKnowledgeDO.SearchConfig config = resolveSearchConfig(knowledge, reqBO.getSearchConfig());
        Long rerankModelId = ObjUtil.defaultIfNull(reqBO.getRerankModelId(), knowledge.getRerankModelId());
        // 检索模式：本次请求覆盖优先（只作用于本次，不保存），否则使用库配置
        AiKnowledgeRetrievalModeEnum mode = ObjUtil.defaultIfNull(AiKnowledgeRetrievalModeEnum.ofValue(
                StrUtil.blankToDefault(reqBO.getRetrievalMode(), knowledge.getRetrievalMode())), AiKnowledgeRetrievalModeEnum.VECTOR);
        int topK = config.getTopK();
        boolean needFusionOrRerank = mode == AiKnowledgeRetrievalModeEnum.HYBRID || rerankModelId != null;
        int recallCount = config.getRecallCandidateCount() != null ? config.getRecallCandidateCount()
                : needFusionOrRerank ? topK * RECALL_CANDIDATE_FACTOR : topK;

        // TODO @AI：方法内注释？聚合和 1 或者中间怎么弄，看看噢；
        AiKnowledgeChunkSearchRespVO respVO = new AiKnowledgeChunkSearchRespVO().setDegraded(false)
                .setDegradeReasons(new ArrayList<>())
                .setEffective(new AiKnowledgeChunkSearchRespVO.Effective().setRetrievalMode(mode.getValue())
                        .setSearchConfig(config).setRerankModelId(rerankModelId));
        Map<String, Long> costMs = Collections.synchronizedMap(new LinkedHashMap<>()); // 混合检索两路并行写入
        AiKnowledgeChunkSearchRespVO.Diagnostics diagnostics = new AiKnowledgeChunkSearchRespVO.Diagnostics()
                .setVectorCount(0).setKeywordCount(0).setFusedCount(0).setRerankCount(0).setCostMs(costMs);
        respVO.setDiagnostics(diagnostics);

        // 2. 召回：向量、全文各自严格执行，不互相回退；混合模式两路并行，单路失败返回另一路并标记降级，两路都失败则报错
        List<AiKnowledgeVectorHitBO> vectorHits = null;
        List<AiKnowledgeKeywordHitBO> keywordHits = null;
        if (mode == AiKnowledgeRetrievalModeEnum.VECTOR) {
            vectorHits = timed(costMs, "embeddingAndVector",
                    () -> searchVector(knowledge, reqBO.getContent(), recallCount, config.getSimilarityThreshold()));
        } else if (mode == AiKnowledgeRetrievalModeEnum.KEYWORD) {
            keywordHits = timed(costMs, "keyword", () -> searchKeyword(knowledge, reqBO.getContent(), recallCount));
        } else {
            // 全文路只访问 Elasticsearch（不依赖租户上下文），放到独立线程；向量路在当前线程执行
            CompletableFuture<List<AiKnowledgeKeywordHitBO>> keywordFuture = CompletableFuture.supplyAsync(
                    () -> timed(costMs, "keyword", () -> searchKeyword(knowledge, reqBO.getContent(), recallCount)),
                    RECALL_EXECUTOR);
            Exception vectorError = null;
            try {
                vectorHits = timed(costMs, "embeddingAndVector",
                        () -> searchVector(knowledge, reqBO.getContent(), recallCount, config.getSimilarityThreshold()));
            } catch (Exception ex) {
                vectorError = ex;
            }
            Exception keywordError = null;
            try {
                keywordHits = keywordFuture.join();
            } catch (CompletionException ex) {
                keywordError = ex.getCause() instanceof Exception ? (Exception) ex.getCause() : ex;
            }
            if (vectorError != null && keywordError != null) {
                log.warn("[searchKnowledgeChunk][知识库({}) 混合检索两路均失败，向量：{}，全文：{}]", knowledge.getId(),
                        vectorError.getMessage(), keywordError.getMessage());
                throw exception(KNOWLEDGE_SEARCH_FAIL, "向量检索与全文检索均失败（向量：" + errorMessage(vectorError)
                        + "；全文：" + errorMessage(keywordError) + "）");
            }
            if (vectorError != null) {
                log.warn("[searchKnowledgeChunk][知识库({}) 混合检索的向量路失败，仅返回全文结果]", knowledge.getId(), vectorError);
                markDegraded(respVO, "向量检索失败，本次仅返回全文检索结果：" + errorMessage(vectorError));
            }
            if (keywordError != null) {
                log.warn("[searchKnowledgeChunk][知识库({}) 混合检索的全文路失败，仅返回向量结果]", knowledge.getId(), keywordError);
                markDegraded(respVO, "全文检索失败，本次仅返回向量检索结果：" + errorMessage(keywordError));
            }
        }
        respVO.setMode(vectorHits != null && keywordHits != null ? AiKnowledgeRetrievalModeEnum.HYBRID.getValue()
                : keywordHits != null ? AiKnowledgeRetrievalModeEnum.KEYWORD.getValue()
                : AiKnowledgeRetrievalModeEnum.VECTOR.getValue());

        // 4. 过滤失效命中：分段启用、文档处理完成（两路在融合前各自过滤，避免失效命中占用名额）
        Map<Long, AiKnowledgeChunkDO> chunkMap = new HashMap<>();
        Map<Long, AiKnowledgeDocumentDO> documentMap = new HashMap<>();
        Set<Long> candidateIds = new LinkedHashSet<>();
        if (vectorHits != null) {
            candidateIds.addAll(convertList(vectorHits, AiKnowledgeVectorHitBO::getChunkId));
        }
        if (keywordHits != null) {
            candidateIds.addAll(convertList(keywordHits, AiKnowledgeKeywordHitBO::getChunkId));
        }
        loadValidChunks(knowledge.getId(), candidateIds, chunkMap, documentMap);
        if (vectorHits != null) {
            vectorHits = filterList(vectorHits, hit -> chunkMap.containsKey(hit.getChunkId()));
            diagnostics.setVectorCount(vectorHits.size());
        }
        if (keywordHits != null) {
            keywordHits = filterList(keywordHits, hit -> chunkMap.containsKey(hit.getChunkId()));
            diagnostics.setKeywordCount(keywordHits.size());
        }

        // 5. 融合
        long fusionStart = System.currentTimeMillis();
        List<AiKnowledgeFusionHitBO> fused;
        if (vectorHits != null && keywordHits != null) {
            fused = AiKnowledgeRankFusion.fuse(vectorHits, keywordHits, config);
        } else {
            fused = toSingleRouteHits(vectorHits, keywordHits);
        }
        diagnostics.setFusedCount(fused.size());
        costMs.put("fusion", System.currentTimeMillis() - fusionStart);

        // 6. 重排
        Map<Long, Double> rerankScores = new HashMap<>();
        long rerankStart = System.currentTimeMillis();
        if (rerankModelId != null && !fused.isEmpty()) {
            int rerankCount = config.getRerankCandidateCount() != null ? config.getRerankCandidateCount()
                    : Math.min(100, topK * RERANK_CANDIDATE_FACTOR);
            List<AiKnowledgeFusionHitBO> candidates = fused.subList(0, Math.min(rerankCount, fused.size()));
            Map<Long, String> candidateContents = new LinkedHashMap<>();
            candidates.forEach(hit -> candidateContents.put(hit.getChunkId(), chunkMap.get(hit.getChunkId()).getContent()));
            AiKnowledgeRerankRespBO rerankResult = rerank(rerankModelId, reqBO.getContent(),
                    candidateContents, topK);
            diagnostics.setRerankCount(candidates.size());
            if (rerankResult.isDegraded() || CollUtil.isEmpty(rerankResult.getHits())) {
                markDegraded(respVO, "重排失败，已回退到" + (vectorHits != null && keywordHits != null ? "融合" : "召回")
                        + "结果" + (StrUtil.isNotBlank(rerankResult.getDegradeReason()) ? "：" + rerankResult.getDegradeReason() : ""));
            } else {
                Map<Long, AiKnowledgeFusionHitBO> hitMap = new HashMap<>();
                candidates.forEach(hit -> hitMap.put(hit.getChunkId(), hit));
                List<AiKnowledgeFusionHitBO> reranked = new ArrayList<>();
                for (AiKnowledgeRerankRespBO.Hit hit : rerankResult.getHits()) {
                    AiKnowledgeFusionHitBO source = hitMap.get(hit.getChunkId());
                    if (source != null) {
                        reranked.add(source);
                        rerankScores.put(hit.getChunkId(), hit.getScore());
                    }
                }
                fused = reranked;
            }
        }
        costMs.put("rerank", System.currentTimeMillis() - rerankStart);

        // 7. 截断 Top K：阈值只作用于向量路，已在召回时执行，融合分、重排分不再与阈值比较
        if (fused.size() > topK) {
            fused = new ArrayList<>(fused.subList(0, topK));
        }

        // 8. 构建结果：邻近上下文、图片证据
        List<AiKnowledgeChunkSearchRespVO.Item> items = buildItems(fused, chunkMap, documentMap, rerankScores);
        long neighborStart = System.currentTimeMillis();
        fillNeighbors(items, config.getNeighborChunkCount(), chunkMap);
        fillImages(items);
        costMs.put("neighbor", System.currentTimeMillis() - neighborStart);
        respVO.setList(items);

        // 9. 召回次数：只统计命中分段，邻近扩展内容不计
        if (!items.isEmpty()) {
            knowledgeChunkService.updateKnowledgeChunkRetrievalCountIncr(convertSet(items, AiKnowledgeChunkSearchRespVO.Item::getChunkId));
            knowledgeDocumentService.updateKnowledgeDocumentRetrievalCountIncr(convertSet(items, AiKnowledgeChunkSearchRespVO.Item::getDocumentId));
        }
        costMs.put("total", System.currentTimeMillis() - totalStart);
        return respVO;
    }

    // TODO @AI：方法注释；
    private static void markDegraded(AiKnowledgeChunkSearchRespVO respVO, String reason) {
        respVO.setDegraded(true);
        respVO.getDegradeReasons().add(reason);
    }

    // TODO @AI：这个没必要把？使用 hutool 的 exceptionUtils 获取下？其它类似也是。看看 ai 模块里。总感觉不少弄错 了！
    private static String errorMessage(Exception ex) {
        return StrUtil.blankToDefault(ex.getMessage(), ex.getClass().getSimpleName());
    }

    // TODO @AI：方法注释；
    private static <T> T timed(Map<String, Long> costMs, String stage, Supplier<T> supplier) {
        long start = System.currentTimeMillis();
        try {
            return supplier.get();
        } finally {
            costMs.put(stage, System.currentTimeMillis() - start);
        }
    }

    // ========== 召回 ==========

    /**
     * 全文召回：严格执行，Elasticsearch 未启用或不可用时直接报错，由调用方决定是否降级
     */
    private List<AiKnowledgeKeywordHitBO> searchKeyword(AiKnowledgeDO knowledge, String query, int topN) {
        if (!knowledgeKeywordIndexer.isAvailable()) {
            throw exception(KNOWLEDGE_KEYWORD_INDEX_UNAVAILABLE);
        }
        return knowledgeKeywordIndexer.search(knowledge, query, topN);
    }

    // TODO @AI：方法注释；方法内注释i；
    private List<AiKnowledgeVectorHitBO> searchVector(AiKnowledgeDO knowledge, String query, int topK, double threshold) {
        List<Document> documents;
        try {
            VectorStore vectorStore = modelService.getOrCreateVectorStore(knowledge.getEmbeddingModelId(), VECTOR_STORE_METADATA_TYPES);
            documents = vectorStore.similaritySearch(SearchRequest.builder().query(query).topK(topK)
                    .similarityThreshold(threshold) // 阈值只过滤向量路，0 表示不过滤
                    .filterExpression(new FilterExpressionBuilder()
                            .eq(VECTOR_STORE_METADATA_KNOWLEDGE_ID, knowledge.getId().toString()).build())
                    .build());
        } catch (Exception ex) {
            log.warn("[searchVector][知识库({}) 向量检索失败]", knowledge.getId(), ex);
            throw exception(KNOWLEDGE_SEARCH_FAIL, StrUtil.blankToDefault(ex.getMessage(), "向量检索失败"));
        }
        if (CollUtil.isEmpty(documents)) {
            return new ArrayList<>();
        }
        Map<String, AiKnowledgeChunkDO> chunkByVectorId = new HashMap<>();
        knowledgeChunkService.getKnowledgeChunkListByVectorIds(convertList(documents, Document::getId))
                .forEach(chunk -> chunkByVectorId.put(chunk.getVectorId(), chunk));
        List<AiKnowledgeVectorHitBO> hits = new ArrayList<>();
        for (Document document : documents) {
            AiKnowledgeChunkDO chunk = chunkByVectorId.get(document.getId());
            if (chunk != null && ObjUtil.equal(chunk.getKnowledgeId(), knowledge.getId())) {
                hits.add(AiKnowledgeVectorHitBO.of(chunk.getId(), chunk.getDocumentId(), document.getScore()));
            }
        }
        hits.sort(Comparator.comparing(AiKnowledgeVectorHitBO::getScore, Comparator.nullsLast(Comparator.reverseOrder())));
        return hits;
    }

    /**
     * 读取候选分段与其文档，只保留“分段启用、文档处理完成、属于本库”的
     */
    // TODO @AI：方法注释；方法内注释i；
    private void loadValidChunks(Long knowledgeId, Collection<Long> chunkIds, Map<Long, AiKnowledgeChunkDO> chunkMap,
                                 Map<Long, AiKnowledgeDocumentDO> documentMap) {
        if (CollUtil.isEmpty(chunkIds)) {
            return;
        }
        List<AiKnowledgeChunkDO> chunks = knowledgeChunkService.getKnowledgeChunkList(chunkIds);
        Map<Long, AiKnowledgeDocumentDO> documents = new HashMap<>();
        knowledgeDocumentService.getKnowledgeDocumentList(convertSet(chunks, AiKnowledgeChunkDO::getDocumentId))
                .forEach(document -> documents.put(document.getId(), document));
        for (AiKnowledgeChunkDO chunk : chunks) {
            AiKnowledgeDocumentDO document = documents.get(chunk.getDocumentId());
            if (document != null && CommonStatusEnum.isEnable(chunk.getStatus())
                    && ObjUtil.equal(chunk.getKnowledgeId(), knowledgeId)
                    && ObjUtil.equal(document.getProcessStatus(), AiKnowledgeProcessStatusEnum.COMPLETED.getValue())) {
                chunkMap.put(chunk.getId(), chunk);
                documentMap.put(document.getId(), document);
            }
        }
    }

    // TODO @AI：方法注释；方法内注释i；
    private static List<AiKnowledgeFusionHitBO> toSingleRouteHits(List<AiKnowledgeVectorHitBO> vectorHits,
                                                                  List<AiKnowledgeKeywordHitBO> keywordHits) {
        List<AiKnowledgeFusionHitBO> result = new ArrayList<>();
        int rank = 0;
        if (vectorHits != null) {
            for (AiKnowledgeVectorHitBO hit : vectorHits) {
                result.add(new AiKnowledgeFusionHitBO().setChunkId(hit.getChunkId()).setDocumentId(hit.getDocumentId())
                        .setVectorScore(hit.getScore()).setVectorRank(++rank));
            }
        } else if (keywordHits != null) {
            for (AiKnowledgeKeywordHitBO hit : keywordHits) {
                result.add(new AiKnowledgeFusionHitBO().setChunkId(hit.getChunkId()).setDocumentId(hit.getDocumentId())
                        .setKeywordScore(hit.getScore()).setKeywordRank(++rank));
            }
        }
        return result;
    }

    // ========== 结果拼装 ==========

    // TODO @AI：方法注释；方法内注释i；
    private List<AiKnowledgeChunkSearchRespVO.Item> buildItems(List<AiKnowledgeFusionHitBO> hits,
                                                               Map<Long, AiKnowledgeChunkDO> chunkMap,
                                                               Map<Long, AiKnowledgeDocumentDO> documentMap,
                                                               Map<Long, Double> rerankScores) {
        List<AiKnowledgeChunkSearchRespVO.Item> items = new ArrayList<>(hits.size());
        for (AiKnowledgeFusionHitBO hit : hits) {
            AiKnowledgeChunkDO chunk = chunkMap.get(hit.getChunkId());
            AiKnowledgeDocumentDO document = documentMap.get(chunk.getDocumentId());
            Double rerankScore = rerankScores.get(hit.getChunkId());
            // 最终排序分：重排分 > 融合分 > 向量/全文分
            Double score = rerankScore != null ? rerankScore : hit.getFusedScore() != null ? hit.getFusedScore()
                    : hit.getVectorScore() != null ? hit.getVectorScore() : hit.getKeywordScore();
            items.add(new AiKnowledgeChunkSearchRespVO.Item().setChunkId(chunk.getId()).setDocumentId(chunk.getDocumentId())
                    .setDocumentName(document.getName()).setKnowledgeId(chunk.getKnowledgeId())
                    .setSort(chunk.getSort()).setParagraphIndex(chunk.getParagraphIndex()).setSource(chunk.getSource())
                    .setContent(chunk.getContent()).setContentLength(chunk.getContentLength()).setTokens(chunk.getTokens())
                    .setScore(score).setVectorScore(hit.getVectorScore()).setVectorRank(hit.getVectorRank())
                    .setKeywordScore(hit.getKeywordScore()).setKeywordRank(hit.getKeywordRank())
                    .setFusedScore(hit.getFusedScore()).setRerankScore(rerankScore)
                    .setRoute(hit.getVectorRank() != null && hit.getKeywordRank() != null ? "BOTH"
                            : hit.getKeywordRank() != null ? "KEYWORD" : "VECTOR")
                    .setNeighborBefore(new ArrayList<>()).setNeighborAfter(new ArrayList<>())
                    .setImages(new ArrayList<>()));
        }
        return items;
    }

    /**
     * 邻近上下文：同文档、文本来源、启用的相邻分段，前后各 N 段；单个命中的总长度有上限
     */
    // TODO @AI：方法注释；方法内注释i；
    private void fillNeighbors(List<AiKnowledgeChunkSearchRespVO.Item> items, Integer neighborCount,
                               Map<Long, AiKnowledgeChunkDO> hitChunkMap) {
        if (neighborCount == null || neighborCount <= 0 || items.isEmpty()) {
            return;
        }
        Set<Long> hitIds = convertSet(items, AiKnowledgeChunkSearchRespVO.Item::getChunkId);
        for (AiKnowledgeChunkSearchRespVO.Item item : items) {
            if (ObjUtil.notEqual(item.getSource(), AiKnowledgeChunkSourceEnum.TEXT.getValue()) || item.getSort() == null) {
                continue;
            }
            List<AiKnowledgeChunkDO> neighbors = knowledgeChunkService.getKnowledgeChunkNeighborList(item.getDocumentId(),
                    item.getSort() - neighborCount, item.getSort() + neighborCount);
            // 离命中近的优先，超过总长度上限即停
            neighbors.sort(Comparator.comparingInt(chunk -> Math.abs(chunk.getSort() - item.getSort())));
            int chars = 0;
            for (AiKnowledgeChunkDO neighbor : neighbors) {
                if (ObjUtil.equal(neighbor.getId(), item.getChunkId()) || hitIds.contains(neighbor.getId())) {
                    continue; // 命中本身，或已经作为独立命中返回
                }
                if (chars + neighbor.getContent().length() > NEIGHBOR_MAX_CHARS) {
                    break;
                }
                chars += neighbor.getContent().length();
                AiKnowledgeChunkSearchRespVO.Neighbor vo = new AiKnowledgeChunkSearchRespVO.Neighbor()
                        .setChunkId(neighbor.getId()).setSort(neighbor.getSort()).setContent(neighbor.getContent());
                (neighbor.getSort() < item.getSort() ? item.getNeighborBefore() : item.getNeighborAfter()).add(vo);
            }
            item.getNeighborBefore().sort(Comparator.comparing(AiKnowledgeChunkSearchRespVO.Neighbor::getSort));
            item.getNeighborAfter().sort(Comparator.comparing(AiKnowledgeChunkSearchRespVO.Neighbor::getSort));
        }
    }

    /**
     * 图片证据：命中图片分段时，附带绑定的图片
     */
    // TODO @AI：方法注释；方法内注释i；
    private void fillImages(List<AiKnowledgeChunkSearchRespVO.Item> items) {
        Set<Long> imageChunkIds = new HashSet<>();
        for (AiKnowledgeChunkSearchRespVO.Item item : items) {
            if (ObjUtil.equal(item.getSource(), AiKnowledgeChunkSourceEnum.IMAGE.getValue())) {
                imageChunkIds.add(item.getChunkId());
            }
        }
        if (imageChunkIds.isEmpty()) {
            return;
        }
        Map<Long, List<AiKnowledgeDocumentImageDO>> imageMap = new HashMap<>();
        for (AiKnowledgeDocumentImageDO image : knowledgeDocumentImageService.getKnowledgeDocumentImageListByChunkIds(imageChunkIds)) {
            imageMap.computeIfAbsent(image.getChunkId(), key -> new ArrayList<>()).add(image);
        }
        for (AiKnowledgeChunkSearchRespVO.Item item : items) {
            for (AiKnowledgeDocumentImageDO image : imageMap.getOrDefault(item.getChunkId(), Collections.emptyList())) {
                item.getImages().add(new AiKnowledgeChunkSearchRespVO.Image().setId(image.getId())
                        .setUrl(image.getUrl()).setPageNo(image.getPageNo())
                        .setCaption(image.getCaption()).setFigureNo(image.getFigureNo())
                        .setFigureTitle(image.getFigureTitle()).setSectionTitle(image.getSectionTitle())
                        .setOcrText(image.getOcrText()));
            }
        }
    }

    // ========== 重排 ==========

    // TODO @AI：方法注释；方法内注释i；
    @Override
    public AiKnowledgeRerankRespBO rerank(Long rerankModelId, String query, Map<Long, String> candidates, int topN) {
        if (CollUtil.isEmpty(candidates)) {
            return buildRerankResult(new ArrayList<>(), false, null);
        }
        List<Long> ids = new ArrayList<>(candidates.keySet());
        if (rerankModelId == null) {
            return degradedRerank(ids, topN, "未配置重排模型");
        }
        try {
            // 1. 调用重排模型：候选按顺序构建为文档，文档编号即分段编号
            RerankModel rerankModel = modelService.getRerankModel(rerankModelId);
            List<Document> documents = new ArrayList<>(candidates.size());
            candidates.forEach((chunkId, content) -> documents.add(Document.builder().id(String.valueOf(chunkId))
                    .text(StrUtil.nullToEmpty(content)).build()));
            int limit = Math.min(Math.max(topN, 1), ids.size());
            RerankResponse response = rerankModel.call(new RerankRequest(query, documents, new AiRerankOptions().setTopN(limit)));

            // 2. 映射回分段编号：结果已按分数降序
            List<AiKnowledgeRerankRespBO.Hit> hits = convertList(response.getResults(), result -> new AiKnowledgeRerankRespBO.Hit()
                    .setChunkId(Long.valueOf(result.getOutput().getId())).setScore(result.getScore()));
            if (hits.isEmpty()) {
                return degradedRerank(ids, topN, "重排服务没有返回结果");
            }
            hits = new ArrayList<>(hits.subList(0, Math.min(hits.size(), limit)));
            return buildRerankResult(hits, false, null);
        } catch (AiRerankException ex) { // 重排模型调用失败：模型层已记录日志，消息已脱敏
            return degradedRerank(ids, topN, ex.getMessage());
        } catch (Exception ex) { // 模型不存在、已禁用等
            log.warn("[rerank][modelId({}) 重排失败: {}]", rerankModelId, ex.getMessage());
            boolean notRerankModel = ex instanceof ServiceException
                    && ObjUtil.equal(((ServiceException) ex).getCode(), MODEL_USE_TYPE_ERROR.getCode());
            return degradedRerank(ids, topN, notRerankModel ? "所选模型不是重排序模型" : "重排失败");
        }
    }

    // TODO @AI：方法注释；方法内注释i
    private static AiKnowledgeRerankRespBO degradedRerank(List<Long> ids, int topN, String reason) {
        List<AiKnowledgeRerankRespBO.Hit> hits = new ArrayList<>();
        for (Long id : ids.subList(0, Math.min(ids.size(), Math.max(topN, 1)))) {
            hits.add(new AiKnowledgeRerankRespBO.Hit().setChunkId(id));
        }
        return buildRerankResult(hits, true, reason);
    }

    private static AiKnowledgeRerankRespBO buildRerankResult(List<AiKnowledgeRerankRespBO.Hit> hits,
                                                             boolean degraded, String reason) {
        return new AiKnowledgeRerankRespBO().setHits(hits).setDegraded(degraded).setDegradeReason(reason);
    }

}
