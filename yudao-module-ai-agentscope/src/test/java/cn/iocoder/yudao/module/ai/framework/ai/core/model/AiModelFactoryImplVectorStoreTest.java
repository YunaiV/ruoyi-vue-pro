package cn.iocoder.yudao.module.ai.framework.ai.core.model;

import cn.hutool.core.io.FileUtil;
import cn.hutool.core.util.ReflectUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.ai.enums.model.AiPlatformEnum;
import cn.iocoder.yudao.module.ai.framework.ai.config.YudaoAiProperties;
import cn.iocoder.yudao.module.ai.framework.ai.core.vector.AiQdrantVectorIndex;
import cn.iocoder.yudao.module.ai.framework.ai.core.vector.AiRedisVectorIndex;
import cn.iocoder.yudao.module.ai.framework.ai.core.vector.AiSimpleVectorIndex;
import cn.iocoder.yudao.module.ai.framework.ai.core.vector.AiVectorStore;
import com.github.fppt.jedismock.RedisServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import redis.clients.jedis.JedisPooled;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link AiModelFactoryImpl#getOrCreateVectorStore} 的单元测试类：本地向量文件、外部向量库集合按模型编号隔离
 *
 * 用临时目录替换 user.home，不读写真实的向量文件，不发网络请求
 *
 * @author 芋道源码
 */
public class AiModelFactoryImplVectorStoreTest {

    private static final String URL = "https://api.openai.com";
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
        File file1 = new File(tempDir, "vector_store/agentscope_1_OPENAI_text-embedding-3-small.json");
        File file2 = new File(tempDir, "vector_store/agentscope_2_OPENAI_text-embedding-3-small.json");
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
        File file = new File(tempDir, "vector_store/agentscope_4_OPENAI_text-embedding-3-small.json");
        FileUtil.writeString(JsonUtils.toJsonString(Collections.singletonList(buildEntry("saved"))),
                file, StandardCharsets.UTF_8);

        // 调用
        AiSimpleVectorIndex index = getIndex(modelFactory.getOrCreateVectorStore(4L, AiPlatformEnum.OPENAI,
                "sk-test", URL, null, MODEL, null));
        // 断言：重新加载已持久化的索引项
        assertEquals(1, index.size());
    }

    @Test
    public void testGetOrCreateVectorStore_external() {
        // 准备参数：Qdrant 客户端创建时不连接，不发网络请求
        YudaoAiProperties.Knowledge.VectorStore properties = new YudaoAiProperties.Knowledge.VectorStore();
        properties.setType(YudaoAiProperties.Knowledge.VectorStoreType.QDRANT);
        AiModelFactoryImpl factory = new AiModelFactoryImpl(properties);

        // 调用
        Object index1 = ReflectUtil.getFieldValue(factory.getOrCreateVectorStore(101L, AiPlatformEnum.OPENAI,
                "sk-test-old", URL, null, MODEL, null), "index");
        Object index2 = ReflectUtil.getFieldValue(factory.getOrCreateVectorStore(101L, AiPlatformEnum.OPENAI,
                "sk-test-new", URL, null, MODEL, null), "index");
        Object index3 = ReflectUtil.getFieldValue(factory.getOrCreateVectorStore(102L, AiPlatformEnum.OPENAI,
                "sk-test-old", URL, null, MODEL, null), "index");
        // 断言：同一模型共用一个集合，不同模型各自一个集合；不写本地文件
        assertInstanceOf(AiQdrantVectorIndex.class, index1);
        assertSame(index1, index2);
        assertEquals("yudao_ai_knowledge_101_openai_text_embedding_3_small",
                ReflectUtil.getFieldValue(index1, "name"));
        assertEquals("yudao_ai_knowledge_102_openai_text_embedding_3_small",
                ReflectUtil.getFieldValue(index3, "name"));
        assertFalse(new File(tempDir, "vector_store").exists());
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
            Object index1 = ReflectUtil.getFieldValue(factory.getOrCreateVectorStore(103L, AiPlatformEnum.OPENAI,
                    "sk-test", URL, null, MODEL, null), "index");
            Object index2 = ReflectUtil.getFieldValue(factory.getOrCreateVectorStore(104L, AiPlatformEnum.OPENAI,
                    "sk-test", URL, null, MODEL, null), "index");
            // 断言：各自一个索引，共用同一个连接池客户端
            assertInstanceOf(AiRedisVectorIndex.class, index1);
            assertNotSame(index1, index2);
            JedisPooled client = assertInstanceOf(JedisPooled.class, ReflectUtil.getFieldValue(index1, "jedis"));
            assertSame(client, ReflectUtil.getFieldValue(index2, "jedis"));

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

    private static AiSimpleVectorIndex getIndex(AiVectorStore vectorStore) {
        return (AiSimpleVectorIndex) ReflectUtil.getFieldValue(vectorStore, "index");
    }

    private static AiSimpleVectorIndex.Entry buildEntry(String id) {
        return new AiSimpleVectorIndex.Entry().setId(id).setText("text-" + id)
                .setMetadata(Collections.<String, Object>singletonMap("knowledgeId", "1")).setVector(new float[]{1F, 0F});
    }

}
