package cn.iocoder.yudao.module.ai.framework.ai.core.websearch;

import cn.hutool.core.net.URLDecoder;
import cn.iocoder.yudao.module.ai.framework.ai.core.ocr.OcrStubServer;
import cn.iocoder.yudao.module.ai.framework.ai.core.ocr.OcrStubServer.Request;
import cn.iocoder.yudao.module.ai.framework.ai.core.ocr.OcrStubServer.Response;
import cn.iocoder.yudao.module.ai.framework.ai.core.webserch.AiWebSearchRequest;
import cn.iocoder.yudao.module.ai.framework.ai.core.webserch.AiWebSearchResponse;
import cn.iocoder.yudao.module.ai.framework.ai.core.webserch.brave.AiBraveWebSearchClient;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link AiBraveWebSearchClient} 的单元测试：通过本地 HTTP 桩服务验证真实发出的请求和对响应的处理
 *
 * @author 芋道源码
 */
public class AiBraveWebSearchClientTest {

    private static final String API_KEY = "brave-search-test-token";

    private OcrStubServer server;
    private AiBraveWebSearchClient client;

    @BeforeEach
    public void setUp() throws Exception {
        server = new OcrStubServer();
        client = new AiBraveWebSearchClient(server.baseUrl(), API_KEY);
    }

    @AfterEach
    public void tearDown() {
        server.close();
    }

    @Test
    public void testSearch_success() {
        // 准备参数：网页结果带高亮标签与转义字符；缺少地址的结果跳过；视频结果不取
        server.enqueue(Response.json(200, "{\"type\":\"search\",\"web\":{\"type\":\"search\",\"results\":["
                + "{\"title\":\"<strong>芋道</strong>源码\",\"url\":\"https://www.iocoder.cn\","
                + "\"description\":\"Spring Boot &amp; <strong>AI</strong> 项目\",\"page_age\":\"2026-01-01\"},"
                + "{\"title\":\"没有地址\"}]},"
                + "\"videos\":{\"results\":[{\"title\":\"视频\",\"url\":\"https://video.example.com\"}]}}"));

        // 调用
        AiWebSearchResponse response = client.search(new AiWebSearchRequest().setQuery("芋道 源码").setCount(5));
        // 断言：结果
        assertEquals(1L, response.getTotal());
        assertEquals(1, response.getLists().size());
        AiWebSearchResponse.WebPage page = response.getLists().get(0);
        assertEquals("芋道源码", page.getTitle());
        assertEquals("https://www.iocoder.cn", page.getUrl());
        assertEquals("Spring Boot & AI 项目", page.getSnippet());
        assertNull(page.getSummary());
        // 断言：请求
        Request request = server.lastRequest();
        assertEquals("GET", request.method());
        assertEquals("/res/v1/web/search", request.path());
        assertEquals(API_KEY, request.header("X-Subscription-Token"));
        String query = URLDecoder.decode(request.rawQuery(), StandardCharsets.UTF_8);
        assertTrue(query.contains("q=芋道 源码"), query);
        assertTrue(query.contains("count=5"), query);
    }

    @Test
    public void testSearch_countDefaultAndMaxAndEmpty() {
        // 准备参数
        server.enqueue(Response.json(200, "{\"type\":\"search\"}"));
        server.enqueue(Response.json(200, "{\"web\":{\"results\":[]}}"));

        // 调用：不传条数、超过上限
        AiWebSearchResponse response = client.search(new AiWebSearchRequest().setQuery("a"));
        AiWebSearchResponse response2 = client.search(new AiWebSearchRequest().setQuery("a").setCount(50));
        // 断言：没有网页结果时为空；条数默认 10，最多 20
        assertEquals(0L, response.getTotal());
        assertTrue(response.getLists().isEmpty());
        assertTrue(response2.getLists().isEmpty());
        assertTrue(server.requests().get(0).rawQuery().contains("count=10"));
        assertTrue(server.requests().get(1).rawQuery().contains("count=20"));
    }

    @Test
    public void testSearch_httpError() {
        // 准备参数
        server.enqueue(Response.json(429, "{\"type\":\"ErrorResponse\",\"error\":{\"code\":\"RATE_LIMITED\"}}"));

        // 调用，并断言异常：带状态码与响应，不带订阅 Token
        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> client.search(new AiWebSearchRequest().setQuery("a").setCount(5)));
        // 断言
        assertTrue(ex.getMessage().contains("429"), ex.getMessage());
        assertTrue(ex.getMessage().contains("RATE_LIMITED"), ex.getMessage());
        assertFalse(ex.getMessage().contains(API_KEY));
    }

    @Test
    public void testFetch_notSupported() {
        assertFalse(client.isFetchSupported());
        assertThrows(UnsupportedOperationException.class, () -> client.fetch("https://www.iocoder.cn"));
        assertTrue(server.requests().isEmpty());
    }

}
