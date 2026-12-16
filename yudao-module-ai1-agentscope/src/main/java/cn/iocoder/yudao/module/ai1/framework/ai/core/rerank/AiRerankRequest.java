package cn.iocoder.yudao.module.ai1.framework.ai.core.rerank;

import cn.iocoder.yudao.module.ai1.framework.ai.core.vector.AiVectorDocument;

import java.util.List;

/**
 * 重排的请求：查询 + 候选文档
 *
 * @author 芋道源码
 */
public class AiRerankRequest {

    private final String query;
    private final List<AiVectorDocument> documents;
    private final AiRerankOptions options;

    public AiRerankRequest(String query, List<AiVectorDocument> documents) {
        this(query, documents, null);
    }

    public AiRerankRequest(String query, List<AiVectorDocument> documents, AiRerankOptions options) {
        this.query = query;
        this.documents = documents;
        this.options = options;
    }

    public String getQuery() {
        return query;
    }

    /**
     * 候选文档
     */
    public List<AiVectorDocument> getInstructions() {
        return documents;
    }

    /**
     * 请求级参数，可空
     */
    public AiRerankOptions getOptions() {
        return options;
    }

}
