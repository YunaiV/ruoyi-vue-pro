package cn.iocoder.yudao.module.ai1.service.knowledge.search.fusion;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.module.ai1.dal.dataobject.knowledge.AiKnowledgeDO;
import cn.iocoder.yudao.module.ai1.enums.knowledge.AiKnowledgeFusionStrategyEnum;
import cn.iocoder.yudao.module.ai1.service.knowledge.search.bo.AiKnowledgeFusionHitBO;
import cn.iocoder.yudao.module.ai1.service.knowledge.search.bo.AiKnowledgeKeywordHitBO;
import cn.iocoder.yudao.module.ai1.service.knowledge.search.bo.AiKnowledgeVectorHitBO;
import cn.iocoder.yudao.module.ai1.util.AiKnowledgeUtils;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * AI 知识库向量与全文两路召回的排序融合：RRF、加权和（区别于调用重排模型的 {@link cn.iocoder.yudao.module.ai1.service.knowledge.search.AiKnowledgeSearchService#rerank}）
 *
 * 两路输入须各自按分数降序；名次从 1 开始，同一分段在一路中重复出现时取最靠前的一次。
 * 融合结果保留两路的原始分数与名次，用于召回诊断。
 *
 * @author 芋道源码
 */
public class AiKnowledgeRankFusion {

    /**
     * 融合两路召回
     *
     * @param vectorHits  向量路命中，可空
     * @param keywordHits 全文路命中，可空
     * @param config      检索配置，缺省值：RRF、rrfK=60、denseWeight=0.5
     * @return 按融合分降序的命中，分数相同时向量名次靠前者在前
     */
    public static List<AiKnowledgeFusionHitBO> fuse(List<AiKnowledgeVectorHitBO> vectorHits,
                                                    List<AiKnowledgeKeywordHitBO> keywordHits,
                                                    AiKnowledgeDO.SearchConfig config) {
        return fuse(vectorHits, keywordHits, config, 0);
    }

    /**
     * 融合两路召回
     *
     * @param limit 最多返回条数，小于等于 0 不限制
     */
    public static List<AiKnowledgeFusionHitBO> fuse(List<AiKnowledgeVectorHitBO> vectorHits,
                                                    List<AiKnowledgeKeywordHitBO> keywordHits,
                                                    AiKnowledgeDO.SearchConfig config, int limit) {
        AiKnowledgeDO.SearchConfig searchConfig = AiKnowledgeUtils.fillSearchConfig(config);
        // 1. 按分段编号合并两路，记录名次与原始分数
        Map<Long, AiKnowledgeFusionHitBO> merged = new LinkedHashMap<>();
        int vectorRank = 0;
        for (AiKnowledgeVectorHitBO hit : CollUtil.emptyIfNull(vectorHits)) {
            if (hit == null || hit.getChunkId() == null) {
                continue;
            }
            AiKnowledgeFusionHitBO fused = merged.computeIfAbsent(hit.getChunkId(),
                    id -> new AiKnowledgeFusionHitBO().setChunkId(id).setDocumentId(hit.getDocumentId()));
            if (fused.getVectorRank() == null) {
                fused.setVectorRank(++vectorRank).setVectorScore(hit.getScore());
            }
        }
        int keywordRank = 0;
        for (AiKnowledgeKeywordHitBO hit : CollUtil.emptyIfNull(keywordHits)) {
            if (hit == null || hit.getChunkId() == null) {
                continue;
            }
            AiKnowledgeFusionHitBO fused = merged.computeIfAbsent(hit.getChunkId(),
                    id -> new AiKnowledgeFusionHitBO().setChunkId(id).setDocumentId(hit.getDocumentId()));
            if (fused.getKeywordRank() == null) {
                fused.setKeywordRank(++keywordRank).setKeywordScore(hit.getScore());
            }
        }

        // 2. 计算融合分
        List<AiKnowledgeFusionHitBO> result = new ArrayList<>(merged.values());
        if (AiKnowledgeFusionStrategyEnum.WEIGHTED_SUM.getValue().equals(searchConfig.getFusionStrategy())) {
            weightedSum(result, searchConfig.getDenseWeight());
        } else {
            rrf(result, searchConfig.getRrfK());
        }

        // 3. 排序并截断
        result.sort(Comparator.comparing(AiKnowledgeFusionHitBO::getFusedScore).reversed()
                .thenComparing(hit -> hit.getVectorRank() != null ? hit.getVectorRank() : Integer.MAX_VALUE)
                .thenComparing(hit -> hit.getKeywordRank() != null ? hit.getKeywordRank() : Integer.MAX_VALUE));
        if (limit > 0 && result.size() > limit) {
            return new ArrayList<>(result.subList(0, limit));
        }
        return result;
    }

    /**
     * RRF（倒数排名融合）：融合分 = 各路 1 / (k + 名次) 之和，只看名次、不看原始分数
     *
     * @param hits 合并后的命中，融合分直接写回
     * @param rrfK 平滑常数 k，小于等于 0 时取默认值
     */
    private static void rrf(List<AiKnowledgeFusionHitBO> hits, int rrfK) {
        // 1. 平滑常数：k 越大，名次靠前的优势越小
        int k = rrfK > 0 ? rrfK : AiKnowledgeUtils.DEFAULT_RRF_K;
        // 2. 逐条累加两路的倒数排名；未命中的一路不计分
        for (AiKnowledgeFusionHitBO hit : hits) {
            double score = 0D;
            if (hit.getVectorRank() != null) {
                score += 1D / (k + hit.getVectorRank());
            }
            if (hit.getKeywordRank() != null) {
                score += 1D / (k + hit.getKeywordRank());
            }
            hit.setFusedScore(score);
        }
    }

    /**
     * 加权求和：两路分数各自归一化到 [0, 1] 后，按 denseWeight 加权相加
     *
     * @param hits        合并后的命中，融合分直接写回
     * @param denseWeight 向量路的权重，全文路为 1 - denseWeight；超出 [0, 1] 时截断
     */
    private static void weightedSum(List<AiKnowledgeFusionHitBO> hits, double denseWeight) {
        // 1. 权重截断到 [0, 1]
        double weight = Math.max(0D, Math.min(1D, denseWeight));
        // 2. 路内 min-max 归一化：只有一条或分数全相同时记为 1，未命中该路记为 0
        double[] vectorRange = range(hits, true);
        double[] keywordRange = range(hits, false);
        // 3. 逐条加权求和
        for (AiKnowledgeFusionHitBO hit : hits) {
            double vector = hit.getVectorScore() == null ? 0D : normalize(hit.getVectorScore(), vectorRange);
            double keyword = hit.getKeywordScore() == null ? 0D : normalize(hit.getKeywordScore(), keywordRange);
            hit.setFusedScore(weight * vector + (1D - weight) * keyword);
        }
    }

    /**
     * 统计一路原始分数的最小值、最大值，用于 min-max 归一化
     *
     * @param hits   合并后的命中
     * @param vector true 统计向量路，false 统计全文路
     * @return [最小值, 最大值]；该路没有命中时最小值大于最大值，此时不会用到
     */
    private static double[] range(List<AiKnowledgeFusionHitBO> hits, boolean vector) {
        double min = Double.MAX_VALUE;
        double max = -Double.MAX_VALUE;
        for (AiKnowledgeFusionHitBO hit : hits) {
            Double score = vector ? hit.getVectorScore() : hit.getKeywordScore();
            if (score == null) { // 未命中该路，不参与统计
                continue;
            }
            min = Math.min(min, score);
            max = Math.max(max, score);
        }
        return new double[]{min, max};
    }

    /**
     * min-max 归一化：把分数映射到 [0, 1]
     *
     * @param score 原始分数
     * @param range [最小值, 最大值]，见 {@link #range(List, boolean)}
     * @return 归一化后的分数
     */
    private static double normalize(double score, double[] range) {
        double span = range[1] - range[0];
        // 只有一条或分数全相同：没有区分度，统一记为 1
        return span <= 0D ? 1D : (score - range[0]) / span;
    }

}
