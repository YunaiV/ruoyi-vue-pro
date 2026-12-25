package cn.iocoder.yudao.module.ai.service.knowledge.search;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.exceptions.ExceptionUtil;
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
import javax.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.SynchronousQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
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
@Validated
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

    @Override
    public AiKnowledgeChunkSearchRespVO searchKnowledgeChunk(AiKnowledgeChunkSearchReqBO reqBO) {
        long totalStart = System.currentTimeMillis();
        // 1.1 校验知识库，合并本次生效的检索配置、重排模型
        AiKnowledgeDO knowledge = knowledgeService.validateKnowledgeExists(reqBO.getKnowledgeId());
        AiKnowledgeDO.SearchConfig config = resolveSearchConfig(knowledge, reqBO.getSearchConfig());
        Long rerankModelId = ObjUtil.defaultIfNull(reqBO.getRerankModelId(), knowledge.getRerankModelId());
        // 1.2 检索模式：本次请求覆盖优先（只作用于本次，不保存），否则使用库配置
        AiKnowledgeRetrievalModeEnum mode = ObjUtil.defaultIfNull(AiKnowledgeRetrievalModeEnum.ofValue(
                StrUtil.blankToDefault(reqBO.getRetrievalMode(), knowledge.getRetrievalMode())), AiKnowledgeRetrievalModeEnum.VECTOR);
        // 1.3 召回数量：需要融合或重排时放大候选，否则等于 Top K
        int topK = config.getTopK();
        boolean needFusionOrRerank = mode == AiKnowledgeRetrievalModeEnum.HYBRID || rerankModelId != null;
        int recallCount = config.getRecallCandidateCount() != null ? config.getRecallCandidateCount()
                : needFusionOrRerank ? topK * RECALL_CANDIDATE_FACTOR : topK;

        // 1.4 初始化响应：本次生效的参数、诊断信息（各路命中数、各阶段耗时）
        AiKnowledgeChunkSearchRespVO respVO = new AiKnowledgeChunkSearchRespVO().setDegraded(false)
                .setDegradeReasons(new ArrayList<>())
                .setEffective(new AiKnowledgeChunkSearchRespVO.Effective().setRetrievalMode(mode.getValue())
                        .setSearchConfig(config).setRerankModelId(rerankModelId));
        Map<String, Long> costMs = Collections.synchronizedMap(new LinkedHashMap<>()); // 混合检索两路并行写入
        AiKnowledgeChunkSearchRespVO.Diagnostics diagnostics = new AiKnowledgeChunkSearchRespVO.Diagnostics()
                .setVectorCount(0).setKeywordCount(0).setFusedCount(0).setRerankCount(0).setCostMs(costMs);
        respVO.setDiagnostics(diagnostics);

        // 2. 召回：向量、全文各自严格执行，不互相回退
        List<AiKnowledgeVectorHitBO> vectorHits = null;
        List<AiKnowledgeKeywordHitBO> keywordHits = null;
        if (mode == AiKnowledgeRetrievalModeEnum.VECTOR) {
            // 2.1 向量模式
            vectorHits = timed(costMs, "embeddingAndVector",
                    () -> searchVector(knowledge, reqBO.getContent(), recallCount, config.getSimilarityThreshold()));
        } else if (mode == AiKnowledgeRetrievalModeEnum.KEYWORD) {
            // 2.2 全文模式
            keywordHits = timed(costMs, "keyword", () -> searchKeyword(knowledge, reqBO.getContent(), recallCount));
        } else {
            // 2.3 混合模式：两路并行。全文路只访问 Elasticsearch（不依赖租户上下文），放到独立线程；向量路在当前线程执行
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
            // 两路都失败则报错；单路失败返回另一路，并标记降级
            if (vectorError != null && keywordError != null) {
                log.warn("[searchKnowledgeChunk][知识库({}) 混合检索两路均失败，向量检索原因({}) 全文检索原因({})]", knowledge.getId(),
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
        // 2.4 实际执行的模式：混合模式单路失败时，为另一路的模式
        respVO.setMode(vectorHits != null && keywordHits != null ? AiKnowledgeRetrievalModeEnum.HYBRID.getValue()
                : keywordHits != null ? AiKnowledgeRetrievalModeEnum.KEYWORD.getValue()
                : AiKnowledgeRetrievalModeEnum.VECTOR.getValue());

        // 3.1 读取两路候选的分段与文档，只保留“分段启用、文档处理完成”的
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
        // 3.2 两路在融合前各自过滤失效命中，避免占用名额
        if (vectorHits != null) {
            vectorHits = filterList(vectorHits, hit -> chunkMap.containsKey(hit.getChunkId()));
            diagnostics.setVectorCount(vectorHits.size());
        }
        if (keywordHits != null) {
            keywordHits = filterList(keywordHits, hit -> chunkMap.containsKey(hit.getChunkId()));
            diagnostics.setKeywordCount(keywordHits.size());
        }

        // 4.1 融合：两路都有结果时融合，否则把单路结果转成统一的结构
        long fusionStart = System.currentTimeMillis();
        List<AiKnowledgeFusionHitBO> fused;
        if (vectorHits != null && keywordHits != null) {
            fused = AiKnowledgeRankFusion.fuse(vectorHits, keywordHits, config);
        } else {
            fused = toSingleRouteHits(vectorHits, keywordHits);
        }
        diagnostics.setFusedCount(fused.size());
        costMs.put("fusion", System.currentTimeMillis() - fusionStart);

        // 4.2 重排：取融合后靠前的候选交给重排模型；失败时回退为融合（或召回）结果，并标记降级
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

        // 4.3 截断 Top K：阈值只作用于向量路，已在召回时执行，融合分、重排分不再与阈值比较
        if (fused.size() > topK) {
            fused = new ArrayList<>(fused.subList(0, topK));
        }

        // 5.1 构建结果，补充邻近上下文、图片证据
        List<AiKnowledgeChunkSearchRespVO.Item> items = buildItems(fused, chunkMap, documentMap, rerankScores);
        long neighborStart = System.currentTimeMillis();
        fillNeighbors(items, config.getNeighborChunkCount(), chunkMap);
        fillImages(items);
        costMs.put("neighbor", System.currentTimeMillis() - neighborStart);
        respVO.setList(items);

        // 5.2 累加召回次数：只统计命中分段，邻近扩展内容不计
        if (!items.isEmpty()) {
            knowledgeChunkService.updateKnowledgeChunkListRetrievalCountIncr(convertSet(items, AiKnowledgeChunkSearchRespVO.Item::getChunkId));
            knowledgeDocumentService.updateKnowledgeDocumentListRetrievalCountIncr(convertSet(items, AiKnowledgeChunkSearchRespVO.Item::getDocumentId));
        }
        costMs.put("total", System.currentTimeMillis() - totalStart);
        return respVO;
    }

    /**
     * 标记本次检索已降级，并记录原因（会展示给用户）
     */
    private static void markDegraded(AiKnowledgeChunkSearchRespVO respVO, String reason) {
        respVO.setDegraded(true);
        respVO.getDegradeReasons().add(reason);
    }

    // TODO @AI：搞到 commonutils 里？ai 里的；
    /**
     * 展示给用户的异常消息：有消息时用消息本身（不带类名），没有消息时用异常的类名
     */
    private static String errorMessage(Exception ex) {
        return StrUtil.blankToDefault(ExceptionUtil.getSimpleMessage(ex), ex.getClass().getSimpleName());
    }

    /**
     * 执行一个阶段并记录耗时；执行失败时同样记录
     *
     * @param costMs   各阶段耗时
     * @param stage    阶段名
     * @param supplier 要执行的逻辑
     * @return 执行结果
     */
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

    /**
     * 向量召回：严格执行，向量模型、向量库不可用时直接报错，由调用方决定是否降级
     *
     * @param threshold 相似度阈值，0 表示不过滤
     * @return 按分数降序的命中
     */
    private List<AiKnowledgeVectorHitBO> searchVector(AiKnowledgeDO knowledge, String query, int topK, double threshold) {
        // 1. 向量检索：按知识库编号过滤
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
        // 2. 按向量编号对应回分段：向量库里残留的（分段已删除、不属于本库）丢弃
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
        // 3. 按分数降序
        hits.sort(Comparator.comparing(AiKnowledgeVectorHitBO::getScore, Comparator.nullsLast(Comparator.reverseOrder())));
        return hits;
    }

    /**
     * 读取候选分段与其文档，只保留“分段启用、文档处理完成、属于本库”的
     *
     * @param chunkIds    候选分段编号
     * @param chunkMap    输出：有效的分段
     * @param documentMap 输出：有效分段所属的文档
     */
    private void loadValidChunks(Long knowledgeId, Collection<Long> chunkIds, Map<Long, AiKnowledgeChunkDO> chunkMap,
                                 Map<Long, AiKnowledgeDocumentDO> documentMap) {
        if (CollUtil.isEmpty(chunkIds)) {
            return;
        }
        // 1. 读取分段及其文档
        List<AiKnowledgeChunkDO> chunks = knowledgeChunkService.getKnowledgeChunkList(chunkIds);
        Map<Long, AiKnowledgeDocumentDO> documents = new HashMap<>();
        knowledgeDocumentService.getKnowledgeDocumentList(convertSet(chunks, AiKnowledgeChunkDO::getDocumentId))
                .forEach(document -> documents.put(document.getId(), document));
        // 2. 只保留有效的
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

    /**
     * 只有一路召回时，把这一路的命中转成融合结果的结构：保留原始分数，名次按顺序从 1 开始，没有融合分
     */
    private static List<AiKnowledgeFusionHitBO> toSingleRouteHits(List<AiKnowledgeVectorHitBO> vectorHits,
                                                                  List<AiKnowledgeKeywordHitBO> keywordHits) {
        List<AiKnowledgeFusionHitBO> result = new ArrayList<>();
        int rank = 0;
        if (vectorHits != null) { // 只有向量路
            for (AiKnowledgeVectorHitBO hit : vectorHits) {
                result.add(new AiKnowledgeFusionHitBO().setChunkId(hit.getChunkId()).setDocumentId(hit.getDocumentId())
                        .setVectorScore(hit.getScore()).setVectorRank(++rank));
            }
        } else if (keywordHits != null) { // 只有全文路
            for (AiKnowledgeKeywordHitBO hit : keywordHits) {
                result.add(new AiKnowledgeFusionHitBO().setChunkId(hit.getChunkId()).setDocumentId(hit.getDocumentId())
                        .setKeywordScore(hit.getScore()).setKeywordRank(++rank));
            }
        }
        return result;
    }

    // ========== 结果拼装 ==========

    /**
     * 把命中拼装成返回项：分段与文档信息、各路的分数与名次、最终排序分、命中来源
     *
     * @param hits         命中，已按最终顺序排好
     * @param rerankScores 重排分，没有重排或重排失败时为空
     * @return 返回项，顺序与 hits 一致；邻近上下文、图片为空列表，由后续步骤填充
     */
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
                    // 命中来源：两路都命中、仅全文、仅向量
                    .setRoute(hit.getVectorRank() != null && hit.getKeywordRank() != null ? "BOTH"
                            : hit.getKeywordRank() != null ? "KEYWORD" : "VECTOR")
                    .setNeighborBefore(new ArrayList<>()).setNeighborAfter(new ArrayList<>())
                    .setImages(new ArrayList<>()));
        }
        return items;
    }

    /**
     * 邻近上下文：同文档、文本来源、启用的相邻分段，前后各 N 段；单个命中的总长度有上限
     *
     * @param neighborCount 前后各取的分段数，为空或小于等于 0 时不扩展
     */
    private void fillNeighbors(List<AiKnowledgeChunkSearchRespVO.Item> items, Integer neighborCount,
                               Map<Long, AiKnowledgeChunkDO> hitChunkMap) {
        if (neighborCount == null || neighborCount <= 0 || items.isEmpty()) {
            return;
        }
        Set<Long> hitIds = convertSet(items, AiKnowledgeChunkSearchRespVO.Item::getChunkId);
        for (AiKnowledgeChunkSearchRespVO.Item item : items) {
            // 1. 只扩展文本分段：图片分段没有上下文
            if (ObjUtil.notEqual(item.getSource(), AiKnowledgeChunkSourceEnum.TEXT.getValue()) || item.getSort() == null) {
                continue;
            }
            // 2. 读取前后各 N 段，离命中近的优先，超过总长度上限即停
            List<AiKnowledgeChunkDO> neighbors = knowledgeChunkService.getKnowledgeChunkNeighborList(item.getDocumentId(),
                    item.getSort() - neighborCount, item.getSort() + neighborCount);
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
            // 3. 前文、后文各自按原文顺序排列
            item.getNeighborBefore().sort(Comparator.comparing(AiKnowledgeChunkSearchRespVO.Neighbor::getSort));
            item.getNeighborAfter().sort(Comparator.comparing(AiKnowledgeChunkSearchRespVO.Neighbor::getSort));
        }
    }

    /**
     * 图片证据：命中图片分段时，附带绑定的图片
     */
    private void fillImages(List<AiKnowledgeChunkSearchRespVO.Item> items) {
        // 1. 找出命中的图片分段
        Set<Long> imageChunkIds = new HashSet<>();
        for (AiKnowledgeChunkSearchRespVO.Item item : items) {
            if (ObjUtil.equal(item.getSource(), AiKnowledgeChunkSourceEnum.IMAGE.getValue())) {
                imageChunkIds.add(item.getChunkId());
            }
        }
        if (imageChunkIds.isEmpty()) {
            return;
        }
        // 2. 读取这些分段绑定的图片，按分段分组
        Map<Long, List<AiKnowledgeDocumentImageDO>> imageMap = new HashMap<>();
        for (AiKnowledgeDocumentImageDO image : knowledgeDocumentImageService.getKnowledgeDocumentImageListByChunkIds(imageChunkIds)) {
            imageMap.computeIfAbsent(image.getChunkId(), key -> new ArrayList<>()).add(image);
        }
        // 3. 挂到对应的返回项上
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

    @Override
    public AiKnowledgeRerankRespBO rerank(Long rerankModelId, String query, Map<Long, String> candidates, int topN) {
        // 0.1 没有候选：不调用模型，也不算降级
        if (CollUtil.isEmpty(candidates)) {
            return buildRerankResult(new ArrayList<>(), false, null);
        }
        // 0.2 没有配置重排模型：按输入顺序降级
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
            log.warn("[rerank][modelId({}) 重排失败({})]", rerankModelId, ex.getMessage());
            boolean notRerankModel = ex instanceof ServiceException
                    && ObjUtil.equal(((ServiceException) ex).getCode(), MODEL_USE_TYPE_ERROR.getCode());
            return degradedRerank(ids, topN, notRerankModel ? "所选模型不是重排序模型" : "重排失败");
        }
    }

    /**
     * 重排降级的结果：保持输入顺序取前 topN 个，分数为空，并带上降级原因
     *
     * @param ids    候选的分段编号，按输入顺序
     * @param topN   返回条数，至少 1
     * @param reason 降级原因，已脱敏
     */
    private static AiKnowledgeRerankRespBO degradedRerank(List<Long> ids, int topN, String reason) {
        // 没有重排分：只截取前 topN 个，调用方据此回退为融合（或召回）的顺序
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
