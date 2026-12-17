package cn.iocoder.yudao.module.ai1.framework.ai.core.vector;

import java.util.List;

// TODO @AI：simple 是不是要新建子表？其它类似，是不是也要类似；
/**
 * 向量库：知识库的分段写入、删除、相似度检索；向量化由实现内部完成
 *
 * 业务只依赖本接口，具体使用哪种向量库由各制品的模型工厂决定
 *
 * @author 芋道源码
 */
public interface AiVectorStore {

    /**
     * 写入文档：对文本向量化后保存；文档编号已存在时覆盖
     *
     * @param documents 文档
     */
    void add(List<AiVectorDocument> documents);

    /**
     * 按文档编号删除；不存在的编号忽略
     *
     * @param ids 文档编号
     */
    void delete(List<String> ids);

    /**
     * 相似度检索
     *
     * @param request 请求
     * @return 命中的文档，按相似度降序，带分数
     */
    List<AiVectorDocument> similaritySearch(AiVectorSearchRequest request);

}
