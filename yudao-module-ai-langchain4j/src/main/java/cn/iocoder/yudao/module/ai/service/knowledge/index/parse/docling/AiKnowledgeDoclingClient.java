package cn.iocoder.yudao.module.ai.service.knowledge.index.parse.docling;

import cn.hutool.core.collection.ListUtil;
import cn.hutool.core.exceptions.ExceptionUtil;
import cn.hutool.core.map.MapUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.http.HttpRequest;
import cn.hutool.http.HttpResponse;
import cn.hutool.http.Method;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.ai.enums.knowledge.AiKnowledgeDoclingFailureTypeEnum;
import cn.iocoder.yudao.module.ai.framework.ai.config.YudaoAiProperties;
import cn.iocoder.yudao.module.ai.service.knowledge.index.bo.AiKnowledgeDoclingStatusRespBO;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.Getter;
import lombok.Setter;
import lombok.experimental.Accessors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

/**
 * Docling 独立服务（docling-serve）HTTP 客户端
 *
 * 协议：POST /v1/convert/file/async（multipart）提交 → GET /v1/status/poll/{task_id} 轮询
 * → GET /v1/result/{task_id} 取结果。API Key 以 X-Api-Key 头发送，不写日志、不进异常信息。
 * 超时：连接 connect-timeout；单个请求读取 read-timeout；任务总超时 timeout；健康检查读取 health-read-timeout。
 * 并发：concurrency 个信号量限制同时处理的文档数，排队等待计入任务总超时。
 *
 * @author 芋道源码
 */
@Slf4j
public class AiKnowledgeDoclingClient {

    /**
     * 可用状态的缓存时长：略大于定时刷新间隔（60 秒），正常情况下由定时任务保持新鲜，不在请求中探测
     */
    private static final long STATUS_CACHE_MILLIS = 90_000L;
    /**
     * 支持的文件扩展名 → from_formats
     */
    private static final Map<String, String> FROM_FORMATS = MapUtil.<String, String>builder()
            .put("pdf", "pdf").put("docx", "docx").put("pptx", "pptx").put("xlsx", "xlsx").put("html", "html")
            .put("htm", "html").put("md", "md").put("markdown", "md").put("csv", "csv").put("adoc", "asciidoc")
            .put("png", "image").put("jpg", "image").put("jpeg", "image").put("tif", "image")
            .put("tiff", "image").put("bmp", "image").build();

    /**
     * Docling 配置
     */
    private final YudaoAiProperties.Knowledge.Docling config;
    /**
     * 服务地址，不带结尾的 /
     */
    private final String baseUrl;
    /**
     * 并发上限：同时提交给 Docling 的文档数
     */
    private final Semaphore semaphore;
    /**
     * 轮询间隔，客户端内部常量；包级可见仅供测试缩短
     */
    private final long pollIntervalMillis;

    /**
     * 最近一次检查的状态；还没有检查过时为 null
     */
    @Getter
    private volatile AiKnowledgeDoclingStatusRespBO status;
    /**
     * 最近一次检查的时间，单位：毫秒
     */
    private volatile long statusMillis;
    /**
     * 已完成的检查次数：用于合并并发的检查
     */
    private volatile long checkCount;
    /**
     * 检查锁：并发的检查排队，只有第一个真正发起探测
     */
    private final Object checkLock = new Object();

    public AiKnowledgeDoclingClient(YudaoAiProperties.Knowledge.Docling config) {
        this(config, 2000L);
    }

    AiKnowledgeDoclingClient(YudaoAiProperties.Knowledge.Docling config, long pollIntervalMillis) {
        this.config = config;
        this.baseUrl = StrUtil.removeSuffix(config.getUrl(), "/");
        this.semaphore = new Semaphore(config.getConcurrency(), true);
        this.pollIntervalMillis = pollIntervalMillis;
    }

    /**
     * 获得文件扩展名对应的 from_formats
     *
     * @param extension 小写的文件扩展名
     * @return from_formats；Docling 不支持该类型时返回 null
     */
    public static String getFromFormat(String extension) {
        return FROM_FORMATS.get(extension);
    }

    // ========== 健康检查 ==========

    /**
     * 是否启用：读取实时配置
     *
     * @return 是否启用
     */
    public boolean isEnabled() {
        return Boolean.TRUE.equals(config.getEnabled());
    }

    /**
     * 服务是否可用：已启用且最近一次检查通过；缓存过期或还没有检查过时，先检查一次
     *
     * @return 是否可用
     */
    public boolean isAvailable() {
        if (!isEnabled()) {
            return false;
        }
        AiKnowledgeDoclingStatusRespBO current = status;
        if (current == null || System.currentTimeMillis() - statusMillis > STATUS_CACHE_MILLIS) {
            current = refreshStatus();
        }
        return Boolean.TRUE.equals(current.getAvailable());
    }

    /**
     * 检查连接并刷新状态缓存：并发的检查合并为一次探测；未启用时不探测
     *
     * @return 最新的状态
     */
    public AiKnowledgeDoclingStatusRespBO refreshStatus() {
        if (!isEnabled()) {
            return buildDisabledStatus();
        }
        long count = checkCount;
        synchronized (checkLock) {
            // 等待期间其他请求（启动检查、定时刷新、解析前检查）已完成探测：直接复用，避免同一时刻重复请求 Docling
            if (checkCount != count && status != null) {
                return status;
            }
            AiKnowledgeDoclingStatusRespBO result = checkStatus();
            status = result;
            statusMillis = System.currentTimeMillis();
            checkCount++;
            return result;
        }
    }

    /**
     * 构建未启用的状态
     */
    private static AiKnowledgeDoclingStatusRespBO buildDisabledStatus() {
        return new AiKnowledgeDoclingStatusRespBO().setEnabled(false).setAvailable(false)
                .setFailureType(AiKnowledgeDoclingFailureTypeEnum.DISABLED.getValue()).setFailureMessage("Docling 服务未启用")
                .setApiKeyConfigured(false);
    }

    /**
     * 检查连接：依次 /health、/ready（404 视为版本不支持，跳过）、/version；结果不含 Key 和请求头
     */
    public AiKnowledgeDoclingStatusRespBO checkStatus() {
        long start = System.currentTimeMillis();
        AiKnowledgeDoclingStatusRespBO status = new AiKnowledgeDoclingStatusRespBO().setEnabled(true).setAvailable(false)
                .setApiKeyConfigured(StrUtil.isNotEmpty(config.getApiKey()))
                .setApiKeyLast4(StrUtil.subSufByLength(config.getApiKey(), 4));
        try {
            // 1. 健康检查
            Reply health = doGet("/health", config.getHealthReadTimeout());
            if (isUnauthorized(health.status)) {
                return buildFailStatus(status, start, AiKnowledgeDoclingFailureTypeEnum.UNAUTHORIZED, "鉴权失败，请检查 API Key");
            }
            if (isServerError(health.status)) {
                return buildFailStatus(status, start, AiKnowledgeDoclingFailureTypeEnum.SERVER_ERROR, "服务错误 HTTP " + health.status);
            }
            if (!isSuccess(health.status)) {
                return buildFailStatus(status, start, AiKnowledgeDoclingFailureTypeEnum.SERVER_ERROR, "健康检查返回 HTTP " + health.status);
            }
            // 2. 就绪检查：404 视为该版本不支持，跳过
            Reply ready = doGet("/ready", config.getHealthReadTimeout());
            if (ready.status != HttpStatus.NOT_FOUND.value() && !isSuccess(ready.status)) {
                return buildFailStatus(status, start, AiKnowledgeDoclingFailureTypeEnum.NOT_READY, "服务未就绪 HTTP " + ready.status);
            }
            // 3. 版本
            status.setVersion(getVersion());
            status.setAvailable(true);
        } catch (DoclingException ex) {
            return buildFailStatus(status, start, ex.getType(), ex.getMessage());
        }
        return status.setCostMillis(System.currentTimeMillis() - start).setCheckTime(LocalDateTime.now());
    }

    /**
     * 构建检查失败的状态
     */
    private static AiKnowledgeDoclingStatusRespBO buildFailStatus(AiKnowledgeDoclingStatusRespBO status, long start,
                                                              AiKnowledgeDoclingFailureTypeEnum type, String message) {
        return status.setAvailable(false).setFailureType(type.getValue()).setFailureMessage(message)
                .setCostMillis(System.currentTimeMillis() - start).setCheckTime(LocalDateTime.now());
    }

    /**
     * 服务版本：/version 的 docling-serve 字段；取不到返回 null，不影响可用性
     */
    public String getVersion() {
        try {
            Reply reply = doGet("/version", config.getHealthReadTimeout());
            if (!isSuccess(reply.status)) {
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
    public JsonNode convertDocument(String fileName, byte[] content, DoclingOptions options) {
        long deadline = System.nanoTime() + config.getTimeout().toNanos();
        boolean acquired = false;
        try {
            // 1. 并发上限：排队等待计入总超时
            acquired = semaphore.tryAcquire(Math.max(deadline - System.nanoTime(), 0L), TimeUnit.NANOSECONDS);
            if (!acquired) {
                throw new DoclingException(AiKnowledgeDoclingFailureTypeEnum.TIMEOUT, "解析排队超时");
            }
            // 2. 提交
            String taskId = submitConvertTask(fileName, content, options);
            // 3. 轮询
            while (true) {
                if (System.nanoTime() >= deadline) {
                    throw new DoclingException(AiKnowledgeDoclingFailureTypeEnum.TIMEOUT, "解析超时（任务总超时 "
                            + config.getTimeout().getSeconds() + " 秒）");
                }
                Reply poll = doGet("/v1/status/poll/" + taskId, config.getReadTimeout());
                validateReply(poll);
                JsonNode status = JsonUtils.parseTree(poll.body);
                String taskStatus = status.path("task_status").asText("");
                if (StrUtil.equalsIgnoreCase("success", taskStatus) || StrUtil.equalsIgnoreCase("partial_success", taskStatus)) {
                    break;
                }
                if (StrUtil.equalsIgnoreCase("failure", taskStatus)) {
                    throw new DoclingException(AiKnowledgeDoclingFailureTypeEnum.TASK_FAILED, "解析任务失败"
                            + buildFailureDetail(status));
                }
                Thread.sleep(pollIntervalMillis);
            }
            // 4. 取结果
            Reply result = doGet("/v1/result/" + taskId, config.getReadTimeout());
            validateReply(result);
            JsonNode root = JsonUtils.parseTree(result.body);
            String resultStatus = root.path("status").asText("");
            if (StrUtil.equalsIgnoreCase("failure", resultStatus)) {
                throw new DoclingException(AiKnowledgeDoclingFailureTypeEnum.TASK_FAILED, "解析失败" + buildFailureDetail(root));
            }
            return root;
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new DoclingException(AiKnowledgeDoclingFailureTypeEnum.TASK_FAILED, "解析被中断");
        } finally {
            if (acquired) {
                semaphore.release();
            }
        }
    }

    /**
     * 构建失败详情：取 errors 的第一条，最多 200 个字符；没有 errors 时返回空串
     *
     * @param node 状态或结果的 JSON 节点
     * @return 失败详情，带前缀“：”
     */
    private static String buildFailureDetail(JsonNode node) {
        JsonNode errors = node.path("errors");
        if (errors.isArray() && !errors.isEmpty()) {
            JsonNode first = errors.get(0);
            String message = first.isTextual() ? first.asText() : first.path("error_message").asText(first.toString());
            return "：" + StrUtil.brief(message, 200);
        }
        return "";
    }

    /**
     * 提交异步转换任务
     *
     * @param fileName 文件名（含扩展名）
     * @param content  文件内容
     * @param options  请求选项
     * @return 任务编号
     */
    private String submitConvertTask(String fileName, byte[] content, DoclingOptions options) {
        // 1. 构造 multipart 请求体：先写选项字段，最后写文件
        String boundary = "----yudao" + UUID.randomUUID().toString().replace("-", "");
        ByteArrayOutputStream body = new ByteArrayOutputStream(content.length + 1024);
        try {
            for (String format : options.getToFormats()) {
                writeFormField(body, boundary, "to_formats", format);
            }
            if (StrUtil.isNotBlank(options.getFromFormat())) {
                writeFormField(body, boundary, "from_formats", options.getFromFormat());
            }
            writeFormField(body, boundary, "image_export_mode", options.getImageExportMode());
            writeFormField(body, boundary, "include_images", String.valueOf(options.isIncludeImages()));
            writeFormField(body, boundary, "do_ocr", String.valueOf(options.isDoOcr()));
            writeFormField(body, boundary, "do_table_structure", String.valueOf(options.isDoTableStructure()));
            if (options.isDoOcr()) {
                for (String lang : options.getOcrLang()) {
                    writeFormField(body, boundary, "ocr_lang", lang);
                }
            }
            if (StrUtil.isNotBlank(options.getPdfBackend())) {
                writeFormField(body, boundary, "pdf_backend", options.getPdfBackend());
            }
            body.write(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"files\"; filename=\""
                    + escapeFileName(fileName) + "\"\r\nContent-Type: application/octet-stream\r\n\r\n")
                    .getBytes(StandardCharsets.UTF_8));
            body.write(content);
            body.write(("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
        } catch (IOException ex) {
            throw new DoclingException(AiKnowledgeDoclingFailureTypeEnum.TASK_FAILED, "构造请求失败");
        }

        // 2. 提交
        // 请求体是自己拼的 multipart：to_formats、ocr_lang 是同名的多个字段，hutool 的 form 会把它们合并成一个
        Reply reply = doSend(buildRequest(Method.POST, "/v1/convert/file/async", config.getReadTimeout())
                .contentType("multipart/form-data; boundary=" + boundary)
                .body(body.toByteArray()));
        validateReply(reply);

        // 3. 读取任务编号
        String taskId = JsonUtils.parseTree(reply.body).path("task_id").asText(null);
        if (StrUtil.isBlank(taskId)) {
            throw new DoclingException(AiKnowledgeDoclingFailureTypeEnum.SERVER_ERROR, "服务没有返回 task_id");
        }
        return taskId;
    }

    /**
     * 写入一个 multipart 普通字段
     *
     * @param out      请求体
     * @param boundary 分隔符
     * @param name     字段名
     * @param value    字段值
     */
    private static void writeFormField(ByteArrayOutputStream out, String boundary, String name, String value) throws IOException {
        // 分隔行 + 字段头 + 空行 + 值
        out.write(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"" + name + "\"\r\n\r\n" + value + "\r\n")
                .getBytes(StandardCharsets.UTF_8));
    }

    /**
     * 转义文件名：放在 Content-Disposition 的引号内，不能出现引号与换行
     *
     * @param name 文件名
     * @return 转义后的文件名
     */
    private static String escapeFileName(String name) {
        // 引号会截断 filename，换行会注入新的头，统一替换为下划线
        return StrUtil.nullToEmpty(name).replace("\"", "_").replace("\r", "_").replace("\n", "_");
    }

    // ========== HTTP ==========

    /**
     * 构建请求：地址、超时与公共请求头
     *
     * @param method      请求方法
     * @param path        请求路径
     * @param readTimeout 读取超时
     * @return 请求
     */
    private HttpRequest buildRequest(Method method, String path, Duration readTimeout) {
        // 1. 地址、连接与读取超时
        HttpRequest request = HttpRequest.of(baseUrl + path).method(method)
                .setConnectionTimeout((int) config.getConnectTimeout().toMillis())
                .setReadTimeout((int) readTimeout.toMillis())
                .header("Accept", "application/json");
        // 2. API Key：配置了才带
        if (StrUtil.isNotEmpty(config.getApiKey())) {
            request.header("X-Api-Key", config.getApiKey());
        }
        return request;
    }

    /**
     * 发送 GET 请求
     */
    private Reply doGet(String path, Duration readTimeout) {
        return doSend(buildRequest(Method.GET, path, readTimeout));
    }

    /**
     * 发送请求，把连接失败、超时按类别转换为 {@link DoclingException}
     */
    private Reply doSend(HttpRequest request) {
        try {
            HttpResponse response = request.execute();
            return new Reply(response.getStatus(), StrUtil.utf8Str(response.bodyBytes())); // 响应固定按 UTF-8 解码
        } catch (Exception ex) {
            // hutool 把网络异常包装成运行时异常，按原始异常分类；异常消息可能带请求地址，只给类别
            SocketTimeoutException timeoutException = (SocketTimeoutException) ExceptionUtil.getCausedBy(ex, SocketTimeoutException.class);
            if (timeoutException == null) {
                throw new DoclingException(AiKnowledgeDoclingFailureTypeEnum.CONNECT, "无法连接 Docling 服务");
            }
            // 连接超时、读取超时都是 SocketTimeoutException，只能按消息区分
            if (StrUtil.containsIgnoreCase(timeoutException.getMessage(), "connect")) {
                throw new DoclingException(AiKnowledgeDoclingFailureTypeEnum.CONNECT, "连接 Docling 服务超时");
            }
            throw new DoclingException(AiKnowledgeDoclingFailureTypeEnum.TIMEOUT, "Docling 服务响应超时");
        }
    }

    /**
     * 校验响应：鉴权失败、服务错误、其它非成功状态分别转换为 {@link DoclingException}
     */
    private static void validateReply(Reply reply) {
        if (isUnauthorized(reply.status)) {
            throw new DoclingException(AiKnowledgeDoclingFailureTypeEnum.UNAUTHORIZED, "Docling 鉴权失败，请检查 API Key");
        }
        if (isServerError(reply.status)) {
            throw new DoclingException(AiKnowledgeDoclingFailureTypeEnum.SERVER_ERROR, "Docling 服务错误 HTTP " + reply.status);
        }
        if (!isSuccess(reply.status)) {
            throw new DoclingException(AiKnowledgeDoclingFailureTypeEnum.SERVER_ERROR, "Docling 请求被拒绝 HTTP " + reply.status
                    + "：" + StrUtil.brief(StrUtil.nullToEmpty(reply.body), 200));
        }
    }

    /**
     * 是否鉴权失败：401、403
     */
    private static boolean isUnauthorized(int status) {
        return status == HttpStatus.UNAUTHORIZED.value() || status == HttpStatus.FORBIDDEN.value();
    }

    /**
     * 是否服务错误：500 及以上
     */
    private static boolean isServerError(int status) {
        return status >= HttpStatus.INTERNAL_SERVER_ERROR.value();
    }

    /**
     * 是否成功：2xx
     */
    private static boolean isSuccess(int status) {
        return HttpStatus.Series.resolve(status) == HttpStatus.Series.SUCCESSFUL;
    }

    /**
     * HTTP 响应
     */
    @AllArgsConstructor
    private static class Reply {

        /**
         * 状态码
         */
        private final int status;
        /**
         * 响应体
         */
        private final String body;

    }

    /**
     * 请求选项：协议参数由客户端固定或由解析配置推导，不入库
     */
    @Data
    @Accessors(chain = true)
    public static class DoclingOptions {

        /**
         * 输出格式：固定 Markdown + JSON
         */
        private final List<String> toFormats = ListUtil.toList("md", "json");
        /**
         * 输入格式，例如 pdf、docx；为空时不传，由服务按文件判断
         */
        private String fromFormat;
        /**
         * 图片导出方式：由 includeImages 决定，不单独设置
         */
        @Setter(AccessLevel.NONE)
        private String imageExportMode = "placeholder";
        /**
         * 是否提取图片
         */
        private boolean includeImages;
        /**
         * 是否对扫描页做 OCR
         */
        private boolean doOcr;
        /**
         * 是否识别表格结构
         */
        private boolean doTableStructure;
        /**
         * OCR 语言代码，仅 OCR 开启时发送
         */
        private List<String> ocrLang = new ArrayList<>();
        /**
         * PDF 解析后端；为空时不传
         */
        private String pdfBackend;

        /**
         * 提取图片：打开时固定 embedded，关闭时 placeholder 以减少返回体积
         */
        public DoclingOptions setIncludeImages(boolean includeImages) {
            this.includeImages = includeImages;
            this.imageExportMode = includeImages ? "embedded" : "placeholder";
            return this;
        }

        /**
         * OCR 语言代码：复制一份，避免与配置共用同一个列表；空值按空列表处理
         */
        public DoclingOptions setOcrLang(List<String> ocrLang) {
            this.ocrLang = ocrLang != null ? new ArrayList<>(ocrLang) : new ArrayList<>();
            return this;
        }

    }

    /**
     * Docling 调用异常：类别 + 已脱敏的消息
     */
    @Getter
    public static class DoclingException extends RuntimeException {

        /**
         * 失败类别
         */
        private final AiKnowledgeDoclingFailureTypeEnum type;

        public DoclingException(AiKnowledgeDoclingFailureTypeEnum type, String message) {
            super(message);
            this.type = type;
        }

    }

}
