package cn.iocoder.yudao.module.ai1.framework.ai.core.rerank;

import cn.hutool.core.io.IoUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import com.alibaba.cloud.ai.document.DocumentWithScore;
import com.alibaba.cloud.ai.model.RerankRequest;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.document.Document;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link CompatibleRerankModel} 的单元测试：通用协议的请求与响应、请求级参数、下标映射，
 * 以及基类统一处理的非 2xx、空结果、无法解析、超时等失败
 *
 * 重排服务由本地 HttpServer 模拟，不发起真实的外部调用
 *
 * @author 芋道源码
 */
public class CompatibleRerankModelTest {

    private static final List<Document> DOCUMENTS = Arrays.asList(new Document("第一段"), new Document("第二段"),
            new Document("第三段"));

    private HttpServer server;
    private String baseUrl;

    private volatile String lastPath;
    private volatile String lastAuthorization;
    private volatile String lastCustomHeader;
    private volatile String lastBody;
    private volatile int responseStatus = 200;
    private volatile String responseBody = "{\"results\":[]}";
    private volatile long responseDelayMillis = 0;

    @BeforeEach
    public void setUp() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", this::handle);
        server.start();
        baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
    }

    @AfterEach
    public void tearDown() {
        server.stop(0);
    }

    private void handle(HttpExchange exchange) throws IOException {
        lastPath = exchange.getRequestURI().getPath();
        lastAuthorization = exchange.getRequestHeaders().getFirst("Authorization");
        lastCustomHeader = exchange.getRequestHeaders().getFirst("X-Provider");
        lastBody = new String(IoUtil.readBytes(exchange.getRequestBody(), false), StandardCharsets.UTF_8);
        if (responseDelayMillis > 0) {
            try {
                Thread.sleep(responseDelayMillis);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
        }
        byte[] bytes = responseBody.getBytes(StandardCharsets.UTF_8);
        exchange.sendResponseHeaders(responseStatus, bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }

    private CompatibleRerankModel newModel(String apiKey, String url, Map<String, String> headers) {
        return new CompatibleRerankModel(apiKey, url, headers, "rerank-model", Duration.ofSeconds(2), Duration.ofSeconds(2));
    }

    private static List<String> texts(List<DocumentWithScore> results) {
        return results.stream().map(result -> result.getOutput().getText()).collect(Collectors.toList());
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> lastBodyMap() {
        return JsonUtils.parseObject(lastBody, Map.class);
    }

    // ========== 请求与响应 ==========

    @Test
    public void testCall_commonProtocol_requestAndIndexMapping() {
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("X-Provider", "yudao");
        headers.put(" ", "忽略空名称");
        headers.put("X-Null", null);
        CompatibleRerankModel model = newModel("sk-test", baseUrl + "/v1/", headers);
        // 乱序返回；下标越界的忽略；没有 relevance_score 时取 score
        responseBody = "{\"results\":[{\"index\":0,\"relevance_score\":0.33},{\"index\":2,\"relevance_score\":0.91},"
                + "{\"index\":99,\"relevance_score\":1.0},{\"index\":1,\"score\":0.5}]}";

        List<DocumentWithScore> results = model.call(new RerankRequest("查询", DOCUMENTS,
                new AiRerankOptions().setTopN(2))).getResults();

        // 请求：{供应商地址}/rerank、Bearer 密钥、自定义请求头、通用协议的请求体
        assertEquals("/v1/rerank", lastPath);
        assertEquals("Bearer sk-test", lastAuthorization);
        assertEquals("yudao", lastCustomHeader);
        Map<String, Object> body = lastBodyMap();
        assertEquals("rerank-model", body.get("model"));
        assertEquals("查询", body.get("query"));
        assertEquals(Arrays.asList("第一段", "第二段", "第三段"), body.get("documents"));
        assertEquals(2, body.get("top_n"));
        // 响应：按下标对应回候选文档（同一个对象），按分数降序
        assertEquals(Arrays.asList("第三段", "第二段", "第一段"), texts(results));
        assertSame(DOCUMENTS.get(2), results.get(0).getOutput());
        assertEquals(0.91D, results.get(0).getScore());
        assertEquals(0.5D, results.get(1).getScore());
    }

    @Test
    public void testCall_requestOptions() {
        CompatibleRerankModel model = newModel(null, baseUrl + "/v1", null);

        // 请求级模型覆盖创建时的模型；没有密钥时不带 Authorization
        model.call(new RerankRequest("查询", DOCUMENTS, new AiRerankOptions().setModel("other-model").setTopN(1)));
        assertEquals("other-model", lastBodyMap().get("model"));
        assertEquals(1, lastBodyMap().get("top_n"));
        assertNull(lastAuthorization);

        // 没有请求级参数：使用创建时的模型，返回全部候选
        model.call(new RerankRequest("查询", DOCUMENTS));
        assertEquals("rerank-model", lastBodyMap().get("model"));
        assertEquals(3, lastBodyMap().get("top_n"));
    }

    // ========== 失败 ==========

    @Test
    public void testCall_httpError_withoutLeakingBody() {
        CompatibleRerankModel model = newModel("sk-test", baseUrl + "/v1", null);
        responseStatus = 500;
        responseBody = "{\"error\":\"internal secret details\"}";

        AiRerankException ex = assertThrows(AiRerankException.class, () -> model.call(new RerankRequest("查询", DOCUMENTS)));

        assertEquals("重排服务返回 HTTP 500", ex.getMessage()); // 只有状态码，不带响应体
        assertNull(ex.getCause());
    }

    @Test
    public void testCall_emptyOrMalformedResponse() {
        CompatibleRerankModel model = newModel("sk-test", baseUrl + "/v1", null);

        // 没有结果：返回空列表，由调用方决定如何处理
        responseBody = "{\"results\":[]}";
        assertTrue(model.call(new RerankRequest("查询", DOCUMENTS)).getResults().isEmpty());
        responseBody = "{\"code\":\"InvalidParameter\"}";
        assertTrue(model.call(new RerankRequest("查询", DOCUMENTS)).getResults().isEmpty());

        // 响应无法解析
        responseBody = "not json";
        assertEquals("重排失败", assertThrows(AiRerankException.class,
                () -> model.call(new RerankRequest("查询", DOCUMENTS))).getMessage());
    }

    @Test
    public void testCall_blankUrl() {
        // 必须配置供应商地址
        CompatibleRerankModel model = newModel("sk-test", " ", null);

        assertEquals("重排失败", assertThrows(AiRerankException.class,
                () -> model.call(new RerankRequest("查询", DOCUMENTS))).getMessage());
        assertNull(lastPath); // 没有发起调用
    }

    @Test
    public void testCall_timeoutOrServerDown() {
        // 读取超时
        CompatibleRerankModel slow = new CompatibleRerankModel("sk-test", baseUrl + "/v1", null, "rerank-model",
                Duration.ofSeconds(2), Duration.ofMillis(200));
        responseDelayMillis = 1500;
        assertEquals("重排服务不可达或超时", assertThrows(AiRerankException.class,
                () -> slow.call(new RerankRequest("查询", DOCUMENTS))).getMessage());

        // 服务不可达
        CompatibleRerankModel model = newModel("sk-test", baseUrl + "/v1", null);
        server.stop(0);
        assertEquals("重排服务不可达或超时", assertThrows(AiRerankException.class,
                () -> model.call(new RerankRequest("查询", DOCUMENTS))).getMessage());
    }

}
