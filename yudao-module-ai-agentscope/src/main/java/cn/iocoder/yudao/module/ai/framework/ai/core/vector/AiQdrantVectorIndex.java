package cn.iocoder.yudao.module.ai.framework.ai.core.vector;

import cn.hutool.core.map.MapUtil;
import com.google.common.util.concurrent.ListenableFuture;
import io.qdrant.client.ConditionFactory;
import io.qdrant.client.PointIdFactory;
import io.qdrant.client.QdrantClient;
import io.qdrant.client.QueryFactory;
import io.qdrant.client.ValueFactory;
import io.qdrant.client.VectorsFactory;
import io.qdrant.client.WithPayloadSelectorFactory;
import io.qdrant.client.grpc.Collections.Distance;
import io.qdrant.client.grpc.Collections.VectorParams;
import io.qdrant.client.grpc.Common.Filter;
import io.qdrant.client.grpc.JsonWithInt.Value;
import io.qdrant.client.grpc.Points.PointStruct;
import io.qdrant.client.grpc.Points.QueryPoints;
import io.qdrant.client.grpc.Points.ScoredPoint;
import lombok.SneakyThrows;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;

/**
 * Qdrant 向量索引：基于 Qdrant 官方 Java 客户端（gRPC），集合使用余弦距离
 *
 * 文本存在 payload 的 doc_content（与 Spring AI 的 QdrantVectorStore 一致），元数据按字符串平铺在 payload 中，按 keyword 精确过滤。
 * 文档编号即 Qdrant 的点编号，必须是 UUID
 *
 * @author 芋道源码
 */
public class AiQdrantVectorIndex extends AbstractAiExternalVectorIndex {

    /**
     * payload 中文本的 KEY
     */
    static final String CONTENT_KEY = "doc_content";

    private final QdrantClient client;

    public AiQdrantVectorIndex(QdrantClient client, String name) {
        super(name);
        this.client = client;
    }

    @Override
    protected Integer loadDimension() {
        if (!Boolean.TRUE.equals(await(client.collectionExistsAsync(name)))) {
            return null;
        }
        return (int) await(client.getCollectionInfoAsync(name)).getConfig().getParams()
                .getVectorsConfig().getParams().getSize();
    }

    @Override
    protected void createCollection(int dimension) {
        await(client.createCollectionAsync(name, VectorParams.newBuilder()
                .setDistance(Distance.Cosine).setSize(dimension).build()));
    }

    @Override
    protected void doPut(Collection<AiSimpleVectorIndex.Entry> items) {
        List<PointStruct> points = new ArrayList<>(items.size());
        for (AiSimpleVectorIndex.Entry item : items) {
            Map<String, Value> payload = new HashMap<>();
            toStringMetadata(item.getMetadata()).forEach((key, value) -> payload.put(key, ValueFactory.value(value)));
            if (item.getText() != null) {
                payload.put(CONTENT_KEY, ValueFactory.value(item.getText()));
            }
            points.add(PointStruct.newBuilder().setId(PointIdFactory.id(UUID.fromString(item.getId())))
                    .setVectors(VectorsFactory.vectors(item.getVector())).putAllPayload(payload).build());
        }
        await(client.upsertAsync(name, points));
    }

    @Override
    protected void doRemove(Collection<String> ids) {
        await(client.deleteAsync(name, convertList(ids, id -> PointIdFactory.id(UUID.fromString(id)))));
    }

    @Override
    protected List<AiSimpleVectorIndex.Hit> doSearch(float[] query, int topK, Map<String, Object> filter) {
        // 1. 检索：元数据等值条件转换为 must + keyword 匹配
        List<Float> vector = new ArrayList<>(query.length);
        for (float value : query) {
            vector.add(value);
        }
        QueryPoints.Builder builder = QueryPoints.newBuilder().setCollectionName(name)
                .setQuery(QueryFactory.nearest(vector)).setLimit(topK)
                .setWithPayload(WithPayloadSelectorFactory.enable(true));
        if (MapUtil.isNotEmpty(filter)) {
            Filter.Builder filterBuilder = Filter.newBuilder();
            filter.forEach((key, value) -> filterBuilder.addMust(ConditionFactory.matchKeyword(key, String.valueOf(value))));
            builder.setFilter(filterBuilder.build());
        }
        List<ScoredPoint> points = await(client.queryAsync(builder.build()));

        // 2. 转换结果：余弦距离的分数即余弦相似度
        List<AiSimpleVectorIndex.Hit> hits = new ArrayList<>(points.size());
        for (ScoredPoint point : points) {
            Map<String, Object> metadata = new HashMap<>();
            point.getPayloadMap().forEach((key, value) -> metadata.put(key, value.getStringValue()));
            Object text = metadata.remove(CONTENT_KEY);
            AiSimpleVectorIndex.Entry entry = new AiSimpleVectorIndex.Entry().setId(point.getId().getUuid())
                    .setText((String) text).setMetadata(metadata);
            hits.add(new AiSimpleVectorIndex.Hit(entry, point.getScore()));
        }
        return hits;
    }

    @SneakyThrows
    private static <T> T await(ListenableFuture<T> future) {
        return future.get();
    }

}
