package cn.iocoder.yudao.module.ai1.service.knowledge.search.bo;

import lombok.Data;

/**
 * AI 知识库融合命中 BO：保留两路的原始分数与名次，便于召回诊断
 *
 * @author 芋道源码
 */
@Data
public class AiKnowledgeFusionHitBO {

    /**
     * 分段编号
     */
    private Long chunkId;
    /**
     * 文档编号
     */
    private Long documentId;

    /**
     * 向量路原始分数，未命中为空
     */
    private Double vectorScore;
    /**
     * 向量路名次，从 1 开始，未命中为空
     */
    private Integer vectorRank;
    /**
     * 全文路原始分数，未命中为空
     */
    private Double keywordScore;
    /**
     * 全文路名次，从 1 开始，未命中为空
     */
    private Integer keywordRank;

    /**
     * 融合分：RRF 为各路 1/(k+rank) 之和；加权和为两路路内归一化后的加权和
     */
    private Double fusedScore;

}
