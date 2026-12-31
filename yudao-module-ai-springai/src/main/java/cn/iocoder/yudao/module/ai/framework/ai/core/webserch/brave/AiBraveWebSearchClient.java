package cn.iocoder.yudao.module.ai.framework.ai.core.webserch.brave;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.lang.Assert;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.http.HtmlUtil;
import cn.iocoder.yudao.module.ai.framework.ai.core.webserch.AiWebFetchResponse;
import cn.iocoder.yudao.module.ai.framework.ai.core.webserch.AiWebSearchClient;
import cn.iocoder.yudao.module.ai.framework.ai.core.webserch.AiWebSearchRequest;
import cn.iocoder.yudao.module.ai.framework.ai.core.webserch.AiWebSearchResponse;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.util.Collections;
import java.util.List;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.filterList;

/**
 * Brave {@link AiWebSearchClient} 实现类：Brave Search API
 *
 * 1. 请求方式参考自有 Agent Utils 的 BraveWebSearchTool：GET /res/v1/web/search，请求头 X-Subscription-Token，参数 q、count
 * 2. 直接解析 API 的结构化结果（web.results 的 title、url、description），不使用 BraveWebSearchTool 输出的成品字符串
 * 3. Brave 没有网页读取接口，{@link #isFetchSupported()} 为 false，不提供 web_fetch
 *
 * @see <a href="https://api-dashboard.search.brave.com/app/documentation/web-search/get-started">Brave Search API</a>
 *
 * @author 芋道源码
 */
@Slf4j
public class AiBraveWebSearchClient implements AiWebSearchClient {

    /**
     * 接口地址
     */
    public static final String BASE_URL = "https://api.search.brave.com";

    /**
     * 网页的默认、最大返回条数：Brave 单次最多 20 条
     */
    private static final int DEFAULT_COUNT = 10;
    /**
     * 单次搜索的最大数量
     */
    private static final int MAX_COUNT = 20;

    private final WebClient webClient;

    public AiBraveWebSearchClient(String apiKey) {
        this(BASE_URL, apiKey);
    }

    public AiBraveWebSearchClient(String baseUrl, String apiKey) {
        Assert.notBlank(apiKey, "Brave 搜索的 apiKey 不能为空");
        this.webClient = WebClient.builder()
                .baseUrl(baseUrl)
                .defaultHeaders(headers -> {
                    headers.setAccept(Collections.singletonList(MediaType.APPLICATION_JSON));
                    headers.set("X-Subscription-Token", apiKey);
                })
                .build();
    }

    @Override
    public AiWebSearchResponse search(AiWebSearchRequest request) {
        Assert.notBlank(request.getQuery(), "query 不能为空");
        // 1. 请求
        int count = Math.min(ObjUtil.defaultIfNull(request.getCount(), DEFAULT_COUNT), MAX_COUNT);
        SearchResponse response = webClient.get()
                .uri(uriBuilder -> uriBuilder.path("/res/v1/web/search")
                        .queryParam("q", "{q}").queryParam("count", count).build(request.getQuery()))
                .retrieve()
                .onRawStatus(status -> HttpStatusCode.valueOf(status).isError(), this::buildException)
                .bodyToMono(SearchResponse.class)
                .block();
        if (response == null) {
            throw new IllegalStateException("[search][搜索结果为空]");
        }

        // 2. 转换结果：只取网页结果，缺少标题或地址的跳过；描述中的高亮标签去掉
        List<Result> results = response.getWeb() != null ? response.getWeb().getResults() : null;
        results = filterList(results, result -> result != null
                && StrUtil.isNotBlank(result.getTitle()) && StrUtil.isNotBlank(result.getUrl()));
        AiWebSearchResponse result = new AiWebSearchResponse().setTotal((long) results.size());
        if (CollUtil.isEmpty(results)) {
            return result.setLists(Collections.emptyList());
        }
        return result.setLists(convertList(results, page -> new AiWebSearchResponse.WebPage()
                .setTitle(cleanText(page.getTitle())).setUrl(page.getUrl())
                .setSnippet(cleanText(page.getDescription()))));
    }

    @Override
    public AiWebFetchResponse fetch(String url) {
        throw new UnsupportedOperationException("Brave 搜索没有网页读取接口");
    }

    @Override
    public boolean isFetchSupported() {
        return false;
    }

    /**
     * 去掉 HTML 标签（Brave 用 strong 标记命中的关键词）并还原转义字符
     */
    private static String cleanText(String text) {
        return StrUtil.isEmpty(text) ? text : HtmlUtil.unescape(HtmlUtil.cleanHtmlTag(text)).trim();
    }

    private Mono<? extends Throwable> buildException(ClientResponse response) {
        return response.bodyToMono(String.class).defaultIfEmpty("").map(body -> {
            log.error("[buildException][AiBraveWebSearchClient 调用失败！状态码({})，响应数据({})]", response.rawStatusCode(), body);
            return new IllegalStateException(String.format("[AiBraveWebSearchClient] 调用失败！status = %s, body = %s",
                    response.rawStatusCode(), StrUtil.maxLength(body, 500)));
        });
    }

    /**
     * 搜索响应
     */
    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class SearchResponse {

        /**
         * 网页结果
         */
        private Web web;

    }

    /**
     * 网页结果
     */
    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Web {

        /**
         * 结果列表
         */
        private List<Result> results;

    }

    /**
     * 单条网页
     */
    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Result {

        /**
         * 标题，可能带 HTML 标签与实体
         */
        private String title;
        /**
         * 网页地址
         */
        private String url;
        /**
         * 摘要，可能带 HTML 标签与实体
         */
        private String description;

    }

}
