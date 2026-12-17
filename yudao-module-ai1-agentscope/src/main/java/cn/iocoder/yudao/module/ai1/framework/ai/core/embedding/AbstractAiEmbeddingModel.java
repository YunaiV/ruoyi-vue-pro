package cn.iocoder.yudao.module.ai1.framework.ai.core.embedding;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.io.IORuntimeException;
import cn.hutool.core.util.StrUtil;
import cn.hutool.http.HttpException;
import cn.hutool.http.HttpRequest;
import cn.hutool.http.HttpResponse;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.ai1.util.AiCommonUtils;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.extern.slf4j.Slf4j;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 向量模型的基类：通过 HTTP 调用供应商的向量化接口
 *
 * 请求地址、请求体、响应里向量数组的位置由子类按协议决定；分批、发起请求（超时、密钥、自定义请求头）、
 * 把失败转成消息已脱敏的 {@link IllegalStateException} 在这里统一处理。没有重试
 *
 * @author 芋道源码
 */
@Slf4j
public abstract class AbstractAiEmbeddingModel implements AiEmbeddingModel {

    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(10);
    private static final Duration READ_TIMEOUT = Duration.ofSeconds(60);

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
     * 单次请求的最大文本数
     */
    private final int batchSize;

    protected AbstractAiEmbeddingModel(String apiKey, String url, Map<String, String> headers, String model, int batchSize) {
        this.apiKey = apiKey;
        this.url = url;
        this.headers = headers;
        this.model = model;
        this.batchSize = batchSize;
    }

    @Override
    public List<float[]> embed(List<String> texts) {
        List<float[]> vectors = new ArrayList<>(texts.size());
        for (List<String> batch : CollUtil.split(texts, batchSize)) {
            vectors.addAll(embedBatch(batch));
        }
        return vectors;
    }

    /**
     * 请求地址，由子类按供应商的地址规则决定
     */
    protected abstract String buildEndpoint();

    /**
     * 请求体，由子类按协议决定
     */
    protected abstract Map<String, Object> buildBody(List<String> texts);

    /**
     * 从响应里取出向量，顺序与请求的文本一致，由子类按协议决定
     *
     * @return 向量；响应格式不正确时返回 null
     */
    protected abstract List<float[]> parseVectors(JsonNode root, int size);

    /**
     * 对一批文本发起一次向量化请求，并解析返回的向量
     */
    private List<float[]> embedBatch(List<String> texts) {
        // 1. 请求：超时、请求体、密钥、自定义请求头；管理员配置的供应商地址只校验协议，允许内网部署
        String endpoint = buildEndpoint();
        AiCommonUtils.validateProviderUrl(endpoint);
        HttpRequest request = HttpRequest.post(endpoint)
                .setConnectionTimeout((int) CONNECT_TIMEOUT.toMillis()).setReadTimeout((int) READ_TIMEOUT.toMillis())
                .body(JsonUtils.toJsonString(buildBody(texts)), "application/json");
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
        // 2. 调用并解析
        try (HttpResponse response = request.execute()) {
            // 非 2xx：响应体可能带请求细节，只给状态码
            if (!response.isOk()) {
                throw new IllegalStateException("向量化服务返回 HTTP " + response.getStatus());
            }
            List<float[]> vectors = parseVectors(JsonUtils.parseTree(StrUtil.utf8Str(response.bodyBytes())), texts.size());
            if (vectors == null || vectors.size() != texts.size()) {
                throw new IllegalStateException("向量化服务返回的向量数量不正确");
            }
            return vectors;
        } catch (IORuntimeException | HttpException ex) { // hutool 把连接失败、超时包装成这两类运行时异常
            log.warn("[embedBatch][向量模型({}) 调用失败 type({})]", model, ex.getClass().getSimpleName());
            throw new IllegalStateException("向量化服务不可达或超时");
        }
    }

    /**
     * 把 JSON 数组解析为向量
     */
    protected static float[] toVector(JsonNode array) {
        if (array == null || !array.isArray()) {
            return null;
        }
        float[] vector = new float[array.size()];
        for (int i = 0; i < vector.length; i++) {
            vector[i] = (float) array.get(i).asDouble();
        }
        return vector;
    }

}
