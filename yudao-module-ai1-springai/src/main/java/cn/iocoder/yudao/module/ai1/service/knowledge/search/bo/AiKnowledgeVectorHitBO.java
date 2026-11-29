package cn.iocoder.yudao.module.ai1.service.knowledge.search.bo;

import lombok.Data;

// TODO DONE @AI：响应还是 RespBO 这种格式，看看要不要调整下；保留 BO：它是召回各环节之间传递的中间数据（一路召回的输出、融合的输入），不是对外的响应；向量、全文、融合三个命中 BO 保持一致
// TODO @AI：不对外，是不是放到 service 里面噢？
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
