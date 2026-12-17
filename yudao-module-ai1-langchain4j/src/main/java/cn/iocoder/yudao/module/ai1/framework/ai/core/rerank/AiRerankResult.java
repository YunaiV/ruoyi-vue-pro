package cn.iocoder.yudao.module.ai1.framework.ai.core.rerank;

import cn.iocoder.yudao.module.ai1.framework.ai.core.vector.AiVectorDocument;

/**
 * 重排的一条结果：候选文档 + 相关性分数
 *
 * @author 芋道源码
 */
public class AiRerankResult {

    private final AiVectorDocument document;
    private final double score;

    public AiRerankResult(AiVectorDocument document, double score) {
        this.document = document;
        this.score = score;
    }

    /**
     * 候选文档
     */
    public AiVectorDocument getOutput() {
        return document;
    }

    public double getScore() {
        return score;
    }

}
