package cn.iocoder.yudao.module.ai.service.knowledge.index.elasticsearch;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.map.MapUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.http.HttpRequest;
import cn.hutool.http.HttpResponse;
import cn.hutool.http.Method;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.ai.framework.ai.config.YudaoAiProperties;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 轻量 Elasticsearch REST 客户端：只覆盖知识库全文索引用到的接口（建索引、bulk、delete_by_query、search）
 *
 * 直接使用 hutool 的 HTTP 客户端走 REST，不依赖 elasticsearch-java 的版本：ES 7.x、8.x 通用，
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

    /**
     * 索引名后缀：索引里存的是知识库分段
     */
    private static final String INDEX_SUFFIX = "_chunk";
    // TODO @AI：spring ai 有对应枚举么？
    private static final String CONTENT_TYPE_JSON = "application/json";
    // TODO @AI：spring ai 有对应枚举么？
    private static final String CONTENT_TYPE_NDJSON = "application/x-ndjson";

    /**
     * 配置
     */
    private final YudaoAiProperties.Knowledge.Elasticsearch config;
    /**
     * ES 地址：配置了多个时只取第一个，不带结尾的 /
     */
    private final String baseUrl;
    /**
     * 索引名：{索引名前缀}_chunk
     */
    @Getter
    private final String index;

    /**
     * 实际生效的分词器，建索引时确定
     */
    @Getter
    private volatile String analyzer;
    /**
     * 索引是否已确认存在；为 false 时下次写入、检索前重新检查
     */
    private volatile boolean indexReady;

    public AiKnowledgeElasticsearchClient(YudaoAiProperties.Knowledge.Elasticsearch config) {
        this.config = config;
        this.baseUrl = StrUtil.removeSuffix(StrUtil.splitTrim(config.getUris(), ',').get(0), "/");
        this.index = config.getIndexPrefix() + INDEX_SUFFIX;
    }

    /**
     * 连通检查：GET /
     *
     * @return 是否可用；请求失败时只记录日志，不抛异常
     */
    public boolean ping() {
        try {
            return request(Method.GET, "/", null, null).isSuccess();
        } catch (Exception ex) {
            log.warn("[ping][Elasticsearch({}) 不可用，原因({})]", baseUrl, ex.getMessage());
            return false;
        }
    }

    /**
     * 确保索引存在：不存在时按分词器创建；已存在则读取其 content 字段的分词器
     */
    public synchronized void ensureIndex() {
        // 1. 已确认过，直接返回
        if (indexReady) {
            return;
        }
        // 2. 索引已存在：读取它实际使用的分词器
        Response headResponse = request(Method.HEAD, "/" + index, null, null);
        if (headResponse.status == HttpStatus.OK.value()) {
            analyzer = readIndexAnalyzer();
            indexReady = true;
            return;
        }

        // 3.1 索引不存在：确定分词器，构建 content 字段的映射
        String resolvedAnalyzer = resolveAnalyzer();
        Map<String, Object> contentProperty = new LinkedHashMap<>();
        contentProperty.put("type", "text");
        if (ANALYZER_IK.equals(resolvedAnalyzer)) {
            contentProperty.put("analyzer", "ik_max_word");
            contentProperty.put("search_analyzer", "ik_smart");
        } else {
            contentProperty.put("analyzer", "standard");
        }
        // 3.2 其余字段只用于过滤，不分词
        Map<String, Object> properties = new LinkedHashMap<>();
        properties.put("tenant_id", Collections.singletonMap("type", "long"));
        properties.put("knowledge_id", Collections.singletonMap("type", "long"));
        properties.put("document_id", Collections.singletonMap("type", "long"));
        properties.put("chunk_id", Collections.singletonMap("type", "long"));
        properties.put("status", Collections.singletonMap("type", "integer"));
        properties.put("source", Collections.singletonMap("type", "integer"));
        properties.put("build_stamp", Collections.singletonMap("type", "long"));
        properties.put("content", contentProperty);
        // 3.3 创建索引
        Map<String, Object> body = MapUtil.<String, Object>builder()
                .put("settings", MapUtil.<String, Object>builder()
                        .put("number_of_shards", config.getShards())
                        .put("number_of_replicas", config.getReplicas()).build())
                .put("mappings", Collections.singletonMap("properties", properties)).build();
        Response createResponse = request(Method.PUT, "/" + index, JsonUtils.toJsonString(body), CONTENT_TYPE_JSON);
        // 并发创建时另一个实例已建好：视为成功
        if (!createResponse.isSuccess() && !StrUtil.contains(createResponse.body, "resource_already_exists_exception")) {
            throw new ElasticsearchException("创建索引失败: " + createResponse.briefError());
        }
        analyzer = resolvedAnalyzer;
        indexReady = true;
    }

    /**
     * 确定新建索引使用的分词器
     *
     * @return {@link #ANALYZER_IK} 或 {@link #ANALYZER_STANDARD}
     */
    private String resolveAnalyzer() {
        // 1. 配置里强制指定了分词器：直接使用
        String configAnalyzer = config.getAnalyzer().toUpperCase(Locale.ROOT);
        if (ANALYZER_STANDARD.equals(configAnalyzer) || ANALYZER_IK.equals(configAnalyzer)) {
            return configAnalyzer;
        }
        // 2. 其余按 AUTO 处理：检测是否安装了 analysis-ik 插件；检测失败时用 standard
        try {
            Response pluginResponse = request(Method.GET, "/_cat/plugins?format=json", null, null);
            if (pluginResponse.isSuccess()) {
                for (JsonNode plugin : JsonUtils.parseTree(pluginResponse.body)) {
                    if (StrUtil.contains(plugin.path("component").asText(), "analysis-ik")) {
                        return ANALYZER_IK;
                    }
                }
            }
        } catch (Exception ex) {
            log.warn("[resolveAnalyzer][检测 ik 插件失败，使用 standard，原因({})]", ex.getMessage());
        }
        return ANALYZER_STANDARD;
    }

    /**
     * 读取已有索引实际使用的分词器
     *
     * @return {@link #ANALYZER_IK} 或 {@link #ANALYZER_STANDARD}；读取失败时按 standard 处理
     */
    private String readIndexAnalyzer() {
        try {
            // 映射里出现 ik_max_word，说明 content 字段建索引时用的是 ik
            Response mappingResponse = request(Method.GET, "/" + index + "/_mapping", null, null);
            if (mappingResponse.isSuccess() && StrUtil.contains(mappingResponse.body, "ik_max_word")) {
                return ANALYZER_IK;
            }
        } catch (Exception ex) {
            log.warn("[readIndexAnalyzer][读取索引映射失败({})]", ex.getMessage());
        }
        return ANALYZER_STANDARD;
    }

    /**
     * 重置索引就绪标记，下次写入时重新检查（索引被外部删除、ES 重启后恢复等）
     */
    public void resetIndexReady() {
        indexReady = false;
    }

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
        // 1. 发起请求：NDJSON 每行以换行结尾
        String body = String.join("\n", lines) + "\n";
        Response response = request(Method.POST, "/_bulk" + (refresh ? "?refresh=wait_for" : ""), body, CONTENT_TYPE_NDJSON);
        if (!response.isSuccess()) {
            throw new ElasticsearchException("bulk 失败: " + response.briefError());
        }

        // 2. 整体成功时，仍要逐条检查：bulk 的单条失败不影响 HTTP 状态码
        JsonNode root = JsonUtils.parseTree(response.body);
        int conflictCount = 0;
        if (root.path("errors").asBoolean(false)) {
            List<String> errors = new ArrayList<>();
            for (JsonNode item : root.path("items")) {
                JsonNode action = item.elements().next();
                int status = action.path("status").asInt();
                if (status == HttpStatus.CONFLICT.value()) {
                    conflictCount++; // 过期版本，视为已有更新的数据，忽略
                } else if (status >= 300 && !(status == HttpStatus.NOT_FOUND.value() && item.has("delete"))) { // 删除不存在的文档不算失败
                    errors.add(action.path("error").path("type").asText() + ":" + action.path("error").path("reason").asText());
                }
            }
            if (!errors.isEmpty()) {
                throw new ElasticsearchException("bulk 部分失败: " + errors.get(0) + "（共 " + errors.size() + " 条）");
            }
        }
        return conflictCount;
    }

    /**
     * 刷新索引：让已写入的文档立即可被检索
     */
    public void refresh() {
        Response response = request(Method.POST, "/" + index + "/_refresh", null, null);
        if (!response.isSuccess()) {
            throw new ElasticsearchException("refresh 失败: " + response.briefError());
        }
    }

    /**
     * 按查询删除
     *
     * @param query 查询条件，即请求体的 query 节点
     */
    public void deleteByQuery(Map<String, Object> query) {
        // 版本冲突时继续删除其余文档，删除后立即刷新
        Response response = request(Method.POST, "/" + index + "/_delete_by_query?conflicts=proceed&refresh=true",
                JsonUtils.toJsonString(Collections.singletonMap("query", query)), CONTENT_TYPE_JSON);
        if (response.status == HttpStatus.NOT_FOUND.value()) {
            return; // 索引不存在，无需删除
        }
        if (!response.isSuccess()) {
            throw new ElasticsearchException("delete_by_query 失败: " + response.briefError());
        }
    }

    /**
     * 检索，返回 hits.hits 节点
     *
     * @param body 请求体
     * @return 命中列表；索引不存在时为空数组
     */
    public JsonNode search(Map<String, Object> body) {
        Response response = request(Method.POST, "/" + index + "/_search", JsonUtils.toJsonString(body), CONTENT_TYPE_JSON);
        // 索引不存在（被外部删除等）：按无命中处理，并让下次写入重新建索引
        if (response.status == HttpStatus.NOT_FOUND.value()) {
            resetIndexReady();
            return JsonUtils.parseTree("[]");
        }
        if (!response.isSuccess()) {
            throw new ElasticsearchException("search 失败: " + response.briefError());
        }
        return JsonUtils.parseTree(response.body).path("hits").path("hits");
    }

    /**
     * 删除整个索引（仅测试与运维使用）
     */
    public void deleteIndex() {
        // 不检查结果：索引不存在时也视为已删除
        request(Method.DELETE, "/" + index, null, null);
        resetIndexReady();
    }

    /**
     * 发起请求
     *
     * @param method      请求方法
     * @param path        请求路径，以 / 开头
     * @param body        请求体，可空
     * @param contentType 请求体类型，可空
     * @return 响应；状态码不是 2xx 时也正常返回，由调用方判断
     */
    private Response request(Method method, String path, String body, String contentType) {
        // 1.1 地址、连接与读取超时
        HttpRequest request = HttpRequest.of(baseUrl + path).method(method)
                .setConnectionTimeout((int) config.getConnectTimeout().toMillis())
                .setReadTimeout((int) config.getReadTimeout().toMillis())
                .header("Accept", CONTENT_TYPE_JSON);
        // 1.2 认证：配置了用户名时使用 Basic 认证
        if (StrUtil.isNotEmpty(config.getUsername())) {
            request.basicAuth(config.getUsername(), StrUtil.nullToEmpty(config.getPassword()));
        }
        // 1.3 请求体
        if (body != null) {
            request.body(body, contentType);
        }

        // 2. 发送；网络异常统一转成 ElasticsearchException
        try {
            HttpResponse response = request.execute();
            return new Response(response.getStatus(), StrUtil.utf8Str(response.bodyBytes())); // 响应固定按 UTF-8 解码
        } catch (Exception ex) {
            throw new ElasticsearchException("请求 Elasticsearch 失败: " + ex.getClass().getSimpleName() + " " + ex.getMessage(), ex);
        }
    }

    /**
     * Elasticsearch 响应
     */
    @AllArgsConstructor
    private static class Response {

        /**
         * HTTP 状态码
         */
        private final int status;
        /**
         * 响应体
         */
        private final String body;

        /**
         * 是否成功：状态码为 2xx
         */
        private boolean isSuccess() {
            return status >= 200 && status < 300;
        }

        /**
         * 错误摘要：状态码 + 截断后的响应体，用于拼接异常信息
         */
        private String briefError() {
            return "HTTP " + status + " " + StrUtil.brief(body, 300);
        }

    }

    /**
     * Elasticsearch 访问异常
     */
    public static class ElasticsearchException extends RuntimeException {

        public ElasticsearchException(String message) {
            super(message);
        }

        public ElasticsearchException(String message, Throwable cause) {
            super(message, cause);
        }

    }

}
