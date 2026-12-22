package cn.iocoder.yudao.module.ai.framework.ai.core.vector;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import dev.langchain4j.data.document.Metadata;
import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.store.embedding.EmbeddingMatch;
import dev.langchain4j.store.embedding.EmbeddingSearchRequest;
import dev.langchain4j.store.embedding.EmbeddingSearchResult;
import dev.langchain4j.store.embedding.EmbeddingStore;
import dev.langchain4j.store.embedding.filter.Filter;
import dev.langchain4j.store.embedding.filter.comparison.IsEqualTo;
import dev.langchain4j.store.embedding.filter.logical.And;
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
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Redis Stack 向量存储：基于 Jedis 调用 RediSearch，数据以 HASH 存储，向量为 FLOAT32 + HNSW + 余弦距离
 *
 * 不使用 langchain4j-community-redis：它按 Jedis 7 编译，与 Spring Boot 管理的 Jedis 6 不兼容（UnifiedJedis#pipelined 的返回类型不同）
 *
 * 1. key 为 {索引名}:{编号}，字段：content（文本）、metadata（元数据 JSON）、embedding（向量），
 *    以及可过滤的元数据字段（TAG，创建索引时声明，缺少值时为空串）；元数据按字符串存储、比较
 * 2. 过滤只支持等值条件（{@link IsEqualTo}）及其 AND 组合，字段需在创建索引时声明
 * 3. 维度以索引为准：写入维度不同的向量直接报错，检索维度不同的查询向量返回空
 * 4. 分数为 LangChain4j 的相关性分数：(余弦相似度 + 1) / 2，即 (2 - 余弦距离) / 2
 *
 * @author 芋道源码
 */
public class AiRedisEmbeddingStore implements EmbeddingStore<TextSegment> {

    static final String CONTENT_FIELD = "content";
    static final String METADATA_FIELD = "metadata";
    static final String VECTOR_FIELD = "embedding";
    static final String SCORE_FIELD = "vector_score";

    private final UnifiedJedis jedis;
    /**
     * 索引名
     */
    private final String name;
    /**
     * 可过滤的元数据字段
     */
    private final Collection<String> filterFields;
    /**
     * 索引的向量维度
     */
    private final int dimension;

    /**
     * @param jedis        Jedis 客户端
     * @param name         索引名
     * @param filterFields 可过滤的元数据字段
     * @param dimension    需要创建索引时的向量维度；为 null 时表示索引已存在，从索引读取维度
     */
    public AiRedisEmbeddingStore(UnifiedJedis jedis, String name, Collection<String> filterFields, Integer dimension) {
        this.jedis = jedis;
        this.name = name;
        this.filterFields = filterFields;
        if (dimension != null) {
            createIndex(dimension);
            this.dimension = dimension;
        } else {
            this.dimension = loadDimension();
        }
    }

    /**
     * 判断索引是否存在
     */
    public static boolean exists(UnifiedJedis jedis, String name) {
        return jedis.ftList().contains(name);
    }

    @Override
    public String add(Embedding embedding) {
        String id = UUID.randomUUID().toString();
        add(id, embedding);
        return id;
    }

    @Override
    public void add(String id, Embedding embedding) {
        addAll(Collections.singletonList(id), Collections.singletonList(embedding), null);
    }

    @Override
    public String add(Embedding embedding, TextSegment textSegment) {
        String id = UUID.randomUUID().toString();
        addAll(Collections.singletonList(id), Collections.singletonList(embedding), Collections.singletonList(textSegment));
        return id;
    }

    @Override
    public List<String> addAll(List<Embedding> embeddings) {
        List<String> ids = generateIds(embeddings.size());
        addAll(ids, embeddings, null);
        return ids;
    }

    @Override
    public void addAll(List<String> ids, List<Embedding> embeddings, List<TextSegment> embedded) {
        // 写入前校验整批的维度，避免写入一部分后才报错
        for (Embedding embedding : embeddings) {
            if (embedding.dimension() != dimension) {
                throw new IllegalStateException(StrUtil.format("向量库({}) 的维度为 {}，与向量模型返回的维度 {} 不一致",
                        name, dimension, embedding.dimension()));
            }
        }
        for (int i = 0; i < ids.size(); i++) {
            Map<byte[], byte[]> hash = new HashMap<>();
            hash.put(bytes(VECTOR_FIELD), toBytes(embeddings.get(i).vector()));
            TextSegment segment = embedded != null ? embedded.get(i) : null;
            Map<String, String> metadata = segment != null ? toStringMetadata(segment.metadata().toMap())
                    : Collections.<String, String>emptyMap();
            // HSET 只覆盖给定的字段：文本、元数据、每个可过滤字段都要写，没有文本时写空串，同一次 HSET 清除同编号的旧值；
            // 可过滤字段缺少值时同样写空串，避免仍被旧条件命中（空 TAG 不匹配任何过滤值）
            hash.put(bytes(CONTENT_FIELD), bytes(segment != null ? segment.text() : ""));
            hash.put(bytes(METADATA_FIELD), bytes(segment != null ? JsonUtils.toJsonString(metadata) : ""));
            for (String field : filterFields) {
                hash.put(bytes(field), bytes(StrUtil.nullToEmpty(metadata.get(field))));
            }
            jedis.hset(bytes(buildKey(ids.get(i))), hash);
        }
    }

    @Override
    public void removeAll(Collection<String> ids) {
        if (CollUtil.isEmpty(ids)) {
            return;
        }
        List<String> keys = new ArrayList<>(ids.size());
        ids.forEach(id -> keys.add(buildKey(id)));
        jedis.del(keys.toArray(new String[0]));
    }

    @Override
    @SuppressWarnings("unchecked")
    public EmbeddingSearchResult<TextSegment> search(EmbeddingSearchRequest request) {
        // 维度不同（无法比较）时没有命中
        float[] queryVector = request.queryEmbedding().vector();
        if (queryVector.length != dimension || request.maxResults() <= 0) {
            return new EmbeddingSearchResult<>(Collections.emptyList());
        }
        // 1. 检索：先按 TAG 等值预过滤，再做 KNN
        Query query = new Query(StrUtil.format("{}=>[KNN {} @{} $BLOB AS {}]", buildFilterExpression(request.filter()),
                request.maxResults(), VECTOR_FIELD, SCORE_FIELD))
                .addParam("BLOB", toBytes(queryVector))
                .returnFields(CONTENT_FIELD, METADATA_FIELD, SCORE_FIELD)
                .setSortBy(SCORE_FIELD, true).limit(0, request.maxResults()).dialect(2);
        List<Document> documents = jedis.ftSearch(name, query).getDocuments();

        // 2. 转换结果，按最低分数过滤
        List<EmbeddingMatch<TextSegment>> matches = new ArrayList<>(documents.size());
        for (Document document : documents) {
            double score = (2 - Double.parseDouble(document.getString(SCORE_FIELD))) / 2;
            if (score < request.minScore()) {
                continue;
            }
            // 没有文本（只写了向量）时为 null，不构造空文本的 TextSegment
            String text = document.getString(CONTENT_FIELD);
            String metadata = document.getString(METADATA_FIELD);
            TextSegment segment = StrUtil.isEmpty(text) ? null : TextSegment.from(text, StrUtil.isEmpty(metadata) ? new Metadata()
                    : Metadata.from(JsonUtils.parseObject(metadata, Map.class)));
            matches.add(new EmbeddingMatch<>(score, StrUtil.removePrefix(document.getId(), name + ":"), null, segment));
        }
        return new EmbeddingSearchResult<>(matches);
    }

    private void createIndex(int size) {
        List<SchemaField> fields = new ArrayList<>();
        filterFields.forEach(field -> fields.add(new TagField(field)));
        Map<String, Object> attributes = new LinkedHashMap<>();
        attributes.put("TYPE", "FLOAT32");
        attributes.put("DIM", size);
        attributes.put("DISTANCE_METRIC", "COSINE");
        fields.add(new VectorField(VECTOR_FIELD, VectorField.VectorAlgorithm.HNSW, attributes));
        jedis.ftCreate(name, FTCreateParams.createParams().on(IndexDataType.HASH).addPrefix(name + ":"), fields);
    }

    private int loadDimension() {
        Integer result = findDimension(jedis.ftInfo(name).get("attributes"));
        if (result == null) {
            throw new IllegalStateException(StrUtil.format("无法读取 Redis 向量索引({}) 的维度", name));
        }
        return result;
    }

    private String buildKey(String id) {
        return name + ":" + id;
    }

    /**
     * 构建 TAG 过滤表达式：@key:{value}，AND 用空格连接；没有条件时为 *
     *
     * @param filter 过滤条件，只支持等值条件及其 AND 组合
     * @return 过滤表达式
     */
    static String buildFilterExpression(Filter filter) {
        return filter == null ? "*" : "(" + toExpression(filter) + ")";
    }

    private static String toExpression(Filter filter) {
        if (filter instanceof IsEqualTo) {
            IsEqualTo condition = (IsEqualTo) filter;
            return "@" + condition.key() + ":{" + escapeTag(String.valueOf(condition.comparisonValue())) + "}";
        }
        if (filter instanceof And) {
            And and = (And) filter;
            return toExpression(and.left()) + " " + toExpression(and.right());
        }
        throw new UnsupportedOperationException(StrUtil.format("Redis 向量存储不支持过滤条件({})",
                filter.getClass().getSimpleName()));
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
                Integer result = findDimension(entry.getValue());
                if (result != null) {
                    return result;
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
            Integer result = findDimension(item);
            if (result != null) {
                return result;
            }
        }
        return null;
    }

    /**
     * 元数据转换为字符串：过滤按字符串相等比较，与本地索引一致；值为 null 的忽略
     */
    private static Map<String, String> toStringMetadata(Map<String, Object> metadata) {
        Map<String, String> result = new LinkedHashMap<>();
        metadata.forEach((key, value) -> {
            if (value != null) {
                result.put(key, String.valueOf(value));
            }
        });
        return result;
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
