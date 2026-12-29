package cn.iocoder.yudao.module.ai.framework.ai.core.model;

import cn.hutool.core.io.FileUtil;
import cn.hutool.core.lang.Singleton;
import cn.hutool.core.lang.func.Func0;
import cn.hutool.core.util.ReflectUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.ai.enums.model.AiPlatformEnum;
import cn.iocoder.yudao.module.ai.framework.ai.config.YudaoAiProperties;
import cn.iocoder.yudao.module.ai.framework.ai.core.vector.AiLazyEmbeddingStore;
import cn.iocoder.yudao.module.ai.framework.ai.core.vector.AiSimpleVectorIndex;
import cn.iocoder.yudao.module.ai.framework.ai.core.vector.AiVectorStore;
import com.github.fppt.jedismock.RedisServer;
import com.google.common.util.concurrent.Futures;
import dev.langchain4j.data.document.Metadata;
import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.store.embedding.EmbeddingMatch;
import dev.langchain4j.store.embedding.EmbeddingSearchRequest;
import dev.langchain4j.store.embedding.EmbeddingStore;
import dev.langchain4j.store.embedding.RelevanceScore;
import dev.langchain4j.store.embedding.filter.MetadataFilterBuilder;
import io.qdrant.client.PointIdFactory;
import io.qdrant.client.QdrantClient;
import io.qdrant.client.ValueFactory;
import io.qdrant.client.grpc.Collections.Distance;
import io.qdrant.client.grpc.Collections.VectorParams;
import io.qdrant.client.grpc.Points.DenseVector;
import io.qdrant.client.grpc.Points.PointStruct;
import io.qdrant.client.grpc.Points.QueryPoints;
import io.qdrant.client.grpc.Points.ScoredPoint;
import io.qdrant.client.grpc.Points.VectorOutput;
import io.qdrant.client.grpc.Points.VectorsOutput;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import redis.clients.jedis.JedisPooled;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * {@link AiModelFactoryImpl#getOrCreateVectorStore} 的单元测试类：本地向量文件、外部向量库集合按模型编号隔离
 *
 * 用临时目录替换 user.home，不读写真实的向量文件，不发网络请求
 *
 * @author 芋道源码
 */
public class AiModelFactoryImplVectorStoreTest {

    /**
     * 测试用的接口地址
     */
    private static final String URL = "https://api.openai.com";
    /**
     * 测试用的向量模型标识
     */
    private static final String MODEL = "text-embedding-3-small";

    private final AiModelFactoryImpl modelFactory = new AiModelFactoryImpl();

    @TempDir
    File tempDir;

    private String originalUserHome;

    @BeforeEach
    public void setUp() {
        originalUserHome = System.getProperty("user.home");
        System.setProperty("user.home", tempDir.getAbsolutePath());
    }

    @AfterEach
    public void tearDown() {
        System.setProperty("user.home", originalUserHome);
    }

    @Test
    public void testGetOrCreateVectorStore_isolatedByModelId() {
        // 调用：两个模型的平台、型号相同，密钥不同
        AiSimpleVectorIndex index1 = getIndex(modelFactory.getOrCreateVectorStore(1L, AiPlatformEnum.OPENAI,
                "sk-test-a", URL, null, MODEL, null));
        AiSimpleVectorIndex index2 = getIndex(modelFactory.getOrCreateVectorStore(2L, AiPlatformEnum.OPENAI,
                "sk-test-b", URL, null, MODEL, null));
        index1.put(Collections.singletonList(buildEntry("a")));
        index1.save();
        index2.put(Collections.singletonList(buildEntry("b")));
        index2.save();
        // 断言：各自一个索引、一个文件，互不覆盖；文件名不含密钥
        assertNotSame(index1, index2);
        File file1 = new File(tempDir, "vector_store/langchain4j_1_OPENAI_text-embedding-3-small.json");
        File file2 = new File(tempDir, "vector_store/langchain4j_2_OPENAI_text-embedding-3-small.json");
        assertTrue(FileUtil.readUtf8String(file1).contains("\"a\""));
        assertFalse(FileUtil.readUtf8String(file1).contains("\"b\""));
        assertTrue(FileUtil.readUtf8String(file2).contains("\"b\""));
        for (String name : new File(tempDir, "vector_store").list()) {
            assertFalse(name.contains("sk-test"));
        }
    }

    @Test
    public void testGetOrCreateVectorStore_sameModelIdShareIndex() {
        // 调用：同一模型更换密钥，会新建向量模型
        AiSimpleVectorIndex index1 = getIndex(modelFactory.getOrCreateVectorStore(3L, AiPlatformEnum.OPENAI,
                "sk-test-old", URL, null, MODEL, null));
        AiSimpleVectorIndex index2 = getIndex(modelFactory.getOrCreateVectorStore(3L, AiPlatformEnum.OPENAI,
                "sk-test-new", URL, null, MODEL, null));
        // 断言：仍共用同一个索引，避免两个实例定时整表写同一个文件
        assertSame(index1, index2);
    }

    @Test
    public void testGetOrCreateVectorStore_loadExistingFile() {
        // mock 数据：该模型已持久化的文件
        File file = new File(tempDir, "vector_store/langchain4j_4_OPENAI_text-embedding-3-small.json");
        FileUtil.writeString(JsonUtils.toJsonString(Collections.singletonList(buildEntry("saved"))),
                file, StandardCharsets.UTF_8);

        // 调用
        AiSimpleVectorIndex index = getIndex(modelFactory.getOrCreateVectorStore(4L, AiPlatformEnum.OPENAI,
                "sk-test", URL, null, MODEL, null));
        // 断言：重新加载已持久化的索引项
        assertEquals(1, index.size());
    }

    @Test
    @SuppressWarnings("unchecked")
    public void testGetOrCreateVectorStore_qdrant() {
        // 准备参数：Qdrant 客户端换成 mock，不连接 Qdrant
        YudaoAiProperties.Knowledge.VectorStore properties = new YudaoAiProperties.Knowledge.VectorStore();
        properties.setType(YudaoAiProperties.Knowledge.VectorStoreType.QDRANT);
        properties.getQdrant().setHost("qdrant-unit-test");
        QdrantClient client = mock(QdrantClient.class);
        Singleton.put(AiModelFactoryImpl.buildQdrantClientCacheKey(properties.getQdrant()), client);
        AiModelFactoryImpl factory = new AiModelFactoryImpl(properties);
        String name = "yudao_ai_knowledge_101_openai_text_embedding_3_small";
        // mock 方法：集合不存在；检索返回两条命中
        when(client.collectionExistsAsync(name)).thenReturn(Futures.immediateFuture(false));
        when(client.createCollectionAsync(eq(name), any(VectorParams.class))).thenReturn(Futures.immediateFuture(null));
        when(client.upsertAsync(eq(name), anyList())).thenReturn(Futures.immediateFuture(null));
        when(client.queryAsync(any(QueryPoints.class))).thenReturn(Futures.immediateFuture(Arrays.asList(
                buildPoint("8b5c3c3e-9b0a-4c55-9f1e-2a9a1c2f6d10", 1F, 0F),
                buildPoint("1c2d3e4f-0000-4000-8000-000000000001", 0F, 1F))));

        // 调用：同一模型取两次，不同模型取一次
        AiVectorStore store1 = factory.getOrCreateVectorStore(101L, AiPlatformEnum.OPENAI, "sk-test-old", URL, null,
                MODEL, Collections.<String, Class<?>>singletonMap("knowledgeId", String.class));
        AiVectorStore store2 = factory.getOrCreateVectorStore(101L, AiPlatformEnum.OPENAI, "sk-test-new", URL, null,
                MODEL, Collections.<String, Class<?>>singletonMap("knowledgeId", String.class));
        AiVectorStore store3 = factory.getOrCreateVectorStore(102L, AiPlatformEnum.OPENAI, "sk-test-old", URL, null,
                MODEL, null);
        // 断言：同一模型共用一个集合，不同模型各自一个集合；不写本地文件
        EmbeddingStore<TextSegment> embeddingStore = (EmbeddingStore<TextSegment>) ReflectUtil.getFieldValue(store1, "embeddingStore");
        assertInstanceOf(AiLazyEmbeddingStore.class, embeddingStore);
        assertSame(embeddingStore, ReflectUtil.getFieldValue(store2, "embeddingStore"));
        assertNotSame(embeddingStore, ReflectUtil.getFieldValue(store3, "embeddingStore"));
        assertFalse(new File(tempDir, "vector_store").exists());

        // 调用：写入，经官方 QdrantEmbeddingStore
        embeddingStore.addAll(Collections.singletonList("8b5c3c3e-9b0a-4c55-9f1e-2a9a1c2f6d10"),
                Collections.singletonList(Embedding.from(new float[]{1F, 0F})),
                Collections.singletonList(TextSegment.from("hello", new Metadata().put("knowledgeId", "1"))));
        // 断言：首次写入按维度创建余弦距离的集合；文本存在 doc_content
        ArgumentCaptor<VectorParams> paramsCaptor = ArgumentCaptor.forClass(VectorParams.class);
        verify(client).createCollectionAsync(eq(name), paramsCaptor.capture());
        assertEquals(2, paramsCaptor.getValue().getSize());
        assertEquals(Distance.Cosine, paramsCaptor.getValue().getDistance());
        ArgumentCaptor<List<PointStruct>> pointsCaptor = ArgumentCaptor.forClass(List.class);
        verify(client).upsertAsync(eq(name), pointsCaptor.capture());
        assertEquals("hello", pointsCaptor.getValue().get(0).getPayloadMap().get("doc_content").getStringValue());
        assertEquals("1", pointsCaptor.getValue().get(0).getPayloadMap().get("knowledgeId").getStringValue());

        // 调用：检索，余弦相似度阈值 0.5
        List<EmbeddingMatch<TextSegment>> matches = embeddingStore.search(EmbeddingSearchRequest.builder()
                .queryEmbedding(Embedding.from(new float[]{1F, 0F})).maxResults(5)
                .minScore(RelevanceScore.fromCosineSimilarity(0.5))
                .filter(MetadataFilterBuilder.metadataKey("knowledgeId").isEqualTo("1")).build()).matches();
        // 断言：服务端按 keyword 过滤，只取回 topK 条；按阈值过滤
        ArgumentCaptor<QueryPoints> queryCaptor = ArgumentCaptor.forClass(QueryPoints.class);
        verify(client).queryAsync(queryCaptor.capture());
        assertEquals(5, queryCaptor.getValue().getLimit());
        assertEquals("knowledgeId", queryCaptor.getValue().getFilter().getMust(0).getField().getKey());
        assertEquals("1", queryCaptor.getValue().getFilter().getMust(0).getField().getMatch().getKeyword());
        assertEquals(1, matches.size());
        assertEquals("8b5c3c3e-9b0a-4c55-9f1e-2a9a1c2f6d10", matches.get(0).embeddingId());
        assertEquals("text", matches.get(0).embedded().text());
        assertEquals(1.0, matches.get(0).score(), 1e-6);
    }

    @Test
    public void testGetOrCreateVectorStore_redis() throws Exception {
        // 准备参数：进程内的 Redis，使用随机端口
        RedisServer redisServer = RedisServer.newRedisServer().start();
        ExecutorService executor = Executors.newFixedThreadPool(8);
        try {
            YudaoAiProperties.Knowledge.VectorStore properties = new YudaoAiProperties.Knowledge.VectorStore();
            properties.setType(YudaoAiProperties.Knowledge.VectorStoreType.REDIS);
            properties.getRedis().setHost(redisServer.getHost()).setPort(redisServer.getBindPort());
            AiModelFactoryImpl factory = new AiModelFactoryImpl(properties);

            // 调用：两个不同的模型
            Object store1 = ReflectUtil.getFieldValue(factory.getOrCreateVectorStore(103L, AiPlatformEnum.OPENAI,
                    "sk-test", URL, null, MODEL, null), "embeddingStore");
            Object store2 = ReflectUtil.getFieldValue(factory.getOrCreateVectorStore(104L, AiPlatformEnum.OPENAI,
                    "sk-test", URL, null, MODEL, null), "embeddingStore");
            // 断言：各自一个向量存储；连接池客户端已按连接配置缓存，不会重复创建
            assertInstanceOf(AiLazyEmbeddingStore.class, store1);
            assertNotSame(store1, store2);
            JedisPooled client = getCachedRedisClient(properties.getRedis());

            // 调用：多线程共享同一个客户端读写
            List<Future<String>> futures = new ArrayList<>();
            for (int i = 0; i < 200; i++) {
                String key = "key-" + i;
                futures.add(executor.submit(() -> {
                    client.set(key, "value-" + key);
                    return client.get(key);
                }));
            }
            // 断言：各线程读到自己写入的值
            for (int i = 0; i < futures.size(); i++) {
                assertEquals("value-key-" + i, futures.get(i).get(30, TimeUnit.SECONDS));
            }
        } finally {
            executor.shutdownNow();
            redisServer.stop();
        }
    }

    @Test
    public void testBuildVectorStoreName() {
        assertEquals("prefix_1_azure_gpt_4o_embedding_v1_0",
                AiModelFactoryImpl.buildVectorStoreName("prefix", 1L, AiPlatformEnum.AZURE, "GPT-4o/embedding:v1.0"));
    }

    /**
     * 按工厂的缓存键规则，获得已缓存的 Redis 客户端；未缓存时断言失败
     */
    private static JedisPooled getCachedRedisClient(YudaoAiProperties.Knowledge.VectorStore.Redis config) {
        String credentialFingerprint = ReflectUtil.invokeStatic(
                ReflectUtil.getMethodByName(AiModelFactoryImpl.class, "buildCredentialFingerprint"),
                (Object) new String[]{config.getUsername(), config.getPassword()});
        String clientKey = ReflectUtil.invokeStatic(
                ReflectUtil.getMethodByName(AiModelFactoryImpl.class, "buildClientCacheKey"),
                JedisPooled.class, new Object[]{config.getHost(), config.getPort(), credentialFingerprint});
        return Singleton.get(clientKey, (Func0<JedisPooled>) () -> fail("Redis 客户端未缓存"));
    }

    private static ScoredPoint buildPoint(String id, float... vector) {
        List<Float> data = new ArrayList<>();
        for (float value : vector) {
            data.add(value);
        }
        return ScoredPoint.newBuilder().setId(PointIdFactory.id(UUID.fromString(id))).setScore(0F)
                .setVectors(VectorsOutput.newBuilder().setVector(VectorOutput.newBuilder()
                        .setDense(DenseVector.newBuilder().addAllData(data))))
                .putPayload("doc_content", ValueFactory.value("text"))
                .putPayload("knowledgeId", ValueFactory.value("1")).build();
    }

    private static AiSimpleVectorIndex getIndex(AiVectorStore vectorStore) {
        Object embeddingStore = ReflectUtil.getFieldValue(vectorStore, "embeddingStore");
        return (AiSimpleVectorIndex) ReflectUtil.getFieldValue(embeddingStore, "index");
    }

    private static AiSimpleVectorIndex.Entry buildEntry(String id) {
        return new AiSimpleVectorIndex.Entry().setId(id).setText("text-" + id)
                .setMetadata(Collections.<String, Object>singletonMap("knowledgeId", "1")).setVector(new float[]{1F, 0F});
    }

}
