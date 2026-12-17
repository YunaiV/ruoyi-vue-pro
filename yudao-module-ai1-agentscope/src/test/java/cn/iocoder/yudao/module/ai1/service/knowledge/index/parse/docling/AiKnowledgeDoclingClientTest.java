package cn.iocoder.yudao.module.ai1.service.knowledge.index.parse.docling;

import cn.hutool.core.io.IoUtil;
import cn.iocoder.yudao.module.ai1.enums.knowledge.AiKnowledgeDoclingFailureTypeEnum;
import cn.iocoder.yudao.module.ai1.framework.ai.config.YudaoAiProperties;
import cn.iocoder.yudao.module.ai1.service.knowledge.index.bo.AiKnowledgeDoclingStatusRespBO;
import cn.iocoder.yudao.module.ai1.service.knowledge.index.parse.docling.AiKnowledgeDoclingClient.DoclingException;
import cn.iocoder.yudao.module.ai1.service.knowledge.index.parse.docling.AiKnowledgeDoclingClient.DoclingOptions;
import com.fasterxml.jackson.databind.JsonNode;
import com.google.common.collect.ImmutableList;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link AiKnowledgeDoclingClient} 的单元测试
 *
 * 使用本地 JDK HttpServer 按 docling-serve 协议模拟服务端（/health、/ready、/version、
 * /v1/convert/file/async、/v1/status/poll/{id}、/v1/result/{id}）；这是协议层单测，不代表真实 docling-serve 验收。
 *
 * @author 芋道源码
 */
public class AiKnowledgeDoclingClientTest {

    private static final String API_KEY = "secret-key-ABCD";

    private HttpServer server;
    private YudaoAiProperties.Knowledge.Docling config;
    /**
     * 每个路径收到的请求头 / 请求体
     */
    private final Map<String, List<String>> receivedApiKeys = new ConcurrentHashMap<>();
    private final List<String> submittedBodies = new CopyOnWriteArrayList<>();

    private volatile int submitStatus = 200;
    private volatile int pollSequenceIndex = 0;
    private volatile String[] pollSequence = {"pending", "started", "success"};
    private volatile String resultBody = "{\"status\":\"success\",\"document\":{\"md_content\":\"# Title\\ntext\"}}";
    private volatile int healthStatus = 200;
    private volatile int readyStatus = 200;
    private volatile long submitDelayMillis = 0;
    private final AtomicInteger activeSubmits = new AtomicInteger();
    private final AtomicInteger maxActive = new AtomicInteger();

    @BeforeEach
    public void setUp() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.setExecutor(java.util.concurrent.Executors.newCachedThreadPool());
        server.createContext("/", this::handle);
        server.start();

        config = new YudaoAiProperties.Knowledge.Docling();
        config.setEnabled(true);
        config.setUrl("http://127.0.0.1:" + server.getAddress().getPort());
        config.setApiKey(API_KEY);
        config.setConnectTimeout(Duration.ofSeconds(2));
        config.setReadTimeout(Duration.ofSeconds(2));
        config.setTimeout(Duration.ofSeconds(5));
    }

    @AfterEach
    public void tearDown() {
        server.stop(0);
    }

    private void handle(HttpExchange exchange) throws IOException {
        String path = exchange.getRequestURI().getPath();
        receivedApiKeys.computeIfAbsent(path, key -> new CopyOnWriteArrayList<>())
                .add(String.valueOf(exchange.getRequestHeaders().getFirst("X-Api-Key")));
        switch (path) {
            case "/health":
                respond(exchange, healthStatus, "{\"status\":\"ok\"}");
                break;
            case "/ready":
                respond(exchange, readyStatus, "{\"status\":\"ok\"}");
                break;
            case "/version":
                respond(exchange, 200, "{\"docling-serve\":\"1.5.0\",\"docling\":\"2.50.0\"}");
                break;
            case "/v1/convert/file/async": {
                byte[] body = IoUtil.readBytes(exchange.getRequestBody(), false);
                submittedBodies.add(new String(body, StandardCharsets.ISO_8859_1));
                int now = activeSubmits.incrementAndGet();
                maxActive.accumulateAndGet(now, Math::max);
                try {
                    if (submitDelayMillis > 0) {
                        Thread.sleep(submitDelayMillis);
                    }
                } catch (InterruptedException ignored) {
                    Thread.currentThread().interrupt();
                } finally {
                    activeSubmits.decrementAndGet();
                }
                respond(exchange, submitStatus, "{\"task_id\":\"task-1\",\"task_status\":\"pending\"}");
                break;
            }
            case "/v1/status/poll/task-1": {
                String status = pollSequence[Math.min(pollSequenceIndex++, pollSequence.length - 1)];
                respond(exchange, 200, "{\"task_id\":\"task-1\",\"task_status\":\"" + status + "\"}");
                break;
            }
            case "/v1/result/task-1":
                respond(exchange, 200, resultBody);
                break;
            default:
                respond(exchange, 404, "{}");
                break;
        }
    }

    private static void respond(HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }

    private AiKnowledgeDoclingClient newClient() {
        return new AiKnowledgeDoclingClient(config, 20L);
    }

    private static DoclingOptions options() {
        return new DoclingOptions().setFromFormat("pdf").setIncludeImages(true).setDoOcr(true).setDoTableStructure(true)
                .setOcrLang(ImmutableList.of("ch_sim", "en")).setPdfBackend("dlparse_v4");
    }

    // ========== 成功流程 ==========

    @Test
    public void testConvert_success_submitPollResult() {
        JsonNode result = newClient().convertDocument("a.pdf", "PDFDATA".getBytes(StandardCharsets.UTF_8), options());

        assertEquals("# Title\ntext", result.path("document").path("md_content").asText());
        // 每个请求都带 X-Api-Key
        assertEquals(ImmutableList.of(API_KEY), receivedApiKeys.get("/v1/convert/file/async"));
        assertTrue(receivedApiKeys.get("/v1/status/poll/task-1").stream().allMatch(API_KEY::equals));
        assertEquals(ImmutableList.of(API_KEY), receivedApiKeys.get("/v1/result/task-1"));
        // 轮询了 pending、started、success 三次
        assertEquals(3, receivedApiKeys.get("/v1/status/poll/task-1").size());
    }

    @Test
    public void testConvert_requestParams_followProtocolDefinition() {
        newClient().convertDocument("合同.pdf", "PDFDATA".getBytes(StandardCharsets.UTF_8), options());

        String body = submittedBodies.get(0);
        // 固定输出 md + json；提取图片时 embedded；OCR 语言逐个发送；后端按部署配置
        assertTrue(body.contains("name=\"to_formats\"\r\n\r\nmd\r\n"));
        assertTrue(body.contains("name=\"to_formats\"\r\n\r\njson\r\n"));
        assertTrue(body.contains("name=\"image_export_mode\"\r\n\r\nembedded\r\n"));
        assertTrue(body.contains("name=\"do_ocr\"\r\n\r\ntrue\r\n"));
        assertTrue(body.contains("name=\"do_table_structure\"\r\n\r\ntrue\r\n"));
        assertTrue(body.contains("name=\"ocr_lang\"\r\n\r\nch_sim\r\n"));
        assertTrue(body.contains("name=\"ocr_lang\"\r\n\r\nen\r\n"));
        assertTrue(body.contains("name=\"pdf_backend\"\r\n\r\ndlparse_v4\r\n"));
        assertTrue(body.contains("name=\"from_formats\"\r\n\r\npdf\r\n"));
        assertTrue(body.contains("name=\"files\"; filename=\""));
        assertTrue(body.contains("PDFDATA"));
    }

    @Test
    public void testConvert_imageExtractOff_placeholder_ocrOff_noLangNoBackend() {
        DoclingOptions options = new DoclingOptions().setIncludeImages(false).setDoOcr(false).setDoTableStructure(false)
                .setOcrLang(ImmutableList.of("ch_sim"));

        newClient().convertDocument("a.docx", "X".getBytes(StandardCharsets.UTF_8), options);

        String body = submittedBodies.get(0);
        assertTrue(body.contains("name=\"image_export_mode\"\r\n\r\nplaceholder\r\n"));
        assertTrue(body.contains("name=\"include_images\"\r\n\r\nfalse\r\n"));
        assertFalse(body.contains("ocr_lang"), "OCR 关闭时不发送语言");
        assertFalse(body.contains("pdf_backend"), "未配置后端时不传");
    }

    @Test
    public void testConvert_noApiKey_noHeader() {
        config.setApiKey(null);

        newClient().convertDocument("a.pdf", "X".getBytes(StandardCharsets.UTF_8), options());

        assertEquals(ImmutableList.of("null"), receivedApiKeys.get("/v1/convert/file/async"));
    }

    // ========== 失败映射 ==========

    @Test
    public void testConvert_unauthorized() {
        submitStatus = 401;

        DoclingException ex = assertThrows(DoclingException.class,
                () -> newClient().convertDocument("a.pdf", "X".getBytes(StandardCharsets.UTF_8), options()));

        assertEquals(AiKnowledgeDoclingFailureTypeEnum.UNAUTHORIZED, ex.getType());
        assertFalse(ex.getMessage().contains(API_KEY), "异常信息不能包含 API Key");
    }

    @Test
    public void testConvert_serverError() {
        submitStatus = 503;

        DoclingException ex = assertThrows(DoclingException.class,
                () -> newClient().convertDocument("a.pdf", "X".getBytes(StandardCharsets.UTF_8), options()));

        assertEquals(AiKnowledgeDoclingFailureTypeEnum.SERVER_ERROR, ex.getType());
        assertTrue(ex.getMessage().contains("503"));
    }

    @Test
    public void testConvert_taskFailure() {
        pollSequence = new String[]{"started", "failure"};

        DoclingException ex = assertThrows(DoclingException.class,
                () -> newClient().convertDocument("a.pdf", "X".getBytes(StandardCharsets.UTF_8), options()));

        assertEquals(AiKnowledgeDoclingFailureTypeEnum.TASK_FAILED, ex.getType());
    }

    @Test
    public void testConvert_resultStatusFailure_withErrorDetail() {
        resultBody = "{\"status\":\"failure\",\"errors\":[{\"error_message\":\"bad pdf\"}],\"document\":{}}";

        DoclingException ex = assertThrows(DoclingException.class,
                () -> newClient().convertDocument("a.pdf", "X".getBytes(StandardCharsets.UTF_8), options()));

        assertEquals(AiKnowledgeDoclingFailureTypeEnum.TASK_FAILED, ex.getType());
        assertTrue(ex.getMessage().contains("bad pdf"));
    }

    @Test
    public void testConvert_taskTotalTimeout() {
        pollSequence = new String[]{"started"}; // 永远处理中
        config.setTimeout(Duration.ofMillis(400));

        DoclingException ex = assertThrows(DoclingException.class,
                () -> newClient().convertDocument("a.pdf", "X".getBytes(StandardCharsets.UTF_8), options()));

        assertEquals(AiKnowledgeDoclingFailureTypeEnum.TIMEOUT, ex.getType());
        assertTrue(ex.getMessage().contains("超时"));
    }

    @Test
    public void testConvert_readTimeout() {
        submitDelayMillis = 1500;
        config.setReadTimeout(Duration.ofMillis(300));

        DoclingException ex = assertThrows(DoclingException.class,
                () -> newClient().convertDocument("a.pdf", "X".getBytes(StandardCharsets.UTF_8), options()));

        assertEquals(AiKnowledgeDoclingFailureTypeEnum.TIMEOUT, ex.getType());
    }

    @Test
    public void testConvert_connectFailure() {
        server.stop(0);

        DoclingException ex = assertThrows(DoclingException.class,
                () -> newClient().convertDocument("a.pdf", "X".getBytes(StandardCharsets.UTF_8), options()));

        assertEquals(AiKnowledgeDoclingFailureTypeEnum.CONNECT, ex.getType());
        assertFalse(ex.getMessage().contains("127.0.0.1"), "不暴露请求地址");
    }

    @Test
    public void testConvert_concurrencyLimit() throws Exception {
        config.setConcurrency(2);
        submitDelayMillis = 200;
        AiKnowledgeDoclingClient client = newClient();

        Thread[] threads = new Thread[5];
        for (int i = 0; i < threads.length; i++) {
            threads[i] = new Thread(() -> client.convertDocument("a.pdf", "X".getBytes(StandardCharsets.UTF_8), options()));
            threads[i].start();
        }
        for (Thread thread : threads) {
            thread.join();
        }

        assertEquals(5, submittedBodies.size());
        assertTrue(maxActive.get() <= 2, "同时提交的文档数不能超过并发上限，实际 " + maxActive.get());
    }

    // ========== 健康检查 ==========

    @Test
    public void testCheck_ok_withVersionAndMaskedKey() {
        AiKnowledgeDoclingStatusRespBO status = newClient().checkStatus();

        assertTrue(status.getAvailable());
        assertEquals("1.5.0", status.getVersion());
        assertTrue(status.getApiKeyConfigured());
        assertEquals("ABCD", status.getApiKeyLast4());
        assertNull(status.getFailureType());
        assertFalse(status.toString().contains(API_KEY), "状态里不含完整 Key");
    }

    @Test
    public void testCheck_unauthorized() {
        healthStatus = 401;

        AiKnowledgeDoclingStatusRespBO status = newClient().checkStatus();

        assertFalse(status.getAvailable());
        assertEquals(AiKnowledgeDoclingFailureTypeEnum.UNAUTHORIZED.getValue(), status.getFailureType());
    }

    @Test
    public void testCheck_notReady() {
        readyStatus = 503;

        AiKnowledgeDoclingStatusRespBO status = newClient().checkStatus();

        assertFalse(status.getAvailable());
        assertEquals(AiKnowledgeDoclingFailureTypeEnum.NOT_READY.getValue(), status.getFailureType());
    }

    @Test
    public void testCheck_readyNotSupported_stillAvailable() {
        readyStatus = 404; // 旧版本没有 /ready，跳过

        AiKnowledgeDoclingStatusRespBO status = newClient().checkStatus();

        assertTrue(status.getAvailable());
    }

    @Test
    public void testCheck_serverError() {
        healthStatus = 500;

        AiKnowledgeDoclingStatusRespBO status = newClient().checkStatus();

        assertFalse(status.getAvailable());
        assertEquals(AiKnowledgeDoclingFailureTypeEnum.SERVER_ERROR.getValue(), status.getFailureType());
    }

    @Test
    public void testCheck_connectFailure() {
        server.stop(0);

        AiKnowledgeDoclingStatusRespBO status = newClient().checkStatus();

        assertFalse(status.getAvailable());
        assertEquals(AiKnowledgeDoclingFailureTypeEnum.CONNECT.getValue(), status.getFailureType());
    }

    @Test
    public void testCheck_apiKeyLast4() {
        // 未配置：不展示
        config.setApiKey(null);
        assertNull(newClient().checkStatus().getApiKeyLast4());
        assertFalse(newClient().checkStatus().getApiKeyConfigured());
        config.setApiKey("");
        assertNull(newClient().checkStatus().getApiKeyLast4());
        // 不足 4 位：原样
        config.setApiKey("abc");
        assertEquals("abc", newClient().checkStatus().getApiKeyLast4());
        // 超过 4 位：只取末 4 位
        config.setApiKey("123456789");
        assertEquals("6789", newClient().checkStatus().getApiKeyLast4());
    }

}
