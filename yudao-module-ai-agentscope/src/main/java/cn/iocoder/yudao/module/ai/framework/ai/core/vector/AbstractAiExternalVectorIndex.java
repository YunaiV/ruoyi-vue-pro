package cn.iocoder.yudao.module.ai.framework.ai.core.vector;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import lombok.extern.slf4j.Slf4j;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 外部向量库索引的抽象类：一个集合（索引）对应一个向量模型
 *
 * 1. 维度：集合在首次写入时按向量维度创建；已存在时以集合的维度为准，写入维度不同的向量直接报错，
 *    检索维度不同的查询向量返回空（与本地索引跳过维度不同的旧数据一致）
 * 2. 过滤：元数据等值条件交给向量库在服务端执行，只取回 topK 条；元数据按字符串存储、比较（知识库的元数据均为字符串）
 * 3. 阈值：在取回的 topK 条内过滤；结果按分数降序，先取 topK 再过滤与先过滤再取 topK 等价
 * 4. 分数：统一为余弦相似度，与本地索引一致
 *
 * @author 芋道源码
 */
@Slf4j
public abstract class AbstractAiExternalVectorIndex implements AiVectorIndex {

    /**
     * 集合（索引）名
     */
    protected final String name;
    /**
     * 集合的向量维度；为空表示尚未确认集合存在
     */
    private volatile Integer dimension;

    protected AbstractAiExternalVectorIndex(String name) {
        this.name = name;
    }

    @Override
    public void put(Collection<AiSimpleVectorIndex.Entry> items) {
        if (CollUtil.isEmpty(items)) {
            return;
        }
        // 写入前校验本批维度一致，避免只按第一条确认集合后写入维度不同的向量
        int size = items.iterator().next().getVector().length;
        for (AiSimpleVectorIndex.Entry item : items) {
            if (item.getVector().length != size) {
                throw new IllegalStateException(StrUtil.format("向量库({}) 同一批写入的向量维度不一致：{} 与 {}",
                        name, size, item.getVector().length));
            }
        }
        int current = ensureCollection(size);
        if (current != size) {
            throw new IllegalStateException(StrUtil.format("向量库({}) 的维度为 {}，与向量模型返回的维度 {} 不一致",
                    name, current, size));
        }
        doPut(items);
    }

    @Override
    public void remove(Collection<String> ids) {
        // 集合不存在时没有可删除的向量
        if (CollUtil.isEmpty(ids) || getDimension() == null) {
            return;
        }
        doRemove(ids);
    }

    @Override
    public List<AiSimpleVectorIndex.Hit> search(float[] query, int topK, double threshold, Map<String, Object> filter) {
        // 集合不存在、维度不同（无法比较）时没有命中
        Integer current = getDimension();
        if (current == null || current != query.length || topK <= 0) {
            return new ArrayList<>();
        }
        List<AiSimpleVectorIndex.Hit> hits = doSearch(query, topK, filter);
        hits.removeIf(hit -> hit.getScore() < threshold);
        return hits;
    }

    /**
     * 获得集合的维度：已确认的直接返回，否则向向量库查询
     *
     * @return 维度；集合不存在时为 null
     */
    private Integer getDimension() {
        if (dimension == null) {
            dimension = loadDimension();
        }
        return dimension;
    }

    /**
     * 确保集合存在：不存在时按向量维度创建；多个实例同时创建失败时，以已创建的集合为准
     *
     * @param size 向量维度
     * @return 集合的维度
     */
    private synchronized int ensureCollection(int size) {
        Integer current = getDimension();
        if (current != null) {
            return current;
        }
        try {
            createCollection(size);
            log.info("[ensureCollection][向量库({}) 创建完成，维度({})]", name, size);
            dimension = size;
            return size;
        } catch (RuntimeException ex) {
            current = loadDimension();
            if (current == null) {
                throw ex;
            }
            dimension = current;
            return current;
        }
    }

    /**
     * 元数据转换为字符串存储：过滤按字符串相等比较，与本地索引一致；值为 null 的忽略
     *
     * @param metadata 元数据，可空
     * @return 字符串元数据
     */
    protected static Map<String, String> toStringMetadata(Map<String, Object> metadata) {
        Map<String, String> result = new LinkedHashMap<>();
        if (metadata != null) {
            metadata.forEach((key, value) -> {
                if (value != null) {
                    result.put(key, String.valueOf(value));
                }
            });
        }
        return result;
    }

    /**
     * 从向量库读取集合的维度
     *
     * @return 维度；集合不存在时为 null
     */
    protected abstract Integer loadDimension();

    /**
     * 创建集合：余弦相似度
     *
     * @param dimension 向量维度
     */
    protected abstract void createCollection(int dimension);

    /**
     * 写入索引项：编号已存在时覆盖
     *
     * @param items 索引项
     */
    protected abstract void doPut(Collection<AiSimpleVectorIndex.Entry> items);

    /**
     * 按编号删除
     *
     * @param ids 编号
     */
    protected abstract void doRemove(Collection<String> ids);

    /**
     * 相似度检索
     *
     * @param query  查询向量
     * @param topK   返回的最大条数
     * @param filter 元数据的等值过滤条件，可空
     * @return 命中项，可修改的列表，按余弦相似度降序
     */
    protected abstract List<AiSimpleVectorIndex.Hit> doSearch(float[] query, int topK, Map<String, Object> filter);

}
