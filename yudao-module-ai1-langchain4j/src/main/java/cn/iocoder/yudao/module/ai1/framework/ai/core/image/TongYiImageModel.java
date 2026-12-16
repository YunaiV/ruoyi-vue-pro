package cn.iocoder.yudao.module.ai1.framework.ai.core.image;

import cn.hutool.core.util.StrUtil;
import cn.hutool.http.HttpRequest;
import cn.hutool.http.Method;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.extern.slf4j.Slf4j;

import java.time.Duration;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * 通义万相（阿里云百炼 DashScope）的绘图模型：异步任务，提交后轮询结果
 *
 * 与 Spring AI Alibaba 的 DashScopeImageModel 对齐：
 * 1. 提交：{@code POST {baseUrl}/api/v1/services/aigc/text2image/image-synthesis}，请求头 {@code X-DashScope-Async: enable}；
 *    请求体只带 model、input.prompt、parameters.size（宽*高）、parameters.n = 1
 * 2. 查询：{@code GET {baseUrl}/api/v1/tasks/{task_id}}，默认每 10 秒一次、最多 5 分钟；
 *    task_status 为 SUCCEEDED 时取 output.results[].url（或 output.choices[].message.content[].image）
 * 3. 只接入万相文生图（wanx 系列、万相 2.5 及以下）的 text2image 接口，即项目绘图已登记的模型；
 *    其它接口（wan2.6-image、qwen-image 等）的型号同样提交到该接口，由平台返回错误说明
 *
 * @author 芋道源码
 */
@Slf4j
public class TongYiImageModel extends AbstractAiImageModel {

    /**
     * 通义官方地址：与 Spring AI 制品一致固定使用，不使用供应商配置的地址（通常是对话的 OpenAI 兼容地址）
     */
    public static final String DEFAULT_BASE_URL = "https://dashscope.aliyuncs.com";

    private static final String SUBMIT_PATH = "/api/v1/services/aigc/text2image/image-synthesis";
    private static final String QUERY_PATH = "/api/v1/tasks/";
    private static final String HEADER_ASYNC = "X-DashScope-Async";
    /**
     * 任务编号的格式：拼接在查询地址中，只允许字母、数字、下划线、中划线
     */
    private static final Pattern TASK_ID_PATTERN = Pattern.compile("[A-Za-z0-9_-]{1,128}");

    /**
     * 默认的查询间隔：与 Spring AI Alibaba 一致，阿里云文档建议 10 秒左右
     */
    private static final Duration DEFAULT_POLL_INTERVAL = Duration.ofSeconds(10);
    /**
     * 默认的等待上限：与 Spring AI Alibaba 一致
     */
    private static final Duration DEFAULT_POLL_TIMEOUT = Duration.ofMinutes(5);

    private final Duration pollInterval;
    private final Duration pollTimeout;

    /**
     * @param apiKey  API 密钥
     * @param baseUrl 平台地址，例如说 {@link #DEFAULT_BASE_URL}
     */
    public TongYiImageModel(String apiKey, String baseUrl) {
        this(apiKey, baseUrl, DEFAULT_POLL_INTERVAL, DEFAULT_POLL_TIMEOUT);
    }

    TongYiImageModel(String apiKey, String baseUrl, Duration pollInterval, Duration pollTimeout) {
        super(apiKey, StrUtil.blankToDefault(baseUrl, DEFAULT_BASE_URL));
        this.pollInterval = pollInterval;
        this.pollTimeout = pollTimeout;
    }

    @Override
    public AiImageResponse call(AiImageRequest request) {
        // 1. 提交异步任务
        HttpRequest submitRequest = createRequest(Method.POST, buildEndpoint()).header(HEADER_ASYNC, "enable")
                .body(JsonUtils.toJsonString(buildBody(request)), "application/json");
        String taskId = execute(submitRequest, request.getModel()).path("output").path("task_id").asText(null);
        if (StrUtil.isBlank(taskId) || !TASK_ID_PATTERN.matcher(taskId).matches()) {
            throw new IllegalStateException("绘图服务没有返回任务编号");
        }

        // 2. 轮询任务结果
        return pollTask(taskId, request.getModel());
    }

    @Override
    protected String buildEndpoint() {
        return baseUrl + SUBMIT_PATH;
    }

    @Override
    protected Map<String, Object> buildBody(AiImageRequest request) {
        Map<String, Object> parameters = new LinkedHashMap<>();
        if (request.getWidth() != null && request.getHeight() != null) {
            parameters.put("size", request.getWidth() + "*" + request.getHeight());
        }
        parameters.put("n", 1);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", request.getModel());
        body.put("input", Collections.singletonMap("prompt", request.getPrompt()));
        body.put("parameters", parameters);
        return body;
    }

    /**
     * 解析成功任务的第一张图片：优先 output.results[].url，其次 output.choices[].message.content[].image
     *
     * @param output 任务结果的 output
     * @return 绘图结果
     */
    @Override
    protected AiImageResponse parseImage(JsonNode output) {
        for (JsonNode result : output.path("results")) {
            String url = result.path("url").asText(null);
            if (StrUtil.isNotBlank(url)) {
                return new AiImageResponse(url, null);
            }
        }
        for (JsonNode choice : output.path("choices")) {
            for (JsonNode content : choice.path("message").path("content")) {
                String url = content.path("image").asText(null);
                if (StrUtil.isNotBlank(url)) {
                    return new AiImageResponse(url, null);
                }
            }
        }
        // 子任务失败时，results 里只有 code、message
        String message = output.path("results").path(0).path("message").asText(null);
        throw new IllegalStateException("绘图服务没有返回图片"
                + (StrUtil.isNotBlank(message) ? "：" + StrUtil.maxLength(message, ERROR_MESSAGE_MAX_LENGTH) : ""));
    }

    /**
     * 轮询任务，直到成功、失败或超过等待上限；查询失败不重试
     *
     * @param taskId 任务编号
     * @param model  模型标识，只用于日志
     * @return 绘图结果
     */
    private AiImageResponse pollTask(String taskId, String model) {
        long deadline = System.currentTimeMillis() + pollTimeout.toMillis();
        while (true) {
            // 1. 查询任务
            JsonNode output = execute(createRequest(Method.GET, baseUrl + QUERY_PATH + taskId), model).path("output");
            String status = output.path("task_status").asText(null);
            // 2.1 成功：解析图片
            if ("SUCCEEDED".equals(status)) {
                return parseImage(output);
            }
            // 2.2 失败、取消、未知（任务不存在或已过期）：带上平台返回的错误说明
            if (StrUtil.equalsAny(status, "FAILED", "CANCELED", "UNKNOWN")) {
                String code = output.path("code").asText(null);
                String message = output.path("message").asText(null);
                log.warn("[pollTask][绘图任务({}) 模型({}) 结束 status({}) code({})]", taskId, model, status, code);
                throw new IllegalStateException(StrUtil.format("绘图任务失败（{}）{}", status,
                        StrUtil.isNotBlank(message) ? "：" + StrUtil.maxLength(message, ERROR_MESSAGE_MAX_LENGTH) : ""));
            }

            // 3. 进行中（PENDING、RUNNING 等）：未超过等待上限时，间隔后再次查询
            if (System.currentTimeMillis() + pollInterval.toMillis() > deadline) {
                throw new IllegalStateException("绘图任务等待超时，任务编号(" + taskId + ")");
            }
            try {
                Thread.sleep(pollInterval.toMillis());
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("绘图任务等待被中断，任务编号(" + taskId + ")");
            }
        }
    }

}
