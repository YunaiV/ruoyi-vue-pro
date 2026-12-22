package cn.iocoder.yudao.module.report.framework.ajreport.core.datasource.http;

import cn.hutool.core.io.IoUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.report.enums.ajreport.datasource.AjDataSourceTypeEnum;
import cn.iocoder.yudao.module.report.framework.ajreport.config.AjReportProperties;
import cn.iocoder.yudao.module.report.framework.ajreport.core.datasource.AjDataSourceQuery;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceExceptionCode;
import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link AjHttpExecutor} 第三方鉴权的单元测试类
 *
 * 不访问外网：在本机回环的随机端口起一个临时 HttpServer，同时充当鉴权接口、业务接口
 *
 * @author 芋道源码
 */
public class AjHttpExecutorAuthTest {

    /**
     * 鉴权接口发放的令牌：测试用的固定文本
     */
    private static final String FIXTURE_TOKEN = "fixture-token-1";
    /**
     * 鉴权接口失败时的响应内容，不能出现在错误提示里
     */
    private static final String FIXTURE_ERROR_BODY = "fixture-auth-error-detail";

    private HttpServer server;
    private String base;
    /**
     * 其他地址（同一回环地址的另一端口，不同源）：重定向的目标，不能收到任何请求
     */
    private HttpServer otherServer;
    private String otherBase;
    private AjHttpExecutor executor;

    private final AtomicInteger tokenHits = new AtomicInteger();
    private final AtomicReference<String> tokenMethod = new AtomicReference<>();
    private final AtomicReference<Headers> tokenHeaders = new AtomicReference<>();
    private final AtomicReference<String> tokenBody = new AtomicReference<>();
    private final AtomicInteger dataHits = new AtomicInteger();
    private final AtomicReference<Headers> dataHeaders = new AtomicReference<>();
    private final AtomicReference<String> dataQuery = new AtomicReference<>();
    private final AtomicReference<String> dataBody = new AtomicReference<>();
    private final AtomicInteger otherHits = new AtomicInteger();

    @BeforeEach
    public void setUp() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 0);
        base = "http://127.0.0.1:" + server.getAddress().getPort();
        otherServer = HttpServer.create(new InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 0);
        otherBase = "http://127.0.0.1:" + otherServer.getAddress().getPort();
        otherServer.createContext("/", exchange -> {
            otherHits.incrementAndGet();
            IoUtil.readBytes(exchange.getRequestBody());
            if (exchange.getRequestURI().getPath().equals("/token")) {
                respond(exchange, 200, "application/json", "{\"data\":{\"token\":\"" + FIXTURE_TOKEN + "\"}}");
            } else {
                respond(exchange, 200, "application/json", "[{\"a\":1}]");
            }
        });
        otherServer.start();
        server.createContext("/", exchange -> {
            String path = exchange.getRequestURI().getPath();
            String body = new String(IoUtil.readBytes(exchange.getRequestBody()), StandardCharsets.UTF_8);
            if (path.startsWith("/token")) {
                tokenHits.incrementAndGet();
                tokenMethod.set(exchange.getRequestMethod());
                tokenHeaders.set(exchange.getRequestHeaders());
                tokenBody.set(body);
            }
            switch (path) {
                case "/token": // 正常发放令牌
                    respond(exchange, 200, "application/json", "{\"code\":0,\"data\":{\"token\":\"" + FIXTURE_TOKEN + "\"}}");
                    break;
                case "/tokenList": // 令牌在嵌套数组里
                    respond(exchange, 200, "application/json",
                            "{\"data\":{\"list\":[{\"token\":\"other\"},{\"token\":\"fixture-token-2\"}]}}");
                    break;
                case "/token401": // 鉴权失败
                    respond(exchange, 401, "application/json", "{\"msg\":\"" + FIXTURE_ERROR_BODY + "\"}");
                    break;
                case "/tokenMissing": // 成功响应，但没有令牌
                    respond(exchange, 200, "application/json", "{\"code\":0,\"data\":{\"msg\":\"" + FIXTURE_ERROR_BODY + "\"}}");
                    break;
                case "/tokenText": // 不是 JSON 响应
                    respond(exchange, 200, "text/html", "<html>" + FIXTURE_ERROR_BODY + "</html>");
                    break;
                case "/tokenRedirect": // 鉴权接口重定向到其他地址：GET 的 302
                    redirect(exchange, 302, otherBase + "/token");
                    break;
                case "/tokenSeeOther": // 鉴权接口重定向到其他地址：303，任何请求方式都会被跟随
                    redirect(exchange, 303, otherBase + "/token");
                    break;
                case "/dataRedirect": // 业务接口重定向到其他地址
                    redirect(exchange, 302, otherBase + "/data");
                    break;
                case "/dataError": // 业务接口失败，响应体里有第三方的内容、回显的令牌
                    respond(exchange, 500, "application/json", "{\"msg\":\"" + FIXTURE_ERROR_BODY + "\",\"echo\":\""
                            + exchange.getRequestHeaders().getFirst("Authorization") + "\"}");
                    break;
                case "/dataText": // 业务接口不是 JSON 响应
                    respond(exchange, 200, "text/html", "<html>" + FIXTURE_ERROR_BODY + "</html>");
                    break;
                case "/dataBadJson": // 业务接口按文本返回的 JSON 不完整
                    respond(exchange, 200, "text/plain", "{\"msg\":\"" + FIXTURE_ERROR_BODY);
                    break;
                case "/data": // 业务接口
                    dataHits.incrementAndGet();
                    dataHeaders.set(exchange.getRequestHeaders());
                    dataQuery.set(exchange.getRequestURI().getRawQuery());
                    dataBody.set(body);
                    respond(exchange, 200, "application/json", "[{\"a\":1},{\"a\":2}]");
                    break;
                default:
                    respond(exchange, 404, "text/plain", "no");
            }
        });
        server.start();
        executor = new AjHttpExecutor(new AjReportProperties());
    }

    @AfterEach
    public void tearDown() {
        executor.destroy();
        server.stop(0);
        otherServer.stop(0);
    }

    private static void respond(HttpExchange exchange, int status, String contentType, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", contentType);
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(bytes);
        }
        exchange.close();
    }

    private static void redirect(HttpExchange exchange, int status, String location) throws IOException {
        exchange.getResponseHeaders().add("Location", location);
        exchange.sendResponseHeaders(status, -1);
        exchange.close();
    }

    /**
     * HTTP 数据源的连接配置：业务接口 /data，鉴权接口按 tokenPath 指定
     */
    private JSONObject buildConfig(String dataUrl, String header, String tokenPath) {
        JSONObject config = new JSONObject();
        config.put("apiUrl", dataUrl);
        config.put("method", "GET");
        config.put("header", header);
        config.put("body", "");
        if (tokenPath != null) {
            JSONObject auth = new JSONObject();
            auth.put("apiUrl", base + tokenPath);
            auth.put("method", "POST");
            auth.put("header", "{\"Content-Type\":\"application/json\",\"X-App-Key\":\"fixture-key\"}");
            auth.put("body", "{\"appSecret\":\"fixture-secret\"}");
            auth.put("tokenPath", "data.token");
            auth.put("tokenHeader", "Authorization");
            auth.put("tokenPrefix", "Bearer ");
            config.put("auth", auth);
        }
        return config;
    }

    private static AjDataSourceQuery buildQuery(Map<String, Object> params) {
        return new AjDataSourceQuery().setQuery("{}").setParams(params);
    }

    @Test
    public void testQuery_authInjectsToken() {
        // 准备参数
        JSONObject config = buildConfig(base + "/data", "{\"X-Biz\":\"1\"}", "/token");

        // 调用
        PageResult<JSONObject> result = executor.query(1L, AjDataSourceTypeEnum.HTTP, config, buildQuery(new HashMap<>()));
        // 断言：鉴权请求按配置发出
        assertEquals(1, tokenHits.get());
        assertEquals("POST", tokenMethod.get());
        assertEquals("fixture-key", tokenHeaders.get().getFirst("X-App-Key"));
        assertEquals("{\"appSecret\":\"fixture-secret\"}", tokenBody.get());
        // 断言：业务请求带上令牌，原有请求头保留
        assertEquals(1, dataHits.get());
        assertEquals("Bearer " + FIXTURE_TOKEN, dataHeaders.get().getFirst("Authorization"));
        assertEquals("1", dataHeaders.get().getFirst("X-Biz"));
        assertEquals(2, result.getList().size());
    }

    @Test
    public void testQuery_credentialBody_utf8() {
        // 准备参数：鉴权请求体没有 Content-Type、有中文；业务请求 POST JSON、有中文
        JSONObject config = buildConfig(base + "/data", "{\"Content-Type\":\"application/json\"}", "/token");
        config.put("method", "POST");
        config.getJSONObject("auth").put("header", "{\"X-App-Key\":\"fixture-key\"}");
        config.getJSONObject("auth").put("body", "name=中文-fixture");

        // 调用
        executor.query(1L, AjDataSourceTypeEnum.HTTP, config,
                new AjDataSourceQuery().setQuery("{\"q\":\"中文\"}").setParams(new HashMap<>()));
        // 断言：鉴权请求同 StringHttpMessageConverter，默认 text/plain;charset=UTF-8
        assertEquals("name=中文-fixture", tokenBody.get());
        assertEquals("text/plain;charset=UTF-8", tokenHeaders.get().getFirst("Content-Type"));
        // 断言：业务请求保留原 Content-Type，按 UTF-8 编码
        assertEquals("{\"q\":\"中文\"}", dataBody.get());
        assertEquals("application/json", dataHeaders.get().getFirst("Content-Type"));
        assertEquals("Bearer " + FIXTURE_TOKEN, dataHeaders.get().getFirst("Authorization"));
    }

    @Test
    public void testQuery_noAuth_unchanged() {
        // 准备参数：没有配置鉴权
        JSONObject config = buildConfig(base + "/data", "{\"X-Biz\":\"1\"}", null);

        // 调用
        PageResult<JSONObject> result = executor.query(1L, AjDataSourceTypeEnum.HTTP, config, buildQuery(new HashMap<>()));
        // 断言：不发鉴权请求，业务请求同原来
        assertEquals(0, tokenHits.get());
        assertEquals(1, dataHits.get());
        assertNull(dataHeaders.get().getFirst("Authorization"));
        assertEquals("1", dataHeaders.get().getFirst("X-Biz"));
        assertEquals(2, result.getList().size());
    }

    @Test
    public void testQuery_authNull_unchanged() {
        // 准备参数：鉴权为 null，同没有配置
        JSONObject config = buildConfig(base + "/data", "", null);
        config.put("auth", null);

        // 调用
        executor.query(1L, AjDataSourceTypeEnum.HTTP, config, buildQuery(new HashMap<>()));
        // 断言
        assertEquals(0, tokenHits.get());
        assertEquals(1, dataHits.get());
    }

    @Test
    public void testQuery_tokenPathNestedIndex() {
        // 准备参数：令牌路径带数组下标
        JSONObject config = buildConfig(base + "/data", "", "/tokenList");
        config.getJSONObject("auth").put("tokenPath", "data.list[1].token");

        // 调用
        executor.query(1L, AjDataSourceTypeEnum.HTTP, config, buildQuery(new HashMap<>()));
        // 断言
        assertEquals("Bearer fixture-token-2", dataHeaders.get().getFirst("Authorization"));

        // 准备参数：令牌路径下标越界
        config.getJSONObject("auth").put("tokenPath", "data.list[5].token");

        // 调用，并断言异常：按没有找到令牌
        assertServiceExceptionCode(() -> executor.query(1L, AjDataSourceTypeEnum.HTTP, config, buildQuery(new HashMap<>())),
                AJ_DATA_SOURCE_AUTH_FAILED);
        // 断言：不发业务请求
        assertEquals(1, dataHits.get());
    }

    @Test
    public void testQuery_authFailed_noBusinessRequest() {
        // 准备参数：鉴权接口返回 401
        JSONObject config = buildConfig(base + "/data", "", "/token401");

        // 调用，并断言异常：鉴权失败，提示不带鉴权响应的内容
        ServiceException ex = assertServiceExceptionCode(
                () -> executor.query(1L, AjDataSourceTypeEnum.HTTP, config, buildQuery(new HashMap<>())),
                AJ_DATA_SOURCE_AUTH_FAILED);
        // 断言
        assertFalse(ex.getMessage().contains(FIXTURE_ERROR_BODY), ex.getMessage());
        // 断言：不发业务请求
        assertEquals(1, tokenHits.get());
        assertEquals(0, dataHits.get());
    }

    @Test
    public void testQuery_tokenMissing_noBusinessRequest() {
        // 准备参数：鉴权响应里没有令牌
        JSONObject config = buildConfig(base + "/data", "", "/tokenMissing");

        // 调用，并断言异常
        ServiceException ex = assertServiceExceptionCode(
                () -> executor.query(1L, AjDataSourceTypeEnum.HTTP, config, buildQuery(new HashMap<>())),
                AJ_DATA_SOURCE_AUTH_FAILED);
        // 断言
        assertFalse(ex.getMessage().contains(FIXTURE_ERROR_BODY), ex.getMessage());
        // 断言
        assertEquals(0, dataHits.get());
    }

    @Test
    public void testQuery_tokenNotJson_noBusinessRequest() {
        // 准备参数：鉴权响应不是 JSON
        JSONObject config = buildConfig(base + "/data", "", "/tokenText");

        // 调用，并断言异常
        ServiceException ex = assertServiceExceptionCode(
                () -> executor.query(1L, AjDataSourceTypeEnum.HTTP, config, buildQuery(new HashMap<>())),
                AJ_DATA_SOURCE_AUTH_FAILED);
        // 断言
        assertFalse(ex.getMessage().contains(FIXTURE_ERROR_BODY), ex.getMessage());
        // 断言
        assertEquals(0, dataHits.get());
    }

    @Test
    public void testQuery_paramsIsolated() {
        // 准备参数：业务请求头、地址有参数；参数试图覆盖令牌请求头，并带上占位符文本
        JSONObject config = buildConfig(base + "/data?q=${q}", "{\"authorization\":\"${t}\",\"X-Q\":\"${q}\"}", "/token");
        Map<String, Object> params = new HashMap<>();
        params.put("t", "visitor-token");
        params.put("q", "v1");

        // 调用
        executor.query(1L, AjDataSourceTypeEnum.HTTP, config, buildQuery(params));
        // 断言：鉴权请求不替换参数，原样按配置发出
        assertEquals("{\"appSecret\":\"fixture-secret\"}", tokenBody.get());
        assertEquals("fixture-key", tokenHeaders.get().getFirst("X-App-Key"));
        // 断言：参数照常替换业务请求，但不能覆盖令牌（同名请求头不区分大小写，只保留注入的令牌）
        assertEquals("q=v1", dataQuery.get());
        assertEquals("v1", dataHeaders.get().getFirst("X-Q"));
        assertEquals(1, dataHeaders.get().get("Authorization").size());
        assertEquals("Bearer " + FIXTURE_TOKEN, dataHeaders.get().getFirst("Authorization"));
    }

    @Test
    public void testQuery_httpDataSet_noAuth() {
        // 准备参数：HTTP 数据集没有数据源，请求信息里即使有 auth 也不鉴权
        JSONObject config = buildConfig(base + "/data", "", "/token");

        // 调用
        executor.query(null, AjDataSourceTypeEnum.HTTP, config, buildQuery(new HashMap<>()));
        // 断言
        assertEquals(0, tokenHits.get());
        assertEquals(1, dataHits.get());
        assertNull(dataHeaders.get().getFirst("Authorization"));
    }

    @Test
    public void testQuery_dynamicOrigin_rejectedBeforeRequest() {
        // 准备参数：已保存的配置绕过了保存时的校验，业务地址的主机来自参数
        JSONObject config = buildConfig("http://${host}/data", "", "/token");
        Map<String, Object> params = new HashMap<>();
        params.put("host", "127.0.0.1:" + server.getAddress().getPort());

        // 调用，并断言异常：不发鉴权请求、业务请求
        assertServiceExceptionCode(() -> executor.query(1L, AjDataSourceTypeEnum.HTTP, config, buildQuery(params)),
                AJ_DATA_SOURCE_CONFIG_INVALID);
        // 断言
        assertEquals(0, tokenHits.get());
        assertEquals(0, dataHits.get());
    }

    @Test
    public void testQuery_authRedirect_notFollowed() {
        // 鉴权接口重定向到其他地址：GET 的 302、POST 的 303（普通请求都会跟随）
        for (String[] item : new String[][]{{"GET", "/tokenRedirect"}, {"POST", "/tokenSeeOther"}}) {
            // 准备参数
            JSONObject config = buildConfig(base + "/data", "", "/token");
            config.getJSONObject("auth").put("method", item[0]);
            config.getJSONObject("auth").put("apiUrl", base + item[1]);

            // 调用，并断言异常：鉴权失败，鉴权密钥不发往其他地址，不发业务请求
            ServiceException ex = assertServiceExceptionCode(
                    () -> executor.query(1L, AjDataSourceTypeEnum.HTTP, config, buildQuery(new HashMap<>())),
                    AJ_DATA_SOURCE_AUTH_FAILED);
            assertFalse(ex.getMessage().contains(otherBase), ex.getMessage());
            // 断言
            assertEquals(0, otherHits.get(), item[1]);
            assertEquals(0, dataHits.get(), item[1]);
        }
        assertEquals(2, tokenHits.get());
    }

    @Test
    public void testQuery_businessRedirect_notFollowed() {
        // 准备参数：令牌写入自定义请求头，业务接口重定向到其他地址
        JSONObject config = buildConfig(base + "/dataRedirect", "", "/token");
        config.getJSONObject("auth").put("tokenHeader", "X-Opaque-Token");

        // 调用，并断言异常：3xx 按失败，提示不带令牌、跳转地址；令牌不发往其他地址
        ServiceException ex = assertServiceExceptionCode(
                () -> executor.query(1L, AjDataSourceTypeEnum.HTTP, config, buildQuery(new HashMap<>())),
                AJ_DATA_SOURCE_CONNECTION_FAILED);
        // 断言
        assertTrue(ex.getMessage().contains("302"), ex.getMessage());
        assertFalse(ex.getMessage().contains(FIXTURE_TOKEN), ex.getMessage());
        assertFalse(ex.getMessage().contains(otherBase), ex.getMessage());
        // 断言
        assertEquals(1, tokenHits.get());
        assertEquals(0, otherHits.get());
    }

    @Test
    public void testQuery_noAuth_redirectStillFollowed() {
        // 准备参数：没有配置鉴权，业务接口重定向
        JSONObject config = buildConfig(base + "/dataRedirect", "", null);

        // 调用
        PageResult<JSONObject> result = executor.query(1L, AjDataSourceTypeEnum.HTTP, config, buildQuery(new HashMap<>()));
        // 断言：同原来，GET 的 302 跟随
        assertEquals(1, otherHits.get());
        assertEquals(1, result.getList().size());
    }

    @Test
    public void testQuery_hostHeaderIgnored() {
        // 准备参数：参数试图通过请求头 Host 改变业务请求的目的地
        JSONObject config = buildConfig(base + "/data", "{\"X-Biz\":\"${v}\",\"host\":\"${h}\"}", "/token");
        Map<String, Object> params = new HashMap<>();
        params.put("v", "1");
        params.put("h", "other.example");

        // 调用
        executor.query(1L, AjDataSourceTypeEnum.HTTP, config, buildQuery(params));
        // 断言：Host 由配置的地址生成，参数不能改变
        assertEquals(1, dataHits.get());
        assertEquals("1", dataHeaders.get().getFirst("X-Biz"));
        assertEquals(base.substring("http://".length()), dataHeaders.get().getFirst("Host"));
    }

    @Test
    public void testQuery_businessError_desensitized() {
        // 准备参数：业务接口 500，响应体里有第三方的内容、回显的令牌
        JSONObject config = buildConfig(base + "/dataError", "", "/token");

        // 调用，并断言异常：开启鉴权时只有状态码
        ServiceException ex = assertServiceExceptionCode(
                () -> executor.query(1L, AjDataSourceTypeEnum.HTTP, config, buildQuery(new HashMap<>())),
                AJ_DATA_SOURCE_CONNECTION_FAILED);
        // 断言
        assertTrue(ex.getMessage().contains("500"), ex.getMessage());
        assertFalse(ex.getMessage().contains(FIXTURE_ERROR_BODY), ex.getMessage());
        assertFalse(ex.getMessage().contains(FIXTURE_TOKEN), ex.getMessage());

        // 准备参数：没有开启鉴权
        JSONObject noAuth = buildConfig(base + "/dataError", "", null);

        // 调用，并断言异常：同原来，带响应体
        ServiceException noAuthEx = assertServiceExceptionCode(
                () -> executor.query(1L, AjDataSourceTypeEnum.HTTP, noAuth, buildQuery(new HashMap<>())),
                AJ_DATA_SOURCE_CONNECTION_FAILED);
        // 断言
        assertTrue(noAuthEx.getMessage().contains(FIXTURE_ERROR_BODY), noAuthEx.getMessage());
    }

    @Test
    public void testQuery_businessNotJson_desensitized() {
        // 业务接口不是 JSON 响应：按 Object 转换失败
        JSONObject config = buildConfig(base + "/dataText", "", "/token");
        ServiceException ex = assertServiceExceptionCode(
                () -> executor.query(1L, AjDataSourceTypeEnum.HTTP, config, buildQuery(new HashMap<>())),
                AJ_DATA_SOURCE_CONNECTION_FAILED);
        assertFalse(ex.getMessage().contains(FIXTURE_ERROR_BODY), ex.getMessage());

        // 按文本接收，JSON 不完整：解析失败
        JSONObject textConfig = buildConfig(base + "/dataBadJson", "{\"Accept\":\"text/plain\"}", "/token");
        ServiceException textEx = assertServiceExceptionCode(
                () -> executor.query(1L, AjDataSourceTypeEnum.HTTP, textConfig, buildQuery(new HashMap<>())),
                AJ_DATA_SET_RESULT_PARSE_FAILED);
        assertFalse(textEx.getMessage().contains(FIXTURE_ERROR_BODY), textEx.getMessage());
    }

    @Test
    public void testQuery_trimmedHeaderNames() {
        // 准备参数：参数替换后的请求头名称带首尾空白，试图绕过令牌请求头、Host 的覆盖
        JSONObject config = buildConfig(base + "/data", "{\" Authorization \":\"${t}\",\" Host \":\"${h}\"}", "/token");
        Map<String, Object> params = new HashMap<>();
        params.put("t", "visitor-token");
        params.put("h", "other.example");

        // 调用
        executor.query(1L, AjDataSourceTypeEnum.HTTP, config, buildQuery(params));
        // 断言：都被去掉，只有注入的令牌；Host 由配置的地址生成
        assertEquals(1, dataHits.get());
        assertEquals(1, dataHeaders.get().get("Authorization").size());
        assertEquals("Bearer " + FIXTURE_TOKEN, dataHeaders.get().getFirst("Authorization"));
        assertEquals(base.substring("http://".length()), dataHeaders.get().getFirst("Host"));
    }

    @Test
    public void testQuery_noFixedHost_rejectedBeforeRequest() {
        // 已保存的配置绕过了保存时的校验：没有固定主机、只有原始 authority（解析不出主机）
        String[][] cases = {{"http:///${p}", "127.0.0.1:" + server.getAddress().getPort() + "/data"},
                {"http://under_score.example/data", ""}};

        // 调用，并断言
        for (String[] item : cases) {
            JSONObject config = buildConfig(item[0], "", "/token");
            Map<String, Object> params = new HashMap<>();
            params.put("p", item[1]);
            assertServiceExceptionCode(() -> executor.query(1L, AjDataSourceTypeEnum.HTTP, config, buildQuery(params)),
                    AJ_DATA_SOURCE_CONFIG_INVALID);
        }
        // 断言：不发鉴权请求、业务请求
        assertEquals(0, tokenHits.get());
        assertEquals(0, dataHits.get());
    }

    @Test
    public void testTestConnection_withAuth() {
        // 准备参数
        JSONObject config = buildConfig(base + "/data", "", "/token");

        // 调用
        executor.testConnection(AjDataSourceTypeEnum.HTTP, config);
        // 断言
        assertEquals(1, tokenHits.get());
        assertEquals("Bearer " + FIXTURE_TOKEN, dataHeaders.get().getFirst("Authorization"));
    }

    @Test
    public void testTestConnection_businessRedirect_notFollowed() {
        // 准备参数
        JSONObject config = buildConfig(base + "/dataRedirect", "", "/token");
        config.getJSONObject("auth").put("tokenHeader", "X-Opaque-Token");

        // 调用，并断言异常
        assertServiceExceptionCode(() -> executor.testConnection(AjDataSourceTypeEnum.HTTP, config),
                AJ_DATA_SOURCE_CONNECTION_FAILED);
        // 断言
        assertEquals(0, otherHits.get());
    }

    @Test
    public void testTestConnection_authFailed_noBusinessRequest() {
        // 准备参数
        JSONObject config = buildConfig(base + "/data", "", "/token401");

        // 调用，并断言异常
        assertServiceExceptionCode(() -> executor.testConnection(AjDataSourceTypeEnum.HTTP, config),
                AJ_DATA_SOURCE_AUTH_FAILED);
        // 断言
        assertEquals(0, dataHits.get());
    }

    @Test
    public void testValidateConfig_success() {
        // 准备参数：保存后再解析，同 AjDataSourceServiceImpl
        JSONObject config = JSON.parseObject(buildConfig(base + "/data?q=${q}", "{\"X-Q\":\"${q}\"}", "/token").toJSONString());

        // 调用，并断言
        assertDoesNotThrow(() -> executor.validateConfig(AjDataSourceTypeEnum.HTTP, config));
    }

    @Test
    public void testValidateConfig_requiredKey() {
        for (String key : new String[]{"apiUrl", "method", "tokenPath", "tokenHeader"}) {
            JSONObject config = buildConfig(base + "/data", "", "/token");
            config.getJSONObject("auth").put(key, " ");
            assertServiceExceptionCode(() -> executor.validateConfig(AjDataSourceTypeEnum.HTTP, config), AJ_PARAM_REQUIRED);
        }
    }

    @Test
    public void testValidateConfig_invalid() {
        // 鉴权请求有 ${参数}
        String[][] placeholders = {{"apiUrl", base + "/token?x=${p}"}, {"header", "{\"a\":\"${p}\"}"}, {"body", "${p}"}};
        for (String[] placeholder : placeholders) {
            JSONObject config = buildConfig(base + "/data", "", "/token");
            config.getJSONObject("auth").put(placeholder[0], placeholder[1]);
            assertServiceExceptionCode(() -> executor.validateConfig(AjDataSourceTypeEnum.HTTP, config), AJ_DATA_SOURCE_CONFIG_INVALID);
        }
        // 业务地址的主机、协议有 ${参数}
        for (String url : new String[]{"http://${host}/data", "${base}/data", "http://127.0.0.1:${port}/data",
                "http://${user}@127.0.0.1/data"}) {
            JSONObject config = buildConfig(url, "", "/token");
            assertServiceExceptionCode(() -> executor.validateConfig(AjDataSourceTypeEnum.HTTP, config), AJ_DATA_SOURCE_CONFIG_INVALID);
        }
        // 鉴权方式、令牌请求头名称不合法，auth 不是对象
        JSONObject badMethod = buildConfig(base + "/data", "", "/token");
        badMethod.getJSONObject("auth").put("method", "CONNECT");
        assertServiceExceptionCode(() -> executor.validateConfig(AjDataSourceTypeEnum.HTTP, badMethod), AJ_DATA_SOURCE_CONFIG_INVALID);
        JSONObject badHeader = buildConfig(base + "/data", "", "/token");
        badHeader.getJSONObject("auth").put("tokenHeader", "Bad Header:");
        assertServiceExceptionCode(() -> executor.validateConfig(AjDataSourceTypeEnum.HTTP, badHeader), AJ_DATA_SOURCE_CONFIG_INVALID);
        JSONObject notObject = buildConfig(base + "/data", "", null);
        notObject.put("auth", "on");
        assertServiceExceptionCode(() -> executor.validateConfig(AjDataSourceTypeEnum.HTTP, notObject), AJ_DATA_SOURCE_CONFIG_INVALID);
        // 只有 HTTP 数据源支持
        JSONObject elastic = buildConfig(base + "/data", "", "/token");
        assertServiceExceptionCode(() -> executor.validateConfig(AjDataSourceTypeEnum.ELASTIC_SEARCH_SQL, elastic), AJ_DATA_SOURCE_CONFIG_INVALID);
    }

    @Test
    public void testValidateConfig_authHeaderInvalid_noLeak() {
        // 鉴权请求头不是 JSON 对象：提示不带内容
        String[] headers = {"{\"X-App-Key\":\"fixture-secret\"", "[\"fixture-secret\"]",
                "{\"X-App-Key\":{\"k\":\"fixture-secret\"}}", "fixture-secret"};
        for (String header : headers) {
            JSONObject config = buildConfig(base + "/data", "", "/token");
            config.getJSONObject("auth").put("header", header);
            ServiceException ex = assertServiceExceptionCode(() -> executor.validateConfig(AjDataSourceTypeEnum.HTTP, config),
                    AJ_DATA_SOURCE_CONFIG_INVALID);
            assertFalse(ex.getMessage().contains("fixture-secret"), ex.getMessage());
        }
        // 有 ${参数} 时先于解析检查：不合法的 JSON 也提示不支持参数
        JSONObject config = buildConfig(base + "/data", "", "/token");
        config.getJSONObject("auth").put("header", "{\"X-App-Key\":\"${p}\"");
        ServiceException ex = assertServiceExceptionCode(() -> executor.validateConfig(AjDataSourceTypeEnum.HTTP, config),
                AJ_DATA_SOURCE_CONFIG_INVALID);
        assertTrue(ex.getMessage().contains("${参数}"), ex.getMessage());
    }

    @Test
    public void testValidateConfig_tokenHeaderHost() {
        for (String tokenHeader : new String[]{"Host", " host ", "HOST"}) {
            JSONObject config = buildConfig(base + "/data", "", "/token");
            config.getJSONObject("auth").put("tokenHeader", tokenHeader);
            assertServiceExceptionCode(() -> executor.validateConfig(AjDataSourceTypeEnum.HTTP, config), AJ_DATA_SOURCE_CONFIG_INVALID);
        }
    }

    @Test
    public void testValidateConfig_originBoundary() {
        // 业务地址：只有原始 authority（解析不出主机）、没有固定主机、没有协议、不是 http(s)、端口不合法
        for (String url : new String[]{"http://under_score.example/data", "http:///${p}", "http:///data",
                "127.0.0.1/data", "ftp://127.0.0.1/data", "http://127.0.0.1:abc/data"}) {
            JSONObject config = buildConfig(url, "", "/token");
            assertServiceExceptionCode(() -> executor.validateConfig(AjDataSourceTypeEnum.HTTP, config), AJ_DATA_SOURCE_CONFIG_INVALID);
        }
        // 鉴权地址：同样须是带主机的 http、https 地址
        for (String authUrl : new String[]{"http://under_score.example/token", "ftp://127.0.0.1/token", "/token"}) {
            JSONObject config = buildConfig(base + "/data", "", "/token");
            config.getJSONObject("auth").put("apiUrl", authUrl);
            assertServiceExceptionCode(() -> executor.validateConfig(AjDataSourceTypeEnum.HTTP, config), AJ_DATA_SOURCE_CONFIG_INVALID);
        }
    }

    @Test
    public void testGetStaticOrigin() {
        assertEquals("http://127.0.0.1:8080", AjHttpExecutor.getStaticOrigin("http://127.0.0.1:8080/data/${id}?q=${q}"));
        assertEquals("https://api.example.com:443", AjHttpExecutor.getStaticOrigin("https://API.example.com?q=${q}"));
        assertEquals("https://api.example.com:443", AjHttpExecutor.getStaticOrigin("https://api.example.com#${q}"));
        assertEquals("http://api.example.com:80", AjHttpExecutor.getStaticOrigin("HTTP://api.example.com"));
        assertNull(AjHttpExecutor.getStaticOrigin("https://api.example.com${path}"));
        assertNull(AjHttpExecutor.getStaticOrigin("${scheme}://api.example.com/data"));
        assertNull(AjHttpExecutor.getStaticOrigin("https://${host}/data"));
        assertNull(AjHttpExecutor.getStaticOrigin("${url}"));
        assertNull(AjHttpExecutor.getStaticOrigin("http:///${p}"));
        assertNull(AjHttpExecutor.getStaticOrigin("http://under_score.example/data"));
    }

}
