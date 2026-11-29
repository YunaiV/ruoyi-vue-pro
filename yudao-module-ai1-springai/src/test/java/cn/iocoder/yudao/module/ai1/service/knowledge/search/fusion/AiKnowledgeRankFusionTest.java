package cn.iocoder.yudao.module.ai1.service.knowledge.search.fusion;

import cn.iocoder.yudao.module.ai1.dal.dataobject.knowledge.AiKnowledgeDO;
import cn.iocoder.yudao.module.ai1.enums.knowledge.AiKnowledgeFusionStrategyEnum;
import cn.iocoder.yudao.module.ai1.service.knowledge.search.bo.AiKnowledgeFusionHitBO;
import cn.iocoder.yudao.module.ai1.service.knowledge.search.bo.AiKnowledgeKeywordHitBO;
import cn.iocoder.yudao.module.ai1.service.knowledge.search.bo.AiKnowledgeVectorHitBO;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link AiKnowledgeRankFusion} 的单元测试
 *
 * @author 芋道源码
 */
public class AiKnowledgeRankFusionTest {

    private static AiKnowledgeVectorHitBO vector(long chunkId, double score) {
        return AiKnowledgeVectorHitBO.of(chunkId, 1L, score);
    }

    private static AiKnowledgeKeywordHitBO keyword(long chunkId, double score) {
        return new AiKnowledgeKeywordHitBO().setChunkId(chunkId).setDocumentId(1L).setScore(score);
    }

    private static List<Long> ids(List<AiKnowledgeFusionHitBO> hits) {
        return hits.stream().map(AiKnowledgeFusionHitBO::getChunkId).collect(Collectors.toList());
    }

    @Test
    public void testFuse_rrf_defaults() {
        // 向量：1,2,3；全文：3,4。默认 RRF k=60
        List<AiKnowledgeFusionHitBO> result = AiKnowledgeRankFusion.fuse(
                Arrays.asList(vector(1, 0.9), vector(2, 0.8), vector(3, 0.7)),
                Arrays.asList(keyword(3, 12D), keyword(4, 5D)), null);

        // 3 两路都命中：1/63 + 1/61，排第一
        assertEquals(Arrays.asList(3L, 1L, 2L, 4L), ids(result));
        AiKnowledgeFusionHitBO top = result.get(0);
        assertEquals(1D / 63 + 1D / 61, top.getFusedScore(), 1e-12);
        assertEquals(3, top.getVectorRank());
        assertEquals(1, top.getKeywordRank());
        // 诊断：保留原始分数
        assertEquals(0.7, top.getVectorScore());
        assertEquals(12D, top.getKeywordScore());
        // 只在一路命中的，另一路为空
        AiKnowledgeFusionHitBO only = result.get(3);
        assertNull(only.getVectorRank());
        assertNull(only.getVectorScore());
        assertEquals(2, only.getKeywordRank());
    }

    @Test
    public void testFuse_rrf_customK() {
        AiKnowledgeDO.SearchConfig config = new AiKnowledgeDO.SearchConfig().setRrfK(10);

        List<AiKnowledgeFusionHitBO> result = AiKnowledgeRankFusion.fuse(
                Collections.singletonList(vector(1, 0.5)), Collections.singletonList(keyword(1, 1D)), config);

        assertEquals(1, result.size());
        assertEquals(2D / 11, result.get(0).getFusedScore(), 1e-12);
    }

    @Test
    public void testFuse_weightedSum_normalizesPerRoute() {
        AiKnowledgeDO.SearchConfig config = new AiKnowledgeDO.SearchConfig()
                .setFusionStrategy(AiKnowledgeFusionStrategyEnum.WEIGHTED_SUM.getValue()).setDenseWeight(0.7);

        // 向量分数 0.9/0.5 → 归一化 1/0；全文分数 100/50/10 → 归一化 1/0.444../0
        List<AiKnowledgeFusionHitBO> result = AiKnowledgeRankFusion.fuse(
                Arrays.asList(vector(1, 0.9), vector(2, 0.5)),
                Arrays.asList(keyword(2, 100D), keyword(3, 50D), keyword(4, 10D)), config);

        // 1：0.7*1 + 0 = 0.7；2：0.7*0 + 0.3*1 = 0.3；3：0.3*(40/90)；4：0
        assertEquals(Arrays.asList(1L, 2L, 3L, 4L), ids(result));
        assertEquals(0.7, result.get(0).getFusedScore(), 1e-12);
        assertEquals(0.3, result.get(1).getFusedScore(), 1e-12);
        assertEquals(0.3 * 40D / 90D, result.get(2).getFusedScore(), 1e-12);
        assertEquals(0D, result.get(3).getFusedScore(), 1e-12);
    }

    @Test
    public void testFuse_weightedSum_defaultWeightIsHalf_andSingleHitNormalizesToOne() {
        AiKnowledgeDO.SearchConfig config = new AiKnowledgeDO.SearchConfig()
                .setFusionStrategy(AiKnowledgeFusionStrategyEnum.WEIGHTED_SUM.getValue());

        List<AiKnowledgeFusionHitBO> result = AiKnowledgeRankFusion.fuse(
                Collections.singletonList(vector(1, 0.3)), Collections.singletonList(keyword(1, 7D)), config);

        assertEquals(1D, result.get(0).getFusedScore(), 1e-12); // 0.5*1 + 0.5*1
    }

    @Test
    public void testFuse_oneRouteEmpty_keepsOtherRouteOrder() {
        List<AiKnowledgeFusionHitBO> result = AiKnowledgeRankFusion.fuse(
                Collections.emptyList(), Arrays.asList(keyword(5, 3D), keyword(6, 2D)), null);

        assertEquals(Arrays.asList(5L, 6L), ids(result));
        assertTrue(result.get(0).getFusedScore() > result.get(1).getFusedScore());
    }

    @Test
    public void testFuse_nullAndEmptyInputs() {
        assertTrue(AiKnowledgeRankFusion.fuse(null, null, null).isEmpty());
        assertTrue(AiKnowledgeRankFusion.fuse(Collections.emptyList(), Collections.emptyList(), new AiKnowledgeDO.SearchConfig()).isEmpty());
    }

    @Test
    public void testFuse_duplicateChunkInOneRoute_usesBestRank() {
        List<AiKnowledgeFusionHitBO> result = AiKnowledgeRankFusion.fuse(
                Arrays.asList(vector(1, 0.9), vector(1, 0.8), vector(2, 0.7)), null, null);

        assertEquals(Arrays.asList(1L, 2L), ids(result));
        assertEquals(1, result.get(0).getVectorRank());
        assertEquals(2, result.get(1).getVectorRank()); // 重复项不占名次
    }

    @Test
    public void testFuse_limit() {
        List<AiKnowledgeFusionHitBO> result = AiKnowledgeRankFusion.fuse(
                Arrays.asList(vector(1, 0.9), vector(2, 0.8), vector(3, 0.7)), null, null, 2);

        assertEquals(Arrays.asList(1L, 2L), ids(result));
    }

    @Test
    public void testFuse_tieBreaksByVectorRankThenKeywordRank() {
        // 1 只在向量第 1，2 只在全文第 1：RRF 分数相同，向量名次靠前者在前
        List<AiKnowledgeFusionHitBO> result = AiKnowledgeRankFusion.fuse(
                Collections.singletonList(vector(1, 0.9)), Collections.singletonList(keyword(2, 9D)), null);

        assertEquals(Arrays.asList(1L, 2L), ids(result));
    }

}
