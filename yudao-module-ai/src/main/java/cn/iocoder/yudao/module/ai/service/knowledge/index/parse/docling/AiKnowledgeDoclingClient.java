package cn.iocoder.yudao.module.ai.service.knowledge.index.parse.docling;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.ai.framework.ai.config.YudaoAiProperties;
import cn.iocoder.yudao.module.ai.service.knowledge.index.bo.AiKnowledgeDoclingStatusBO;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpConnectTimeoutException;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

// TODO @AI：方法名优化下，看看怎么更符合项目的风格噢；
/**
 * Docling 独立服务（docling-serve）HTTP 客户端
 *
 * 协议：POST /v1/convert/file/async（multipart）提交 → GET /v1/status/poll/{task_id} 轮询
 * → GET /v1/result/{task_id} 取结果。API Key 以 X-Api-Key 头发送，不写日志、不进异常信息。
 * 超时：连接 connect-timeout；单个请求读取 read-timeout；任务总超时 timeout；健康检查读取固定 3 秒。
 * 并发：concurrency 个信号量限制同时处理的文档数，排队等待计入任务总超时。
 *
 * @author 芋道源码
 */
@Slf4j
public class AiKnowledgeDoclingClient {

    /**
     * 健康检查读取超时，固定
     */
    // TODO @AI：放到 Docling 里，更合理点？
    static final Duration HEALTH_READ_TIMEOUT = Duration.ofSeconds(3);

    // TODO @AI：变量注释；
    private final YudaoAiProperties.Knowledge.Docling config;
    private final HttpClient httpClient;
    private final String baseUrl;
    private final Semaphore semaphore;
    /**
     * 轮询间隔，客户端内部常量；包级可见仅供测试缩短
     */
    private final long pollIntervalMillis;

    public AiKnowledgeDoclingClient(YudaoAiProperties.Knowledge.Docling config) {
        this(config, 2000L);
    }

    AiKnowledgeDoclingClient(YudaoAiProperties.Knowledge.Docling config, long pollIntervalMillis) {
        this.config = config;
        // TODO@AI：这里没必要 default 吧？！properties 里面保证下；
        this.baseUrl = StrUtil.removeSuffix(StrUtil.blankToDefault(config.getUrl(), "http://localhost:5001"), "/");
        this.httpClient = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1) // 固定 HTTP/1.1，避免 JDK 默认的 h2c 升级探测
                .connectTimeout(nonNull(config.getConnectTimeout(), Duration.ofSeconds(5))).build();
        this.semaphore = new Semaphore(config.getConcurrency() != null && config.getConcurrency() > 0
                ? config.getConcurrency() : 3, true);
        this.pollIntervalMillis = pollIntervalMillis;
    }

    // TODO @AI：感觉 hutool 有类似的方法？如果没有，ObjectUtils 封装下；
    private static Duration nonNull(Duration value, Duration defaultValue) {
        return value != null ? value : defaultValue;
    }

    // ========== 健康检查 ==========

    /**
     * 检查连接：依次 /health、/ready（404 视为版本不支持，跳过）、/version；结果不含 Key 和请求头
     */
    public AiKnowledgeDoclingStatusBO check() {
        long start = System.currentTimeMillis();
        AiKnowledgeDoclingStatusBO status = new AiKnowledgeDoclingStatusBO().setEnabled(true).setAvailable(false)
                .setApiKeyConfigured(StrUtil.isNotEmpty(config.getApiKey()))
                .setApiKeyLast4(maskApiKey(config.getApiKey()));
        try {
            Reply health = get("/health", HEALTH_READ_TIMEOUT);
            // TODO @AI：错误码，使用下 spring 的枚举看看？
            if (health.status == 401 || health.status == 403) {
                return fail(status, start, AiKnowledgeDoclingStatusBO.FAILURE_UNAUTHORIZED, "鉴权失败，请检查 API Key");
            }
            if (health.status >= 500) {
                return fail(status, start, AiKnowledgeDoclingStatusBO.FAILURE_SERVER_ERROR, "服务错误 HTTP " + health.status);
            }
            if (health.status < 200 || health.status >= 300) {
                return fail(status, start, AiKnowledgeDoclingStatusBO.FAILURE_SERVER_ERROR, "健康检查返回 HTTP " + health.status);
            }
            Reply ready = get("/ready", HEALTH_READ_TIMEOUT);
            if (ready.status != 404 && (ready.status < 200 || ready.status >= 300)) {
                return fail(status, start, AiKnowledgeDoclingStatusBO.FAILURE_NOT_READY, "服务未就绪 HTTP " + ready.status);
            }
            status.setVersion(readVersion());
            status.setAvailable(true);
        } catch (DoclingException ex) {
            return fail(status, start, ex.getType(), ex.getMessage());
        }
        return status.setCostMillis(System.currentTimeMillis() - start).setCheckTime(LocalDateTime.now());
    }

    private static AiKnowledgeDoclingStatusBO fail(AiKnowledgeDoclingStatusBO status, long start, String type, String message) {
        return status.setAvailable(false).setFailureType(type).setFailureMessage(message)
                .setCostMillis(System.currentTimeMillis() - start).setCheckTime(LocalDateTime.now());
    }

    /**
     * 服务版本：/version 的 docling-serve 字段；取不到返回 null，不影响可用性
     */
    // TODO @AI：错误码，使用下 spring 的枚举看看？
    public String readVersion() {
        try {
            Reply reply = get("/version", HEALTH_READ_TIMEOUT);
            if (reply.status < 200 || reply.status >= 300) {
                return null;
            }
            JsonNode node = JsonUtils.parseTree(reply.body);
            for (String key : new String[]{"docling-serve", "docling_serve", "version"}) {
                if (node.hasNonNull(key) && node.get(key).isTextual()) {
                    return node.get(key).asText();
                }
            }
            return null;
        } catch (Exception ex) {
            return null;
        }
    }

    // TODO@AI：ai 看看哪个 utils 覆盖下？没必要这里搞哈；
    static String maskApiKey(String apiKey) {
        if (StrUtil.isEmpty(apiKey)) {
            return null;
        }
        return apiKey.length() <= 4 ? apiKey : apiKey.substring(apiKey.length() - 4);
    }

    // ========== 转换 ==========

    /**
     * 转换文档：提交异步任务 → 轮询 → 取结果。整个过程受任务总超时约束
     *
     * @param fileName 文件名（含扩展名）
     * @param content  文件内容
     * @param options  请求选项
     * @return /v1/result 的 JSON 根节点
     * @throws DoclingException 失败，已按类别映射且不含 Key
     */
    public JsonNode convert(String fileName, byte[] content, DoclingOptions options) {
        long deadline = System.nanoTime() + nonNull(config.getTimeout(), Duration.ofMinutes(5)).toNanos();
        boolean acquired = false;
        try {
            // 1. 并发上限：排队等待计入总超时
            acquired = semaphore.tryAcquire(Math.max(deadline - System.nanoTime(), 0L), TimeUnit.NANOSECONDS);
            if (!acquired) {
                throw new DoclingException(DoclingException.TIMEOUT, "解析排队超时");
            }
            // 2. 提交
            String taskId = submit(fileName, content, options);
            // 3. 轮询
            // TODO @AI：是不是有个最大次数噢？不然死循环了。。。
            while (true) {
                if (System.nanoTime() >= deadline) {
                    throw new DoclingException(DoclingException.TIMEOUT, "解析超时（任务总超时 "
                            + nonNull(config.getTimeout(), Duration.ofMinutes(5)).toSeconds() + " 秒）");
                }
                Reply poll = get("/v1/status/poll/" + taskId, nonNull(config.getReadTimeout(), Duration.ofSeconds(30)));
                ensureOk(poll);
                JsonNode status = JsonUtils.parseTree(poll.body);
                String taskStatus = status.path("task_status").asText("");
                if ("success".equalsIgnoreCase(taskStatus) || "partial_success".equalsIgnoreCase(taskStatus)) {
                    break;
                }
                if ("failure".equalsIgnoreCase(taskStatus)) {
                    throw new DoclingException(DoclingException.TASK_FAILED, "解析任务失败"
                            + failureDetail(status));
                }
                Thread.sleep(pollIntervalMillis);
            }
            // 4. 取结果
            Reply result = get("/v1/result/" + taskId, nonNull(config.getReadTimeout(), Duration.ofSeconds(30)));
            ensureOk(result);
            JsonNode root = JsonUtils.parseTree(result.body);
            String resultStatus = root.path("status").asText("");
            if ("failure".equalsIgnoreCase(resultStatus)) {
                throw new DoclingException(DoclingException.TASK_FAILED, "解析失败" + failureDetail(root));
            }
            return root;
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new DoclingException(DoclingException.TASK_FAILED, "解析被中断");
        } finally {
            if (acquired) {
                semaphore.release();
            }
        }
    }

    // TODO @AI：方法注释；
    private static String failureDetail(JsonNode node) {
        JsonNode errors = node.path("errors");
        if (errors.isArray() && !errors.isEmpty()) {
            JsonNode first = errors.get(0);
            String message = first.isTextual() ? first.asText() : first.path("error_message").asText(first.toString());
            return "：" + StrUtil.brief(message, 200);
        }
        return "";
    }

    // TODO @AI：方法注释；
    // TODO @AI：方法内注释；
    private String submit(String fileName, byte[] content, DoclingOptions options) {
        String boundary = "----yudao" + UUID.randomUUID().toString().replace("-", "");
        ByteArrayOutputStream body = new ByteArrayOutputStream(content.length + 1024);
        try {
            for (String format : options.getToFormats()) {
                writeField(body, boundary, "to_formats", format);
            }
            if (StrUtil.isNotBlank(options.getFromFormat())) {
                writeField(body, boundary, "from_formats", options.getFromFormat());
            }
            writeField(body, boundary, "image_export_mode", options.getImageExportMode());
            writeField(body, boundary, "include_images", String.valueOf(options.isIncludeImages()));
            writeField(body, boundary, "do_ocr", String.valueOf(options.isDoOcr()));
            writeField(body, boundary, "do_table_structure", String.valueOf(options.isDoTableStructure()));
            if (options.isDoOcr()) {
                for (String lang : options.getOcrLang()) {
                    writeField(body, boundary, "ocr_lang", lang);
                }
            }
            if (StrUtil.isNotBlank(options.getPdfBackend())) {
                writeField(body, boundary, "pdf_backend", options.getPdfBackend());
            }
            body.write(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"files\"; filename=\""
                    + escapeQuotes(fileName) + "\"\r\nContent-Type: application/octet-stream\r\n\r\n")
                    .getBytes(StandardCharsets.UTF_8));
            body.write(content);
            body.write(("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
        } catch (IOException ex) {
            throw new DoclingException(DoclingException.TASK_FAILED, "构造请求失败");
        }
        HttpRequest.Builder builder = baseRequest("/v1/convert/file/async", nonNull(config.getReadTimeout(), Duration.ofSeconds(30)))
                .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                .POST(HttpRequest.BodyPublishers.ofByteArray(body.toByteArray()));
        Reply reply = send(builder.build());
        ensureOk(reply);
        String taskId = JsonUtils.parseTree(reply.body).path("task_id").asText(null);
        if (StrUtil.isBlank(taskId)) {
            throw new DoclingException(DoclingException.SERVER_ERROR, "服务没有返回 task_id");
        }
        return taskId;
    }

    // TODO @AI：方法注释；
    // TODO @AI：方法内注释；
    private static void writeField(ByteArrayOutputStream out, String boundary, String name, String value) throws IOException {
        out.write(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"" + name + "\"\r\n\r\n" + value + "\r\n")
                .getBytes(StandardCharsets.UTF_8));
    }

    // TODO @AI：方法注释；
    // TODO @AI：方法内注释；
    private static String escapeQuotes(String name) {
        return StrUtil.nullToEmpty(name).replace("\"", "_").replace("\r", "_").replace("\n", "_");
    }

    // ========== HTTP ==========

    // TODO @AI：方法注释；
    // TODO @AI：方法内注释；
    private HttpRequest.Builder baseRequest(String path, Duration readTimeout) {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(baseUrl + path)).timeout(readTimeout)
                .header("Accept", "application/json");
        if (StrUtil.isNotEmpty(config.getApiKey())) {
            builder.header("X-Api-Key", config.getApiKey());
        }
        return builder;
    }

    private Reply get(String path, Duration readTimeout) {
        return send(baseRequest(path, readTimeout).GET().build());
    }

    private Reply send(HttpRequest request) {
        try {
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            return new Reply(response.statusCode(), response.body());
        } catch (HttpConnectTimeoutException ex) {
            throw new DoclingException(DoclingException.CONNECT, "连接 Docling 服务超时");
        } catch (HttpTimeoutException ex) {
            throw new DoclingException(DoclingException.TIMEOUT, "Docling 服务响应超时");
        } catch (IOException ex) {
            // 异常消息可能带请求地址，只给类别
            throw new DoclingException(DoclingException.CONNECT, "无法连接 Docling 服务");
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new DoclingException(DoclingException.TASK_FAILED, "请求被中断");
        }
    }

    // TODO @AI：错误码枚举；
    private static void ensureOk(Reply reply) {
        if (reply.status == 401 || reply.status == 403) {
            throw new DoclingException(DoclingException.UNAUTHORIZED, "Docling 鉴权失败，请检查 API Key");
        }
        if (reply.status >= 500) {
            throw new DoclingException(DoclingException.SERVER_ERROR, "Docling 服务错误 HTTP " + reply.status);
        }
        if (reply.status < 200 || reply.status >= 300) {
            throw new DoclingException(DoclingException.SERVER_ERROR, "Docling 请求被拒绝 HTTP " + reply.status
                    + "：" + StrUtil.brief(StrUtil.nullToEmpty(reply.body), 200));
        }
    }

    // TODO @AI：变量注释；lombok 简化；
    private static class Reply {

        private final int status;
        private final String body;

        private Reply(int status, String body) {
            this.status = status;
            this.body = body;
        }

    }

    /**
     * 请求选项：协议参数由客户端固定或由解析配置推导，不入库
     */
    // TODO @AI：变量注释；lombok 简化；
    @Getter
    public static class DoclingOptions {

        private final List<String> toFormats = new ArrayList<>(List.of("md", "json"));
        private String fromFormat;
        private String imageExportMode = "placeholder";
        private boolean includeImages;
        private boolean doOcr;
        private boolean doTableStructure;
        private List<String> ocrLang = new ArrayList<>();
        private String pdfBackend;

        public DoclingOptions fromFormat(String fromFormat) {
            this.fromFormat = fromFormat;
            return this;
        }

        /**
         * 提取图片：打开时固定 embedded，关闭时 placeholder 以减少返回体积
         */
        public DoclingOptions includeImages(boolean includeImages) {
            this.includeImages = includeImages;
            this.imageExportMode = includeImages ? "embedded" : "placeholder";
            return this;
        }

        public DoclingOptions doOcr(boolean doOcr) {
            this.doOcr = doOcr;
            return this;
        }

        public DoclingOptions doTableStructure(boolean doTableStructure) {
            this.doTableStructure = doTableStructure;
            return this;
        }

        public DoclingOptions ocrLang(List<String> ocrLang) {
            this.ocrLang = ocrLang != null ? new ArrayList<>(ocrLang) : new ArrayList<>();
            return this;
        }

        public DoclingOptions pdfBackend(String pdfBackend) {
            this.pdfBackend = pdfBackend;
            return this;
        }

    }

    /**
     * Docling 调用异常：类别 + 已脱敏的消息
     */
    @Getter
    // TODO @AI：变量注释；lombok 简化；
    public static class DoclingException extends RuntimeException {

        public static final String CONNECT = AiKnowledgeDoclingStatusBO.FAILURE_CONNECT;
        public static final String TIMEOUT = AiKnowledgeDoclingStatusBO.FAILURE_TIMEOUT;
        public static final String UNAUTHORIZED = AiKnowledgeDoclingStatusBO.FAILURE_UNAUTHORIZED;
        public static final String SERVER_ERROR = AiKnowledgeDoclingStatusBO.FAILURE_SERVER_ERROR;
        public static final String TASK_FAILED = "TASK_FAILED";

        private final String type;

        public DoclingException(String type, String message) {
            super(message);
            this.type = type;
        }

    }

}
