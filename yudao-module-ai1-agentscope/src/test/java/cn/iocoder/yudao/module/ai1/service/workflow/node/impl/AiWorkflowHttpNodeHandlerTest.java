package cn.iocoder.yudao.module.ai1.service.workflow.node.impl;

import cn.hutool.core.io.IoUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.ai1.framework.ai.config.YudaoAiProperties;
import cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowRunGraph;
import cn.iocoder.yudao.module.ai1.service.workflow.node.AiWorkflowNodeContext;
import cn.iocoder.yudao.module.ai1.service.workflow.node.AiWorkflowNodeResult;
import com.alibaba.fastjson2.JSONObject;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Spy;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link AiWorkflowHttpNodeHandler} 的单元测试：请求构建与输出、不跟随重定向、不共享 Cookie、超时与连接失败、重试、响应体大小上限
 *
 * 不访问外部网络：只连接 127.0.0.1 上的本地受控服务
 *
 * @author 芋道源码
 */
public class AiWorkflowHttpNodeHandlerTest extends BaseMockitoUnitTest {

    @InjectMocks
    private AiWorkflowHttpNodeHandler handler;

    @Spy
    private YudaoAiProperties aiProperties = new YudaoAiProperties();

    /**
     * 本地受控服务：记录每个路径收到的请求数、最近一次请求
     */
    private HttpServer server;
    private ExecutorService serverExecutor;
    private final Map<String, AtomicInteger> hits = new ConcurrentHashMap<>();
    private final Map<String, String> lastRequest = new ConcurrentHashMap<>();

    @BeforeEach
    public void setUp() throws Exception {
        serverExecutor = Executors.newCachedThreadPool();
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.setExecutor(serverExecutor);
        server.createContext("/", this::handle);
        server.start();
    }

    @AfterEach
    public void tearDown() {
        server.stop(0);
        serverExecutor.shutdownNow();
    }

    @Test
    @SuppressWarnings("unchecked")
    public void testExecute_success() {
        // 准备参数：POST JSON，引用按 JSON 值替换（含引号的文本不破坏结构）；凭据类请求头照常发送
        AiWorkflowNodeContext context = context("{\"method\":\"POST\",\"url\":\"" + baseUrl() + "/v1/{{start.path}}\","
                + "\"params\":[{\"name\":\"q\",\"value\":\"{{start.query}}\"}],"
                + "\"headers\":[{\"name\":\"X-Trace\",\"value\":\"t-{{start.path}}\"},{\"name\":\"Authorization\",\"value\":\"Bearer abc\"}],"
                + "\"bodyType\":\"json\",\"body\":\"{\\\"query\\\": {{start.query}}, \\\"tags\\\": {{start.tags}}}\"}");

        // 调用
        Map<String, Object> inputs = handler.buildInputs(context);
        AiWorkflowNodeResult result = handler.execute(context, inputs);
        // 断言：请求
        assertEquals("POST /v1/search?q=%E8%AF%B4+%22hi%22", lastRequest.get("line"));
        assertEquals("t-search", lastRequest.get("X-Trace"));
        assertEquals("Bearer abc", lastRequest.get("Authorization"));
        assertTrue(lastRequest.get("Content-Type").startsWith("application/json"), lastRequest.get("Content-Type"));
        assertEquals("{\"query\": \"说 \\\"hi\\\"\", \"tags\": [\"a\",\"b\"]}", inputs.get("body"));
        assertEquals(inputs.get("body"), lastRequest.get("body"));
        // 断言：输出，JSON 响应解析为对象，不输出其它响应头
        assertEquals(200, result.getOutputs().get("statusCode"));
        assertEquals("application/json; charset=UTF-8", result.getOutputs().get("contentType"));
        assertEquals("ok", ((Map<String, Object>) result.getOutputs().get("body")).get("answer"));
        assertEquals(3, result.getOutputs().size());
    }

    @Test
    public void testExecute_putAndDeleteWithBody() {
        for (String method : Arrays.asList("PUT", "DELETE")) {
            AiWorkflowNodeContext context = context("{\"method\":\"" + method + "\",\"url\":\"" + baseUrl() + "/item\","
                    + "\"bodyType\":\"text\",\"body\":\"x-{{start.path}}\"}");
            AiWorkflowNodeResult result = handler.execute(context, handler.buildInputs(context));
            assertEquals(200, result.getOutputs().get("statusCode"));
            assertTrue(lastRequest.get("line").startsWith(method + " /item"), lastRequest.get("line"));
            assertEquals("x-search", lastRequest.get("body"));
            assertTrue(lastRequest.get("Content-Type").startsWith("text/plain"), lastRequest.get("Content-Type"));
        }
    }

    @Test
    public void testExecute_redirectNotFollowed() {
        // 3xx 作为普通输出，不输出 Location，也不请求跳转目标
        AiWorkflowNodeContext context = context("{\"method\":\"GET\",\"url\":\"" + baseUrl() + "/redirect\"}");
        AiWorkflowNodeResult result = handler.execute(context, handler.buildInputs(context));
        assertEquals(302, result.getOutputs().get("statusCode"));
        assertEquals("moved", result.getOutputs().get("body"));
        assertEquals(1, hits.get("/redirect").get());
        assertNull(hits.get("/target"));
    }

    @Test
    public void testExecute_cookieNotShared() {
        // 第一次响应设置 Cookie，第二次请求不带上：不使用 Hutool 的全局 Cookie
        AiWorkflowNodeContext context = context("{\"method\":\"GET\",\"url\":\"" + baseUrl() + "/cookie\"}");
        handler.execute(context, handler.buildInputs(context));
        handler.execute(context, handler.buildInputs(context));
        assertEquals(2, hits.get("/cookie").get());
        // Hutool 的 disableCookie 发送空的 Cookie 请求头，不带上一次响应设置的值
        assertFalse(lastRequest.get("Cookie").contains("sid"), lastRequest.get("Cookie"));
    }

    @Test
    public void testExecute_timeout() {
        // 响应头已返回、响应体迟迟不来：读取超时按节点超时失败（非业务异常，GET 可重试）
        AiWorkflowNodeContext context = context("{\"method\":\"GET\",\"url\":\"" + baseUrl() + "/slow\",\"timeoutSeconds\":1}");
        long start = System.nanoTime();
        IllegalStateException exception = assertThrows(IllegalStateException.class, () -> handler.execute(context, handler.buildInputs(context)));
        long elapsedMillis = (System.nanoTime() - start) / 1_000_000;
        assertTrue(exception.getMessage().startsWith("HTTP 请求失败"), exception.getMessage());
        assertTrue(elapsedMillis < 4000, "elapsed " + elapsedMillis);
    }

    @Test
    public void testExecute_connectFailed() throws Exception {
        // 连接失败：非业务异常，GET 可重试
        int closedPort;
        try (ServerSocket socket = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            closedPort = socket.getLocalPort();
        }
        AiWorkflowNodeContext context = context("{\"method\":\"GET\",\"url\":\"http://127.0.0.1:" + closedPort + "/\",\"timeoutSeconds\":2}");
        IllegalStateException exception = assertThrows(IllegalStateException.class, () -> handler.execute(context, handler.buildInputs(context)));
        assertTrue(exception.getMessage().startsWith("HTTP 请求失败"), exception.getMessage());
    }

    @Test
    public void testExecute_responseTooLarge() {
        // 响应体超过上限：声明了 Content-Length 的直接失败；分块传输的读到上限即失败。属于配置问题，不重试（业务异常）
        aiProperties.getWorkflow().getHttp().setMaxResponseBytes(16);
        for (String path : Arrays.asList("/large", "/chunked")) {
            AiWorkflowNodeContext context = context("{\"method\":\"GET\",\"url\":\"" + baseUrl() + path + "\"}");
            ServiceException exception = assertThrows(ServiceException.class, () -> handler.execute(context, handler.buildInputs(context)));
            assertTrue(exception.getMessage().contains("HTTP 响应体超过 16 字节"), exception.getMessage());
        }
        // 未超过上限：正常输出
        AiWorkflowNodeContext context = context("{\"method\":\"GET\",\"url\":\"" + baseUrl() + "/cookie\"}");
        assertEquals("ok", handler.execute(context, handler.buildInputs(context)).getOutputs().get("body"));
    }

    @Test
    public void testGetMaxRetriesAndTimeout() {
        assertEquals(2, handler.getMaxRetries(node("{\"method\":\"GET\",\"maxRetries\":2}")));
        assertEquals(0, handler.getMaxRetries(node("{\"method\":\"POST\",\"maxRetries\":2}"))); // 非 GET 不重试
        assertEquals(10, handler.getTimeoutSeconds(node("{\"method\":\"GET\"}")));
        assertEquals(30, handler.getTimeoutSeconds(node("{\"method\":\"GET\",\"timeoutSeconds\":30}")));
        // 绕过校验的配置按校验器的上下界归一
        assertEquals(2, handler.getMaxRetries(node("{\"method\":\"GET\",\"maxRetries\":9}")));
        assertEquals(0, handler.getMaxRetries(node("{\"method\":\"GET\",\"maxRetries\":-1}")));
        assertEquals(30, handler.getTimeoutSeconds(node("{\"method\":\"GET\",\"timeoutSeconds\":3600}")));
        assertEquals(1, handler.getTimeoutSeconds(node("{\"method\":\"GET\",\"timeoutSeconds\":0}")));
    }

    // ========== 本地受控服务 ==========

    private void handle(HttpExchange exchange) throws IOException {
        String path = exchange.getRequestURI().getPath();
        hits.computeIfAbsent(path, key -> new AtomicInteger()).incrementAndGet();
        lastRequest.put("line", exchange.getRequestMethod() + " " + exchange.getRequestURI().getRawPath()
                + "?" + exchange.getRequestURI().getRawQuery());
        for (String name : Arrays.asList("X-Trace", "Authorization", "Content-Type", "Cookie")) {
            lastRequest.put(name, String.valueOf(exchange.getRequestHeaders().getFirst(name)));
        }
        lastRequest.put("body", new String(IoUtil.readBytes(exchange.getRequestBody()), StandardCharsets.UTF_8));
        try {
            if ("/redirect".equals(path)) {
                exchange.getResponseHeaders().add("Location", baseUrl() + "/target");
                exchange.getResponseHeaders().add("Content-Type", "text/html");
                send(exchange, 302, "moved".getBytes(StandardCharsets.UTF_8));
            } else if ("/cookie".equals(path)) {
                exchange.getResponseHeaders().add("Set-Cookie", "sid=secret; Path=/");
                send(exchange, 200, "ok".getBytes(StandardCharsets.UTF_8));
            } else if ("/slow".equals(path)) {
                // 先返回响应头，再长时间不输出响应体
                exchange.sendResponseHeaders(200, 0);
                OutputStream out = exchange.getResponseBody();
                out.flush();
                try {
                    Thread.sleep(10_000);
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                }
            } else if ("/large".equals(path)) {
                // 声明了 Content-Length 的大响应
                send(exchange, 200, new byte[1024]);
            } else if ("/chunked".equals(path)) {
                // 分块传输，没有 Content-Length
                exchange.sendResponseHeaders(200, 0);
                exchange.getResponseBody().write(new byte[1024]);
            } else {
                exchange.getResponseHeaders().add("Content-Type", "application/json; charset=UTF-8");
                exchange.getResponseHeaders().add("X-Secret", "not-output");
                send(exchange, 200, "{\"answer\":\"ok\",\"items\":[1,2]}".getBytes(StandardCharsets.UTF_8));
            }
        } finally {
            exchange.close();
        }
    }

    private static void send(HttpExchange exchange, int statusCode, byte[] body) throws IOException {
        exchange.sendResponseHeaders(statusCode, body.length);
        exchange.getResponseBody().write(body);
    }

    private String baseUrl() {
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    private static AiWorkflowRunGraph.Node node(String config) {
        return new AiWorkflowRunGraph.Node("http_1", "http", null, JSONObject.parseObject(config));
    }

    private static AiWorkflowNodeContext context(String config) {
        Map<String, Object> start = new LinkedHashMap<>();
        start.put("path", "search");
        start.put("query", "说 \"hi\"");
        start.put("tags", Arrays.asList("a", "b"));
        Map<String, Object> state = new LinkedHashMap<>();
        state.put("start", start);
        return new AiWorkflowNodeContext(1L, 1L, 1L, node(config), state);
    }

}
