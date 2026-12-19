package cn.iocoder.yudao.module.ai.framework.ai.core.vector;

import cn.hutool.core.collection.CollUtil;
import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.store.embedding.EmbeddingSearchRequest;
import dev.langchain4j.store.embedding.EmbeddingSearchResult;
import dev.langchain4j.store.embedding.EmbeddingStore;

import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.Function;

/**
 * 外部向量库的延迟创建包装：集合（Redis 为索引）在首次写入时按向量维度创建，之后交给实际的 {@link EmbeddingStore}
 *
 * 1. 写入：集合不存在时，按本次向量的维度创建；不为探测维度额外调用向量模型
 * 2. 删除、检索：集合不存在时为空操作、空结果，不创建集合（与本地索引一致）
 * 3. 多个实例同时创建集合失败时，以已创建的集合为准
 *
 * @author 芋道源码
 */
public class AiLazyEmbeddingStore implements EmbeddingStore<TextSegment> {

    /**
     * 判断集合是否存在
     */
    private final BooleanSupplier existsChecker;
    /**
     * 创建实际的向量存储：入参为需要创建集合时的向量维度，集合已存在时为 null
     */
    private final Function<Integer, EmbeddingStore<TextSegment>> storeCreator;

    private volatile EmbeddingStore<TextSegment> delegate;

    public AiLazyEmbeddingStore(BooleanSupplier existsChecker,
                                Function<Integer, EmbeddingStore<TextSegment>> storeCreator) {
        this.existsChecker = existsChecker;
        this.storeCreator = storeCreator;
    }

    @Override
    public String add(Embedding embedding) {
        String id = UUID.randomUUID().toString();
        add(id, embedding);
        return id;
    }

    @Override
    public void add(String id, Embedding embedding) {
        addAll(Collections.singletonList(id), Collections.singletonList(embedding), null);
    }

    @Override
    public String add(Embedding embedding, TextSegment textSegment) {
        String id = UUID.randomUUID().toString();
        addAll(Collections.singletonList(id), Collections.singletonList(embedding), Collections.singletonList(textSegment));
        return id;
    }

    @Override
    public List<String> addAll(List<Embedding> embeddings) {
        List<String> ids = generateIds(embeddings.size());
        addAll(ids, embeddings, null);
        return ids;
    }

    @Override
    public void addAll(List<String> ids, List<Embedding> embeddings, List<TextSegment> embedded) {
        if (CollUtil.isEmpty(embeddings)) {
            return;
        }
        getStore(embeddings.get(0).dimension()).addAll(ids, embeddings, embedded);
    }

    @Override
    public void removeAll(Collection<String> ids) {
        if (CollUtil.isEmpty(ids)) {
            return;
        }
        EmbeddingStore<TextSegment> store = getStore(null);
        if (store != null) {
            store.removeAll(ids);
        }
    }

    @Override
    public EmbeddingSearchResult<TextSegment> search(EmbeddingSearchRequest request) {
        EmbeddingStore<TextSegment> store = getStore(null);
        return store != null ? store.search(request) : new EmbeddingSearchResult<>(Collections.emptyList());
    }

    /**
     * 获得实际的向量存储
     *
     * @param dimension 需要时用于创建集合的向量维度；为 null 表示不创建
     * @return 向量存储；集合不存在且不创建时为 null
     */
    private EmbeddingStore<TextSegment> getStore(Integer dimension) {
        EmbeddingStore<TextSegment> store = delegate;
        if (store != null) {
            return store;
        }
        synchronized (this) {
            if (delegate != null) {
                return delegate;
            }
            boolean exists = existsChecker.getAsBoolean();
            if (!exists && dimension == null) {
                return null;
            }
            try {
                delegate = storeCreator.apply(exists ? null : dimension);
            } catch (RuntimeException ex) {
                // 其它实例已创建集合时，以已创建的为准
                if (exists || !existsChecker.getAsBoolean()) {
                    throw ex;
                }
                delegate = storeCreator.apply(null);
            }
            return delegate;
        }
    }

}
