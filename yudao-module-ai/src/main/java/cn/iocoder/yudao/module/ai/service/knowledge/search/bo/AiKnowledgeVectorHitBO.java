package cn.iocoder.yudao.module.ai.service.knowledge.search.bo;

import lombok.Data;

// TODO @AI：响应还是 RespBO 这种格式，看看要不要调整下；
/**
 * AI 知识库向量命中 BO：由召回编排把向量库结果映射而来，供融合使用
 *
 * @author 芋道源码
 */
@Data
public class AiKnowledgeVectorHitBO {

    /**
     * 分段编号
     */
    private Long chunkId;
    /**
     * 文档编号
     */
    private Long documentId;
    /**
     * 向量相似度原始分数
     */
    private Double score;

    public static AiKnowledgeVectorHitBO of(Long chunkId, Long documentId, Double score) {
        return new AiKnowledgeVectorHitBO().setChunkId(chunkId).setDocumentId(documentId).setScore(score);
    }

}
