package cn.iocoder.yudao.module.ai.framework.ai.core.vector;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import com.google.gson.JsonObject;
import io.milvus.v2.client.MilvusClientV2;
import io.milvus.v2.common.ConsistencyLevel;
import io.milvus.v2.common.IndexParam;
import io.milvus.v2.service.collection.request.CreateCollectionReq;
import io.milvus.v2.service.collection.request.HasCollectionReq;
import io.milvus.v2.service.vector.request.DeleteReq;
import io.milvus.v2.service.vector.request.SearchReq;
import io.milvus.v2.service.vector.request.UpsertReq;
import io.milvus.v2.service.vector.response.SearchResp;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * {@link AiMilvusVectorIndex} 的单元测试类：mock Milvus 客户端，不连接 Milvus
 *
 * @author 芋道源码
 */
public class AiMilvusVectorIndexTest extends BaseMockitoUnitTest {

    private static final String NAME = "yudao_ai_knowledge_1_openai_text_embedding_3_small";

    @Mock
    private MilvusClientV2 client;

    private AiMilvusVectorIndex index;

    @BeforeEach
    public void setUp() {
        index = new AiMilvusVectorIndex(client, NAME);
    }

    @Test
    public void testPutRemoveSearch() {
        // mock 方法：集合不存在；检索返回两条命中
        when(client.hasCollection(any(HasCollectionReq.class))).thenReturn(false);
        List<SearchResp.SearchResult> results = Arrays.asList(buildResult("a", 0.9F), buildResult("b", 0.2F));
        SearchResp searchResp = mock(SearchResp.class);
        when(searchResp.getSearchResults()).thenReturn(Collections.singletonList(results));
        when(client.search(any(SearchReq.class))).thenReturn(searchResp);

        // 调用：写入
        index.put(Collections.singletonList(new AiSimpleVectorIndex.Entry().setId("a").setText("hello")
                .setMetadata(Collections.<String, Object>singletonMap("knowledgeId", 1L)).setVector(new float[]{1F, 0F})));
        // 断言：按维度创建余弦、强一致的集合
        ArgumentCaptor<CreateCollectionReq> createCaptor = ArgumentCaptor.forClass(CreateCollectionReq.class);
        verify(client).createCollection(createCaptor.capture());
        CreateCollectionReq createReq = createCaptor.getValue();
        assertEquals(NAME, createReq.getCollectionName());
        assertEquals(2, createReq.getCollectionSchema().getField(AiMilvusVectorIndex.VECTOR_FIELD).getDimension());
        assertEquals(IndexParam.MetricType.COSINE, createReq.getIndexParams().get(0).getMetricType());
        assertEquals(ConsistencyLevel.STRONG, createReq.getConsistencyLevel());
        // 断言：行数据，元数据为字符串
        ArgumentCaptor<UpsertReq> upsertCaptor = ArgumentCaptor.forClass(UpsertReq.class);
        verify(client).upsert(upsertCaptor.capture());
        JsonObject row = upsertCaptor.getValue().getData().get(0);
        assertEquals("a", row.get(AiMilvusVectorIndex.ID_FIELD).getAsString());
        assertEquals("hello", row.get(AiMilvusVectorIndex.CONTENT_FIELD).getAsString());
        assertEquals("1", row.getAsJsonObject(AiMilvusVectorIndex.METADATA_FIELD).get("knowledgeId").getAsString());
        assertEquals(2, row.getAsJsonArray(AiMilvusVectorIndex.VECTOR_FIELD).size());

        // 调用：批量删除
        index.remove(Arrays.asList("a", "b"));
        // 断言
        ArgumentCaptor<DeleteReq> deleteCaptor = ArgumentCaptor.forClass(DeleteReq.class);
        verify(client).delete(deleteCaptor.capture());
        assertEquals(Arrays.<Object>asList("a", "b"), deleteCaptor.getValue().getIds());

        // 调用：检索
        List<AiSimpleVectorIndex.Hit> hits = index.search(new float[]{1F, 0F}, 5, 0.5,
                Collections.<String, Object>singletonMap("knowledgeId", "1"));
        // 断言：服务端过滤，只取回 topK 条
        ArgumentCaptor<SearchReq> searchCaptor = ArgumentCaptor.forClass(SearchReq.class);
        verify(client).search(searchCaptor.capture());
        SearchReq searchReq = searchCaptor.getValue();
        assertEquals("metadata[\"knowledgeId\"] == \"1\"", searchReq.getFilter());
        assertEquals(5, searchReq.getLimit());
        // 断言：阈值过滤，文本、元数据还原
        assertEquals(1, hits.size());
        assertEquals("a", hits.get(0).getEntry().getId());
        assertEquals("text-a", hits.get(0).getEntry().getText());
        assertEquals("1", hits.get(0).getEntry().getMetadata().get("knowledgeId"));
        assertEquals(0.9, hits.get(0).getScore(), 1e-6);
    }

    @Test
    public void testSearch_collectionNotExists() {
        // mock 方法
        when(client.hasCollection(any(HasCollectionReq.class))).thenReturn(false);

        // 调用，并断言：集合不存在时不检索
        assertTrue(index.search(new float[]{1F, 0F}, 5, 0, null).isEmpty());
        verify(client, never()).search(any(SearchReq.class));
    }

    @Test
    public void testBuildFilterExpression() {
        // 准备参数
        Map<String, Object> filter = new LinkedHashMap<>();
        filter.put("knowledgeId", "1");
        filter.put("name", "a\"b\\c");

        // 调用，并断言：多个条件用 and 连接，引号、反斜杠转义
        assertEquals("metadata[\"knowledgeId\"] == \"1\" and metadata[\"name\"] == \"a\\\"b\\\\c\"",
                AiMilvusVectorIndex.buildFilterExpression(filter));
    }

    private static SearchResp.SearchResult buildResult(String id, float score) {
        Map<String, Object> entity = new HashMap<>();
        entity.put(AiMilvusVectorIndex.CONTENT_FIELD, "text-" + id);
        entity.put(AiMilvusVectorIndex.METADATA_FIELD, "{\"knowledgeId\":\"1\"}");
        SearchResp.SearchResult result = mock(SearchResp.SearchResult.class);
        when(result.getId()).thenReturn(id);
        when(result.getScore()).thenReturn(score);
        when(result.getEntity()).thenReturn(entity);
        return result;
    }

}
