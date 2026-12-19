package cn.iocoder.yudao.module.ai.framework.ai.core.vector;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import com.google.common.util.concurrent.Futures;
import io.qdrant.client.PointIdFactory;
import io.qdrant.client.QdrantClient;
import io.qdrant.client.ValueFactory;
import io.qdrant.client.grpc.Collections.CollectionConfig;
import io.qdrant.client.grpc.Collections.CollectionInfo;
import io.qdrant.client.grpc.Collections.CollectionParams;
import io.qdrant.client.grpc.Collections.Distance;
import io.qdrant.client.grpc.Collections.VectorParams;
import io.qdrant.client.grpc.Collections.VectorsConfig;
import io.qdrant.client.grpc.Common.Condition;
import io.qdrant.client.grpc.Common.PointId;
import io.qdrant.client.grpc.JsonWithInt.Value;
import io.qdrant.client.grpc.Points.PointStruct;
import io.qdrant.client.grpc.Points.QueryPoints;
import io.qdrant.client.grpc.Points.ScoredPoint;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * {@link AiQdrantVectorIndex} 的单元测试类：mock Qdrant 客户端，不连接 Qdrant
 *
 * @author 芋道源码
 */
public class AiQdrantVectorIndexTest extends BaseMockitoUnitTest {

    private static final String NAME = "yudao_ai_knowledge_1_openai_text_embedding_3_small";
    private static final String ID = "8b5c3c3e-9b0a-4c55-9f1e-2a9a1c2f6d10";

    @Mock
    private QdrantClient client;

    private AiQdrantVectorIndex index;

    @BeforeEach
    public void setUp() {
        index = new AiQdrantVectorIndex(client, NAME);
    }

    @Test
    public void testPut_createCollection() {
        // mock 方法：集合不存在
        when(client.collectionExistsAsync(NAME)).thenReturn(Futures.immediateFuture(false));
        when(client.createCollectionAsync(eq(NAME), any(VectorParams.class))).thenReturn(Futures.immediateFuture(null));
        when(client.upsertAsync(eq(NAME), anyList())).thenReturn(Futures.immediateFuture(null));

        // 调用
        index.put(Collections.singletonList(new AiSimpleVectorIndex.Entry().setId(ID).setText("hello")
                .setMetadata(Collections.<String, Object>singletonMap("knowledgeId", 1L)).setVector(new float[]{1F, 0F})));

        // 断言：按维度创建余弦距离的集合
        ArgumentCaptor<VectorParams> paramsCaptor = ArgumentCaptor.forClass(VectorParams.class);
        verify(client).createCollectionAsync(eq(NAME), paramsCaptor.capture());
        assertEquals(2, paramsCaptor.getValue().getSize());
        assertEquals(Distance.Cosine, paramsCaptor.getValue().getDistance());
        // 断言：点编号、文本、元数据（字符串）
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<PointStruct>> pointsCaptor = ArgumentCaptor.forClass(List.class);
        verify(client).upsertAsync(eq(NAME), pointsCaptor.capture());
        PointStruct point = pointsCaptor.getValue().get(0);
        assertEquals(ID, point.getId().getUuid());
        assertEquals("hello", point.getPayloadMap().get(AiQdrantVectorIndex.CONTENT_KEY).getStringValue());
        assertEquals("1", point.getPayloadMap().get("knowledgeId").getStringValue());
    }

    @Test
    public void testRemove() {
        // mock 方法：集合已存在
        mockCollectionExists(2);
        when(client.deleteAsync(eq(NAME), anyList())).thenReturn(Futures.immediateFuture(null));

        // 调用
        index.remove(Collections.singletonList(ID));

        // 断言：按点编号批量删除
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<PointId>> idsCaptor = ArgumentCaptor.forClass(List.class);
        verify(client).deleteAsync(eq(NAME), idsCaptor.capture());
        assertEquals(Collections.singletonList(PointIdFactory.id(UUID.fromString(ID))), idsCaptor.getValue());
    }

    @Test
    public void testSearch() {
        // mock 方法：集合已存在；返回两条命中
        mockCollectionExists(2);
        when(client.queryAsync(any(QueryPoints.class))).thenReturn(Futures.immediateFuture(Arrays.asList(
                buildPoint(ID, 0.9F, "1"),
                buildPoint("1c2d3e4f-0000-4000-8000-000000000001", 0.3F, "1"))));

        // 调用
        List<AiSimpleVectorIndex.Hit> hits = index.search(new float[]{1F, 0F}, 5, 0.5,
                Collections.<String, Object>singletonMap("knowledgeId", "1"));

        // 断言：服务端按 keyword 过滤，只取回 topK 条
        ArgumentCaptor<QueryPoints> queryCaptor = ArgumentCaptor.forClass(QueryPoints.class);
        verify(client).queryAsync(queryCaptor.capture());
        QueryPoints query = queryCaptor.getValue();
        assertEquals(NAME, query.getCollectionName());
        assertEquals(5, query.getLimit());
        Condition condition = query.getFilter().getMust(0);
        assertEquals("knowledgeId", condition.getField().getKey());
        assertEquals("1", condition.getField().getMatch().getKeyword());
        // 断言：阈值过滤；文本、元数据还原
        assertEquals(1, hits.size());
        AiSimpleVectorIndex.Hit hit = hits.get(0);
        assertEquals(ID, hit.getEntry().getId());
        assertEquals("text", hit.getEntry().getText());
        assertEquals(Collections.<String, Object>singletonMap("knowledgeId", "1"), hit.getEntry().getMetadata());
        assertEquals(0.9, hit.getScore(), 1e-6);
    }

    private void mockCollectionExists(int dimension) {
        when(client.collectionExistsAsync(NAME)).thenReturn(Futures.immediateFuture(true));
        CollectionInfo info = CollectionInfo.newBuilder().setConfig(CollectionConfig.newBuilder()
                .setParams(CollectionParams.newBuilder().setVectorsConfig(VectorsConfig.newBuilder()
                        .setParams(VectorParams.newBuilder().setSize(dimension).setDistance(Distance.Cosine))))).build();
        when(client.getCollectionInfoAsync(NAME)).thenReturn(Futures.immediateFuture(info));
    }

    private static ScoredPoint buildPoint(String id, float score, String knowledgeId) {
        Map<String, Value> payload = new HashMap<>();
        payload.put(AiQdrantVectorIndex.CONTENT_KEY, ValueFactory.value("text"));
        payload.put("knowledgeId", ValueFactory.value(knowledgeId));
        return ScoredPoint.newBuilder().setId(PointIdFactory.id(UUID.fromString(id))).setScore(score)
                .putAllPayload(payload).build();
    }

}
