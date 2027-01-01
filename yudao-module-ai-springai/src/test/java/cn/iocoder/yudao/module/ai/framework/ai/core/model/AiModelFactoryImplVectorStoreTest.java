package cn.iocoder.yudao.module.ai.framework.ai.core.model;

import cn.hutool.core.io.FileUtil;
import cn.iocoder.yudao.module.ai.enums.model.AiPlatformEnum;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.vectorstore.SimpleVectorStore;
import org.springframework.ai.vectorstore.VectorStore;

import java.io.File;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * {@link AiModelFactoryImpl#getOrCreateVectorStore} 的单元测试类：本地 SimpleVectorStore 文件按模型编号隔离
 *
 * 用临时目录替换 user.home，不读写真实的向量文件；向量模型使用 Mock，不发网络请求
 *
 * @author 芋道源码
 */
public class AiModelFactoryImplVectorStoreTest {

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
    public void testGetOrCreateVectorStore_simpleIsolatedByModelId() {
        // 准备参数：两个模型的平台、型号、向量模型类型都相同
        EmbeddingModel embeddingModel1 = mockEmbeddingModel();
        EmbeddingModel embeddingModel2 = mockEmbeddingModel();

        // 调用
        VectorStore vectorStore1 = getOrCreateSimpleVectorStore(1L, embeddingModel1);
        VectorStore vectorStore2 = getOrCreateSimpleVectorStore(2L, embeddingModel2);
        vectorStore1.add(Collections.singletonList(new Document("doc-a", "a", Collections.<String, Object>emptyMap())));
        ((SimpleVectorStore) vectorStore1).save(new File(tempDir, "vector_store/simple_1_OPENAI_text-embedding-3-small.json"));
        // 断言：各自一个实例、一个文件
        assertNotSame(vectorStore1, vectorStore2);
        assertTrue(FileUtil.readUtf8String(new File(tempDir, "vector_store/simple_1_OPENAI_text-embedding-3-small.json"))
                .contains("doc-a"));
        assertFalse(FileUtil.readUtf8String(new File(tempDir, "vector_store/simple_2_OPENAI_text-embedding-3-small.json"))
                .contains("doc-a"));
    }

    @Test
    public void testGetOrCreateVectorStore_simpleSwitchEmbeddingModel() {
        // 准备参数：同一模型更换密钥，会新建向量模型
        EmbeddingModel oldEmbeddingModel = mockEmbeddingModel();
        EmbeddingModel newEmbeddingModel = mockEmbeddingModel();

        // 调用
        VectorStore vectorStore1 = getOrCreateSimpleVectorStore(3L, oldEmbeddingModel);
        VectorStore vectorStore2 = getOrCreateSimpleVectorStore(3L, newEmbeddingModel);
        vectorStore2.add(Collections.singletonList(new Document("doc-b", "b", Collections.<String, Object>emptyMap())));
        // 断言：仍是同一个实例（避免两个实例定时整表写同一个文件），向量化切换到新的向量模型
        assertSame(vectorStore1, vectorStore2);
        verify(newEmbeddingModel).embed(any(Document.class));
        verify(oldEmbeddingModel, never()).embed(any(Document.class));
    }

    @Test
    public void testGetOrCreateVectorStore_simpleLoadExistingFile() {
        // mock 数据：该模型已持久化的文件
        EmbeddingModel embeddingModel = mockEmbeddingModel();
        File file = new File(tempDir, "vector_store/simple_4_OPENAI_text-embedding-3-small.json");
        FileUtil.mkParentDirs(file);
        SimpleVectorStore savedStore = SimpleVectorStore.builder(embeddingModel).build();
        savedStore.add(Collections.singletonList(new Document("doc-saved", "saved", Collections.<String, Object>emptyMap())));
        savedStore.save(file);

        // 调用
        SimpleVectorStore vectorStore = (SimpleVectorStore) getOrCreateSimpleVectorStore(4L, embeddingModel);
        // 断言：重新加载已持久化的文档，另存后可以看到
        File checkFile = new File(tempDir, "check.json");
        vectorStore.save(checkFile);
        assertTrue(FileUtil.readUtf8String(checkFile).contains("doc-saved"));
    }

    private VectorStore getOrCreateSimpleVectorStore(Long modelId, EmbeddingModel embeddingModel) {
        return modelFactory.getOrCreateVectorStore(SimpleVectorStore.class, modelId, AiPlatformEnum.OPENAI, MODEL,
                embeddingModel, Collections.<String, Class<?>>emptyMap());
    }

    private static EmbeddingModel mockEmbeddingModel() {
        EmbeddingModel embeddingModel = mock(EmbeddingModel.class);
        when(embeddingModel.embed(any(Document.class))).thenReturn(new float[]{1F, 0F});
        return embeddingModel;
    }

}
