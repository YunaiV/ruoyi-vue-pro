package cn.iocoder.yudao.module.ai.framework.ai.core.rerank;

import cn.hutool.core.io.IORuntimeException;
import cn.hutool.core.util.StrUtil;
import cn.hutool.http.HttpException;
import cn.hutool.http.HttpRequest;
import cn.hutool.http.HttpResponse;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.ai.util.AiCommonUtils;
import com.alibaba.cloud.ai.document.DocumentWithScore;
import com.alibaba.cloud.ai.model.RerankModel;
import com.alibaba.cloud.ai.model.RerankOptions;
import com.alibaba.cloud.ai.model.RerankRequest;
import com.alibaba.cloud.ai.model.RerankResponse;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.document.Document;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 重排模型的基类：通过 HTTP 调用供应商的重排接口
 *
 * 请求地址、请求体由子类按协议决定；发起请求（超时、密钥、自定义请求头）、解析响应、把失败转成 {@link AiRerankException} 在这里统一处理。
 * 调用失败的消息已脱敏，由调用方决定降级还是提示；没有重试
 *
 * @author 芋道源码
 */
@Slf4j
public abstract class AbstractAiRerankModel implements RerankModel {

    /**
     * 默认的连接超时
     */
    protected static final Duration DEFAULT_CONNECT_TIMEOUT = Duration.ofSeconds(10);
    /**
     * 默认的读取超时：候选分段较多、模型较慢时单次重排可能需要数十秒
     */
    protected static final Duration DEFAULT_READ_TIMEOUT = Duration.ofSeconds(60);

    /**
     * API 密钥，可空；非空时以 Bearer 方式发送
     */
    protected final String apiKey;
    /**
     * 供应商地址
     */
    protected final String url;
    /**
     * 供应商的自定义请求头，可空
     */
    protected final Map<String, String> headers;
    /**
     * 模型标识
     */
    protected final String model;
    /**
     * 连接超时
     */
    protected final Duration connectTimeout;
    /**
     * 读取超时
     */
    protected final Duration readTimeout;

    protected AbstractAiRerankModel(String apiKey, String url, Map<String, String> headers, String model) {
        this(apiKey, url, headers, model, DEFAULT_CONNECT_TIMEOUT, DEFAULT_READ_TIMEOUT);
    }

    /**
     * 指定超时创建，仅供子类的单元测试缩短超时
     */
    protected AbstractAiRerankModel(String apiKey, String url, Map<String, String> headers, String model,
                                    Duration connectTimeout, Duration readTimeout) {
        this.apiKey = apiKey;
        this.url = url;
        this.headers = headers;
        this.model = model;
        this.connectTimeout = connectTimeout;
        this.readTimeout = readTimeout;
    }

    @Override
    public RerankResponse call(RerankRequest request) {
        List<Document> documents = request.getInstructions();
        try (HttpResponse response = buildHttpRequest(request.getQuery(), documents, request.getOptions()).execute()) {
            // 1. 非 2xx：响应体可能带请求细节，只给状态码
            if (!response.isOk()) {
                throw new AiRerankException("重排服务返回 HTTP " + response.getStatus());
            }
            // 2. 解析结果
            return new RerankResponse(parseResults(StrUtil.utf8Str(response.bodyBytes()), documents));
        } catch (AiRerankException ex) {
            log.warn("[call][重排模型({}) 调用失败({})]", model, ex.getMessage());
            throw ex;
        } catch (IORuntimeException | HttpException ex) { // hutool 把连接失败、超时包装成这两类运行时异常
            log.warn("[call][重排模型({}) 调用失败，异常类型({})]", model, ex.getClass().getSimpleName());
            throw new AiRerankException("重排服务不可达或超时");
        } catch (RuntimeException ex) { // 地址不合法、响应无法解析等
            log.warn("[call][重排模型({}) 重排失败({})]", model, ex.getMessage());
            throw new AiRerankException("重排失败");
        }
    }

    /**
     * 请求地址，由子类按供应商的地址规则决定
     *
     * @return 完整的接口地址
     */
    protected abstract String buildEndpoint();

    /**
     * 请求体，由子类按协议决定
     *
     * @param model 模型标识：请求级参数指定了就用请求级的，否则是创建时指定的
     * @param query 查询
     * @param texts 候选文档的正文，按顺序
     * @param topN  返回的最大条数
     * @return 请求体
     */
    protected abstract Map<String, Object> buildBody(String model, String query, List<String> texts, int topN);

    /**
     * 通用协议的请求体：model / query / documents / top_n
     *
     * 硅基流动、Jina、Cohere 兼容的 /rerank 接口，以及 DashScope 的 OpenAI 兼容重排接口都是这个结构
     */
    protected static Map<String, Object> buildCompatibleBody(String model, String query, List<String> texts, int topN) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", model);
        body.put("query", query);
        body.put("documents", texts);
        body.put("top_n", topN);
        return body;
    }

    // TODO DONE @AI：方法内注释；
    /**
     * 构造请求
     *
     * @param query     查询
     * @param documents 候选文档
     * @param options   请求级参数，可空
     * @return 请求
     */
    private HttpRequest buildHttpRequest(String query, List<Document> documents, RerankOptions options) {
        // 1. 请求级参数：模型、返回条数
        String requestModel = options != null && StrUtil.isNotBlank(options.getModel()) ? options.getModel() : model;
        int topN = options != null && options.getTopN() != null ? options.getTopN() : documents.size();
        List<String> texts = new ArrayList<>(documents.size());
        documents.forEach(document -> texts.add(document.getText()));

        // 2. 请求地址、请求体：由子类按协议决定
        String endpoint = buildEndpoint();
        Map<String, Object> body = buildBody(requestModel, query, texts, topN);
        // 管理员配置的供应商地址：只校验协议，允许内网部署的重排服务
        AiCommonUtils.validateProviderUrl(endpoint);

        // 3. 请求：超时、请求体、密钥、自定义请求头
        HttpRequest request = HttpRequest.post(endpoint)
                .setConnectionTimeout((int) connectTimeout.toMillis()).setReadTimeout((int) readTimeout.toMillis())
                .body(JsonUtils.toJsonString(body), "application/json");
        if (StrUtil.isNotBlank(apiKey)) {
            request.header("Authorization", "Bearer " + apiKey);
        }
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
     * 解析响应：兼容 results（通用协议）与 output.results（DashScope 原生协议），按下标对应回候选文档，按分数降序
     *
     * @param responseBody 响应体
     * @param documents    候选文档
     * @return 重排结果；下标越界的结果忽略，没有结果时为空列表
     */
    private static List<DocumentWithScore> parseResults(String responseBody, List<Document> documents) {
        // 1. 定位结果数组
        JsonNode root = JsonUtils.parseTree(responseBody);
        JsonNode results = root.path("output").path("results");
        if (!results.isArray()) {
            results = root.path("results");
        }
        List<DocumentWithScore> list = new ArrayList<>();
        if (!results.isArray()) {
            return list;
        }
        // 2. 按下标对应回候选文档
        for (JsonNode item : results) {
            int index = item.path("index").asInt(-1);
            if (index < 0 || index >= documents.size()) {
                continue;
            }
            list.add(DocumentWithScore.builder().withDocument(documents.get(index))
                    .withScore(item.path("relevance_score").asDouble(item.path("score").asDouble())).build());
        }
        // 3. 按分数降序
        list.sort((a, b) -> Double.compare(b.getScore(), a.getScore()));
        return list;
    }

}
