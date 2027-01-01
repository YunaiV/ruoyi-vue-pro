package cn.iocoder.yudao.module.ai.framework.ai.core.vector;

import cn.hutool.core.map.MapUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import redis.clients.jedis.UnifiedJedis;
import redis.clients.jedis.search.Document;
import redis.clients.jedis.search.FTCreateParams;
import redis.clients.jedis.search.IndexDataType;
import redis.clients.jedis.search.Query;
import redis.clients.jedis.search.schemafields.SchemaField;
import redis.clients.jedis.search.schemafields.TagField;
import redis.clients.jedis.search.schemafields.VectorField;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Redis Stack 向量索引：基于 Jedis 调用 RediSearch，数据以 HASH 存储，向量为 FLOAT32 + HNSW + 余弦距离
 *
 * 1. key 为 {索引名}:{文档编号}，字段：content（文本）、metadata（元数据 JSON）、embedding（向量），
 *    以及可过滤的元数据字段（TAG，创建索引时声明）
 * 2. 只能按创建索引时声明的元数据字段过滤
 *
 * @author 芋道源码
 */
public class AiRedisVectorIndex extends AbstractAiExternalVectorIndex {

    static final String CONTENT_FIELD = "content";
    static final String METADATA_FIELD = "metadata";
    static final String VECTOR_FIELD = "embedding";
    static final String SCORE_FIELD = "vector_score";

    private final UnifiedJedis jedis;
    /**
     * 可过滤的元数据字段
     */
    private final Set<String> filterFields;

    public AiRedisVectorIndex(UnifiedJedis jedis, String name, Set<String> filterFields) {
        super(name);
        this.jedis = jedis;
        this.filterFields = filterFields;
    }

    @Override
    protected Integer loadDimension() {
        if (!jedis.ftList().contains(name)) {
            return null;
        }
        Integer dimension = findDimension(jedis.ftInfo(name).get("attributes"));
        if (dimension == null) {
            throw new IllegalStateException(StrUtil.format("无法读取 Redis 向量索引({}) 的维度", name));
        }
        return dimension;
    }

    @Override
    protected void createCollection(int dimension) {
        List<SchemaField> fields = new ArrayList<>();
        filterFields.forEach(field -> fields.add(new TagField(field)));
        Map<String, Object> attributes = new LinkedHashMap<>();
        attributes.put("TYPE", "FLOAT32");
        attributes.put("DIM", dimension);
        attributes.put("DISTANCE_METRIC", "COSINE");
        fields.add(new VectorField(VECTOR_FIELD, VectorField.VectorAlgorithm.HNSW, attributes));
        jedis.ftCreate(name, FTCreateParams.createParams().on(IndexDataType.HASH).addPrefix(name + ":"), fields);
    }

    @Override
    protected void doPut(Collection<AiSimpleVectorIndex.Entry> items) {
        for (AiSimpleVectorIndex.Entry item : items) {
            Map<String, String> metadata = toStringMetadata(item.getMetadata());
            Map<byte[], byte[]> hash = new HashMap<>();
            hash.put(bytes(CONTENT_FIELD), bytes(StrUtil.nullToEmpty(item.getText())));
            hash.put(bytes(METADATA_FIELD), bytes(JsonUtils.toJsonString(metadata)));
            // HSET 只覆盖给定的字段：每个可过滤字段都要写，缺少值时写空串，避免保留旧值、仍被旧条件命中（空 TAG 不匹配任何过滤值）
            for (String field : filterFields) {
                hash.put(bytes(field), bytes(StrUtil.nullToEmpty(metadata.get(field))));
            }
            hash.put(bytes(VECTOR_FIELD), toBytes(item.getVector()));
            jedis.hset(bytes(buildKey(item.getId())), hash);
        }
    }

    @Override
    protected void doRemove(Collection<String> ids) {
        List<String> keys = new ArrayList<>(ids.size());
        ids.forEach(id -> keys.add(buildKey(id)));
        jedis.del(keys.toArray(new String[0]));
    }

    @Override
    @SuppressWarnings("unchecked")
    protected List<AiSimpleVectorIndex.Hit> doSearch(float[] query, int topK, Map<String, Object> filter) {
        // 1. 检索：先按 TAG 等值预过滤，再做 KNN
        Query request = new Query(StrUtil.format("{}=>[KNN {} @{} $BLOB AS {}]", buildFilterExpression(filter),
                topK, VECTOR_FIELD, SCORE_FIELD))
                .addParam("BLOB", toBytes(query))
                .returnFields(CONTENT_FIELD, METADATA_FIELD, SCORE_FIELD)
                .setSortBy(SCORE_FIELD, true).limit(0, topK).dialect(2);
        List<Document> documents = jedis.ftSearch(name, request).getDocuments();

        // 2. 转换结果：余弦距离 = 1 - 余弦相似度
        List<AiSimpleVectorIndex.Hit> hits = new ArrayList<>(documents.size());
        for (Document document : documents) {
            String metadata = document.getString(METADATA_FIELD);
            AiSimpleVectorIndex.Entry entry = new AiSimpleVectorIndex.Entry()
                    .setId(StrUtil.removePrefix(document.getId(), name + ":"))
                    .setText(document.getString(CONTENT_FIELD))
                    .setMetadata(StrUtil.isNotEmpty(metadata) ? JsonUtils.parseObject(metadata, Map.class) : null);
            hits.add(new AiSimpleVectorIndex.Hit(entry, 1 - Double.parseDouble(document.getString(SCORE_FIELD))));
        }
        return hits;
    }

    private String buildKey(String id) {
        return name + ":" + id;
    }

    /**
     * 构建 TAG 过滤表达式：@key:{value}，多个条件用空格连接（并且）；没有条件时为 *
     *
     * @param filter 元数据的等值过滤条件，可空
     * @return 过滤表达式
     */
    static String buildFilterExpression(Map<String, Object> filter) {
        if (MapUtil.isEmpty(filter)) {
            return "*";
        }
        StringBuilder expression = new StringBuilder("(");
        filter.forEach((key, value) -> {
            if (expression.length() > 1) {
                expression.append(' ');
            }
            expression.append('@').append(key).append(":{").append(escapeTag(String.valueOf(value))).append('}');
        });
        return expression.append(')').toString();
    }

    /**
     * TAG 值转义：字母、数字、下划线以外的字符前加反斜杠
     */
    private static String escapeTag(String value) {
        StringBuilder result = new StringBuilder(value.length());
        for (char c : value.toCharArray()) {
            if (!Character.isLetterOrDigit(c) && c != '_') {
                result.append('\\');
            }
            result.append(c);
        }
        return result.toString();
    }

    /**
     * 从 FT.INFO 的 attributes 中查找 dim：逐层查找键值对，兼容 RESP2（列表）、RESP3（Map）的嵌套结构
     */
    static Integer findDimension(Object attributes) {
        if (attributes instanceof Map) {
            for (Map.Entry<?, ?> entry : ((Map<?, ?>) attributes).entrySet()) {
                if (StrUtil.equalsIgnoreCase("dim", toString(entry.getKey()))) {
                    return Integer.valueOf(toString(entry.getValue()));
                }
                Integer dimension = findDimension(entry.getValue());
                if (dimension != null) {
                    return dimension;
                }
            }
            return null;
        }
        if (!(attributes instanceof List)) {
            return null;
        }
        List<?> list = (List<?>) attributes;
        for (int i = 0; i < list.size(); i++) {
            Object item = list.get(i);
            if (i + 1 < list.size() && StrUtil.equalsIgnoreCase("dim", toString(item))) {
                return Integer.valueOf(toString(list.get(i + 1)));
            }
            Integer dimension = findDimension(item);
            if (dimension != null) {
                return dimension;
            }
        }
        return null;
    }

    private static String toString(Object value) {
        return value instanceof byte[] ? new String((byte[]) value, StandardCharsets.UTF_8) : String.valueOf(value);
    }

    private static byte[] bytes(String value) {
        return value.getBytes(StandardCharsets.UTF_8);
    }

    /**
     * 向量转换为 RediSearch 的 FLOAT32 小端字节
     */
    static byte[] toBytes(float[] vector) {
        ByteBuffer buffer = ByteBuffer.allocate(vector.length * Float.BYTES).order(ByteOrder.LITTLE_ENDIAN);
        for (float value : vector) {
            buffer.putFloat(value);
        }
        return buffer.array();
    }

}
