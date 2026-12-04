package cn.iocoder.yudao.module.ai1.framework.ai.core.webserch.specstream;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.lang.Assert;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.ai1.framework.ai.core.webserch.AiWebFetchResponse;
import cn.iocoder.yudao.module.ai1.framework.ai.core.webserch.AiWebSearchClient;
import cn.iocoder.yudao.module.ai1.framework.ai.core.webserch.AiWebSearchRequest;
import cn.iocoder.yudao.module.ai1.framework.ai.core.webserch.AiWebSearchResponse;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.core.type.TypeReference;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.Exceptions;

import java.net.URI;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.TimeoutException;

/**
 * SpecStream {@link AiWebSearchClient} 实现类
 *
 * 1. 必须配置 API Key，通过 Authorization: Bearer 访问；未配置时直接失败，不发出请求
 * 2. 搜索使用 fast 档位；成功的响应体统一包装在 data 中
 * 3. 失败时返回接口路径、HTTP 状态码和 SpecStream 返回的 error.message，不返回、不记录请求内容：其中可能带有搜索词、网页地址
 *
 * @see <a href="https://specstream.ai/docs">SpecStream API</a>
 */
@Slf4j
public class AiSpecStreamWebSearchClient implements AiWebSearchClient {

    public static final String BASE_URL = "https://api.specstream.ai";

    private static final String SEARCH_URI = "/v1/web-search";
    private static final String FETCH_URI = "/v1/extract";

    /**
     * 示例 API Key：application.yaml 中的默认值，视为未配置
     */
    private static final String SAMPLE_API_KEY = "sk-xxxx";
    /**
     * 搜索档位：fast 更快、更便宜
     */
    private static final String SPEED = "fast";
    /**
     * 网页读取格式
     */
    private static final String FORMAT = "markdown";
    /**
     * 网页读取成功的状态；其它状态（blocked、not_found、failed 等）HTTP 状态码仍为 200
     */
    private static final String STATUS_OK = "ok";

    /**
     * 返回结果的条数范围：与 {@link AiWebSearchRequest#getCount()} 的校验一致
     */
    private static final int MIN_COUNT = 1;
    private static final int MAX_COUNT = 50;
    /**
     * 错误信息的最大长度
     */
    private static final int MAX_ERROR_LENGTH = 200;

    /**
     * 单个请求的默认超时时间，包括建立连接、等待响应头、读取结果
     */
    private static final Duration DEFAULT_TIMEOUT = Duration.ofSeconds(30);
    /**
     * 单个响应的最大字节数：extract 返回整页正文
     */
    private static final int MAX_RESPONSE_SIZE = 4 * 1024 * 1024;

    private final WebClient webClient;
    private final boolean configured;
    private final Duration timeout;

    public AiSpecStreamWebSearchClient(String apiKey) {
        this(BASE_URL, apiKey, DEFAULT_TIMEOUT);
    }

    public AiSpecStreamWebSearchClient(String baseUrl, String apiKey, Duration timeout) {
        String key = StrUtil.trim(apiKey);
        this.configured = StrUtil.isNotEmpty(key) && !SAMPLE_API_KEY.equals(key);
        this.timeout = timeout;
        this.webClient = WebClient.builder()
                .baseUrl(baseUrl)
                .defaultHeaders(headers -> {
                    headers.setContentType(MediaType.APPLICATION_JSON);
                    headers.setAccept(Collections.singletonList(MediaType.APPLICATION_JSON));
                    if (configured) {
                        headers.setBearerAuth(key);
                    }
                })
                .codecs(codecs -> codecs.defaultCodecs().maxInMemorySize(MAX_RESPONSE_SIZE))
                .build();
    }

    @Override
    public AiWebSearchResponse search(AiWebSearchRequest request) {
        Assert.notBlank(request.getQuery(), "query 不能为空");
        // 1. 请求
        Integer count = request.getCount() != null ? Math.max(MIN_COUNT, Math.min(request.getCount(), MAX_COUNT)) : null;
        SearchRequest searchRequest = new SearchRequest().setQ(StrUtil.trim(request.getQuery()))
                .setNum(count).setSpeed(SPEED);
        SearchData data = post(SEARCH_URI, searchRequest, new TypeReference<DataResponse<SearchData>>() {});
        if (data.getSources() == null) {
            throw buildException(SEARCH_URI, "invalid response");
        }

        // 2. 转换结果：snippet 为空时使用 highlights；只保留 http(s) 网页；官方不返回总匹配数，使用本次返回条数
        List<AiWebSearchResponse.WebPage> pages = new ArrayList<>();
        for (SearchSource source : data.getSources()) {
            String host = getHttpHost(source.getUrl());
            if (host == null) {
                continue;
            }
            String highlights = CollUtil.isEmpty(source.getHighlights()) ? null
                    : CollUtil.join(source.getHighlights(), "\n\n");
            String snippet = StrUtil.blankToDefault(source.getSnippet(), highlights);
            pages.add(new AiWebSearchResponse.WebPage().setName(StrUtil.blankToDefault(source.getSite(), host))
                    .setTitle(StrUtil.blankToDefault(source.getTitle(), host)).setUrl(source.getUrl())
                    .setSnippet(snippet)
                    .setSummary(Boolean.TRUE.equals(request.getSummary()) ? StrUtil.blankToDefault(highlights, snippet) : null));
        }
        return new AiWebSearchResponse().setTotal((long) pages.size()).setLists(pages);
    }

    @Override
    public AiWebFetchResponse fetch(String url) {
        Assert.notBlank(url, "url 不能为空");
        // 1. 请求：每次只读取一个网页
        FetchRequest fetchRequest = new FetchRequest().setUrls(Collections.singletonList(url)).setFormat(FORMAT);
        FetchData data = post(FETCH_URI, fetchRequest, new TypeReference<DataResponse<FetchData>>() {});
        FetchPage page = CollUtil.getFirst(data.getResults());
        if (page == null) {
            throw buildException(FETCH_URI, "invalid response");
        }
        // 2. 读取失败时，HTTP 状态码仍为 200，错误在单条结果的 status 中：只返回 status，reason 等可能带有网页地址
        if (!STATUS_OK.equals(page.getStatus())) {
            throw buildException(FETCH_URI, "page status = " + page.getStatus());
        }

        // 3. 转换结果
        return new AiWebFetchResponse().setTitle(page.getTitle()).setUrl(url).setContent(page.getText());
    }

    /**
     * 发送 POST 请求，并解析 data 中的结果
     *
     * @param uri 接口路径
     * @param body 请求体
     * @param responseType 结果类型
     * @return data 中的结果
     */
    private <T> T post(String uri, Object body, TypeReference<DataResponse<T>> responseType) {
        if (!configured) {
            throw buildException(uri, "api key is not configured");
        }
        ResponseEntity<String> entity;
        try {
            entity = webClient.post()
                    .uri(uri)
                    .bodyValue(body)
                    .exchangeToMono(response -> response.toEntity(String.class))
                    .timeout(timeout)
                    .block();
        } catch (RuntimeException ex) {
            // 网络、超时等异常的信息里，可能带有请求内容
            throw buildException(uri, Exceptions.unwrap(ex) instanceof TimeoutException ? "timeout" : "request failed");
        }
        if (entity == null) {
            throw buildException(uri, "empty response");
        }
        int status = entity.getStatusCode().value();
        if (!entity.getStatusCode().is2xxSuccessful()) {
            throw buildException(uri, "status = " + status + getErrorMessage(entity.getBody()));
        }
        DataResponse<T> response = StrUtil.isBlank(entity.getBody()) ? null
                : JsonUtils.parseObjectQuietly(entity.getBody(), responseType);
        if (response == null || response.getData() == null) {
            throw buildException(uri, "invalid response");
        }
        return response.getData();
    }

    /**
     * 获得错误响应中的 error.message；没有时返回空串
     */
    private static String getErrorMessage(String body) {
        ErrorResponse response = JsonUtils.parseObjectQuietly(body, ErrorResponse.class);
        if (response == null || response.getError() == null || StrUtil.isBlank(response.getError().getMessage())) {
            return "";
        }
        return ", message = " + StrUtil.maxLength(response.getError().getMessage(), MAX_ERROR_LENGTH);
    }

    private static IllegalStateException buildException(String uri, String error) {
        log.error("[AiSpecStreamWebSearchClient] 调用失败！接口: [{}]，错误: [{}]", uri, error);
        return new IllegalStateException(String.format("[AiSpecStreamWebSearchClient] 调用失败！uri = %s, error = %s",
                uri, error));
    }

    /**
     * 获得 http(s) 网页的域名；其它协议或无效地址返回 null
     */
    private static String getHttpHost(String url) {
        if (StrUtil.isBlank(url)) {
            return null;
        }
        try {
            URI uri = URI.create(url);
            return StrUtil.equalsAnyIgnoreCase(uri.getScheme(), "http", "https") ? uri.getHost() : null;
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    /**
     * 搜索请求参数
     */
    @Data
    @JsonInclude(value = JsonInclude.Include.NON_NULL)
    public static class SearchRequest {

        private String q;
        private Integer num;
        private String speed;

    }

    /**
     * 网页读取请求参数
     */
    @Data
    public static class FetchRequest {

        private List<String> urls;
        private String format;

    }

    /**
     * 成功响应：结果包装在 data 中
     */
    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class DataResponse<T> {

        private T data;

    }

    /**
     * 搜索结果
     */
    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class SearchData {

        private List<SearchSource> sources;

    }

    /**
     * 搜索结果中的网页
     */
    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class SearchSource {

        private String url;
        private String title;
        private String snippet;
        /**
         * 网站域名，例如说 example.com
         */
        private String site;
        private List<String> highlights;

    }

    /**
     * 读取结果：每个 URL 一条，顺序与请求相同
     */
    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class FetchData {

        private List<FetchPage> results;

    }

    /**
     * 读取结果中的网页：status 为 ok 时有 title、text；其它状态只有 reason
     */
    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class FetchPage {

        private String status;
        private String title;
        /**
         * 网页正文，Markdown 格式
         */
        private String text;

    }

    /**
     * 错误响应
     */
    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class ErrorResponse {

        private ErrorDetail error;

        @Data
        @JsonIgnoreProperties(ignoreUnknown = true)
        public static class ErrorDetail {

            private String code;
            private String message;

        }

    }

}
