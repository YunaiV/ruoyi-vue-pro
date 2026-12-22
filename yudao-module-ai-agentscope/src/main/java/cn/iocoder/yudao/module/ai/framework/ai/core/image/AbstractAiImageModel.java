package cn.iocoder.yudao.module.ai.framework.ai.core.image;

import cn.hutool.core.io.IORuntimeException;
import cn.hutool.core.util.StrUtil;
import cn.hutool.http.HttpException;
import cn.hutool.http.HttpRequest;
import cn.hutool.http.HttpResponse;
import cn.hutool.http.Method;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.ai.util.AiCommonUtils;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.extern.slf4j.Slf4j;

import java.time.Duration;
import java.util.Map;

/**
 * 绘图模型的基类：默认通过 HTTP 调用「OpenAI 图片生成」结构的接口，响应为 {@code data[].url | b64_json}
 *
 * 请求地址、请求体由子类按平台决定；发起请求、解析响应、把失败转成 {@link IllegalStateException} 在这里统一处理。
 * 响应结构不同的平台覆盖 {@link #parseImage(JsonNode)}，异步任务类的平台基于 {@link #createRequest(Method, String)}、
 * {@link #execute(HttpRequest, String)} 自行编排提交与查询。
 * 失败消息会保存到绘图记录并展示给用户：只包含 HTTP 状态码与平台返回的错误说明，不包含请求地址、密钥；没有重试
 *
 * @author 芋道源码
 */
@Slf4j
public abstract class AbstractAiImageModel implements AiImageModel {

    /**
     * 连接超时
     */
    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(10);
    /**
     * 读取超时：绘图为同步接口，单张图片可能需要数十秒到数分钟
     */
    private static final Duration READ_TIMEOUT = Duration.ofMinutes(3);
    /**
     * 平台错误说明的最大长度
     */
    protected static final int ERROR_MESSAGE_MAX_LENGTH = 300;

    /**
     * API 密钥
     */
    protected final String apiKey;
    /**
     * 平台地址
     */
    protected final String baseUrl;

    protected AbstractAiImageModel(String apiKey, String baseUrl) {
        this.apiKey = apiKey;
        this.baseUrl = StrUtil.removeSuffix(StrUtil.trim(baseUrl), "/");
    }

    @Override
    public AiImageResponse call(AiImageRequest request) {
        HttpRequest httpRequest = createRequest(Method.POST, buildEndpoint())
                .body(JsonUtils.toJsonString(buildBody(request)), "application/json");
        return parseImage(execute(httpRequest, request.getModel()));
    }

    /**
     * 创建请求：校验地址，设置超时与鉴权
     *
     * @param method   请求方法
     * @param endpoint 完整的接口地址
     * @return 请求
     */
    protected HttpRequest createRequest(Method method, String endpoint) {
        // 管理员配置的平台地址：只校验协议，允许内网部署的绘图服务
        AiCommonUtils.validateProviderUrl(endpoint);
        HttpRequest httpRequest = HttpRequest.of(endpoint).method(method)
                .setConnectionTimeout((int) CONNECT_TIMEOUT.toMillis()).setReadTimeout((int) READ_TIMEOUT.toMillis());
        if (StrUtil.isNotBlank(apiKey)) {
            httpRequest.header("Authorization", "Bearer " + apiKey);
        }
        return httpRequest;
    }

    /**
     * 发起请求，返回 2xx 响应的 JSON；非 2xx、不可达或超时，转成 {@link IllegalStateException}
     *
     * @param httpRequest 请求
     * @param model       模型标识，只用于日志
     * @return 响应的 JSON
     */
    protected JsonNode execute(HttpRequest httpRequest, String model) {
        try (HttpResponse response = httpRequest.execute()) {
            String body = StrUtil.utf8Str(response.bodyBytes());
            // 非 2xx：带上平台返回的错误说明（例如说提示词不合规、尺寸不支持）
            if (!response.isOk()) {
                String errorMessage = parseErrorMessage(body);
                throw new IllegalStateException("绘图服务返回 HTTP " + response.getStatus()
                        + (StrUtil.isNotBlank(errorMessage) ? "：" + errorMessage : ""));
            }
            return JsonUtils.parseTree(body);
        } catch (IORuntimeException | HttpException ex) { // hutool 把连接失败、超时包装成这两类运行时异常
            log.warn("[execute][绘图模型({}) 调用失败 type({})]", model, ex.getClass().getSimpleName());
            throw new IllegalStateException("绘图服务不可达或超时");
        }
    }

    /**
     * 解析第一张图片：默认按 OpenAI 结构 {@code data[0].url | b64_json}
     *
     * @param root 响应的 JSON
     * @return 绘图结果
     */
    protected AiImageResponse parseImage(JsonNode root) {
        JsonNode image = root.path("data").path(0);
        String url = image.path("url").asText(null);
        String b64Json = image.path("b64_json").asText(null);
        if (StrUtil.isAllBlank(url, b64Json)) {
            throw new IllegalStateException("绘图服务没有返回图片");
        }
        return new AiImageResponse(url, b64Json);
    }

    /**
     * 请求地址，由子类按平台的地址规则决定
     *
     * @return 完整的接口地址
     */
    protected abstract String buildEndpoint();

    /**
     * 请求体，由子类按平台的协议决定
     *
     * @param request 绘图请求
     * @return 请求体
     */
    protected abstract Map<String, Object> buildBody(AiImageRequest request);

    /**
     * 解析平台返回的错误说明：兼容 {@code error.message}（OpenAI）与 {@code message}（硅基流动、通义万相、Stability AI）；
     * 不是 JSON 时返回 null
     */
    private static String parseErrorMessage(String body) {
        if (StrUtil.isBlank(body)) {
            return null;
        }
        try {
            JsonNode root = JsonUtils.parseTree(body);
            String message = root.path("error").path("message").asText(null);
            if (StrUtil.isBlank(message)) {
                message = root.path("message").asText(null);
            }
            return StrUtil.maxLength(message, ERROR_MESSAGE_MAX_LENGTH);
        } catch (RuntimeException ex) {
            return null;
        }
    }

}
