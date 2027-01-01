package cn.iocoder.yudao.module.ai.framework.ai.core.vector;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link AbstractAiExternalVectorIndex} 的单元测试类：集合按需创建、维度校验、阈值过滤
 *
 * @author 芋道源码
 */
public class AbstractAiExternalVectorIndexTest {

    @Test
    public void testPut_createCollection() {
        // 准备参数
        FakeVectorIndex index = new FakeVectorIndex(null);

        // 调用
        index.put(Collections.singletonList(buildEntry("a", 1F, 0F)));
        index.put(Collections.singletonList(buildEntry("b", 0F, 1F)));
        // 断言：首次写入按向量维度创建集合，只创建一次
        assertEquals(Collections.singletonList(2), index.created);
        assertEquals(2, index.putItems.size());
    }

    @Test
    public void testPut_dimensionMismatch() {
        // 准备参数：集合已存在，维度为 3
        FakeVectorIndex index = new FakeVectorIndex(3);

        // 调用，并断言异常：写入维度不同的向量直接报错，不写入
        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> index.put(Collections.singletonList(buildEntry("a", 1F, 0F))));
        // 断言
        assertTrue(ex.getMessage().contains("维度为 3"));
        assertTrue(index.putItems.isEmpty());
        assertTrue(index.created.isEmpty());
    }

    @Test
    public void testPut_createConflict() {
        // 准备参数：创建时冲突（其它实例已创建），之后读到维度
        FakeVectorIndex index = new FakeVectorIndex(null);
        index.createError = new RuntimeException("already exists");
        index.dimensionAfterCreateError = 2;

        // 调用
        index.put(Collections.singletonList(buildEntry("a", 1F, 0F)));
        // 断言：以已创建的集合为准，继续写入
        assertEquals(1, index.putItems.size());
    }

    @Test
    public void testRemove_collectionNotExists() {
        // 准备参数
        FakeVectorIndex index = new FakeVectorIndex(null);

        // 调用
        index.remove(Collections.singletonList("a"));
        // 断言：集合不存在时不请求删除
        assertTrue(index.removedIds.isEmpty());
    }

    @Test
    public void testRemove() {
        // 准备参数
        FakeVectorIndex index = new FakeVectorIndex(2);

        // 调用
        index.remove(Arrays.asList("a", "b"));
        // 断言：批量删除
        assertEquals(Arrays.asList("a", "b"), index.removedIds);
    }

    @Test
    public void testSearch_collectionNotExistsOrDimensionMismatch() {
        // 调用，并断言：集合不存在、维度不同时没有命中，不请求向量库
        assertTrue(new FakeVectorIndex(null).search(new float[]{1F, 0F}, 3, 0, null).isEmpty());
        FakeVectorIndex index = new FakeVectorIndex(3);
        assertTrue(index.search(new float[]{1F, 0F}, 3, 0, null).isEmpty());
        assertNull(index.searchFilter);
    }

    @Test
    public void testSearch_threshold() {
        // 准备参数
        FakeVectorIndex index = new FakeVectorIndex(2);
        index.hits.add(new AiSimpleVectorIndex.Hit(buildEntry("a", 1F, 0F), 0.9));
        index.hits.add(new AiSimpleVectorIndex.Hit(buildEntry("b", 0F, 1F), 0.4));
        Map<String, Object> filter = Collections.<String, Object>singletonMap("knowledgeId", "1");

        // 调用
        List<AiSimpleVectorIndex.Hit> hits = index.search(new float[]{1F, 0F}, 2, 0.5, filter);
        // 断言：过滤条件交给向量库，阈值在取回的结果内过滤
        assertEquals(filter, index.searchFilter);
        assertEquals(2, index.searchTopK);
        assertEquals(1, hits.size());
        assertEquals("a", hits.get(0).getEntry().getId());
    }

    @Test
    public void testToStringMetadata() {
        // 准备参数
        Map<String, Object> metadata = new HashMap<>();
        metadata.put("knowledgeId", 1L);
        metadata.put("empty", null);

        // 调用，并断言：值转为字符串，忽略 null
        assertEquals(Collections.singletonMap("knowledgeId", "1"),
                AbstractAiExternalVectorIndex.toStringMetadata(metadata));
        assertTrue(AbstractAiExternalVectorIndex.toStringMetadata(null).isEmpty());
    }

    private static AiSimpleVectorIndex.Entry buildEntry(String id, float... vector) {
        return new AiSimpleVectorIndex.Entry().setId(id).setText("text-" + id).setVector(vector);
    }

    private static class FakeVectorIndex extends AbstractAiExternalVectorIndex {

        private Integer dimension;
        private RuntimeException createError;
        private Integer dimensionAfterCreateError;
        private final List<Integer> created = new ArrayList<>();
        private final List<AiSimpleVectorIndex.Entry> putItems = new ArrayList<>();
        private final List<String> removedIds = new ArrayList<>();
        private final List<AiSimpleVectorIndex.Hit> hits = new ArrayList<>();
        private Map<String, Object> searchFilter;
        private int searchTopK;

        private FakeVectorIndex(Integer dimension) {
            super("test");
            this.dimension = dimension;
        }

        @Override
        protected Integer loadDimension() {
            return dimension;
        }

        @Override
        protected void createCollection(int size) {
            if (createError != null) {
                dimension = dimensionAfterCreateError;
                throw createError;
            }
            created.add(size);
        }

        @Override
        protected void doPut(Collection<AiSimpleVectorIndex.Entry> items) {
            putItems.addAll(items);
        }

        @Override
        protected void doRemove(Collection<String> ids) {
            removedIds.addAll(ids);
        }

        @Override
        protected List<AiSimpleVectorIndex.Hit> doSearch(float[] query, int topK, Map<String, Object> filter) {
            searchFilter = filter;
            searchTopK = topK;
            return new ArrayList<>(hits);
        }

    }

}
