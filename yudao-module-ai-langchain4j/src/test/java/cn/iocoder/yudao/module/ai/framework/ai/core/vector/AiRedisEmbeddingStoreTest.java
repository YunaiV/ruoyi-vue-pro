package cn.iocoder.yudao.module.ai.framework.ai.core.vector;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import dev.langchain4j.data.document.Metadata;
import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.store.embedding.EmbeddingMatch;
import dev.langchain4j.store.embedding.EmbeddingSearchRequest;
import dev.langchain4j.store.embedding.RelevanceScore;
import dev.langchain4j.store.embedding.filter.Filter;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import redis.clients.jedis.UnifiedJedis;
import redis.clients.jedis.search.Document;
import redis.clients.jedis.search.FTCreateParams;
import redis.clients.jedis.search.Query;
import redis.clients.jedis.search.SearchResult;
import redis.clients.jedis.search.schemafields.SchemaField;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static dev.langchain4j.store.embedding.filter.MetadataFilterBuilder.metadataKey;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * {@link AiRedisEmbeddingStore} 的单元测试类：mock Jedis 客户端，不连接 Redis
 *
 * @author 芋道源码
 */
public class AiRedisEmbeddingStoreTest extends BaseMockitoUnitTest {

    private static final String NAME = "yudao_ai_knowledge_1_openai_text_embedding_3_small";

    @Mock
    private UnifiedJedis jedis;

    @Test
    @SuppressWarnings("unchecked")
    public void testAddRemoveSearch() {
        // mock 方法：检索返回两条命中，余弦距离分别为 0.1、0.8
        List<Document> documents = Arrays.asList(buildDocument("a", "0.1"), buildDocument("b", "0.8"));
        SearchResult searchResult = mock(SearchResult.class);
        when(searchResult.getDocuments()).thenReturn(documents);
        when(jedis.ftSearch(eq(NAME), any(Query.class))).thenReturn(searchResult);

        // 调用：按维度创建索引
        AiRedisEmbeddingStore store = new AiRedisEmbeddingStore(jedis, NAME,
                Arrays.asList("knowledgeId", "documentId"), 2);
        // 断言：声明 TAG 字段与向量字段
        ArgumentCaptor<Iterable<SchemaField>> fieldsCaptor = ArgumentCaptor.forClass(Iterable.class);
        verify(jedis).ftCreate(eq(NAME), any(FTCreateParams.class), fieldsCaptor.capture());
        int fieldCount = 0;
        for (SchemaField ignored : fieldsCaptor.getValue()) {
            fieldCount++;
        }
        assertEquals(3, fieldCount);

        // 调用：写入
        store.addAll(Collections.singletonList("a"), Collections.singletonList(Embedding.from(new float[]{1F, 0F})),
                Collections.singletonList(TextSegment.from("hello", new Metadata().put("knowledgeId", 1L))));
        // 断言：HASH 数据，可过滤字段单独存储；缺少值的可过滤字段写空串，覆盖同编号的旧值
        Map<String, byte[]> hash = captureHash(NAME + ":a");
        assertEquals("hello", new String(hash.get(AiRedisEmbeddingStore.CONTENT_FIELD), StandardCharsets.UTF_8));
        assertEquals("1", new String(hash.get("knowledgeId"), StandardCharsets.UTF_8));
        assertEquals("", new String(hash.get("documentId"), StandardCharsets.UTF_8));
        assertArrayEquals(AiRedisEmbeddingStore.toBytes(new float[]{1F, 0F}), hash.get(AiRedisEmbeddingStore.VECTOR_FIELD));

        // 调用：批量删除
        store.removeAll(Arrays.asList("a", "b"));
        // 断言
        verify(jedis).del(NAME + ":a", NAME + ":b");

        // 调用：检索，余弦相似度阈值 0.5
        List<EmbeddingMatch<TextSegment>> matches = store.search(EmbeddingSearchRequest.builder()
                .queryEmbedding(Embedding.from(new float[]{1F, 0F})).maxResults(5)
                .minScore(RelevanceScore.fromCosineSimilarity(0.5))
                .filter(metadataKey("knowledgeId").isEqualTo("1")).build()).matches();
        // 断言：相关性分数 = (2 - 余弦距离) / 2，按阈值过滤；编号去掉 key 前缀，文本、元数据还原
        assertEquals(1, matches.size());
        assertEquals("a", matches.get(0).embeddingId());
        assertEquals(RelevanceScore.fromCosineSimilarity(0.9), matches.get(0).score(), 1e-6);
        assertEquals("text-a", matches.get(0).embedded().text());
        assertEquals("1", matches.get(0).embedded().metadata().getString("knowledgeId"));
    }

    @Test
    public void testAddAll_dimensionMismatch() {
        // 准备参数：索引已存在，维度为 3
        Map<String, Object> info = new HashMap<>();
        info.put("attributes", Collections.singletonList(Arrays.<Object>asList("identifier", "embedding", "dim", 3L)));
        when(jedis.ftInfo(NAME)).thenReturn(info);
        AiRedisEmbeddingStore store = new AiRedisEmbeddingStore(jedis, NAME, Collections.<String>emptyList(), null);

        // 调用，并断言异常：写入维度不同的向量直接报错；检索维度不同的查询向量返回空
        assertThrows(IllegalStateException.class, () -> store.addAll(Collections.singletonList("a"),
                Collections.singletonList(Embedding.from(new float[]{1F, 0F})), null));
        // 断言
        assertTrue(store.search(EmbeddingSearchRequest.builder()
                .queryEmbedding(Embedding.from(new float[]{1F, 0F})).build()).matches().isEmpty());
        verify(jedis, never()).ftCreate(any(String.class), any(FTCreateParams.class), any(Iterable.class));
        verify(jedis, never()).ftSearch(any(String.class), any(Query.class));
    }

    @Test
    public void testAddAll_mixedDimensionBatch() {
        // 准备参数：按维度 2 创建索引
        AiRedisEmbeddingStore store = new AiRedisEmbeddingStore(jedis, NAME, Collections.singletonList("knowledgeId"), 2);

        // 调用，并断言异常：同一批中第二条维度不同，整批报错，第一条也不写入
        assertThrows(IllegalStateException.class, () -> store.addAll(Arrays.asList("a", "b"),
                Arrays.asList(Embedding.from(new float[]{1F, 0F}), Embedding.from(new float[]{1F, 0F, 0F})), null));
        verify(jedis, never()).hset(any(byte[].class), anyMap());
    }

    @Test
    @SuppressWarnings("unchecked")
    public void testAddAll_overwriteWithoutSegment() {
        // 准备参数：按维度 2 创建索引
        AiRedisEmbeddingStore store = new AiRedisEmbeddingStore(jedis, NAME,
                Arrays.asList("knowledgeId", "documentId"), 2);

        // 调用：先带文本写入，再用 add(id, embedding)、addAll(..., null) 覆盖同一编号
        store.addAll(Collections.singletonList("a"), Collections.singletonList(Embedding.from(new float[]{1F, 0F})),
                Collections.singletonList(TextSegment.from("hello", new Metadata().put("knowledgeId", "1"))));
        store.add("a", Embedding.from(new float[]{0F, 1F}));
        store.addAll(Collections.singletonList("a"), Collections.singletonList(Embedding.from(new float[]{1F, 1F})), null);
        // 断言：每次覆盖都是同一个 key 的一次 HSET；没有文本时文本、元数据、可过滤字段都写空串，清除旧值
        ArgumentCaptor<byte[]> keyCaptor = ArgumentCaptor.forClass(byte[].class);
        ArgumentCaptor<Map<byte[], byte[]>> hashCaptor = ArgumentCaptor.forClass(Map.class);
        verify(jedis, times(3)).hset(keyCaptor.capture(), hashCaptor.capture());
        for (byte[] key : keyCaptor.getAllValues()) {
            assertEquals(NAME + ":a", new String(key, StandardCharsets.UTF_8));
        }
        Map<String, byte[]> first = toStringKeyHash(hashCaptor.getAllValues().get(0));
        assertEquals("hello", new String(first.get(AiRedisEmbeddingStore.CONTENT_FIELD), StandardCharsets.UTF_8));
        assertEquals("1", new String(first.get("knowledgeId"), StandardCharsets.UTF_8));
        float[][] vectors = {{0F, 1F}, {1F, 1F}};
        for (int i = 1; i < 3; i++) {
            Map<String, byte[]> hash = toStringKeyHash(hashCaptor.getAllValues().get(i));
            assertEquals("", new String(hash.get(AiRedisEmbeddingStore.CONTENT_FIELD), StandardCharsets.UTF_8));
            assertEquals("", new String(hash.get(AiRedisEmbeddingStore.METADATA_FIELD), StandardCharsets.UTF_8));
            assertEquals("", new String(hash.get("knowledgeId"), StandardCharsets.UTF_8));
            assertEquals("", new String(hash.get("documentId"), StandardCharsets.UTF_8));
            assertArrayEquals(AiRedisEmbeddingStore.toBytes(vectors[i - 1]), hash.get(AiRedisEmbeddingStore.VECTOR_FIELD));
        }
    }

    @Test
    public void testSearch_withoutText() {
        // mock 方法：命中的是只写了向量的数据，文本、元数据为空串
        Document document = mock(Document.class);
        when(document.getId()).thenReturn(NAME + ":a");
        when(document.getString(AiRedisEmbeddingStore.SCORE_FIELD)).thenReturn("0.1");
        when(document.getString(AiRedisEmbeddingStore.CONTENT_FIELD)).thenReturn("");
        when(document.getString(AiRedisEmbeddingStore.METADATA_FIELD)).thenReturn("");
        SearchResult searchResult = mock(SearchResult.class);
        when(searchResult.getDocuments()).thenReturn(Collections.singletonList(document));
        when(jedis.ftSearch(eq(NAME), any(Query.class))).thenReturn(searchResult);
        AiRedisEmbeddingStore store = new AiRedisEmbeddingStore(jedis, NAME, Collections.singletonList("knowledgeId"), 2);

        // 调用
        List<EmbeddingMatch<TextSegment>> matches = store.search(EmbeddingSearchRequest.builder()
                .queryEmbedding(Embedding.from(new float[]{1F, 0F})).maxResults(5).build()).matches();
        // 断言：没有文本时 embedded 为 null，不构造空文本的 TextSegment
        assertEquals(1, matches.size());
        assertEquals("a", matches.get(0).embeddingId());
        assertNull(matches.get(0).embedded());
    }

    @Test
    public void testBuildFilterExpression() {
        // 准备参数
        Filter filter = metadataKey("knowledgeId").isEqualTo("1").and(metadataKey("documentId").isEqualTo("a-b"));

        // 调用，并断言：AND 用空格连接，TAG 值的特殊字符转义
        assertEquals("(@knowledgeId:{1} @documentId:{a\\-b})", AiRedisEmbeddingStore.buildFilterExpression(filter));
        assertEquals("*", AiRedisEmbeddingStore.buildFilterExpression(null));

        // 调用，并断言异常
        // 不支持的条件直接报错，不静默忽略
        assertThrows(UnsupportedOperationException.class, () -> AiRedisEmbeddingStore.buildFilterExpression(
                metadataKey("knowledgeId").isNotEqualTo("1")));
    }

    @Test
    public void testFindDimension() {
        // RESP2：列表嵌套
        assertEquals(1536, AiRedisEmbeddingStore.findDimension(Collections.singletonList(
                Arrays.<Object>asList("identifier", "embedding", "type", "VECTOR", "dim", 1536L))));
        // RESP3：Map 嵌套
        Map<String, Object> attribute = new LinkedHashMap<>();
        attribute.put("identifier", "embedding");
        attribute.put("dim", 768L);
        assertEquals(768, AiRedisEmbeddingStore.findDimension(Collections.singletonList(attribute)));
    }

    /**
     * 获取唯一一次 HSET 写入的 HASH，并断言 key
     */
    @SuppressWarnings("unchecked")
    private Map<String, byte[]> captureHash(String expectedKey) {
        ArgumentCaptor<byte[]> keyCaptor = ArgumentCaptor.forClass(byte[].class);
        ArgumentCaptor<Map<byte[], byte[]>> hashCaptor = ArgumentCaptor.forClass(Map.class);
        verify(jedis).hset(keyCaptor.capture(), hashCaptor.capture());
        assertEquals(expectedKey, new String(keyCaptor.getValue(), StandardCharsets.UTF_8));
        return toStringKeyHash(hashCaptor.getValue());
    }

    private static Map<String, byte[]> toStringKeyHash(Map<byte[], byte[]> hash) {
        Map<String, byte[]> result = new HashMap<>();
        hash.forEach((key, value) -> result.put(new String(key, StandardCharsets.UTF_8), value));
        return result;
    }

    private static Document buildDocument(String id, String distance) {
        Document document = mock(Document.class);
        when(document.getString(AiRedisEmbeddingStore.SCORE_FIELD)).thenReturn(distance);
        // 低于阈值（余弦相似度 0.5，即余弦距离 0.5）的命中不再读取其它字段
        if (Double.parseDouble(distance) <= 0.5) {
            when(document.getId()).thenReturn(NAME + ":" + id);
            when(document.getString(AiRedisEmbeddingStore.CONTENT_FIELD)).thenReturn("text-" + id);
            when(document.getString(AiRedisEmbeddingStore.METADATA_FIELD)).thenReturn("{\"knowledgeId\":\"1\"}");
        }
        return document;
    }

}
