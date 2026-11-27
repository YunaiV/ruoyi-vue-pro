package cn.iocoder.yudao.module.ai.service.knowledge.search.rerank;

import cn.hutool.core.map.MapUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.http.HttpRequest;
import cn.hutool.http.HttpResponse;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.ai.dal.dataobject.model.AiModelDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.model.AiModelProviderDO;
import cn.iocoder.yudao.module.ai.enums.model.AiPlatformEnum;
import cn.iocoder.yudao.module.ai.service.knowledge.search.bo.AiKnowledgeRerankRespBO;
import cn.iocoder.yudao.module.ai.util.AiCommonUtils;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

// TODO @AI：是不是其它的 rerank client 封装下 ？这样，这个类就没必要了噢？？？感觉会更好？rerank model？
/**
 * AI 知识库重排模型的 HTTP 客户端：按平台构造请求、解析响应
 *
 * <ul>
 *     <li>阿里（DashScope）：text-rerank 原生接口，供应商地址为空时使用官方地址</li>
 *     <li>其它平台（硅基流动、Jina、Cohere 兼容）：{供应商地址}/rerank，请求 model / query / documents / top_n</li>
 * </ul>
 * 模型、供应商的校验与失败降级由检索 Service 负责
 *
 * @author 芋道源码
 */
@Component
public class AiKnowledgeRerankClient {

    // TODO @AI：alibaba ai 有地址么？注释下；
    private static final String DASHSCOPE_RERANK_URL =
            "https://dashscope.aliyuncs.com/api/v1/services/rerank/text-rerank/text-rerank";
    // TODO @AI：会不会太短，拉长一点？或者 properties 配置下把。5、/20 太短了；
    /**
     * 连接超时
     */
    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(5);
    /**
     * 读取超时
     */
    private static final Duration READ_TIMEOUT = Duration.ofSeconds(20);

    /**
     * 调用重排服务
     *
     * @return 响应；状态码由调用方判断。连接失败、超时由 hutool 抛出运行时异常
     */
    public HttpResponse send(AiModelDO model, AiModelProviderDO provider, String query, List<String> documents, int topN) {
        return buildRequest(model, provider, query, documents, topN).execute();
    }

    /**
     * 构造请求
     */
    // TODO @AI：方法内注释；
    public static HttpRequest buildRequest(AiModelDO model, AiModelProviderDO provider, String query,
                                           List<String> documents, int topN) {
        String apiKey = AiCommonUtils.resolveSpringPlaceholders(provider.getApiKey());
        String url = AiCommonUtils.resolveSpringPlaceholders(provider.getUrl());
        Map<String, Object> body = new LinkedHashMap<>();
        String endpoint;
        if (AiPlatformEnum.ALIBABA.getPlatform().equals(provider.getPlatform())) {
            endpoint = StrUtil.isBlank(url) ? DASHSCOPE_RERANK_URL
                    : (StrUtil.containsIgnoreCase(url, "text-rerank") ? url : DASHSCOPE_RERANK_URL);
            body.put("model", model.getModel());
            body.put("input", MapUtil.<String, Object>builder().put("query", query).put("documents", documents).build());
            body.put("parameters", MapUtil.<String, Object>builder().put("top_n", topN).put("return_documents", false).build());
        } else {
            if (StrUtil.isBlank(url)) {
                throw new IllegalArgumentException("供应商未配置 API 地址");
            }
            endpoint = StrUtil.removeSuffix(url, "/") + "/rerank";
            body.put("model", model.getModel());
            body.put("query", query);
            body.put("documents", documents);
            body.put("top_n", topN);
        }
        // 管理员配置的供应商地址：只校验协议，允许内网部署的重排服务
        AiCommonUtils.validateProviderUrl(endpoint);
        HttpRequest request = HttpRequest.post(endpoint)
                .setConnectionTimeout((int) CONNECT_TIMEOUT.toMillis()).setReadTimeout((int) READ_TIMEOUT.toMillis())
                .body(JsonUtils.toJsonString(body), "application/json");
        if (StrUtil.isNotBlank(apiKey)) {
            request.header("Authorization", "Bearer " + apiKey);
        }
        Map<String, String> headers = AiCommonUtils.resolveSpringPlaceholders(provider.getHeaders());
        if (headers != null) {
            headers.forEach((name, value) -> {
                if (StrUtil.isNotBlank(name) && value != null) {
                    request.header(name, value);
                }
            });
        }
        return request;
    }

    /**
     * 解析响应：兼容 results（Jina / Cohere / 硅基流动）与 output.results（DashScope），按分数降序
     */
    public static List<AiKnowledgeRerankRespBO.Hit> parseHits(String responseBody, List<Long> chunkIds) {
        JsonNode root = JsonUtils.parseTree(responseBody);
        JsonNode results = root.path("output").path("results");
        if (!results.isArray()) {
            results = root.path("results");
        }
        List<AiKnowledgeRerankRespBO.Hit> hits = new ArrayList<>();
        if (!results.isArray()) {
            return hits;
        }
        for (JsonNode item : results) {
            int index = item.path("index").asInt(-1);
            if (index < 0 || index >= chunkIds.size()) {
                continue;
            }
            hits.add(new AiKnowledgeRerankRespBO.Hit().setChunkId(chunkIds.get(index))
                    .setScore(item.path("relevance_score").asDouble(item.path("score").asDouble())));
        }
        hits.sort((a, b) -> Double.compare(b.getScore(), a.getScore()));
        return hits;
    }

}
