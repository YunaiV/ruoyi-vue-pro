package cn.iocoder.yudao.module.ai1.framework.ai.core.rerank.tongyi;

import cn.hutool.core.io.IoUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.ai1.framework.ai.core.rerank.AiRerankException;
import cn.iocoder.yudao.module.ai1.framework.ai.core.rerank.AiRerankOptions;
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
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link TongYiRerankModel} 的单元测试：DashScope 原生协议、OpenAI 兼容协议的请求与响应，以及请求地址的选择规则
 *
 * 重排服务由本地 HttpServer 模拟，不发起真实的外部调用
 *
 * @author 芋道源码
 */
public class TongYiRerankModelTest {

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

    private TongYiRerankModel newModel(String apiKey, String url, Map<String, String> headers) {
        return new TongYiRerankModel(apiKey, url, headers, "rerank-model");
    }

    private static List<String> texts(List<DocumentWithScore> results) {
        return results.stream().map(result -> result.getOutput().getText()).collect(Collectors.toList());
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> lastBodyMap() {
        return JsonUtils.parseObject(lastBody, Map.class);
    }

    // ========== 原生协议 ==========

    @Test
    @SuppressWarnings("unchecked")
    public void testCall_nativeProtocol() {
        TongYiRerankModel model = newModel("sk-test", baseUrl + "/api/v1/services/rerank/text-rerank/text-rerank",
                Collections.singletonMap("X-Provider", "yudao"));
        responseBody = "{\"output\":{\"results\":[{\"index\":1,\"relevance_score\":0.8},{\"index\":0,\"relevance_score\":0.2}]}}";

        List<DocumentWithScore> results = model.call(new RerankRequest("查询", DOCUMENTS,
                new AiRerankOptions().setTopN(3))).getResults();

        // 配置了原生接口的完整地址：按配置使用；请求体是 input / parameters 结构
        assertEquals("/api/v1/services/rerank/text-rerank/text-rerank", lastPath);
        assertEquals("Bearer sk-test", lastAuthorization);
        assertEquals("yudao", lastCustomHeader);
        Map<String, Object> body = lastBodyMap();
        assertEquals("rerank-model", body.get("model"));
        assertEquals("查询", ((Map<String, Object>) body.get("input")).get("query"));
        assertEquals(Arrays.asList("第一段", "第二段", "第三段"), ((Map<String, Object>) body.get("input")).get("documents"));
        assertEquals(3, ((Map<String, Object>) body.get("parameters")).get("top_n"));
        assertEquals(false, ((Map<String, Object>) body.get("parameters")).get("return_documents"));
        assertNull(body.get("query"));
        // 响应：output.results
        assertEquals(Arrays.asList("第二段", "第一段"), texts(results));
    }

    // ========== OpenAI 兼容协议 ==========

    @Test
    public void testCall_compatibleProtocol() {
        TongYiRerankModel model = newModel("sk-test", baseUrl + "/compatible-api/v1/reranks", null);
        responseBody = "{\"object\":\"list\",\"results\":[{\"index\":2,\"relevance_score\":0.7}]}";

        List<DocumentWithScore> results = model.call(new RerankRequest("查询", DOCUMENTS,
                new AiRerankOptions().setTopN(1))).getResults();

        // OpenAI 兼容接口：地址按配置使用（不再追加 /rerank），请求体、响应都是通用协议
        assertEquals("/compatible-api/v1/reranks", lastPath);
        Map<String, Object> body = lastBodyMap();
        assertEquals("查询", body.get("query"));
        assertEquals(1, body.get("top_n"));
        assertNull(body.get("input"));
        assertEquals(Arrays.asList("第三段"), texts(results));
    }

    // ========== 请求地址 ==========

    @Test
    public void testBuildEndpoint() {
        String defaultUrl = "https://dashscope.aliyuncs.com/api/v1/services/rerank/text-rerank/text-rerank";
        assertEquals(defaultUrl, TongYiRerankModel.DEFAULT_URL);

        // 地址为空，或不是重排接口的地址（例如对话用的兼容模式地址）：使用原生接口的默认地址
        assertEquals(defaultUrl, newModel("sk-test", null, null).buildEndpoint());
        assertEquals(defaultUrl, newModel("sk-test", "https://dashscope.aliyuncs.com/compatible-mode/v1", null).buildEndpoint());
        // 其它地域：配置完整的原生接口地址，按配置使用
        String regionUrl = "https://dashscope-intl.aliyuncs.com/api/v1/services/rerank/text-rerank/text-rerank";
        assertEquals(regionUrl, newModel("sk-test", regionUrl, null).buildEndpoint());
        // OpenAI 兼容接口：以 /reranks 结尾（允许带结尾的 /），按配置使用
        String compatibleUrl = "https://dashscope.aliyuncs.com/compatible-api/v1/reranks";
        assertEquals(compatibleUrl, newModel("sk-test", compatibleUrl, null).buildEndpoint());
        assertEquals(compatibleUrl + "/", newModel("sk-test", compatibleUrl + "/", null).buildEndpoint());
    }

    // ========== 失败 ==========

    @Test
    public void testCall_httpError_withoutLeakingBody() {
        TongYiRerankModel model = newModel("sk-bad", baseUrl + "/api/v1/services/rerank/text-rerank/text-rerank", null);
        responseStatus = 401;
        responseBody = "{\"code\":\"InvalidApiKey\",\"message\":\"secret details\"}";

        AiRerankException ex = assertThrows(AiRerankException.class, () -> model.call(new RerankRequest("查询", DOCUMENTS)));

        assertEquals("重排服务返回 HTTP 401", ex.getMessage()); // 与通用协议共用基类的失败处理：只有状态码
    }

}
