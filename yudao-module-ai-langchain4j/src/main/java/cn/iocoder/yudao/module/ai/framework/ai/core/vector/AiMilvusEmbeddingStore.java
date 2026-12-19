package cn.iocoder.yudao.module.ai.framework.ai.core.vector;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.store.embedding.milvus.MilvusEmbeddingStore;
import io.milvus.client.MilvusServiceClient;
import io.milvus.common.clientenum.ConsistencyLevelEnum;
import io.milvus.grpc.DescribeCollectionResponse;
import io.milvus.grpc.FieldSchema;
import io.milvus.grpc.MutationResult;
import io.milvus.param.IndexType;
import io.milvus.param.MetricType;
import io.milvus.param.R;
import io.milvus.param.collection.DescribeCollectionParam;
import io.milvus.param.dml.InsertParam;
import io.milvus.param.dml.UpsertParam;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;

/**
 * Milvus 向量存储：在 LangChain4j 官方 {@link MilvusEmbeddingStore} 的基础上，写入改为 upsert
 *
 * 1. 写入：官方的 addAll 为 insert，重复写同一编号会留下多条（旧元数据仍被过滤命中）；这里改为按主键原子覆盖的 upsert
 * 2. 字段：统一为 id、content、metadata、embedding，与 AgentScope 的 Milvus 向量库一致，两边可读写同名集合
 * 3. 已有集合缺少上述字段（如 LangChain4j 默认的 text、vector）时直接报错，避免误读误写
 * 4. 检索、删除、建集合沿用官方实现；余弦距离、AUTOINDEX、强一致（写入、删除后立即可见，与本地索引一致）
 *
 * @author 芋道源码
 */
public class AiMilvusEmbeddingStore extends MilvusEmbeddingStore {

    static final String ID_FIELD = "id";
    static final String CONTENT_FIELD = "content";
    static final String METADATA_FIELD = "metadata";
    static final String VECTOR_FIELD = "embedding";

    private static final Gson GSON = new Gson();

    private final MilvusServiceClient client;
    /**
     * 集合名
     */
    private final String name;

    /**
     * @param client    Milvus 客户端
     * @param name      集合名
     * @param dimension 需要创建集合时的向量维度；为 null 时表示集合已存在
     */
    public AiMilvusEmbeddingStore(MilvusServiceClient client, String name, Integer dimension) {
        super(MilvusEmbeddingStore.builder().milvusClient(client).collectionName(name).dimension(dimension)
                .indexType(IndexType.AUTOINDEX).metricType(MetricType.COSINE)
                .consistencyLevel(ConsistencyLevelEnum.STRONG)
                .idFieldName(ID_FIELD).textFieldName(CONTENT_FIELD)
                .metadataFieldName(METADATA_FIELD).vectorFieldName(VECTOR_FIELD));
        this.client = client;
        this.name = name;
        validateFields();
    }

    @Override
    public void addAll(List<String> ids, List<Embedding> embeddings, List<TextSegment> textSegments) {
        if (CollUtil.isEmpty(embeddings)) {
            return;
        }
        if (ids.size() != embeddings.size() || (textSegments != null && textSegments.size() != embeddings.size())) {
            throw new IllegalArgumentException(StrUtil.format("向量库({}) 写入的编号、向量、文本数量不一致", name));
        }
        // 与官方 addAll 的列一致：没有文本时写空串、空元数据
        List<String> contents = new ArrayList<>(ids.size());
        List<JsonObject> metadatas = new ArrayList<>(ids.size());
        for (int i = 0; i < ids.size(); i++) {
            TextSegment segment = textSegments != null ? textSegments.get(i) : null;
            contents.add(segment != null ? segment.text() : "");
            metadatas.add(segment != null ? GSON.toJsonTree(segment.metadata().toMap()).getAsJsonObject() : new JsonObject());
        }
        List<InsertParam.Field> fields = Arrays.asList(
                new InsertParam.Field(ID_FIELD, ids),
                new InsertParam.Field(CONTENT_FIELD, contents),
                new InsertParam.Field(METADATA_FIELD, metadatas),
                new InsertParam.Field(VECTOR_FIELD, convertList(embeddings, Embedding::vectorAsList)));
        // upsert 按主键原子覆盖整行，一批在同一个请求内，维度不一致时整批失败
        R<MutationResult> response = client.upsert(UpsertParam.newBuilder()
                .withCollectionName(name).withFields(fields).build());
        if (response.getStatus() != R.Status.Success.getCode()) {
            throw new IllegalStateException(StrUtil.format("写入 Milvus 集合({}) 失败", name), response.getException());
        }
    }

    /**
     * 校验集合的字段：已有集合可能由其它字段命名创建（如 LangChain4j 默认的 text、vector），直接报错，避免误读误写
     */
    private void validateFields() {
        R<DescribeCollectionResponse> response = client.describeCollection(
                DescribeCollectionParam.newBuilder().withCollectionName(name).build());
        if (response.getStatus() != R.Status.Success.getCode()) {
            throw new IllegalStateException(StrUtil.format("查询 Milvus 集合({}) 失败", name), response.getException());
        }
        Set<String> fieldNames = convertSet(response.getData().getSchema().getFieldsList(), FieldSchema::getName);
        List<String> missingFields = new ArrayList<>();
        for (String field : Arrays.asList(ID_FIELD, CONTENT_FIELD, METADATA_FIELD, VECTOR_FIELD)) {
            if (!fieldNames.contains(field)) {
                missingFields.add(field);
            }
        }
        if (!missingFields.isEmpty()) {
            throw new IllegalStateException(StrUtil.format("Milvus 集合({}) 缺少字段 {}，与当前的字段命名（{}、{}、{}、{}）不一致，"
                    + "请删除该集合后重建索引", name, missingFields, ID_FIELD, CONTENT_FIELD, METADATA_FIELD, VECTOR_FIELD));
        }
    }

}
