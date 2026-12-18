package cn.iocoder.yudao.module.ai.framework.ai.core.model;

import cn.hutool.core.io.IoUtil;
import cn.hutool.core.util.IdUtil;
import cn.iocoder.yudao.module.ai.enums.model.AiPlatformEnum;
import cn.iocoder.yudao.module.ai.framework.ai.core.embedding.AiEmbeddingModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.embedding.AzureOpenAiEmbeddingModel;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.common.collect.ImmutableMap;
import com.sun.net.httpserver.HttpServer;
import lombok.Value;
import lombok.experimental.Accessors;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.*;

// TODO @AI：单测应该对齐吧？不应该单独有个 Test 吧？AiModelFactoryImpl 统一单测就行吧。其他也检查下噢；
/**
 * {@link AiModelFactoryImpl#getOrCreateEmbeddingModel} 的单元测试类：Azure OpenAI 向量模型的根地址、v1 地址、鉴权与缓存
 *
 * 指向本机临时端口的 Embeddings 接口，记录实际发出的请求，不请求真实的 Azure 资源
 *
 * @author 芋道源码
 */
public class AiModelFactoryImplEmbeddingModelTest {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();
    private static final String EMBEDDINGS_RESPONSE = "{\"object\":\"list\",\"model\":\"stub\",\"data\":[{\"object\":"
            + "\"embedding\",\"index\":0,\"embedding\":[0.1,0.2]}],\"usage\":{\"prompt_tokens\":1,\"total_tokens\":1}}";

    private final AiModelFactoryImpl modelFactory = new AiModelFactoryImpl();

    @Test
    public void testGetOrCreateEmbeddingModel_azureRootUrl() throws Exception {
        List<RecordedRequest> requests = new CopyOnWriteArrayList<>();
        HttpServer server = startEmbeddingsServer(requests);
        try {
            // 准备参数：根地址带 /openai 与末尾斜杠；部署名带首尾空白与空格；供应商 Header 带同名（大小写不同）的 api-key
            String apiKey = fakeApiKey();
            String url = "http://127.0.0.1:" + server.getAddress().getPort() + "/openai/";
            AiEmbeddingModel model = modelFactory.getOrCreateEmbeddingModel(AiPlatformEnum.AZURE, apiKey, url,
                    ImmutableMap.of("X-Trace", "trace-1", "API-KEY", "header-key"), " my deploy ");

            // 调用
            List<float[]> vectors = model.embed(Collections.singletonList("你好"));
            // 断言：请求发到部署路径（部署名按路径段编码），带 api-version；请求体的 model 为部署名
            assertInstanceOf(AzureOpenAiEmbeddingModel.class, model);
            assertEquals(1, vectors.size());
            assertArrayEquals(new float[]{0.1F, 0.2F}, vectors.get(0));
            assertEquals(1, requests.size());
            RecordedRequest request = requests.get(0);
            assertEquals("/openai/deployments/my%20deploy/embeddings", request.path());
            assertEquals("api-version=2024-10-21", request.query());
            assertEquals("my deploy", request.body().path("model").asText());
            assertEquals("你好", request.body().path("input").path(0).asText());
            // 断言：api-key 以密钥为准且只发一个，不发送 Authorization；自定义 Header 原样发送
            assertEquals(Collections.singletonList(apiKey), request.headers().get("api-key"));
            assertEquals(Collections.singletonList("trace-1"), request.headers().get("x-trace"));
            assertNull(request.headers().get("authorization"));
        } finally {
            server.stop(0);
        }
    }

    @Test
    public void testGetOrCreateEmbeddingModel_azureV1Url() throws Exception {
        List<RecordedRequest> requests = new CopyOnWriteArrayList<>();
        HttpServer server = startEmbeddingsServer(requests);
        try {
            // 准备参数：v1 接口地址
            String apiKey = fakeApiKey();
            String url = "http://127.0.0.1:" + server.getAddress().getPort() + "/openai/v1/";
            AiEmbeddingModel model = modelFactory.getOrCreateEmbeddingModel(AiPlatformEnum.AZURE, apiKey, url, null,
                    "text-embedding-3-small");

            // 调用
            model.embed(Collections.singletonList("你好"));
            // 断言：请求发到 {endpoint}/embeddings，不带 api-version，请求体的 model 为部署名；api-key 鉴权
            assertEquals(1, requests.size());
            RecordedRequest request = requests.get(0);
            assertEquals("/openai/v1/embeddings", request.path());
            assertNull(request.query());
            assertEquals("text-embedding-3-small", request.body().path("model").asText());
            assertEquals(Collections.singletonList(apiKey), request.headers().get("api-key"));
            assertNull(request.headers().get("authorization"));
        } finally {
            server.stop(0);
        }
    }

    @Test
    public void testGetOrCreateEmbeddingModel_azureCache() {
        // 准备参数
        String apiKey = fakeApiKey();
        String url = "https://demo.openai.azure.com";

        // 调用
        AiEmbeddingModel first = modelFactory.getOrCreateEmbeddingModel(AiPlatformEnum.AZURE, apiKey, url, null, "emb-a");
        AiEmbeddingModel second = modelFactory.getOrCreateEmbeddingModel(AiPlatformEnum.AZURE, apiKey, url, null, "emb-a");
        AiEmbeddingModel otherDeployment = modelFactory.getOrCreateEmbeddingModel(AiPlatformEnum.AZURE, apiKey, url,
                null, "emb-b");
        AiEmbeddingModel otherHeaders = modelFactory.getOrCreateEmbeddingModel(AiPlatformEnum.AZURE, apiKey, url,
                ImmutableMap.of("X-Trace", "trace-1"), "emb-a");
        AiEmbeddingModel otherApiKey = modelFactory.getOrCreateEmbeddingModel(AiPlatformEnum.AZURE, fakeApiKey(), url,
                null, "emb-a");
        // 断言：同一配置复用；部署名、Header、密钥不同时各自创建
        assertSame(first, second);
        assertNotSame(first, otherDeployment);
        assertNotSame(first, otherHeaders);
        assertNotSame(first, otherApiKey);
    }

    @Test
    public void testGetOrCreateEmbeddingModel_azureInvalid() {
        // 准备参数
        String apiKey = fakeApiKey();

        // 调用，并断言：部署名为空、endpoint 为空或带查询参数、部署名为相对路径或带斜杠时直接拒绝
        assertThrows(IllegalArgumentException.class, () -> modelFactory.getOrCreateEmbeddingModel(AiPlatformEnum.AZURE,
                apiKey, "https://demo.openai.azure.com", null, " "));
        assertThrows(IllegalArgumentException.class, () -> modelFactory.getOrCreateEmbeddingModel(AiPlatformEnum.AZURE,
                apiKey, null, null, "emb-a"));
        assertThrows(IllegalArgumentException.class, () -> modelFactory.getOrCreateEmbeddingModel(AiPlatformEnum.AZURE,
                apiKey, "https://demo.openai.azure.com?api-version=2024-10-21", null, "emb-a"));
        assertThrows(IllegalArgumentException.class, () -> modelFactory.getOrCreateEmbeddingModel(AiPlatformEnum.AZURE,
                apiKey, "https://demo.openai.azure.com", null, ".."));
        assertThrows(IllegalArgumentException.class, () -> modelFactory.getOrCreateEmbeddingModel(AiPlatformEnum.AZURE,
                apiKey, "https://demo.openai.azure.com", null, "a/b"));
    }

    // ========== 工具方法 ==========

    private static String fakeApiKey() {
        return "fake-" + IdUtil.fastSimpleUUID();
    }

    /**
     * 启动本机临时端口的 Embeddings 接口：记录请求的路径、查询参数、Header（名称小写）与请求体，固定返回一个二维向量
     */
    private static HttpServer startEmbeddingsServer(List<RecordedRequest> requests) throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            byte[] body = IoUtil.readBytes(exchange.getRequestBody(), false);
            Map<String, List<String>> headers = new HashMap<>();
            exchange.getRequestHeaders().forEach((name, values) -> headers.put(name.toLowerCase(Locale.ROOT), values));
            requests.add(new RecordedRequest(exchange.getRequestURI().getRawPath(), exchange.getRequestURI().getRawQuery(),
                    headers, OBJECT_MAPPER.readTree(new String(body, StandardCharsets.UTF_8))));
            byte[] response = EMBEDDINGS_RESPONSE.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, response.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(response);
            }
        });
        server.start();
        return server;
    }

    /**
     * 本机接口记录的请求
     *
     * @param path    请求路径原文（未解码）
     * @param query   查询参数原文，没有时为空
     * @param headers 请求 Header，名称小写
     * @param body    请求体
     */
    @Value
    @Accessors(fluent = true)
    private static class RecordedRequest {

        String path;
        String query;
        Map<String, List<String>> headers;
        JsonNode body;

    }

}
