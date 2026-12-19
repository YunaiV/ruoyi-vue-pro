package cn.iocoder.yudao.module.ai.framework.ai.core.vector;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import org.junit.jupiter.api.BeforeEach;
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
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * {@link AiRedisVectorIndex} 的单元测试类：mock Jedis 客户端，不连接 Redis
 *
 * @author 芋道源码
 */
public class AiRedisVectorIndexTest extends BaseMockitoUnitTest {

    private static final String NAME = "yudao_ai_knowledge_1_openai_text_embedding_3_small";

    @Mock
    private UnifiedJedis jedis;

    private AiRedisVectorIndex index;

    @BeforeEach
    public void setUp() {
        index = new AiRedisVectorIndex(jedis, NAME, new LinkedHashSet<>(Arrays.asList("knowledgeId", "documentId")));
    }

    @Test
    @SuppressWarnings("unchecked")
    public void testPutRemoveSearch() {
        // mock 方法：索引不存在；检索返回两条命中
        when(jedis.ftList()).thenReturn(Collections.<String>emptySet());
        List<Document> documents = Arrays.asList(buildDocument("a", "0.1"), buildDocument("b", "0.8"));
        SearchResult searchResult = mock(SearchResult.class);
        when(searchResult.getDocuments()).thenReturn(documents);
        when(jedis.ftSearch(eq(NAME), any(Query.class))).thenReturn(searchResult);

        // 调用：写入
        index.put(Collections.singletonList(new AiSimpleVectorIndex.Entry().setId("a").setText("hello")
                .setMetadata(Collections.<String, Object>singletonMap("knowledgeId", 1L)).setVector(new float[]{1F, 0F})));
        // 断言：创建索引，声明 TAG 字段与向量字段
        ArgumentCaptor<Iterable<SchemaField>> fieldsCaptor = ArgumentCaptor.forClass(Iterable.class);
        verify(jedis).ftCreate(eq(NAME), any(FTCreateParams.class), fieldsCaptor.capture());
        int fieldCount = 0;
        for (SchemaField ignored : fieldsCaptor.getValue()) {
            fieldCount++;
        }
        assertEquals(3, fieldCount);
        // 断言：HASH 数据，可过滤字段单独存储；缺少值的可过滤字段写空串，覆盖同编号的旧值
        ArgumentCaptor<byte[]> keyCaptor = ArgumentCaptor.forClass(byte[].class);
        ArgumentCaptor<Map<byte[], byte[]>> hashCaptor = ArgumentCaptor.forClass(Map.class);
        verify(jedis).hset(keyCaptor.capture(), hashCaptor.capture());
        assertEquals(NAME + ":a", new String(keyCaptor.getValue(), StandardCharsets.UTF_8));
        Map<String, byte[]> hash = new HashMap<>();
        hashCaptor.getValue().forEach((key, value) -> hash.put(new String(key, StandardCharsets.UTF_8), value));
        assertEquals("hello", new String(hash.get(AiRedisVectorIndex.CONTENT_FIELD), StandardCharsets.UTF_8));
        assertEquals("1", new String(hash.get("knowledgeId"), StandardCharsets.UTF_8));
        assertTrue(hash.containsKey("documentId"));
        assertEquals("", new String(hash.get("documentId"), StandardCharsets.UTF_8));
        assertArrayEquals(AiRedisVectorIndex.toBytes(new float[]{1F, 0F}), hash.get(AiRedisVectorIndex.VECTOR_FIELD));

        // 调用：批量删除
        index.remove(Arrays.asList("a", "b"));
        // 断言
        verify(jedis).del(NAME + ":a", NAME + ":b");

        // 调用：检索
        List<AiSimpleVectorIndex.Hit> hits = index.search(new float[]{1F, 0F}, 5, 0.5,
                Collections.<String, Object>singletonMap("knowledgeId", "1"));
        // 断言：分数为 1 - 余弦距离，阈值过滤；编号去掉 key 前缀，元数据还原
        assertEquals(1, hits.size());
        assertEquals("a", hits.get(0).getEntry().getId());
        assertEquals("text-a", hits.get(0).getEntry().getText());
        assertEquals("1", hits.get(0).getEntry().getMetadata().get("knowledgeId"));
        assertEquals(0.9, hits.get(0).getScore(), 1e-6);
    }

    @Test
    public void testSearch_indexNotExists() {
        // mock 方法
        when(jedis.ftList()).thenReturn(Collections.<String>emptySet());

        // 调用，并断言：索引不存在时不检索
        assertTrue(index.search(new float[]{1F, 0F}, 5, 0, null).isEmpty());
        verify(jedis, never()).ftSearch(any(String.class), any(Query.class));
    }

    @Test
    public void testBuildFilterExpression() {
        // 准备参数
        Map<String, Object> filter = new LinkedHashMap<>();
        filter.put("knowledgeId", "1");
        filter.put("documentId", "a-b");

        // 调用，并断言：多个条件空格连接，TAG 值的特殊字符转义
        assertEquals("(@knowledgeId:{1} @documentId:{a\\-b})", AiRedisVectorIndex.buildFilterExpression(filter));
        assertEquals("*", AiRedisVectorIndex.buildFilterExpression(null));
    }

    @Test
    public void testFindDimension() {
        // RESP2：列表嵌套
        List<Object> resp2 = Collections.<Object>singletonList(Arrays.<Object>asList("identifier", "embedding",
                "type", "VECTOR", "algorithm", "HNSW", "dim", 1536L, "distance_metric", "COSINE"));
        assertEquals(1536, AiRedisVectorIndex.findDimension(resp2));
        // RESP3：Map 嵌套
        Map<String, Object> attribute = new LinkedHashMap<>();
        attribute.put("identifier", "embedding");
        attribute.put("dim", 768L);
        assertEquals(768, AiRedisVectorIndex.findDimension(Collections.singletonList(attribute)));
        // 没有向量字段
        assertNull(AiRedisVectorIndex.findDimension(Collections.singletonList(Arrays.asList("identifier", "knowledgeId"))));
    }

    private static Document buildDocument(String id, String distance) {
        Document document = mock(Document.class);
        when(document.getId()).thenReturn(NAME + ":" + id);
        when(document.getString(AiRedisVectorIndex.CONTENT_FIELD)).thenReturn("text-" + id);
        when(document.getString(AiRedisVectorIndex.METADATA_FIELD)).thenReturn("{\"knowledgeId\":\"1\"}");
        when(document.getString(AiRedisVectorIndex.SCORE_FIELD)).thenReturn(distance);
        return document;
    }

}
