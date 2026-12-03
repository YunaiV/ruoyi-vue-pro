package cn.iocoder.yudao.module.ai1.framework.ai.core.websearch;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.ai1.framework.ai.config.AiAutoConfiguration;
import cn.iocoder.yudao.module.ai1.framework.ai.config.YudaoAiProperties;
import cn.iocoder.yudao.module.ai1.framework.ai.core.ocr.OcrStubServer;
import cn.iocoder.yudao.module.ai1.framework.ai.core.ocr.OcrStubServer.Request;
import cn.iocoder.yudao.module.ai1.framework.ai.core.ocr.OcrStubServer.Response;
import cn.iocoder.yudao.module.ai1.framework.ai.core.webserch.AiWebFetchResponse;
import cn.iocoder.yudao.module.ai1.framework.ai.core.webserch.AiWebSearchPlatformEnum;
import cn.iocoder.yudao.module.ai1.framework.ai.core.webserch.AiWebSearchRequest;
import cn.iocoder.yudao.module.ai1.framework.ai.core.webserch.AiWebSearchResponse;
import cn.iocoder.yudao.module.ai1.framework.ai.core.webserch.deepseek.AiDeepSeekWebSearchClient;
import cn.iocoder.yudao.module.ai1.framework.ai.core.webserch.specstream.AiSpecStreamWebSearchClient;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link AiSpecStreamWebSearchClient} 的单元测试：通过本地 HTTP 桩服务验证真实发出的请求和对响应的处理
 */
public class AiSpecStreamWebSearchClientTest {

    private static final String QUERY = "芋道 SpecStream 搜索词";
    private static final String URL = "https://example.com/page";
    private static final String API_KEY = "ss_test";

    private OcrStubServer server;

    @BeforeEach
    public void setUp() throws Exception {
        server = new OcrStubServer();
    }

    @AfterEach
    public void tearDown() {
        server.close();
    }

    private AiSpecStreamWebSearchClient buildClient(String apiKey) {
        return new AiSpecStreamWebSearchClient(server.baseUrl(), apiKey, Duration.ofSeconds(5));
    }

    @Test
    public void testSearch_success() {
        // 准备参数：第 1 条完整，第 2 条非 http(s) 网页，第 3 条没有标题、site、snippet，第 4 条没有 url
        server.enqueue(Response.json(200, "{\"data\":{\"request_id\":\"req_1\",\"query\":\"q\",\"took_ms\":412,"
                + "\"price_usd\":0.001,\"sources\":["
                + "{\"url\":\"https://www.example.com/a\",\"title\":\"标题 A\",\"snippet\":\"摘要 A\",\"site\":\"example.com\","
                + "\"published\":\"2026-11-30\",\"highlights\":[\"片段 1\",\"片段 2\"],\"excerpt\":null},"
                + "{\"url\":\"ftp://example.com/b\",\"title\":\"FTP\",\"snippet\":\"忽略\"},"
                + "{\"url\":\"http://example.org/c\",\"title\":\"\",\"snippet\":null,\"published\":null,"
                + "\"highlights\":[\"只有片段\"]},"
                + "{\"title\":\"没有 url\",\"snippet\":\"忽略\"}]}}"));

        // 调用
        AiWebSearchResponse response = buildClient(" " + API_KEY + " ").search(new AiWebSearchRequest()
                .setQuery("  " + QUERY + "  ").setSummary(true).setCount(100));

        // 断言：结果
        assertEquals(2L, response.getTotal());
        AiWebSearchResponse.WebPage page = response.getLists().get(0);
        assertEquals("example.com", page.getName());
        assertEquals("标题 A", page.getTitle());
        assertEquals("https://www.example.com/a", page.getUrl());
        assertEquals("摘要 A", page.getSnippet());
        assertEquals("片段 1\n\n片段 2", page.getSummary());
        AiWebSearchResponse.WebPage page2 = response.getLists().get(1);
        assertEquals("example.org", page2.getName());
        assertEquals("example.org", page2.getTitle());
        assertEquals("只有片段", page2.getSnippet());
        // 断言：请求，Bearer 鉴权，q 去除首尾空格，num 不超过 50，使用 fast 档位
        Request request = server.lastRequest();
        assertEquals("POST", request.method());
        assertEquals("/v1/web-search", request.path());
        assertEquals("Bearer " + API_KEY, request.header("Authorization"));
        JsonNode body = JsonUtils.parseTree(request.body());
        assertEquals(QUERY, body.get("q").asText());
        assertEquals(50, body.get("num").asInt());
        assertEquals("fast", body.get("speed").asText());
    }

    @Test
    public void testSearch_withoutSummary() {
        // 准备参数
        server.enqueue(Response.json(200, "{\"data\":{\"sources\":[{\"url\":\"https://example.com/a\",\"title\":\"A\","
                + "\"snippet\":\"摘要\"}]}}"));

        // 调用
        AiWebSearchResponse response = buildClient(API_KEY).search(new AiWebSearchRequest().setQuery(QUERY));

        // 断言：不返回 summary，不传 num
        assertNull(response.getLists().get(0).getSummary());
        assertFalse(JsonUtils.parseTree(server.lastRequest().body()).has("num"));
    }

    @Test
    public void testSearch_countMin() {
        // 准备参数
        server.enqueue(Response.json(200, "{\"data\":{\"sources\":[]}}"));

        // 调用
        AiWebSearchResponse response = buildClient(API_KEY).search(new AiWebSearchRequest().setQuery(QUERY).setCount(0));

        // 断言：num 不小于 1
        assertEquals(0L, response.getTotal());
        assertEquals(1, JsonUtils.parseTree(server.lastRequest().body()).get("num").asInt());
    }

    @Test
    public void testSearch_withoutApiKey() {
        // 调用，并断言异常：未配置、示例 API Key 都不发出请求
        for (String apiKey : new String[]{null, "", " sk-xxxx "}) {
            IllegalStateException ex = assertThrows(IllegalStateException.class,
                    () -> buildClient(apiKey).search(new AiWebSearchRequest().setQuery(QUERY)));
            assertTrue(ex.getMessage().contains("api key is not configured"));
        }
        assertTrue(server.requests().isEmpty());
    }

    @Test
    public void testSearch_invalidApiKey() {
        // 准备参数
        server.enqueue(Response.json(401, "{\"error\":{\"code\":\"unauthorized\",\"message\":\"Invalid API key\"}}"));

        // 调用，并断言异常：返回 HTTP 状态码和 error.message，不返回请求内容
        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> buildClient("ss_bad").search(new AiWebSearchRequest().setQuery(QUERY)));
        assertTrue(ex.getMessage().contains("status = 401, message = Invalid API key"));
        assertFalse(ex.getMessage().contains("ss_bad"));
        assertFalse(ex.getMessage().contains(QUERY));
        assertEquals(1, server.requests().size());
    }

    @Test
    public void testSearch_errorWithoutMessage() {
        // 准备参数
        server.enqueue(Response.json(502, "Bad Gateway"));

        // 调用，并断言异常：只有 HTTP 状态码
        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> buildClient(API_KEY).search(new AiWebSearchRequest().setQuery(QUERY)));
        assertTrue(ex.getMessage().endsWith("status = 502"));
    }

    @Test
    public void testSearch_timeout() {
        // 准备参数
        server.enqueue(Response.delayed(1500));
        AiSpecStreamWebSearchClient client = new AiSpecStreamWebSearchClient(server.baseUrl(), API_KEY,
                Duration.ofMillis(300));

        // 调用，并断言异常
        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> client.search(new AiWebSearchRequest().setQuery(QUERY)));
        assertTrue(ex.getMessage().contains("timeout"));
        assertFalse(ex.getMessage().contains(QUERY));
    }

    @Test
    public void testSearch_invalidResponse() {
        // 调用，并断言异常：JSON 无效、缺少 data、缺少 sources
        for (String body : new String[]{"{\"data\":", "{\"sources\":[]}", "{\"data\":{}}"}) {
            server.enqueue(Response.json(200, body));
            IllegalStateException ex = assertThrows(IllegalStateException.class,
                    () -> buildClient(API_KEY).search(new AiWebSearchRequest().setQuery(QUERY)));
            assertTrue(ex.getMessage().contains("invalid response"), body);
        }
    }

    @Test
    public void testFetch_success() {
        // 准备参数
        server.enqueue(Response.json(200, "{\"data\":{\"request_id\":\"req_2\",\"took_ms\":900,\"price_usd\":0.0008,"
                + "\"results\":[{\"url\":\"" + URL + "\",\"status\":\"ok\",\"title\":\"页面标题\",\"text\":\"# 正文\","
                + "\"text_truncated\":false,\"published\":null,\"final_url\":\"https://example.com/final\"}]}}"));

        // 调用
        AiWebFetchResponse response = buildClient(API_KEY).fetch(URL);

        // 断言：结果
        assertEquals("页面标题", response.getTitle());
        assertEquals(URL, response.getUrl());
        assertEquals("# 正文", response.getContent());
        // 断言：请求，POST 只传一个 URL，Markdown 格式
        Request request = server.lastRequest();
        assertEquals("POST", request.method());
        assertEquals("/v1/extract", request.path());
        assertEquals("Bearer " + API_KEY, request.header("Authorization"));
        JsonNode body = JsonUtils.parseTree(request.body());
        assertEquals(1, body.get("urls").size());
        assertEquals(URL, body.get("urls").get(0).asText());
        assertEquals("markdown", body.get("format").asText());
    }

    @Test
    public void testFetch_pageError() {
        // 准备参数：外层 HTTP 200，单条结果失败
        server.enqueue(Response.json(200, "{\"data\":{\"results\":[{\"url\":\"" + URL + "\",\"status\":\"blocked\","
                + "\"reason\":\"" + URL + " blocked\",\"text\":\"\"}]}}"));

        // 调用，并断言异常：只返回该网页的 status
        IllegalStateException ex = assertThrows(IllegalStateException.class, () -> buildClient(API_KEY).fetch(URL));
        assertTrue(ex.getMessage().contains("page status = blocked"));
        assertFalse(ex.getMessage().contains(URL));
    }

    @Test
    public void testFetch_emptyResults() {
        // 准备参数
        server.enqueue(Response.json(200, "{\"data\":{\"results\":[]}}"));

        // 调用，并断言异常
        IllegalStateException ex = assertThrows(IllegalStateException.class, () -> buildClient(API_KEY).fetch(URL));
        assertTrue(ex.getMessage().contains("invalid response"));
    }

    @Test
    public void testFetch_noCredit() {
        // 准备参数
        server.enqueue(Response.json(402, "{\"error\":{\"code\":\"payment_required\",\"message\":\"No credit left\"}}"));

        // 调用，并断言异常
        IllegalStateException ex = assertThrows(IllegalStateException.class, () -> buildClient(API_KEY).fetch(URL));
        assertTrue(ex.getMessage().contains("status = 402, message = No credit left"));
    }

    @Test
    public void testWebSearchClient_default() {
        // 调用：未指定平台
        YudaoAiProperties properties = new YudaoAiProperties().setWebSearch(new YudaoAiProperties.WebSearch()
                .setEnable(true).setApiKey("sk-xxxx"));

        // 断言：仍为 DeepSeek
        assertInstanceOf(AiDeepSeekWebSearchClient.class, new AiAutoConfiguration().webSearchClient(properties));
    }

    @Test
    public void testWebSearchClient_specStream() {
        // 调用：显式指定 specstream
        YudaoAiProperties properties = new YudaoAiProperties().setWebSearch(new YudaoAiProperties.WebSearch()
                .setEnable(true).setPlatform(AiWebSearchPlatformEnum.SPECSTREAM).setApiKey(API_KEY));

        // 断言
        assertInstanceOf(AiSpecStreamWebSearchClient.class, new AiAutoConfiguration().webSearchClient(properties));
    }

}
