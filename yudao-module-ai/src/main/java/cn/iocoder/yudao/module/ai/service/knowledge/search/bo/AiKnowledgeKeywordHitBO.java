package cn.iocoder.yudao.module.ai.service.knowledge.search.bo;

import lombok.Data;

// TODO @AI：响应还是 RespBO 这种格式，看看要不要调整下；
/**
 * AI 知识库全文（BM25）命中 BO
 *
 * @author 芋道源码
 */
@Data
public class AiKnowledgeKeywordHitBO {

    /**
     * 分段编号
     */
    private Long chunkId;
    /**
     * 文档编号
     */
    private Long documentId;
    /**
     * BM25 原始分数
     */
    private Double score;

}
