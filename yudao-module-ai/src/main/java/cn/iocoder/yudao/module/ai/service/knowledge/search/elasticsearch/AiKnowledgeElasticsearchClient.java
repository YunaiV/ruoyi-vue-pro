package cn.iocoder.yudao.module.ai.service.knowledge.search.elasticsearch;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.ai.framework.ai.config.YudaoAiProperties;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.extern.slf4j.Slf4j;

import java.io.IOException;
import java.net.URI;
// TODO @AI：使用 httputils 可以 么？
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

// TOOD @AI：注释需要写下；
// TODO @AI：方法内注释；
// TODO @AI：变量；
/**
 * 轻量 Elasticsearch REST 客户端：只覆盖知识库全文索引用到的接口（建索引、bulk、delete_by_query、search）
 *
 * 直接使用 JDK HttpClient 走 REST，不依赖 elasticsearch-java 的版本：ES 7.x、8.x 通用，
 * 避免 7.17 客户端连 8.x 时的 compatibility header 问题；也不引入 easy-es 的自动配置。
 *
 * @author 芋道源码
 */
@Slf4j
public class AiKnowledgeElasticsearchClient {

    /**
     * 分词器：ik（需要 analysis-ik 插件）
     */
    public static final String ANALYZER_IK = "IK";
    /**
     * 分词器：standard
     */
    public static final String ANALYZER_STANDARD = "STANDARD";

    private final YudaoAiProperties.Knowledge.Elasticsearch config;
    private final HttpClient httpClient;
    private final String baseUrl;
    private final String index;

    /**
     * 实际生效的分词器，建索引时确定
     */
    private volatile String analyzer;
    private volatile boolean indexReady;

    public AiKnowledgeElasticsearchClient(YudaoAiProperties.Knowledge.Elasticsearch config) {
        this.config = config;
        String first = StrUtil.splitTrim(StrUtil.blankToDefault(config.getUris(), "http://127.0.0.1:9200"), ',').get(0);
        this.baseUrl = StrUtil.removeSuffix(first, "/");
        // TODO @AI：@AI：可以 yudao_ai_knowledge 枚举到对应的 DO 里？把 "yudao_ai_knowledge") + "_chunk"; 一起带上？
        this.index = StrUtil.blankToDefault(config.getIndexPrefix(), "yudao_ai_knowledge") + "_chunk";
        this.httpClient = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1) // 固定 HTTP/1.1，避免 JDK 默认的 h2c 升级探测
                .connectTimeout(config.getConnectTimeout() != null ? config.getConnectTimeout() : Duration.ofSeconds(3))
                .build();
    }

    // TODO @AI：lombok 简化
    public String getIndex() {
        return index;
    }

    // TODO @AI：lombok 简化
    public String getAnalyzer() {
        return analyzer;
    }

    /**
     * 连通检查：GET /
     */
    public boolean ping() {
        try {
            Response response = request("GET", "/", null, null);
            return response.status >= 200 && response.status < 300;
        } catch (Exception ex) {
            log.warn("[ping][Elasticsearch({}) 不可用: {}]", baseUrl, ex.getMessage());
            return false;
        }
    }

    /**
     * 确保索引存在：不存在时按分词器创建；已存在则读取其 content 字段的分词器
     */
    // TODO @AI：方法内注释；
    public synchronized void ensureIndex() {
        if (indexReady) {
            return;
        }
        Response head = request("HEAD", "/" + index, null, null);
        if (head.status == 200) {
            analyzer = readIndexAnalyzer();
            indexReady = true;
            return;
        }
        String effective = resolveAnalyzer();
        Map<String, Object> content = new LinkedHashMap<>();
        content.put("type", "text");
        if (ANALYZER_IK.equals(effective)) {
            content.put("analyzer", "ik_max_word");
            content.put("search_analyzer", "ik_smart");
        } else {
            content.put("analyzer", "standard");
        }
        Map<String, Object> properties = new LinkedHashMap<>();
        properties.put("tenant_id", Map.of("type", "long"));
        properties.put("knowledge_id", Map.of("type", "long"));
        properties.put("document_id", Map.of("type", "long"));
        properties.put("chunk_id", Map.of("type", "long"));
        properties.put("status", Map.of("type", "integer"));
        properties.put("source", Map.of("type", "integer"));
        properties.put("build_stamp", Map.of("type", "long"));
        properties.put("content", content);
        Map<String, Object> body = Map.of(
                "settings", Map.of("number_of_shards", config.getShards() != null ? config.getShards() : 1,
                        "number_of_replicas", config.getReplicas() != null ? config.getReplicas() : 0),
                "mappings", Map.of("properties", properties));
        Response created = request("PUT", "/" + index, JsonUtils.toJsonString(body), "application/json");
        // 并发创建时另一个实例已建好：视为成功
        if (!created.ok() && !StrUtil.contains(created.body, "resource_already_exists_exception")) {
            throw new EsException("创建索引失败: " + created.briefError());
        }
        analyzer = effective;
        indexReady = true;
    }

    // TODO @AI：方法注释；
    // TODO @AI：方法内注释；
    private String resolveAnalyzer() {
        String configured = StrUtil.blankToDefault(config.getAnalyzer(), "AUTO").toUpperCase();
        if (ANALYZER_STANDARD.equals(configured) || ANALYZER_IK.equals(configured)) {
            return configured;
        }
        // AUTO：检测 analysis-ik 插件
        try {
            Response plugins = request("GET", "/_cat/plugins?format=json", null, null);
            if (plugins.ok()) {
                JsonNode root = JsonUtils.parseTree(plugins.body);
                for (JsonNode item : root) {
                    if (StrUtil.contains(item.path("component").asText(), "analysis-ik")) {
                        return ANALYZER_IK;
                    }
                }
            }
        } catch (Exception ex) {
            log.warn("[resolveAnalyzer][检测 ik 插件失败，使用 standard: {}]", ex.getMessage());
        }
        return ANALYZER_STANDARD;
    }

    // TODO @AI：方法注释；
    // TODO @AI：方法内注释；
    private String readIndexAnalyzer() {
        try {
            Response mapping = request("GET", "/" + index + "/_mapping", null, null);
            if (mapping.ok() && StrUtil.contains(mapping.body, "ik_max_word")) {
                return ANALYZER_IK;
            }
        } catch (Exception ex) {
            log.warn("[readIndexAnalyzer][读取索引映射失败: {}]", ex.getMessage());
        }
        return ANALYZER_STANDARD;
    }

    /**
     * 重置索引就绪标记，下次写入时重新检查（索引被外部删除、ES 重启后恢复等）
     */
    public void resetIndexReady() {
        indexReady = false;
    }

    // TODO @AI：方法注释；
    // TODO @AI：方法内注释；
    /**
     * 批量写入。每行已是 JSON（index / delete 动作行与文档行交替）
     *
     * @param lines   NDJSON 行
     * @param refresh 是否等待刷新后可见
     * @return 版本冲突（过期更新被拒绝）的条数
     */
    public int bulk(List<String> lines, boolean refresh) {
        if (CollUtil.isEmpty(lines)) {
            return 0;
        }
        String body = String.join("\n", lines) + "\n";
        Response response = request("POST", "/_bulk" + (refresh ? "?refresh=wait_for" : ""), body, "application/x-ndjson");
        if (!response.ok()) {
            throw new EsException("bulk 失败: " + response.briefError());
        }
        JsonNode root = JsonUtils.parseTree(response.body);
        int conflicts = 0;
        if (root.path("errors").asBoolean(false)) {
            List<String> errors = new ArrayList<>();
            for (JsonNode item : root.path("items")) {
                JsonNode action = item.elements().next();
                int status = action.path("status").asInt();
                if (status == 409) {
                    conflicts++; // 过期版本，视为已有更新的数据，忽略
                } else if (status >= 300 && !(status == 404 && item.has("delete"))) {
                    errors.add(action.path("error").path("type").asText() + ":" + action.path("error").path("reason").asText());
                }
            }
            if (!errors.isEmpty()) {
                throw new EsException("bulk 部分失败: " + errors.get(0) + "（共 " + errors.size() + " 条）");
            }
        }
        return conflicts;
    }

    // TODO @AI：方法注释；
    // TODO @AI：方法内注释；
    public void refresh() {
        Response response = request("POST", "/" + index + "/_refresh", null, null);
        if (!response.ok()) {
            throw new EsException("refresh 失败: " + response.briefError());
        }
    }

    /**
     * 按查询删除
     */
    // TODO @AI：方法注释；
    // TODO @AI：方法内注释；
    public void deleteByQuery(Map<String, Object> query) {
        Response response = request("POST", "/" + index + "/_delete_by_query?conflicts=proceed&refresh=true",
                JsonUtils.toJsonString(Map.of("query", query)), "application/json");
        if (response.status == 404) {
            return; // 索引不存在，无需删除
        }
        if (!response.ok()) {
            throw new EsException("delete_by_query 失败: " + response.briefError());
        }
    }

    /**
     * 检索，返回 hits.hits 节点
     */
    // TODO @AI：方法注释；
    // TODO @AI：方法内注释；
    public JsonNode search(Map<String, Object> body) {
        Response response = request("POST", "/" + index + "/_search", JsonUtils.toJsonString(body), "application/json");
        if (response.status == 404) {
            resetIndexReady();
            return JsonUtils.parseTree("[]");
        }
        if (!response.ok()) {
            throw new EsException("search 失败: " + response.briefError());
        }
        return JsonUtils.parseTree(response.body).path("hits").path("hits");
    }

    /**
     * 删除整个索引（仅测试与运维使用）
     */
    // TODO @AI：方法注释；
    // TODO @AI：方法内注释；
    public void deleteIndex() {
        request("DELETE", "/" + index, null, null);
        resetIndexReady();
    }

    // TODO @AI：方法注释；
    // TODO @AI：方法内注释；
    private Response request(String method, String path, String body, String contentType) {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(baseUrl + path))
                .timeout(config.getReadTimeout() != null ? config.getReadTimeout() : Duration.ofSeconds(10));
        if (StrUtil.isNotEmpty(config.getUsername())) {
            String token = Base64.getEncoder().encodeToString((config.getUsername() + ":"
                    + StrUtil.nullToEmpty(config.getPassword())).getBytes(StandardCharsets.UTF_8));
            builder.header("Authorization", "Basic " + token);
        }
        if (contentType != null) {
            builder.header("Content-Type", contentType);
        }
        builder.header("Accept", "application/json");
        HttpRequest.BodyPublisher publisher = body == null ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8);
        builder.method(method, publisher);
        try {
            HttpResponse<String> response = httpClient.send(builder.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            return new Response(response.statusCode(), response.body());
        } catch (IOException ex) {
            throw new EsException("请求 Elasticsearch 失败: " + ex.getClass().getSimpleName() + " " + ex.getMessage(), ex);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new EsException("请求 Elasticsearch 被中断", ex);
        }
    }

    // TODO @AI：方法注释？
    private static class Response {

        private final int status;
        private final String body;

        private Response(int status, String body) {
            this.status = status;
            this.body = body;
        }

        private boolean ok() {
            return status >= 200 && status < 300;
        }

        private String briefError() {
            return "HTTP " + status + " " + StrUtil.brief(body, 300);
        }

    }

    /**
     * Elasticsearch 访问异常
     */
    // TODO @AI：不要 Es 缩写，还是完整点。
    public static class EsException extends RuntimeException {

        public EsException(String message) {
            super(message);
        }

        public EsException(String message, Throwable cause) {
            super(message, cause);
        }

    }

}
