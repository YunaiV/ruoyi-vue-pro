package cn.iocoder.yudao.module.ai.framework.ai.core.vector;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import com.google.gson.JsonObject;
import dev.langchain4j.data.document.Metadata;
import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.data.segment.TextSegment;
import io.milvus.client.MilvusServiceClient;
import io.milvus.grpc.CollectionSchema;
import io.milvus.grpc.DescribeCollectionResponse;
import io.milvus.grpc.FieldSchema;
import io.milvus.grpc.MutationResult;
import io.milvus.param.R;
import io.milvus.param.collection.DescribeCollectionParam;
import io.milvus.param.collection.HasCollectionParam;
import io.milvus.param.collection.LoadCollectionParam;
import io.milvus.param.dml.InsertParam;
import io.milvus.param.dml.UpsertParam;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;

import java.util.Arrays;
import java.util.List;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * {@link AiMilvusEmbeddingStore} 的单元测试类：mock Milvus 客户端，不连接 Milvus
 *
 * @author 芋道源码
 */
public class AiMilvusEmbeddingStoreTest extends BaseMockitoUnitTest {

    private static final String NAME = "yudao_ai_knowledge_1_openai_text_embedding_3_small";

    @Mock
    private MilvusServiceClient client;

    @Test
    @SuppressWarnings("unchecked")
    public void testAddAll_upsert() {
        // mock 方法：集合已存在，字段与 AgentScope 一致
        mockExistingCollection("id", "content", "metadata", "embedding");
        when(client.upsert(any(UpsertParam.class))).thenReturn(R.success(MutationResult.getDefaultInstance()));
        AiMilvusEmbeddingStore store = new AiMilvusEmbeddingStore(client, NAME, null);

        // 调用：同一批写入有文本、无文本两条
        store.addAll(Arrays.asList("a", "b"),
                Arrays.asList(Embedding.from(new float[]{1F, 0F}), Embedding.from(new float[]{0F, 1F})),
                Arrays.asList(TextSegment.from("hello", new Metadata().put("knowledgeId", "2")), null));
        // 断言：一次 upsert 按主键覆盖整行，不走 insert
        ArgumentCaptor<UpsertParam> captor = ArgumentCaptor.forClass(UpsertParam.class);
        verify(client).upsert(captor.capture());
        verify(client, never()).insert(any(InsertParam.class));
        UpsertParam param = captor.getValue();
        assertEquals(NAME, param.getCollectionName());
        List<InsertParam.Field> fields = param.getFields();
        assertEquals(Arrays.asList("id", "content", "metadata", "embedding"), convertList(fields, InsertParam.Field::getName));
        assertEquals(Arrays.asList("a", "b"), fields.get(0).getValues());
        assertEquals(Arrays.asList("hello", ""), fields.get(1).getValues());
        List<JsonObject> metadatas = (List<JsonObject>) fields.get(2).getValues();
        assertEquals("2", metadatas.get(0).get("knowledgeId").getAsString());
        assertEquals(0, metadatas.get(1).size());
        assertEquals(Arrays.asList(Arrays.asList(1F, 0F), Arrays.asList(0F, 1F)), fields.get(3).getValues());
    }

    @Test
    public void testAddAll_failed() {
        // mock 方法：集合已存在，upsert 失败
        mockExistingCollection("id", "content", "metadata", "embedding");
        when(client.upsert(any(UpsertParam.class))).thenReturn(R.failed(R.Status.UnexpectedError, "dimension mismatch"));
        AiMilvusEmbeddingStore store = new AiMilvusEmbeddingStore(client, NAME, null);

        // 调用，并断言异常：失败直接报错，不静默忽略
        assertThrows(IllegalStateException.class, () -> store.add("a", Embedding.from(new float[]{1F, 0F, 0F})));
    }

    @Test
    public void testConstructor_legacyFields() {
        // mock 方法：已有集合为 LangChain4j 默认的字段命名
        mockExistingCollection("id", "text", "metadata", "vector");

        // 调用，并断言异常：字段不一致直接报错，避免误读误写
        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> new AiMilvusEmbeddingStore(client, NAME, null));
        // 断言
        assertTrue(exception.getMessage().contains("[content, embedding]"));
    }

    private void mockExistingCollection(String... fieldNames) {
        when(client.hasCollection(any(HasCollectionParam.class))).thenReturn(R.success(true));
        when(client.loadCollection(any(LoadCollectionParam.class))).thenReturn(R.success());
        CollectionSchema.Builder schema = CollectionSchema.newBuilder();
        for (String fieldName : fieldNames) {
            schema.addFields(FieldSchema.newBuilder().setName(fieldName).build());
        }
        when(client.describeCollection(any(DescribeCollectionParam.class))).thenReturn(
                R.success(DescribeCollectionResponse.newBuilder().setSchema(schema).build()));
    }

}
