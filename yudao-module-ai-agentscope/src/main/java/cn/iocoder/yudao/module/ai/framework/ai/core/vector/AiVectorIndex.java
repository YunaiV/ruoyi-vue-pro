package cn.iocoder.yudao.module.ai.framework.ai.core.vector;

import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * 向量索引：按编号写入、删除已向量化的索引项，按查询向量检索；向量化由 {@link AiSimpleVectorStore} 完成
 *
 * 实现：本地内存索引 {@link AiSimpleVectorIndex}；外部向量库 {@link AiRedisVectorIndex}、{@link AiQdrantVectorIndex}、
 * {@link AiMilvusVectorIndex}
 *
 * @author 芋道源码
 */
public interface AiVectorIndex {

    /**
     * 写入索引项：编号已存在时覆盖
     *
     * @param items 索引项，向量不能为空
     */
    void put(Collection<AiSimpleVectorIndex.Entry> items);

    /**
     * 按编号删除；不存在的编号忽略
     *
     * @param ids 编号
     */
    void remove(Collection<String> ids);

    /**
     * 相似度检索
     *
     * @param query     查询向量
     * @param topK      返回的最大条数
     * @param threshold 余弦相似度的阈值，小于阈值的不返回
     * @param filter    元数据的等值过滤条件，可空；多个条件之间是「并且」，按字符串比较
     * @return 命中项，按余弦相似度降序
     */
    List<AiSimpleVectorIndex.Hit> search(float[] query, int topK, double threshold, Map<String, Object> filter);

}
