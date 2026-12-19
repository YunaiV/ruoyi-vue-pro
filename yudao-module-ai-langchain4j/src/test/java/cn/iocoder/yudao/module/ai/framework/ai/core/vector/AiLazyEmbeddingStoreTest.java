package cn.iocoder.yudao.module.ai.framework.ai.core.vector;

import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.store.embedding.EmbeddingSearchRequest;
import dev.langchain4j.store.embedding.EmbeddingStore;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * {@link AiLazyEmbeddingStore} 的单元测试类：集合在首次写入时按向量维度创建
 *
 * @author 芋道源码
 */
public class AiLazyEmbeddingStoreTest {

    @SuppressWarnings("unchecked")
    private final EmbeddingStore<TextSegment> delegate = mock(EmbeddingStore.class);
    /**
     * 创建实际向量存储时传入的维度
     */
    private final List<Integer> createdDimensions = new ArrayList<>();

    @Test
    public void testAddAll_createCollection() {
        // 准备参数：集合不存在
        AiLazyEmbeddingStore store = new AiLazyEmbeddingStore(() -> false, this::create);
        List<String> ids = Collections.singletonList("a");
        List<Embedding> embeddings = Collections.singletonList(Embedding.from(new float[]{1F, 0F, 0F}));

        // 调用：写入两次
        store.addAll(ids, embeddings, null);
        store.addAll(ids, embeddings, null);

        // 断言：按向量维度创建一次，之后复用
        assertEquals(Collections.singletonList(3), createdDimensions);
        verify(delegate, times(2)).addAll(ids, embeddings, null);
    }

    @Test
    public void testAddAll_collectionExists() {
        // 准备参数：集合已存在
        AiLazyEmbeddingStore store = new AiLazyEmbeddingStore(() -> true, this::create);

        // 调用
        store.addAll(Collections.singletonList("a"), Collections.singletonList(Embedding.from(new float[]{1F, 0F})), null);

        // 断言：不再创建集合
        assertEquals(Collections.singletonList((Integer) null), createdDimensions);
    }

    @Test
    public void testAddAll_createConflict() {
        // 准备参数：检查时不存在，创建时被其它实例抢先创建
        boolean[] exists = {false};
        AiLazyEmbeddingStore store = new AiLazyEmbeddingStore(() -> exists[0], dimension -> {
            if (dimension != null) {
                exists[0] = true;
                throw new RuntimeException("already exists");
            }
            return create(null);
        });

        // 调用
        store.addAll(Collections.singletonList("a"), Collections.singletonList(Embedding.from(new float[]{1F, 0F})), null);

        // 断言：以已创建的集合为准，继续写入
        assertEquals(Collections.singletonList((Integer) null), createdDimensions);
        verify(delegate).addAll(any(), any(), any());
    }

    @Test
    public void testRemoveAllAndSearch_collectionNotExists() {
        // 准备参数
        AiLazyEmbeddingStore store = new AiLazyEmbeddingStore(() -> false, this::create);

        // 调用
        store.removeAll(Collections.singletonList("a"));
        boolean empty = store.search(EmbeddingSearchRequest.builder()
                .queryEmbedding(Embedding.from(new float[]{1F, 0F})).build()).matches().isEmpty();

        // 断言：集合不存在时为空操作、空结果，不创建集合
        assertTrue(empty);
        assertTrue(createdDimensions.isEmpty());
        verifyNoInteractions(delegate);
    }

    @Test
    public void testRemoveAll_collectionExists() {
        // 准备参数
        AiLazyEmbeddingStore store = new AiLazyEmbeddingStore(() -> true, this::create);

        // 调用
        store.removeAll(Collections.singletonList("a"));

        // 断言
        verify(delegate).removeAll(Collections.singletonList("a"));
    }

    private EmbeddingStore<TextSegment> create(Integer dimension) {
        createdDimensions.add(dimension);
        return delegate;
    }

}
