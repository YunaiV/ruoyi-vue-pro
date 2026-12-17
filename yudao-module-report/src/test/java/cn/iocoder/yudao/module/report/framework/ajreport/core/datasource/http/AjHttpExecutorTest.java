package cn.iocoder.yudao.module.report.framework.ajreport.core.datasource.http;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.report.framework.ajreport.config.AjReportProperties;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import com.sun.net.httpserver.HttpsConfigurator;
import com.sun.net.httpserver.HttpsServer;
import org.apache.hc.client5.http.HttpRoute;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManager;
import org.apache.hc.client5.http.protocol.HttpClientContext;
import org.apache.hc.core5.http.HttpHost;
import org.apache.hc.core5.http.message.BasicHttpResponse;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.test.util.ReflectionTestUtils;

import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyStore;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.Collections;
import java.util.Arrays;
import cn.hutool.core.util.StrUtil;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import cn.hutool.core.io.IoUtil;
import com.fasterxml.jackson.core.JacksonException;

import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.*;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceExceptionCode;
import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link AjHttpExecutor} 的单元测试类
 *
 * 不访问外网：在本机回环的随机端口起一个临时 HttpServer；HTTPS 用例另起自签名证书的 HttpsServer
 *
 * @author 芋道源码
 */
public class AjHttpExecutorTest {

    private HttpServer server;
    /**
     * 只在 HTTPS 用例里启动
     */
    private HttpsServer httpsServer;
    private int port;
    private String base;

    private AjReportProperties properties;
    private AjHttpExecutor executor;

    /**
     * 最近一次 /echo 收到的请求
     */
    private final AtomicReference<String> lastMethod = new AtomicReference<>();
    private final AtomicReference<String> lastBody = new AtomicReference<>();
    private final AtomicReference<com.sun.net.httpserver.Headers> lastHeaders = new AtomicReference<>();
    private final AtomicInteger targetHits = new AtomicInteger();
    private final AtomicInteger allHits = new AtomicInteger();

    @BeforeEach
    public void setUp() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 0);
        port = server.getAddress().getPort();
        base = "http://127.0.0.1:" + port;
        server.createContext("/", exchange -> {
            allHits.incrementAndGet();
            String path = exchange.getRequestURI().getPath();
            switch (path) {
                case "/echo":
                    lastMethod.set(exchange.getRequestMethod());
                    lastHeaders.set(exchange.getRequestHeaders());
                    lastBody.set(new String(IoUtil.readBytes(exchange.getRequestBody()), StandardCharsets.UTF_8));
                    respond(exchange, 200, "application/json;charset=UTF-8", ("{\"ok\":true,\"query\":\"" + exchange.getRequestURI().getRawQuery() + "\"}")
                            .getBytes(StandardCharsets.UTF_8));
                    break;
                case "/redirect":
                case "/redirect301":
                case "/redirect303":
                case "/redirect307":
                case "/redirect308":
                    int redirectStatus = path.equals("/redirect") ? 302 : Integer.parseInt(path.substring("/redirect".length()));
                    IoUtil.readBytes(exchange.getRequestBody());
                    exchange.getResponseHeaders().add("Location", base + "/target");
                    respond(exchange, redirectStatus, null, new byte[0]);
                    break;
                case "/target":
                    targetHits.incrementAndGet();
                    lastMethod.set(exchange.getRequestMethod());
                    respond(exchange, 200, "text/plain", ("target-" + exchange.getRequestMethod()).getBytes(StandardCharsets.UTF_8));
                    break;
                case "/gzip":
                    exchange.getResponseHeaders().add("Content-Encoding", "gzip");
                    java.io.ByteArrayOutputStream zipped = new java.io.ByteArrayOutputStream();
                    try (java.util.zip.GZIPOutputStream gzip = new java.util.zip.GZIPOutputStream(zipped)) {
                        gzip.write("{\"zipped\":true}".getBytes(StandardCharsets.UTF_8));
                    }
                    respond(exchange, 200, "application/json", zipped.toByteArray());
                    break;
                case "/status404":
                    respond(exchange, 404, "text/plain", "not\n  found here".getBytes(StandardCharsets.UTF_8));
                    break;
                case "/status500":
                    respond(exchange, 500, "text/plain", StrUtil.repeat('e', 900).getBytes(StandardCharsets.UTF_8));
                    break;
                case "/status204":
                    respond(exchange, 204, null, new byte[0]);
                    break;
                case "/big":
                    respond(exchange, 200, "text/plain", StrUtil.repeat('a', 2000).getBytes(StandardCharsets.UTF_8));
                    break;
                case "/exact":
                    respond(exchange, 200, "text/plain", StrUtil.repeat('a', 1024).getBytes(StandardCharsets.UTF_8));
                    break;
                case "/bigerror": // 非 2xx 且响应体也超限
                    respond(exchange, 500, "text/plain", StrUtil.repeat('a', 2000).getBytes(StandardCharsets.UTF_8));
                    break;
                case "/gbk":
                    respond(exchange, 200, "text/plain; charset=GBK", "中文".getBytes(Charset.forName("GBK")));
                    break;
                case "/slow":
                    try {
                        Thread.sleep(1500);
                    } catch (InterruptedException ignored) {
                        Thread.currentThread().interrupt();
                    }
                    respond(exchange, 200, "text/plain", "late".getBytes(StandardCharsets.UTF_8));
                    break;
                case "/redirect302NoLocation": { // 302 没有 Location，带响应体
                    byte[] moved = "moved-without-location".getBytes(StandardCharsets.UTF_8);
                    IoUtil.readBytes(exchange.getRequestBody());
                    exchange.getResponseHeaders().add("Content-Type", "text/plain");
                    exchange.sendResponseHeaders(302, moved.length);
                    try (OutputStream out = exchange.getResponseBody()) {
                        out.write(moved);
                    }
                    exchange.close();
                    break;
                }
                case "/setcookie":
                    exchange.getResponseHeaders().add("Set-Cookie", "SESSION=aj-secret; Path=/");
                    respond(exchange, 200, "text/plain", "cookie-set".getBytes(StandardCharsets.UTF_8));
                    break;
                case "/setcookieRedirect": // 设置 Cookie 并重定向到 /echo
                    exchange.getResponseHeaders().add("Set-Cookie", "SESSION=aj-redirect; Path=/");
                    exchange.getResponseHeaders().add("Location", base + "/echo");
                    respond(exchange, 302, null, new byte[0]);
                    break;
                // 响应体转换：各种 Content-Type 与正文
                case "/jsonArray":
                    respond(exchange, 200, "application/json", "[{\"a\":1},{\"a\":2}]".getBytes(StandardCharsets.UTF_8));
                    break;
                case "/plusJson":
                    respond(exchange, 200, "application/vnd.api+json", "{\"a\":1}".getBytes(StandardCharsets.UTF_8));
                    break;
                case "/gbkJson":
                    respond(exchange, 200, "application/json;charset=GBK", "{\"a\":\"中文\"}".getBytes(Charset.forName("GBK")));
                    break;
                case "/jsonNumber":
                    respond(exchange, 200, "application/json", "123".getBytes(StandardCharsets.UTF_8));
                    break;
                case "/jsonString":
                    respond(exchange, 200, "application/json", "\"abc\"".getBytes(StandardCharsets.UTF_8));
                    break;
                case "/jsonBoolean":
                    respond(exchange, 200, "application/json", "true".getBytes(StandardCharsets.UTF_8));
                    break;
                case "/jsonNull":
                    respond(exchange, 200, "application/json", "null".getBytes(StandardCharsets.UTF_8));
                    break;
                case "/jsonEmpty":
                    respond(exchange, 200, "application/json", new byte[0]);
                    break;
                case "/badJson":
                    respond(exchange, 200, "application/json", "{\"a\":".getBytes(StandardCharsets.UTF_8));
                    break;
                case "/textJson": // 内容是 JSON，但 Content-Type 是 text/plain
                    respond(exchange, 200, "text/plain", "{\"a\":1}".getBytes(StandardCharsets.UTF_8));
                    break;
                case "/noContentType":
                    respond(exchange, 200, null, "{\"a\":1}".getBytes(StandardCharsets.UTF_8));
                    break;
                case "/textHtmlJson": // 内容是 JSON 数组，但 Content-Type 是 text/html；记下请求头
                    lastHeaders.set(exchange.getRequestHeaders());
                    respond(exchange, 200, "text/html;charset=UTF-8", "[{\"a\":\"中\"},{\"a\":2}]".getBytes(StandardCharsets.UTF_8));
                    break;
                case "/loginPage": // 登录页
                    respond(exchange, 200, "text/html", "<html><body>login</body></html>".getBytes(StandardCharsets.UTF_8));
                    break;
                case "/noContentTypeEmpty":
                    respond(exchange, 200, null, new byte[0]);
                    break;
                case "/yaml": // 宿主有 YAML 转换器，源没有：不读
                    respond(exchange, 200, "application/yaml", "a: 1".getBytes(StandardCharsets.UTF_8));
                    break;
                case "/bigJson": // 超过上限的 JSON
                    respond(exchange, 200, "application/json", ("[\"" + StrUtil.repeat('a', 2000) + "\"]").getBytes(StandardCharsets.UTF_8));
                    break;
                case "/chunkedPaddedJson": // 分块：先发完整的 JSON，再分块发 4000 个空白，Jackson 读完根节点就不再读
                case "/chunkedSmallJson": { // 同上，空白共 500 个，不超限
                    exchange.getResponseHeaders().add("Content-Type", "application/json");
                    exchange.sendResponseHeaders(200, 0);
                    try (OutputStream out = exchange.getResponseBody()) {
                        out.write("{\"a\":1}".getBytes(StandardCharsets.UTF_8));
                        out.flush();
                        int padding = path.equals("/chunkedPaddedJson") ? 1000 : 125;
                        for (int i = 0; i < 4; i++) {
                            out.write(StrUtil.repeat(' ', padding).getBytes(StandardCharsets.UTF_8));
                            out.flush();
                        }
                    }
                    exchange.close();
                    break;
                }
                case "/gzipBig": { // 压缩后很小、解压后超过上限的 JSON
                    exchange.getResponseHeaders().add("Content-Encoding", "gzip");
                    java.io.ByteArrayOutputStream bigZipped = new java.io.ByteArrayOutputStream();
                    try (java.util.zip.GZIPOutputStream gzip = new java.util.zip.GZIPOutputStream(bigZipped)) {
                        gzip.write(("{\"a\":1}" + StrUtil.repeat(' ', 4000)).getBytes(StandardCharsets.UTF_8));
                    }
                    respond(exchange, 200, "application/json", bigZipped.toByteArray());
                    break;
                }
                case "/keepAliveHeader": // 响应头 Keep-Alive 带 timeout
                    exchange.getResponseHeaders().add("Keep-Alive", "timeout=1, max=100");
                    respond(exchange, 200, "text/plain", "ok".getBytes(StandardCharsets.UTF_8));
                    break;
                default:
                    respond(exchange, 404, "text/plain", "no".getBytes(StandardCharsets.UTF_8));
            }
        });
        server.start();
        properties = new AjReportProperties();
        properties.getHttp().setMaxResponseBytes(1024);
        rebuild();
    }

    private void rebuild() {
        if (executor != null) {
            executor.destroy();
        }
        executor = new AjHttpExecutor(properties);
    }

    private PoolingHttpClientConnectionManager connectionManager() {
        return (PoolingHttpClientConnectionManager) ReflectionTestUtils.getField(executor, "connectionManager");
    }

    /**
     * 请求结束后没有占用中的连接：响应已关闭，连接归还或已关闭
     */
    private void assertNoLeasedConnection() {
        assertEquals(0, connectionManager().getTotalStats().getLeased());
    }

    @AfterEach
    public void tearDown() {
        executor.destroy();
        server.stop(0);
        if (httpsServer != null) {
            httpsServer.stop(0);
        }
    }

    /**
     * /echo 的响应体转换后的 Map
     */
    private static Map<String, Object> echoResult(String query) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("ok", true);
        result.put("query", query);
        return result;
    }

    private static void respond(HttpExchange exchange, int status, String contentType, byte[] body) throws IOException {
        if (contentType != null) {
            exchange.getResponseHeaders().add("Content-Type", contentType);
        }
        exchange.sendResponseHeaders(status, status == 204 || (status >= 300 && status < 400) ? -1 : body.length);
        if (body.length > 0 && status != 204) {
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(body);
            }
        }
        exchange.close();
    }

    // ========== 正常请求 ==========

    @Test
    public void testGet_success() {
        // 准备参数：自定义 X-Token 与 User-Agent 请求头
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("X-Token", "t-123");
        headers.put("User-Agent", "aj-test");

        // 调用：GET 请求，另传请求体（应被忽略）
        Object result = executor.execute(base + "/echo?a=1&b=%E4%B8%AD", "GET", headers, "ignored-body");
        // 断言
        // application/json 的响应体同 RestTemplate.exchange(..., Object.class)，由 Jackson 转成 Map
        assertEquals(echoResult("a=1&b=%E4%B8%AD"), result);
        assertEquals("GET", lastMethod.get());
        assertEquals("t-123", lastHeaders.get().getFirst("X-Token"));
        assertEquals("aj-test", lastHeaders.get().getFirst("User-Agent"));
        assertEquals("", lastBody.get(), "GET 不发送请求体");
    }

    @Test
    public void testDefaultHeaders_sameAsAj() {
        // 调用：不带任何请求头
        executor.execute(base + "/echo", "GET", null, null);
        // 断言：服务端收到的默认请求头与 AJ-Report 一致，且没有 Cookie
        assertEquals(AjHttpExecutor.DEFAULT_USER_AGENT, lastHeaders.get().getFirst("User-Agent"));
        assertEquals("gzip,deflate", lastHeaders.get().getFirst("Accept-Encoding"));
        assertEquals("zh-CN", lastHeaders.get().getFirst("Accept-Language"));
        assertEquals("application/json, application/*+json", lastHeaders.get().getFirst("Accept"));
        assertNull(lastHeaders.get().getFirst("Cookie"));
    }

    @Test
    public void testGzipResponse_decompressed() {
        // gzip 响应被解压并转成 Map
        assertEquals(Collections.singletonMap("zipped", true), executor.execute(base + "/gzip", "GET", null, null));
    }

    @Test
    public void testPost_bodyAndDefaultContentType() {
        // 调用：POST 带 JSON 文本请求体，不指定 Content-Type
        Object result = executor.execute(base + "/echo", "POST", null, "{\"name\":\"张三\"}");
        // 断言：响应转换结果、请求方式、请求体
        assertEquals(echoResult("null"), result);
        assertEquals("POST", lastMethod.get());
        assertEquals("{\"name\":\"张三\"}", lastBody.get());
        // 同 AJ-Report 的 RestTemplate + StringHttpMessageConverter(UTF-8)
        assertEquals("text/plain;charset=UTF-8", lastHeaders.get().getFirst("Content-Type"));
    }

    @Test
    public void testPost_customContentTypeAndHeaders() {
        // 准备参数：自定义 Content-Type（键名小写）和 Authorization
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("content-type", "text/plain;charset=UTF-8");
        headers.put("Authorization", "Bearer abc");

        // 调用：请求方式写成小写 post
        executor.execute(base + "/echo", "post", headers, "hello");
        // 断言：请求方式、请求体与请求头
        assertEquals("POST", lastMethod.get()); // 请求方式不区分大小写
        assertEquals("hello", lastBody.get());
        assertTrue(lastHeaders.get().getFirst("Content-Type").startsWith("text/plain"), lastHeaders.get().getFirst("Content-Type"));
        assertEquals("Bearer abc", lastHeaders.get().getFirst("Authorization"));
        // Content-Type 由请求体携带，只出现一次
        assertEquals(1, lastHeaders.get().get("Content-Type").size());
    }

    @Test
    public void testPost_nullBody_sendsEmpty() {
        // 调用：POST 不带请求体
        executor.execute(base + "/echo", "POST", null, null);
        // 断言：发送空请求体
        assertEquals("", lastBody.get());
    }

    @Test
    public void testOtherMethods_bodyOnlyForPostPutPatch() {
        // 调用
        executor.execute(base + "/echo", "PUT", null, "p");
        // 断言：PUT 带请求体
        assertEquals("PUT", lastMethod.get());
        assertEquals("p", lastBody.get());

        // 调用
        executor.execute(base + "/echo", "PATCH", null, "q");
        // 断言：PATCH 带请求体
        assertEquals("PATCH", lastMethod.get());
        assertEquals("q", lastBody.get());

        // DELETE、OPTIONS、TRACE、HEAD 不带请求体（源的 DELETE 带请求体，已确认保持不带）
        executor.execute(base + "/echo", " delete ", null, "ignored");
        assertEquals("DELETE", lastMethod.get());
        assertEquals("", lastBody.get());
        for (String method : new String[]{"OPTIONS", "TRACE", "HEAD"}) {
            executor.execute(base + "/echo", method, null, "ignored");
            assertEquals(method, lastMethod.get());
            assertEquals("", lastBody.get());
        }
    }

    @Test
    public void testBodyMethods_blankOrNullContentType_usesDefault() {
        // 空白、null 的 Content-Type 同没有设置：POST、PUT、PATCH 都按默认 text/plain;charset=UTF-8 发送，不抛 NPE
        for (String method : new String[]{"POST", "PUT", "PATCH"}) {
            for (String contentType : new String[]{"", "   ", null}) {
                // 准备参数：Content-Type 为空串、空白或 null
                Map<String, String> headers = new LinkedHashMap<>();
                headers.put("Content-Type", contentType);

                // 调用
                Object result = executor.execute(base + "/echo", method, headers, "中文");
                // 断言：按默认 text/plain;charset=UTF-8 发送，Content-Type 只出现一次
                assertEquals(echoResult("null"), result, method + " [" + contentType + "]");
                assertEquals(method, lastMethod.get());
                assertEquals("中文", lastBody.get());
                assertEquals("text/plain;charset=UTF-8", lastHeaders.get().getFirst("Content-Type"));
                assertEquals(1, lastHeaders.get().get("Content-Type").size());
            }
        }
    }

    @Test
    public void testHeaders_nullValueAndBlankName() {
        // 准备参数
        // null 值按空串发送；null、空、空白名称的请求头跳过，不抛异常
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put(null, "a");
        headers.put("", "b");
        headers.put("  ", "c");
        headers.put("X-Null", null);
        headers.put("X-Token", "t");
        for (String method : new String[]{"GET", "POST", "PUT", "PATCH", "DELETE"}) {
            // 调用
            executor.execute(base + "/echo", method, headers, "x");
            // 断言：null 值按空串发送，名称为空的请求头被跳过
            assertEquals(method, lastMethod.get());
            assertEquals("", lastHeaders.get().getFirst("X-Null"));
            assertEquals("t", lastHeaders.get().getFirst("X-Token"));
            assertFalse(lastHeaders.get().containsValue(Collections.singletonList("a")));
            assertFalse(lastHeaders.get().containsValue(Collections.singletonList("b")));
            assertFalse(lastHeaders.get().containsValue(Collections.singletonList("c")));
        }
    }

    @Test
    public void testResponse_emptyAndCharset() {
        // 没有响应体为 null（源的 executeHttp 再转成一个空对象）
        assertNull(executor.execute(base + "/status204", "GET", null, null));
        assertNull(executor.execute(base + "/jsonEmpty", "GET", null, null));
        assertNull(executor.execute(base + "/noContentTypeEmpty", "GET", null, null));
        // 按 Content-Type 的字符集解码：JSON 由 Jackson 解码，指定 String 时由 StringHttpMessageConverter 解码
        assertEquals(Collections.singletonMap("a", "中文"), executor.execute(base + "/gbkJson", "GET", null, null));
        assertEquals("中文", executor.execute(base + "/gbk", "GET", null, null, String.class));
    }

    @Test
    public void testResponse_jsonByContentType_likeRestTemplateObject() {
        // 同源 restTemplate.exchange(..., Object.class)：application/json、application/*+json 由 Jackson 转换
        assertEquals(Arrays.asList(Collections.singletonMap("a", 1), Collections.singletonMap("a", 2)),
                executor.execute(base + "/jsonArray", "GET", null, null));
        assertEquals(Collections.singletonMap("a", 1), executor.execute(base + "/plusJson", "GET", null, null));
        // 标量原样，JSON 的 null 为 null
        assertEquals(123, executor.execute(base + "/jsonNumber", "GET", null, null));
        assertEquals("abc", executor.execute(base + "/jsonString", "GET", null, null));
        assertEquals(true, executor.execute(base + "/jsonBoolean", "GET", null, null));
        assertNull(executor.execute(base + "/jsonNull", "GET", null, null));
        // 同源 Elasticsearch SQL 按 JSONObject 接收
        assertEquals(1, executor.execute(base + "/plusJson", "GET", null, null, JSONObject.class).getIntValue("a"));
    }

    @Test
    public void testResponse_stringType_readsAnyContentType() {
        // 调用：按 String 接收（HTTP 数据集的请求头 Accept 含 text 时这样取），text/plain、没有 Content-Type 的 JSON 内容原样返回
        assertEquals("{\"a\":1}", executor.execute(base + "/textJson", "GET", null, null, String.class));
        assertEquals("{\"a\":1}", executor.execute(base + "/noContentType", "GET", null, null, String.class));
    }

    @Test
    public void testAcceptsText() {
        // 有 q 大于 0 的 text 类型才允许，请求头名称不区分大小写
        assertTrue(AjHttpExecutor.acceptsText(Collections.singletonMap("Accept", "text/html")));
        assertTrue(AjHttpExecutor.acceptsText(Collections.singletonMap("accept", "TEXT/PLAIN; charset=UTF-8")));
        assertTrue(AjHttpExecutor.acceptsText(Collections.singletonMap("Accept", "application/json, text/plain;q=0.5, */*")));
        assertTrue(AjHttpExecutor.acceptsText(Collections.singletonMap("Accept", "text/*")));
        // 没有 Accept、非 text 类型、*/*、名称或子类型里含 text 的、q=0 的都不允许
        assertFalse(AjHttpExecutor.acceptsText(null));
        assertFalse(AjHttpExecutor.acceptsText(Collections.emptyMap()));
        assertFalse(AjHttpExecutor.acceptsText(Collections.singletonMap("Accept", "")));
        assertFalse(AjHttpExecutor.acceptsText(Collections.singletonMap("X-Accept", "text/html")));
        assertFalse(AjHttpExecutor.acceptsText(Collections.singletonMap("Accept", "application/json")));
        assertFalse(AjHttpExecutor.acceptsText(Collections.singletonMap("Accept", "*/*")));
        assertFalse(AjHttpExecutor.acceptsText(Collections.singletonMap("Accept", "application/x-text")));
        assertFalse(AjHttpExecutor.acceptsText(Collections.singletonMap("Accept", "textual/html")));
        assertFalse(AjHttpExecutor.acceptsText(Collections.singletonMap("Accept", "text/html;q=0")));
        assertFalse(AjHttpExecutor.acceptsText(Collections.singletonMap("Accept", "text/html;q=0.0, application/json")));
        // Accept 不合法同没有设置
        assertFalse(AjHttpExecutor.acceptsText(Collections.singletonMap("Accept", "text")));
        assertFalse(AjHttpExecutor.acceptsText(Collections.singletonMap("Accept", "text/html;q=abc")));
    }

    @Test
    public void testAcceptText_textHtmlJson_readAsStringWithSameHeaders() {
        // 准备参数：数据集取数、数据源测试连接用的同一份请求头
        Map<String, String> headers = Collections.singletonMap("Accept", "text/html");
        assertTrue(AjHttpExecutor.acceptsText(headers));

        // 调用：允许文本时按 String 接收
        String textHtml = executor.execute(base + "/textHtmlJson", "GET", headers, null, String.class);
        // 断言：text/html 返回的 JSON 原样取到（UTF-8 解码），Accept 原样发出
        assertEquals("[{\"a\":\"中\"},{\"a\":2}]", textHtml);
        assertEquals("text/html", lastHeaders.get().getFirst("Accept"));

        // 调用：登录页按 String 接收
        String loginPage = executor.execute(base + "/loginPage", "GET", headers, null, String.class);
        // 断言：也能读到（是否 JSON 由数据集解析判断）
        assertEquals("<html><body>login</body></html>", loginPage);

        // 调用，并断言异常：同一接口不允许文本时（同源按 Object 接收）无法转换
        assertServiceExceptionCode(() -> executor.execute(base + "/textHtmlJson", "GET", null, null), AJ_DATA_SOURCE_CONNECTION_FAILED);
    }

    @Test
    public void testResponse_notJsonContentType_failsLikeRestTemplate() {
        // 同源：只有 Jackson 能读 Object；text/plain（即使内容是 JSON）、没有 Content-Type 但有内容、源没有的 YAML 都无法转换
        // 准备参数：请求路径，以及错误信息中应出现的响应 Content-Type
        String[][] cases = {
                {"/textJson", "text/plain"},
                {"/noContentType", "application/octet-stream"},
                {"/yaml", "application/yaml"},
                {"/redirect302NoLocation", "text/plain"},
        };
        for (String[] item : cases) {
            // 调用，并断言异常：无法转换，错误信息不带请求地址
            ServiceException ex = assertServiceExceptionCode(() -> executor.execute(base + item[0], "GET", null, null), AJ_DATA_SOURCE_CONNECTION_FAILED);
            assertTrue(ex.getMessage().contains("no suitable HttpMessageConverter found for response type [class java.lang.Object]"
                    + " and content type [" + item[1] + "]"), ex.getMessage());
            assertFalse(ex.getMessage().contains("127.0.0.1"), "错误信息不带地址：" + ex.getMessage());
        }
        // Elasticsearch SQL 的 JSONObject：JSON 数组无法转换
        ServiceException ex = assertServiceExceptionCode(() -> executor.execute(base + "/jsonArray", "GET", null, null, JSONObject.class), AJ_DATA_SOURCE_CONNECTION_FAILED);
        assertTrue(ex.getMessage().contains("Error while extracting response for type [" + JSONObject.class + "]"), ex.getMessage());
    }

    @Test
    public void testResponse_badJson_failsWithCause() {
        // 调用，并断言异常：JSON 不完整
        ServiceException ex = assertServiceExceptionCode(() -> executor.execute(base + "/badJson", "GET", null, null), AJ_DATA_SOURCE_CONNECTION_FAILED);
        // RestTemplate 的信息附上 Jackson 的原因（同 Spring 5 的 nested exception）
        assertTrue(ex.getMessage().contains("Error while extracting response for type [class java.lang.Object] and content type [application/json]"),
                ex.getMessage());
        assertTrue(ex.getMessage().contains("Unexpected end-of-input"), ex.getMessage());
    }

    @Test
    public void testResponse_exactlyAtLimit() {
        // 响应体恰好等于上限 1024 字节，不报错
        assertEquals(1024, executor.execute(base + "/exact", "GET", null, null, String.class).length());
    }

    // ========== 失败 ==========

    @Test
    public void testNon2xx_throws() {
        // 调用，并断言异常
        // 同 Spring 5 的格式「状态码 状态描述: "响应体"」，空白被压缩；不带请求地址（Spring 6 的信息带地址）
        ServiceException ex = assertServiceExceptionCode(() -> executor.execute(base + "/status404", "GET", null, null), AJ_DATA_SOURCE_CONNECTION_FAILED);
        assertTrue(ex.getMessage().endsWith("404 Not Found: \"not found here\""), ex.getMessage());
        assertFalse(ex.getMessage().contains("127.0.0.1"), ex.getMessage());

        // 调用，并断言异常：500 且响应体很长，错误信息被截断
        ServiceException ex500 = assertServiceExceptionCode(() -> executor.execute(base + "/status500", "GET", null, null), AJ_DATA_SOURCE_CONNECTION_FAILED);
        assertTrue(ex500.getMessage().contains("500 Internal Server Error: \"eee"), ex500.getMessage());
        assertTrue(ex500.getMessage().length() < 400, "错误体被截断：" + ex500.getMessage().length());
    }

    @Test
    public void testRedirect_getFollowedLikeHttpClient4() {
        // GET 对 301、302、303、307、308 都跟随到目标地址
        for (String path : new String[]{"/redirect", "/redirect301", "/redirect303", "/redirect307", "/redirect308"}) {
            assertEquals("target-GET", executor.execute(base + path, "GET", null, null, String.class), path);
        }
        // 断言：目标地址共被访问 5 次
        assertEquals(5, targetHits.get());
    }

    @Test
    public void testRedirect_postOnlyFollows303AsGet() {
        // 303：改为 GET 跟随
        assertEquals("target-GET", executor.execute(base + "/redirect303", "POST", null, "x", String.class));
        assertEquals(1, targetHits.get());
        // 301、302、307、308：POST 不跟随，按普通响应返回空内容（null），不报错（RestTemplate 只把 4xx、5xx 当错误）
        for (String path : new String[]{"/redirect", "/redirect301", "/redirect307", "/redirect308"}) {
            assertNull(executor.execute(base + path, "POST", null, "x"), path);
        }
        // 断言：未跟随的请求没有再访问目标地址
        assertEquals(1, targetHits.get());
    }

    @Test
    public void testRetry_ioExceptionRetriedTwiceIncludingPost() throws Exception {
        // 服务端收到请求后直接断开，客户端得到 NoHttpResponseException（IO 异常），同源重试 2 次，共 3 次
        // 准备参数：本地 ServerSocket，收到请求后直接断开，统计接受的连接数
        AtomicInteger accepted = new AtomicInteger();
        try (ServerSocket socket = new ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))) {
            Thread acceptor = new Thread(() -> {
                while (!socket.isClosed()) {
                    try (java.net.Socket client = socket.accept()) {
                        accepted.incrementAndGet();
                        client.getInputStream().read(new byte[1024]);
                    } catch (IOException ignored) {
                        // 关闭时退出
                    }
                }
            });
            acceptor.setDaemon(true);
            acceptor.start();
            String url = "http://127.0.0.1:" + socket.getLocalPort() + "/x";

            // 调用，并断言异常：POST 也重试 2 次
            assertServiceExceptionCode(() -> executor.execute(url, "POST", null, "x"), AJ_DATA_SOURCE_CONNECTION_FAILED);
            // 断言：共接受 3 次连接
            assertEquals(3, accepted.get());

            // 准备参数：重试次数设为 0，重建执行器
            properties.getHttp().setRetryTimes(0);
            rebuild();
            accepted.set(0);

            // 调用，并断言异常：不重试
            assertServiceExceptionCode(() -> executor.execute(url, "GET", null, null), AJ_DATA_SOURCE_CONNECTION_FAILED);
            // 断言：只接受 1 次连接
            assertEquals(1, accepted.get());
        }
    }

    @Test
    public void testResponseSize_unlimitedByDefault() {
        // 准备参数：使用默认配置（不限制响应大小）
        properties = new AjReportProperties();
        assertEquals(0, properties.getHttp().getMaxResponseBytes());
        rebuild();

        // 调用：2000 字节的响应正常返回
        int length = executor.execute(base + "/big", "GET", null, null, String.class).length();
        // 断言
        assertEquals(2000, length);
    }

    @Test
    public void testResponseTooLarge() {
        // 调用，并断言异常：响应超过上限 1024
        ServiceException ex = assertServiceExceptionCode(() -> executor.execute(base + "/big", "GET", null, null, String.class), AJ_HTTP_RESPONSE_TOO_LARGE);
        // 断言：错误信息含上限值
        assertTrue(ex.getMessage().contains("1024"), ex.getMessage());
        // Jackson 转换中、无法转换（RestTemplate 读出响应体放进异常）、非 2xx（错误处理读响应体）同样受限
        assertServiceExceptionCode(() -> executor.execute(base + "/bigJson", "GET", null, null), AJ_HTTP_RESPONSE_TOO_LARGE);
        assertServiceExceptionCode(() -> executor.execute(base + "/big", "GET", null, null), AJ_HTTP_RESPONSE_TOO_LARGE);
        assertServiceExceptionCode(() -> executor.execute(base + "/bigerror", "GET", null, null), AJ_HTTP_RESPONSE_TOO_LARGE);
        assertNoLeasedConnection();
        // 超限后连接池仍可用
        assertEquals(1024, executor.execute(base + "/exact", "GET", null, null, String.class).length());
        assertNoLeasedConnection();
    }

    @Test
    public void testResponseTooLarge_chunkedJsonCountsWholeBody() {
        // 调用，并断言异常
        // Jackson 读完 {"a":1} 就停，剩余空白原本在关闭响应时才读掉：按完整响应体计算，超限报错，超限的连接关闭不复用
        assertServiceExceptionCode(() -> executor.execute(base + "/chunkedPaddedJson", "GET", null, null), AJ_HTTP_RESPONSE_TOO_LARGE);
        assertNoLeasedConnection();
        assertEquals(0, connectionManager().getTotalStats().getAvailable());
        // 不超限的分块响应正常转换，连接归还连接池
        assertEquals(Collections.singletonMap("a", 1), executor.execute(base + "/chunkedSmallJson", "GET", null, null));
        assertNoLeasedConnection();
        assertEquals(1, connectionManager().getTotalStats().getAvailable());
    }

    @Test
    public void testResponseTooLarge_gzipCountsDecompressedBody() {
        // 调用，并断言异常
        // 按解压之后的大小计算
        assertServiceExceptionCode(() -> executor.execute(base + "/gzipBig", "GET", null, null), AJ_HTTP_RESPONSE_TOO_LARGE);
        assertNoLeasedConnection();
        // 不超限的压缩响应正常解压、转换，连接归还连接池
        assertEquals(Collections.singletonMap("zipped", true), executor.execute(base + "/gzip", "GET", null, null));
        assertNoLeasedConnection();
        assertEquals(1, connectionManager().getTotalStats().getAvailable());
    }

    // ========== 长连接保持时间 ==========

    @Test
    public void testKeepAliveStrategy_priorityLikeAj() {
        // 准备参数：目标主机 API.Example.com 配置 5 秒，路由主机写成 api.example.COM
        AjReportProperties.Http http = new AjReportProperties.Http();
        http.getKeepAliveTargetHost().put("API.Example.com", 5);
        AjHttpExecutor.AjKeepAliveStrategy strategy = new AjHttpExecutor.AjKeepAliveStrategy(http);
        HttpClientContext context = HttpClientContext.create();
        context.setRoute(new HttpRoute(new HttpHost("http", "api.example.COM", 80)));
        // 准备参数：1. 响应头 Keep-Alive 的 timeout 优先（参数名不区分大小写）；不合法时跳过
        BasicHttpResponse withTimeout = new BasicHttpResponse(200);
        withTimeout.addHeader("Keep-Alive", "max=100, Timeout=7");

        // 调用：按优先级逐条验证
        long seconds = strategy.getKeepAliveDuration(withTimeout, context).toSeconds();
        // 断言
        assertEquals(7, seconds);

        // 准备参数
        BasicHttpResponse invalidTimeout = new BasicHttpResponse(200);
        invalidTimeout.addHeader("Keep-Alive", "timeout=abc");

        // 调用
        long seconds2 = strategy.getKeepAliveDuration(invalidTimeout, context).toSeconds();
        // 2. 目标主机的配置，主机名不区分大小写
        long seconds3 = strategy.getKeepAliveDuration(new BasicHttpResponse(200), context).toSeconds();
        // 断言
        assertEquals(5, seconds2);
        assertEquals(5, seconds3);

        // 准备参数：3. 其他主机、没有路由时用默认 60 秒
        HttpClientContext otherContext = HttpClientContext.create();
        otherContext.setRoute(new HttpRoute(new HttpHost("http", "other.example.com", 80)));

        // 调用
        long seconds4 = strategy.getKeepAliveDuration(new BasicHttpResponse(200), otherContext).toSeconds();
        long seconds5 = strategy.getKeepAliveDuration(new BasicHttpResponse(200), HttpClientContext.create()).toSeconds();
        // 断言
        assertEquals(60, seconds4);
        assertEquals(60, seconds5);
    }

    @Test
    public void testKeepAlive_appliedToPooledConnections() throws InterruptedException {
        // 分三段验证连接保持时间
        // 1. 默认 60 秒：1.5 秒后连接仍在池里
        executor.execute(base + "/echo", "GET", null, null);
        Thread.sleep(1500);
        connectionManager().closeExpired();
        assertEquals(1, connectionManager().getTotalStats().getAvailable());

        // 2. 目标主机配置 1 秒：到期后关闭
        properties.getHttp().getKeepAliveTargetHost().put("127.0.0.1", 1);
        rebuild();
        executor.execute(base + "/echo", "GET", null, null);
        assertEquals(1, connectionManager().getTotalStats().getAvailable());
        Thread.sleep(1500);
        connectionManager().closeExpired();
        assertEquals(0, connectionManager().getTotalStats().getAvailable());

        // 3. 响应头 timeout=1 优先于目标主机配置的 60 秒
        properties.getHttp().getKeepAliveTargetHost().put("127.0.0.1", 60);
        rebuild();
        executor.execute(base + "/keepAliveHeader", "GET", null, null, String.class);
        assertEquals(1, connectionManager().getTotalStats().getAvailable());
        Thread.sleep(1500);
        connectionManager().closeExpired();
        assertEquals(0, connectionManager().getTotalStats().getAvailable());
    }

    @Test
    public void testInvalidUrl_rejected() {
        // 调用，并断言异常：地址为 null、空白、不是完整 URL
        assertServiceExceptionCode(() -> executor.execute(null, "GET", null, null), AJ_PARAM_REQUIRED);
        assertServiceExceptionCode(() -> executor.execute(" ", "GET", null, null), AJ_PARAM_REQUIRED);
        assertServiceExceptionCode(() -> executor.execute("/echo", "GET", null, null), AJ_DATA_SOURCE_CONFIG_INVALID);
        // 断言：请求没有发出
        assertEquals(0, allHits.get());
    }

    @Test
    public void testUrl_illegalCharsEncodedLikeRestTemplate() {
        // 未编码的空格、中文由执行器编码；已编码的 %XX 保持不变
        assertEquals(echoResult("q=%E4%B8%AD%20%E6%96%87&r=%E4%B8%AD&s=100%25"),
                executor.execute(base + "/echo?q=中 文&r=%E4%B8%AD&s=100%", "GET", null, null));
        assertEquals("http://h/a%20b?x=%22y%22", AjHttpExecutor.encodeIllegalChars("http://h/a b?x=\"y\""));
        assertEquals("http://h/%F0%9F%98%80", AjHttpExecutor.encodeIllegalChars("http://h/😀"));
        assertEquals("http://h/x?a=1&b=2", AjHttpExecutor.encodeIllegalChars("http://h/x?a=1&b=2"));
        // % 后面是全角数字：不是合法的 %XX，% 编码为 %25，全角数字按 UTF-8 编码
        assertEquals("http://h/%25%EF%BC%90%EF%BC%91", AjHttpExecutor.encodeIllegalChars("http://h/%０１"));
    }

    @Test
    public void testMethodNotAllowed() {
        // 同 Spring HttpMethod.valueOf：只认 GET、HEAD、POST、PUT、PATCH、DELETE、OPTIONS、TRACE
        // 调用，并断言异常：不支持的请求方式
        for (String method : new String[]{"CONNECT", "FOO", "", null, "GET POST"}) {
            assertServiceExceptionCode(() -> executor.execute(base + "/echo", method, null, null), AJ_DATA_SOURCE_CONFIG_INVALID);
        }
        // 断言：请求没有发出
        assertEquals(0, allHits.get());
    }

    @Test
    public void testInvalidContentType_rejectedBeforeRequest() {
        // 调用，并断言异常：Content-Type 的字符集非法，请求发出前就被拒绝
        assertServiceExceptionCode(() -> executor.execute(base + "/echo", "POST", Collections.singletonMap("Content-Type", "a;charset=nope-x"), "x"), AJ_DATA_SOURCE_CONFIG_INVALID);
        // 断言：请求没有发出
        assertEquals(0, allHits.get());
    }

    @Test
    public void testConnectionRefused() throws IOException {
        // 准备参数：取一个已关闭的本地端口
        int closedPort;
        try (ServerSocket socket = new ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))) {
            closedPort = socket.getLocalPort();
        }

        // 调用，并断言异常：连接被拒绝
        ServiceException ex = assertServiceExceptionCode(() -> executor.execute("http://127.0.0.1:" + closedPort + "/x?token=secret", "GET", null, null), AJ_DATA_SOURCE_CONNECTION_FAILED);
        // 只取 IO 异常本身的信息，不带 RestTemplate 信息里的地址（可能有令牌）
        assertFalse(ex.getMessage().contains("secret"), ex.getMessage());
        assertFalse(ex.getMessage().contains("I/O error on GET request"), ex.getMessage());
    }

    @Test
    public void testReadTimeout() {
        // 准备参数：读取超时设为 300 毫秒，重建执行器
        properties.getHttp().setReadTimeoutMs(300);
        rebuild();

        // 调用，并断言异常：/slow 响应超时
        assertServiceExceptionCode(() -> executor.execute(base + "/slow", "GET", null, null), AJ_DATA_SOURCE_CONNECTION_FAILED);
        // 断言
        assertEquals(1, allHits.get(), "读取超时不重试");
    }

    @Test
    public void testNon2xx_notRetried() {
        // 调用，并断言异常
        // 同 HttpClient 4：不按状态码重试，4xx、5xx 各只请求一次
        assertServiceExceptionCode(() -> executor.execute(base + "/status404", "GET", null, null), AJ_DATA_SOURCE_CONNECTION_FAILED);
        assertEquals(1, allHits.get());
        assertServiceExceptionCode(() -> executor.execute(base + "/status500", "POST", null, "x"), AJ_DATA_SOURCE_CONNECTION_FAILED);
        assertEquals(2, allHits.get());
    }

    @Test
    public void testRetry_recoversOnSecondAttempt() throws Exception {
        // 第一次连接收到请求后直接断开（IO 异常），第二次正常响应：重试后成功
        // 准备参数：本地 ServerSocket，第一次连接直接断开，第二次起返回 200
        AtomicInteger accepted = new AtomicInteger();
        try (ServerSocket socket = new ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))) {
            Thread acceptor = new Thread(() -> {
                while (!socket.isClosed()) {
                    try (java.net.Socket client = socket.accept()) {
                        int n = accepted.incrementAndGet();
                        client.getInputStream().read(new byte[4096]);
                        if (n >= 2) {
                            client.getOutputStream().write(("HTTP/1.1 200 OK\r\nContent-Type: text/plain\r\nContent-Length: 9\r\n"
                                    + "Connection: close\r\n\r\nrecovered").getBytes(StandardCharsets.US_ASCII));
                            client.getOutputStream().flush();
                        }
                    } catch (IOException ignored) {
                        // 关闭时退出
                    }
                }
            });
            acceptor.setDaemon(true);
            acceptor.start();
            String url = "http://127.0.0.1:" + socket.getLocalPort() + "/x";

            // 调用
            String result = executor.execute(url, "POST", null, "x", String.class);
            // 断言：重试后成功
            assertEquals("recovered", result);
            // 断言：共接受 2 次连接
            assertEquals(2, accepted.get());
        }
    }

    @Test
    public void testRetryStrategy_sameAsDefaultHttpRequestRetryHandler() {
        // 准备参数：最多重试 2 次的策略，一个已发送的 POST 请求
        AjHttpExecutor.AjRetryStrategy strategy = new AjHttpExecutor.AjRetryStrategy(2);
        org.apache.hc.core5.http.HttpRequest request = new org.apache.hc.client5.http.classic.methods.HttpPost("http://127.0.0.1/x");
        // 不重试：连接被拒、域名解析失败、SSL 异常、超时（InterruptedIOException 及其子类）
        IOException[] nonRetriable = {
                new java.net.ConnectException("refused"),
                new java.net.UnknownHostException("no.such.host"),
                new javax.net.ssl.SSLException("ssl"),
                new javax.net.ssl.SSLHandshakeException("handshake"),
                new java.io.InterruptedIOException("interrupted"),
                new java.net.SocketTimeoutException("timeout"),
                new org.apache.hc.client5.http.ConnectTimeoutException("connect timeout"),
        };
        for (IOException ex : nonRetriable) {
            assertFalse(strategy.retryRequest(request, ex, 1, null), ex.getClass().getName());
        }
        // 其他 IO 异常重试，含已发送的 POST；第 3 次执行后不再重试
        IOException[] retriable = {
                new IOException("reset"),
                new java.net.SocketException("Connection reset"),
                new org.apache.hc.core5.http.NoHttpResponseException("no response"),
        };
        for (IOException ex : retriable) {
            assertTrue(strategy.retryRequest(request, ex, 1, null), ex.getClass().getName());
            assertTrue(strategy.retryRequest(request, ex, 2, null), ex.getClass().getName());
            assertFalse(strategy.retryRequest(request, ex, 3, null), ex.getClass().getName());
        }
        // 断言：重试次数为 0 时不重试
        assertFalse(new AjHttpExecutor.AjRetryStrategy(0).retryRequest(request, new IOException("reset"), 1, null));
        // 不按响应重试
        org.apache.hc.core5.http.message.BasicHttpResponse response = new org.apache.hc.core5.http.message.BasicHttpResponse(503);
        assertFalse(strategy.retryRequest(response, 1, null));
        assertEquals(0, strategy.getRetryInterval(response, 1, null).toMilliseconds());
    }

    @Test
    public void testRedirect_302WithoutLocation_returnsBody() {
        // 同 HttpClient 4.5：302 没有 Location 不跟随，按普通响应返回
        assertEquals("moved-without-location", executor.execute(base + "/redirect302NoLocation", "GET", null, null, String.class));
        assertEquals("moved-without-location", executor.execute(base + "/redirect302NoLocation", "POST", null, "x", String.class));
        // 断言：两次请求都已发出，且没有跟随到目标地址
        assertEquals(2, allHits.get());
        assertEquals(0, targetHits.get());
    }

    @Test
    public void testRedirect_headPutPatchDelete() {
        // HEAD 同 GET：跟随 301、302、307、308、303，跟随后仍为 HEAD
        for (String path : new String[]{"/redirect", "/redirect301", "/redirect303", "/redirect307", "/redirect308"}) {
            assertNull(executor.execute(base + path, "HEAD", null, null, String.class), path);
            assertEquals("HEAD", lastMethod.get(), path);
        }
        assertEquals(5, targetHits.get());
        // PUT、PATCH、DELETE：只有 303 改为 GET 跟随，其他 3xx 按普通响应返回
        for (String method : new String[]{"PUT", "PATCH", "DELETE"}) {
            targetHits.set(0);
            assertEquals("target-GET", executor.execute(base + "/redirect303", method, null, "x", String.class), method);
            assertEquals(1, targetHits.get(), method);
            for (String path : new String[]{"/redirect", "/redirect301", "/redirect307", "/redirect308"}) {
                assertNull(executor.execute(base + path, method, null, "x", String.class), method + " " + path);
            }
            assertEquals(1, targetHits.get(), method);
        }
    }

    @Test
    public void testSetCookie_notSentBack() {
        // 与源的差异：不保存 Cookie，避免串到其他用户的请求
        assertEquals("cookie-set", executor.execute(base + "/setcookie", "GET", null, null, String.class));
        executor.execute(base + "/echo", "GET", null, null);
        assertNull(lastHeaders.get().getFirst("Cookie"));
        // 重定向链内同样不带上一跳的 Cookie
        executor.execute(base + "/setcookieRedirect", "GET", null, null);
        assertEquals("GET", lastMethod.get());
        assertNull(lastHeaders.get().getFirst("Cookie"));
        // 调用方显式传的 Cookie 原样发送
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("Cookie", "own=1");
        executor.execute(base + "/echo", "GET", headers, null);
        assertEquals("own=1", lastHeaders.get().getFirst("Cookie"));
    }

    @Test
    public void testSystemProxy_notUsed() {
        // 准备参数
        // 同源：直连配置的地址，不按系统代理设置走 HTTP 代理。系统 ProxySelector 指向不可达的 HTTP 代理，请求仍直达本机服务，
        // 且没有按 http/https 地址查询过它（JDK Socket 自身会按 socket:// 查询 SOCKS 代理，源的 HttpClient 4 也一样，不在此列）
        java.util.List<String> schemes = new java.util.concurrent.CopyOnWriteArrayList<>();
        java.net.ProxySelector original = java.net.ProxySelector.getDefault();
        java.net.ProxySelector.setDefault(new java.net.ProxySelector() {

            @Override
            public java.util.List<java.net.Proxy> select(java.net.URI uri) {
                schemes.add(uri.getScheme());
                return Collections.singletonList(new java.net.Proxy(java.net.Proxy.Type.HTTP,
                        new InetSocketAddress("127.0.0.1", 9)));
            }

            @Override
            public void connectFailed(java.net.URI uri, java.net.SocketAddress sa, IOException ioe) {
            }

        });
        try {
            rebuild();

            // 调用：直连本机服务，不走系统代理
            Object result = executor.execute(base + "/echo", "GET", null, null);
            // 断言
            assertEquals(echoResult("null"), result);
            // 断言：没有按 http、https 地址查询过系统代理
            assertFalse(schemes.contains("http") || schemes.contains("https"), schemes.toString());
            assertEquals(1, allHits.get());
        } finally {
            java.net.ProxySelector.setDefault(original);
        }
    }

    // ========== 域名 ==========

    @Test
    public void testDomain_resolvedByDefaultDns() {
        // 大小写不同的域名 LocalHost 经默认 DNS 解析后可访问
        assertEquals(echoResult("null"), executor.execute("http://LocalHost:" + port + "/echo", "GET", null, null));
        assertEquals(1, allHits.get());
    }

    // ========== HTTPS：自签名证书 ==========

    private static final char[] STORE_PASSWORD = "aj-test-only".toCharArray();

    @Test
    public void testHttps_selfSignedTrustedByDefault(@TempDir Path tempDir) throws Exception {
        // 准备参数：同源 HttpClientConfig，默认信任所有证书、不校验主机名
        AtomicInteger hits = new AtomicInteger();
        String httpsBase = startSelfSignedHttpsServer(tempDir, hits);
        assertTrue(properties.getHttp().isTrustAllSsl());

        // 调用
        String result = executor.execute(httpsBase + "/x", "GET", null, null, String.class);
        // 断言：text/plain 按字符串读取
        assertEquals("secure-ok", result);
        assertEquals("secure-ok", executor.execute(httpsBase + "/y", "POST", null, "x", String.class));
        assertEquals(2, hits.get());
    }

    @Test
    public void testHttps_selfSignedRejectedWhenTrustAllDisabled(@TempDir Path tempDir) throws Exception {
        // 准备参数
        AtomicInteger hits = new AtomicInteger();
        String httpsBase = startSelfSignedHttpsServer(tempDir, hits);
        properties.getHttp().setTrustAllSsl(false);
        rebuild();

        // 调用，并断言异常：证书不受信任，SSL 握手失败，不重试，请求不会到达服务端
        ServiceException ex = assertServiceExceptionCode(() -> executor.execute(httpsBase + "/x", "GET", null, null), AJ_DATA_SOURCE_CONNECTION_FAILED);
        assertNotNull(ex.getMessage());
        // 断言
        assertEquals(0, hits.get());
    }

    /**
     * 起一个自签名证书的本地 HTTPS 服务，只在 HTTPS 用例里调用，由 {@link #tearDown()} 停止。
     * 证书用当前 JDK 的 keytool 生成，主机名故意与访问地址 127.0.0.1 不一致
     *
     * @return 访问地址
     */
    private String startSelfSignedHttpsServer(Path tempDir, AtomicInteger hits) throws Exception {
        Path keystore = tempDir.resolve("self-signed.p12");
        String keytool = System.getProperty("java.home") + File.separator + "bin" + File.separator + "keytool";
        List<String> command = Arrays.asList(keytool, "-genkeypair", "-alias", "aj", "-keyalg", "RSA", "-keysize", "2048",
                "-dname", "CN=aj-self-signed.invalid", "-validity", "2", "-storetype", "PKCS12",
                "-keystore", keystore.toString(), "-storepass", new String(STORE_PASSWORD), "-keypass", new String(STORE_PASSWORD));
        Process process = new ProcessBuilder(command).redirectErrorStream(true).start();
        assertTrue(process.waitFor(60, TimeUnit.SECONDS), "keytool 超时");
        assertEquals(0, process.exitValue(), "keytool 生成证书失败");

        KeyStore store = KeyStore.getInstance("PKCS12");
        try (InputStream in = Files.newInputStream(keystore)) {
            store.load(in, STORE_PASSWORD);
        }
        KeyManagerFactory kmf = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
        kmf.init(store, STORE_PASSWORD);
        SSLContext sslContext = SSLContext.getInstance("TLS");
        sslContext.init(kmf.getKeyManagers(), null, null);

        httpsServer = HttpsServer.create(new InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 0);
        httpsServer.setHttpsConfigurator(new HttpsConfigurator(sslContext));
        httpsServer.createContext("/", exchange -> {
            hits.incrementAndGet();
            respond(exchange, 200, "text/plain", "secure-ok".getBytes(StandardCharsets.UTF_8));
        });
        httpsServer.start();
        return "https://127.0.0.1:" + httpsServer.getAddress().getPort();
    }

    // ========== 静态方法 ==========

    @Test
    public void testAllowedMethodHelpers() {
        // 请求方式不区分大小写、忽略首尾空白，CONNECT、null、空串不允许，共 8 种
        assertTrue(AjHttpExecutor.isAllowedMethod("get"));
        assertTrue(AjHttpExecutor.isAllowedMethod(" POST "));
        assertTrue(AjHttpExecutor.isAllowedMethod("Put"));
        assertTrue(AjHttpExecutor.isAllowedMethod("DELETE"));
        assertTrue(AjHttpExecutor.isAllowedMethod("PATCH"));
        assertTrue(AjHttpExecutor.isAllowedMethod("trace"));
        assertFalse(AjHttpExecutor.isAllowedMethod("CONNECT"));
        assertFalse(AjHttpExecutor.isAllowedMethod(null));
        assertFalse(AjHttpExecutor.isAllowedMethod(""));
        assertEquals(8, AjHttpExecutor.allowedMethods().size());
    }

    // ========== 取数：参数替换、结果解析 ==========

    private static Map<String, Object> ctx(Object... keyValues) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i < keyValues.length; i += 2) {
            map.put((String) keyValues[i], keyValues[i + 1]);
        }
        return map;
    }

    @Test
    public void testResolveParams_likeAj() {
        // 空文本、空上下文的处理
        assertNull(AjHttpExecutor.resolveParams(ctx(), null));
        assertEquals(" ", AjHttpExecutor.resolveParams(ctx(), " "));
        assertEquals("select 1", AjHttpExecutor.resolveParams(null, "select 1"));
        // 参数不存在、参数为 null、contextData 为 null：都替换成 "null"
        assertEquals("a=null,b=null", AjHttpExecutor.resolveParams(ctx("b", null), "a=${a},b=${b}"));
        assertEquals("a=null", AjHttpExecutor.resolveParams(null, "a=${a}"));
        // 非字符串的值按 toString
        assertEquals("a=5,b=true", AjHttpExecutor.resolveParams(ctx("a", 5, "b", true), "a=${a},b=${b}"));
    }


    @Test
    public void testParseHttpResult_nullAndBlank() {
        // 空响应（响应体为 null 时转成的 "null"，以及 null、空白）：同非 JSON，返回一个空对象
        for (String text : new String[]{"null", null, "", "   "}) {
            List<JSONObject> data = AjHttpExecutor.parseHttpResult(text);
            assertEquals(1, data.size());
            assertTrue(data.get(0).isEmpty());
        }
    }


    @Test
    public void testParseHttpText_validJsonSameAsObjectResponse() {
        // 对象一行，对象数组每个元素一行
        assertEquals(Collections.singletonList(JSON.parseObject("{\"a\":1}")), AjHttpExecutor.parseHttpText(" {\"a\":1} "));
        assertEquals(2, AjHttpExecutor.parseHttpText("[{\"a\":1},{\"a\":2}]").size());
        assertTrue(AjHttpExecutor.parseHttpText("[]").isEmpty());
        // 字符串、数字、布尔、null，以及空响应体（null、空串、空白）：同按 Object 接收，一个空对象
        for (String text : new String[]{"\"abc\"", "123", "true", "null", null, "", "  \r\n"}) {
            assertEquals(Collections.singletonList(new JSONObject()), AjHttpExecutor.parseHttpText(text), String.valueOf(text));
        }

        // 调用，并断言异常：数组元素不是对象，同 parseHttpResult 按解析失败
        assertServiceExceptionCode(() -> AjHttpExecutor.parseHttpText("[1,2]"), AJ_DATA_SET_RESULT_PARSE_FAILED);
    }

    @Test
    public void testParseHttpText_lenientJson() {
        // 同迁移前 fastjson 1.x API 的宽松解析，对象的键不带引号、单引号也可以取数
        assertEquals("[{\"amount\":1}]", JSON.toJSONString(AjHttpExecutor.parseHttpText("{amount:1}")));
        assertEquals("[{\"name\":\"a\"},{\"name\":\"b\"}]", JSON.toJSONString(AjHttpExecutor.parseHttpText("[{name:'a'},{name:'b'}]")));

        // 调用
        JSONObject row = AjHttpExecutor.parseHttpText("{amount:12345678901234567890.123456789,remark:null}").get(0);
        // 断言：高精度小数、值为 null 的字段原样保留
        assertEquals(new BigDecimal("12345678901234567890.123456789"), row.get("amount"));
        assertTrue(row.containsKey("remark") && row.get("remark") == null);

        // 调用，并断言异常：不是 JSON、后面有多余内容的，仍按解析失败
        assertServiceExceptionCode(() -> AjHttpExecutor.parseHttpText("{amount:1} tail"), AJ_DATA_SET_RESULT_PARSE_FAILED);
        assertServiceExceptionCode(() -> AjHttpExecutor.parseHttpText("<html>login</html>"), AJ_DATA_SET_RESULT_PARSE_FAILED);
    }


    @Test
    public void testParseConfigHeaders() {
        // 空串、null 文本：没有请求头
        assertTrue(AjHttpExecutor.parseConfigHeaders("").isEmpty());
        assertTrue(AjHttpExecutor.parseConfigHeaders(" ").isEmpty());
        assertTrue(AjHttpExecutor.parseConfigHeaders("null").isEmpty());
        // 宿主 JsonUtils 解析：数字、布尔转成字符串，null 保留（由 AjHttpExecutor 按空串发送）
        Map<String, String> headers = AjHttpExecutor.parseConfigHeaders(
                "{\"a\":1,\"b\":true,\"e\":null,\"f\":\"x\",\"g\":1.5}");
        assertEquals("1", headers.get("a"));
        assertEquals("true", headers.get("b"));
        assertTrue(headers.containsKey("e"));
        assertNull(headers.get("e"));
        assertEquals("x", headers.get("f"));
        assertEquals("1.5", headers.get("g"));
        // 嵌套对象、数组：按 JsonUtils（Jackson）规则不能转成字符串，报解析异常
        assertConfigHeaderParseError("{\"c\":{\"d\":2}}");
        assertConfigHeaderParseError("{\"c\":[1]}");
        // 不是 JSON 对象：直接抛解析异常
        assertConfigHeaderParseError("[1]");
        assertConfigHeaderParseError("x");
        assertConfigHeaderParseError("{\"a\":");
    }

    /**
     * 请求头由 JsonUtils 解析：失败时抛 RuntimeException，原因是 Jackson 的解析异常
     */
    private static void assertConfigHeaderParseError(String header) {
        RuntimeException ex = assertThrows(RuntimeException.class, () -> AjHttpExecutor.parseConfigHeaders(header));
        assertInstanceOf(JacksonException.class, ex.getCause(), String.valueOf(ex));
    }

}
