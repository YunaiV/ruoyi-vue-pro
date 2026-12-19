package cn.iocoder.yudao.module.ai.framework.ai.core.vector;

import cn.hutool.core.map.MapUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.milvus.v2.client.MilvusClientV2;
import io.milvus.v2.common.ConsistencyLevel;
import io.milvus.v2.common.DataType;
import io.milvus.v2.common.IndexParam;
import io.milvus.v2.service.collection.request.AddFieldReq;
import io.milvus.v2.service.collection.request.CreateCollectionReq;
import io.milvus.v2.service.collection.request.DescribeCollectionReq;
import io.milvus.v2.service.collection.request.HasCollectionReq;
import io.milvus.v2.service.vector.request.DeleteReq;
import io.milvus.v2.service.vector.request.SearchReq;
import io.milvus.v2.service.vector.request.UpsertReq;
import io.milvus.v2.service.vector.request.data.FloatVec;
import io.milvus.v2.service.vector.response.SearchResp;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * Milvus 向量索引：基于 Milvus 官方 Java SDK（MilvusClientV2），集合使用 AUTOINDEX + 余弦相似度
 *
 * 字段：id（主键，VarChar）、content（文本）、metadata（JSON）、embedding（FloatVector）；
 * 元数据等值条件转换为 metadata["key"] == "value" 过滤表达式
 *
 * @author 芋道源码
 */
public class AiMilvusVectorIndex extends AbstractAiExternalVectorIndex {

    static final String ID_FIELD = "id";
    static final String CONTENT_FIELD = "content";
    static final String METADATA_FIELD = "metadata";
    static final String VECTOR_FIELD = "embedding";

    /**
     * 文档编号的最大长度
     */
    private static final int ID_MAX_LENGTH = 64;
    /**
     * 文本的最大长度：Milvus VarChar 的上限
     */
    private static final int CONTENT_MAX_LENGTH = 65535;

    private final MilvusClientV2 client;

    public AiMilvusVectorIndex(MilvusClientV2 client, String name) {
        super(name);
        this.client = client;
    }

    @Override
    protected Integer loadDimension() {
        if (!Boolean.TRUE.equals(client.hasCollection(HasCollectionReq.builder().collectionName(name).build()))) {
            return null;
        }
        return client.describeCollection(DescribeCollectionReq.builder().collectionName(name).build())
                .getCollectionSchema().getField(VECTOR_FIELD).getDimension();
    }

    @Override
    protected void createCollection(int dimension) {
        CreateCollectionReq.CollectionSchema schema = MilvusClientV2.CreateSchema();
        schema.addField(AddFieldReq.builder().fieldName(ID_FIELD).dataType(DataType.VarChar)
                .maxLength(ID_MAX_LENGTH).isPrimaryKey(true).autoID(false).build());
        schema.addField(AddFieldReq.builder().fieldName(CONTENT_FIELD).dataType(DataType.VarChar)
                .maxLength(CONTENT_MAX_LENGTH).build());
        schema.addField(AddFieldReq.builder().fieldName(METADATA_FIELD).dataType(DataType.JSON).build());
        schema.addField(AddFieldReq.builder().fieldName(VECTOR_FIELD).dataType(DataType.FloatVector)
                .dimension(dimension).build());
        // 带索引参数创建时，集合创建后即加载，可以直接检索；强一致：写入、删除后立即可见，与本地索引一致
        IndexParam indexParam = IndexParam.builder().fieldName(VECTOR_FIELD)
                .indexType(IndexParam.IndexType.AUTOINDEX).metricType(IndexParam.MetricType.COSINE).build();
        client.createCollection(CreateCollectionReq.builder().collectionName(name).collectionSchema(schema)
                .indexParams(Collections.singletonList(indexParam))
                .consistencyLevel(ConsistencyLevel.STRONG).build());
    }

    @Override
    protected void doPut(Collection<AiSimpleVectorIndex.Entry> items) {
        List<JsonObject> rows = new ArrayList<>(items.size());
        for (AiSimpleVectorIndex.Entry item : items) {
            JsonObject row = new JsonObject();
            row.addProperty(ID_FIELD, item.getId());
            row.addProperty(CONTENT_FIELD, StrUtil.nullToEmpty(item.getText()));
            row.add(METADATA_FIELD, JsonParser.parseString(JsonUtils.toJsonString(toStringMetadata(item.getMetadata()))));
            row.add(VECTOR_FIELD, JsonParser.parseString(JsonUtils.toJsonString(item.getVector())));
            rows.add(row);
        }
        client.upsert(UpsertReq.builder().collectionName(name).data(rows).build());
    }

    @Override
    protected void doRemove(Collection<String> ids) {
        client.delete(DeleteReq.builder().collectionName(name).ids(new ArrayList<Object>(ids)).build());
    }

    @Override
    @SuppressWarnings("unchecked")
    protected List<AiSimpleVectorIndex.Hit> doSearch(float[] query, int topK, Map<String, Object> filter) {
        // 1. 检索：元数据等值条件转换为过滤表达式，由 Milvus 在服务端过滤
        SearchReq request = SearchReq.builder().collectionName(name)
                .data(Collections.singletonList(new FloatVec(query))).annsField(VECTOR_FIELD)
                .metricType(IndexParam.MetricType.COSINE).limit(topK)
                .filter(MapUtil.isNotEmpty(filter) ? buildFilterExpression(filter) : "")
                .outputFields(Arrays.asList(CONTENT_FIELD, METADATA_FIELD)).build();
        List<List<SearchResp.SearchResult>> results = client.search(request).getSearchResults();

        // 2. 转换结果：COSINE 的分数即余弦相似度
        List<AiSimpleVectorIndex.Hit> hits = new ArrayList<>();
        if (results == null || results.isEmpty()) {
            return hits;
        }
        for (SearchResp.SearchResult result : results.get(0)) {
            Map<String, Object> entity = result.getEntity();
            Object metadata = entity.get(METADATA_FIELD);
            AiSimpleVectorIndex.Entry entry = new AiSimpleVectorIndex.Entry().setId(String.valueOf(result.getId()))
                    .setText((String) entity.get(CONTENT_FIELD))
                    .setMetadata(metadata != null ? JsonUtils.parseObject(metadata.toString(), Map.class) : null);
            hits.add(new AiSimpleVectorIndex.Hit(entry, result.getScore()));
        }
        return hits;
    }

    /**
     * 构建过滤表达式：metadata["key"] == "value"，多个条件用 and 连接；键和值按字符串转义
     *
     * @param filter 元数据的等值过滤条件
     * @return 过滤表达式
     */
    static String buildFilterExpression(Map<String, Object> filter) {
        List<String> conditions = new ArrayList<>(filter.size());
        filter.forEach((key, value) -> conditions.add(StrUtil.format("{}[\"{}\"] == \"{}\"",
                METADATA_FIELD, escape(key), escape(String.valueOf(value)))));
        return StrUtil.join(" and ", conditions);
    }

    private static String escape(String value) {
        return value.replace("\\", "\\\\").replace("\"", "\\\"");
    }

}
