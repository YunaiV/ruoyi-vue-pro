package cn.iocoder.yudao.module.ai1.service.knowledge.index.elasticsearch;

import cn.hutool.core.io.IoUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.ai1.dal.dataobject.knowledge.AiKnowledgeChunkDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.knowledge.AiKnowledgeDO;
import cn.iocoder.yudao.module.ai1.dal.mysql.knowledge.AiKnowledgeChunkMapper;
import cn.iocoder.yudao.module.ai1.dal.mysql.knowledge.AiKnowledgeMapper;
import cn.iocoder.yudao.module.ai1.enums.knowledge.AiKnowledgeSearchIndexStatusEnum;
import cn.iocoder.yudao.module.ai1.framework.ai.config.YudaoAiProperties;
import cn.iocoder.yudao.module.ai1.service.knowledge.search.bo.AiKnowledgeKeywordHitBO;
import com.fasterxml.jackson.databind.JsonNode;
import com.google.common.collect.ImmutableList;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import javax.sql.DataSource;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.KNOWLEDGE_KEYWORD_INDEX_UNAVAILABLE;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.*;

/**
 * {@link AiKnowledgeKeywordIndexer} 全文索引维护与查询的单元测试
 *
 * 使用本地 JDK HttpServer 模拟 Elasticsearch REST 接口，校验请求形态与状态维护；
 * 实际 Spring 事务（H2）中的写入时机见 {@link TransactionTest}，真实 ES 的集成验证见 {@link RealEsTest}（默认跳过）。
 *
 * @author 芋道源码
 */
public class AiKnowledgeKeywordIndexerTest {

    private static final Long TENANT_ID = 7L;
    private static final Long KNOWLEDGE_ID = 100L;

    private HttpServer server;
    private final List<String> requests = new CopyOnWriteArrayList<>(); // "METHOD path | body"
    private final Map<Long, AiKnowledgeChunkDO> dbChunks = Collections.synchronizedMap(new LinkedHashMap<>());
    private volatile boolean ikInstalled = true;
    private volatile boolean indexExists = false;
    private volatile String bulkResponse = "{\"errors\":false,\"items\":[]}";
    private volatile String searchResponse = "{\"hits\":{\"hits\":[]}}";
    private volatile int searchStatus = 200;
    private volatile int deleteStatus = 200;

    private AiKnowledgeKeywordIndexer indexer;
    private AiKnowledgeMapper knowledgeMapper;
    private AiKnowledgeChunkMapper chunkMapper;
    private YudaoAiProperties.Knowledge.Elasticsearch es;

    @BeforeEach
    public void setUp() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", this::handle);
        server.start();

        YudaoAiProperties properties = new YudaoAiProperties();
        es = properties.getKnowledge().getElasticsearch();
        es.setEnabled(true);
        es.setUris("http://127.0.0.1:" + server.getAddress().getPort());
        knowledgeMapper = mock(AiKnowledgeMapper.class);
        chunkMapper = mock(AiKnowledgeChunkMapper.class);
        indexer = new AiKnowledgeKeywordIndexer();
        ReflectionTestUtils.setField(indexer, "aiProperties", properties);
        ReflectionTestUtils.setField(indexer, "knowledgeMapper", knowledgeMapper);
        ReflectionTestUtils.setField(indexer, "chunkMapper", chunkMapper);
        // 模拟数据库：服务在锁内按编号重新读取已提交的分段
        when(chunkMapper.selectByIds(anyCollection())).thenAnswer(invocation -> {
            Collection<?> ids = invocation.getArgument(0);
            synchronized (dbChunks) {
                return dbChunks.values().stream().filter(chunk -> ids.contains(chunk.getId())).collect(Collectors.toList());
            }
        });
    }

    @AfterEach
    public void tearDown() {
        server.stop(0);
    }

    private void handle(HttpExchange exchange) throws IOException {
        String path = exchange.getRequestURI().getPath();
        String query = exchange.getRequestURI().getQuery();
        String method = exchange.getRequestMethod();
        String body = new String(IoUtil.readBytes(exchange.getRequestBody(), false), StandardCharsets.UTF_8);
        requests.add(method + " " + path + (query != null ? "?" + query : "") + " | " + body);
        int status = 200;
        String response = "{}";
        if (path.equals("/")) {
            response = "{\"version\":{\"number\":\"8.5.3\"}}";
        } else if (path.equals("/_cat/plugins")) {
            response = ikInstalled ? "[{\"name\":\"n1\",\"component\":\"analysis-ik\"}]" : "[]";
        } else if (path.equals("/yudao_ai1_knowledge_chunk") && method.equals("HEAD")) {
            status = indexExists ? 200 : 404;
        } else if (path.equals("/yudao_ai1_knowledge_chunk") && method.equals("PUT")) {
            indexExists = true;
        } else if (path.equals("/yudao_ai1_knowledge_chunk/_mapping")) {
            response = "{\"yudao_ai1_knowledge_chunk\":{\"mappings\":{\"properties\":{\"content\":{\"analyzer\":\"ik_max_word\"}}}}}";
        } else if (path.equals("/_bulk")) {
            response = bulkResponse;
        } else if (path.endsWith("/_search")) {
            status = searchStatus;
            response = searchResponse;
        } else if (path.endsWith("/_delete_by_query")) {
            status = deleteStatus;
        }
        byte[] bytes = response.getBytes(StandardCharsets.UTF_8);
        exchange.sendResponseHeaders(status, method.equals("HEAD") ? -1 : bytes.length);
        if (!method.equals("HEAD")) {
            exchange.getResponseBody().write(bytes);
        }
        exchange.close();
    }

    private AiKnowledgeDO knowledge(String retrievalMode) {
        AiKnowledgeDO knowledge = new AiKnowledgeDO().setId(KNOWLEDGE_ID).setRetrievalMode(retrievalMode);
        knowledge.setTenantId(TENANT_ID);
        return knowledge;
    }

    /**
     * 构建分段，并作为数据库中该编号的最新数据
     */
    private AiKnowledgeChunkDO chunk(long id, String content, int status) {
        AiKnowledgeChunkDO chunk = new AiKnowledgeChunkDO().setId(id).setKnowledgeId(KNOWLEDGE_ID).setDocumentId(9L)
                .setContent(content).setStatus(status).setSource(10);
        chunk.setUpdateTime(LocalDateTime.of(2026, 11, 22, 10, 0, 0));
        chunk.setTenantId(TENANT_ID);
        dbChunks.put(id, chunk);
        return chunk;
    }

    private List<JsonNode[]> bulkDocs() {
        List<JsonNode[]> docs = new ArrayList<>();
        for (String body : requestsOf("POST /_bulk")) {
            String[] lines = body.split("\n");
            for (int i = 0; i < lines.length; i++) {
                JsonNode action = JsonUtils.parseTree(lines[i]);
                if (action.has("index")) {
                    docs.add(new JsonNode[]{action.path("index"), JsonUtils.parseTree(lines[++i])});
                } else {
                    docs.add(new JsonNode[]{action.path("delete"), null});
                }
            }
        }
        return docs;
    }

    private List<String> requestsOf(String prefix) {
        List<String> result = new ArrayList<>();
        for (String request : requests) {
            if (request.startsWith(prefix)) {
                result.add(request.substring(request.indexOf(" | ") + 3));
            }
        }
        return result;
    }

    private AiKnowledgeSearchIndexStatusEnum lastStatus() {
        ArgumentCaptor<AiKnowledgeDO> captor = ArgumentCaptor.forClass(AiKnowledgeDO.class);
        verify(knowledgeMapper, atLeastOnce()).updateById(captor.capture());
        return AiKnowledgeSearchIndexStatusEnum.ofValue(captor.getValue().getSearchIndexStatus());
    }

    // ========== isAvailable ==========

    @Test
    public void testIsAvailable() {
        assertTrue(indexer.isAvailable());

        es.setEnabled(false);
        assertFalse(indexer.isAvailable());
    }

    @Test
    public void testIsAvailable_esDown() {
        server.stop(0);

        assertFalse(indexer.isAvailable());
    }

    // ========== indexChunks ==========

    @Test
    public void testIndexChunks_createsIkIndexAndWritesBulkWithVersion() {
        boolean ok = indexer.indexChunks(knowledge("HYBRID"), Arrays.asList(chunk(1, "错误码 E1001 表示超时", 0), chunk(2, "停用的分段", 1)));

        assertTrue(ok);
        // 创建索引：检测到 ik 插件，使用 ik_max_word / ik_smart
        String createBody = requestsOf("PUT /yudao_ai1_knowledge_chunk ").get(0);
        JsonNode content = JsonUtils.parseTree(createBody).path("mappings").path("properties").path("content");
        assertEquals("ik_max_word", content.path("analyzer").asText());
        assertEquals("ik_smart", content.path("search_analyzer").asText());
        // bulk：动作行 + 文档行
        String[] lines = requestsOf("POST /_bulk").get(0).split("\n");
        assertEquals(4, lines.length);
        JsonNode action = JsonUtils.parseTree(lines[0]).path("index");
        assertEquals("1", action.path("_id").asText());
        assertEquals("external_gte", action.path("version_type").asText());
        assertEquals(LocalDateTime.of(2026, 11, 22, 10, 0, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(),
                action.path("version").asLong());
        JsonNode doc = JsonUtils.parseTree(lines[1]);
        assertEquals(TENANT_ID, doc.path("tenant_id").asLong());
        assertEquals(KNOWLEDGE_ID, doc.path("knowledge_id").asLong());
        assertEquals(9L, doc.path("document_id").asLong());
        assertEquals(1L, doc.path("chunk_id").asLong());
        assertEquals(0, doc.path("status").asInt());
        assertEquals("错误码 E1001 表示超时", doc.path("content").asText());
        // 停用的分段同样写入，带 status=1
        assertEquals(1, JsonUtils.parseTree(lines[3]).path("status").asInt());
    }

    @Test
    public void testIndexChunks_noIkPlugin_usesStandard() {
        ikInstalled = false;

        indexer.indexChunks(knowledge("KEYWORD"), Collections.singletonList(chunk(1, "abc", 0)));

        JsonNode content = JsonUtils.parseTree(requestsOf("PUT /yudao_ai1_knowledge_chunk ").get(0))
                .path("mappings").path("properties").path("content");
        assertEquals("standard", content.path("analyzer").asText());
        assertTrue(content.path("search_analyzer").isMissingNode());
    }

    @Test
    public void testIndexChunks_configuredStandard_skipsPluginDetection() {
        es.setAnalyzer("STANDARD");

        indexer.indexChunks(knowledge("HYBRID"), Collections.singletonList(chunk(1, "abc", 0)));

        assertTrue(requestsOf("GET /_cat/plugins").isEmpty());
    }

    @Test
    public void testIndexChunks_vectorMode_notIndexed() {
        assertFalse(indexer.indexChunks(knowledge("VECTOR"), Collections.singletonList(chunk(1, "abc", 0))));
        assertFalse(indexer.indexChunks(knowledge(null), Collections.singletonList(chunk(1, "abc", 0))));

        assertTrue(requests.isEmpty());
    }

    @Test
    public void testIndexChunks_disabled_noRequests() {
        es.setEnabled(false);

        assertFalse(indexer.indexChunks(knowledge("HYBRID"), Collections.singletonList(chunk(1, "abc", 0))));

        assertTrue(requests.isEmpty());
        verifyNoInteractions(knowledgeMapper);
    }

    @Test
    public void testIndexChunks_versionConflictIgnored() {
        bulkResponse = "{\"errors\":true,\"items\":[{\"index\":{\"status\":409,\"error\":{\"type\":\"version_conflict_engine_exception\"}}}]}";

        assertTrue(indexer.indexChunks(knowledge("HYBRID"), Collections.singletonList(chunk(1, "abc", 0))));

        verify(knowledgeMapper, never()).updateById(any(AiKnowledgeDO.class));
    }

    @Test
    public void testIndexChunks_bulkError_marksFailed_andNeverThrows() {
        bulkResponse = "{\"errors\":true,\"items\":[{\"index\":{\"status\":400,\"error\":{\"type\":\"mapper_parsing_exception\",\"reason\":\"bad\"}}}]}";

        boolean ok = indexer.indexChunks(knowledge("HYBRID"), Collections.singletonList(chunk(1, "abc", 0)));

        assertFalse(ok);
        assertEquals(AiKnowledgeSearchIndexStatusEnum.FAILED, lastStatus());
    }

    @Test
    public void testIndexChunks_esDown_marksFailed_andIsUnavailable() {
        server.stop(0);

        boolean ok = indexer.indexChunks(knowledge("HYBRID"), Collections.singletonList(chunk(1, "abc", 0)));

        assertFalse(ok);
        assertEquals(AiKnowledgeSearchIndexStatusEnum.FAILED, lastStatus());
        assertFalse(indexer.isAvailable());
    }

    @Test
    public void testIndexChunks_blankContentSkipped() {
        indexer.indexChunks(knowledge("HYBRID"), Arrays.asList(chunk(1, "  ", 0), chunk(2, "有内容", 0)));

        String[] lines = requestsOf("POST /_bulk").get(0).split("\n");
        assertEquals(2, lines.length);
        assertEquals("2", JsonUtils.parseTree(lines[0]).path("index").path("_id").asText());
    }

    @Test
    public void testIndexChunks_noTenantOnKnowledge_usesChunkTenant() {
        AiKnowledgeDO noTenant = new AiKnowledgeDO().setId(KNOWLEDGE_ID).setRetrievalMode("HYBRID");

        assertTrue(indexer.indexChunks(noTenant, Collections.singletonList(chunk(1, "abc", 0))));

        assertEquals(TENANT_ID, bulkDocs().get(0)[1].path("tenant_id").asLong());
    }

    // ========== delete ==========

    @Test
    public void testDeleteChunks_deleteByQueryOfKnowledge() {
        indexer.deleteChunks(KNOWLEDGE_ID, Arrays.asList(5L, 6L));

        // 按知识库 + chunk_id 删除
        assertTrue(requestsOf("POST /_bulk").isEmpty());
        JsonNode filter = JsonUtils.parseTree(requestsOf("POST /yudao_ai1_knowledge_chunk/_delete_by_query").get(0))
                .path("query").path("bool").path("filter");
        assertEquals(KNOWLEDGE_ID, filter.get(0).path("term").path("knowledge_id").asLong());
        assertEquals("[5,6]", filter.get(1).path("terms").path("chunk_id").toString());
    }

    @Test
    public void testDeleteChunks_emptyOrEsDown_noThrow() {
        indexer.deleteChunks(KNOWLEDGE_ID, Collections.emptyList());
        assertTrue(requests.isEmpty());

        server.stop(0);
        assertDoesNotThrow(() -> indexer.deleteChunks(KNOWLEDGE_ID, Collections.singletonList(1L)));
        assertDoesNotThrow(() -> indexer.deleteKnowledge(KNOWLEDGE_ID));
    }

    @Test
    public void testDeleteKnowledge_deleteByQuery() {
        indexer.deleteKnowledge(KNOWLEDGE_ID);

        String body = requestsOf("POST /yudao_ai1_knowledge_chunk/_delete_by_query").get(0);
        assertEquals(KNOWLEDGE_ID, JsonUtils.parseTree(body).path("query").path("bool").path("filter").get(0)
                .path("term").path("knowledge_id").asLong());
    }

    // ========== 并发 ==========

    @Test
    public void testIndexChunks_rereadsCommittedChunk_sameSecondStaleSnapshotNotWritten() {
        // 调用方持有同一秒（版本号相同）的旧快照；锁内重新读取，写入的是数据库中已提交的最新内容
        AiKnowledgeChunkDO stale = chunk(1, "旧快照 STALE", 0);
        chunk(1, "已提交的新内容 FRESH", 0);

        indexer.indexChunks(knowledge("HYBRID"), Collections.singletonList(stale));

        assertEquals("已提交的新内容 FRESH", bulkDocs().get(0)[1].path("content").asText());
    }

    // ========== 事务时机 ==========

    /**
     * 模拟一次事务：action 在“事务内”执行，结束前不允许访问索引；然后按提交或回滚触发事务同步
     */
    private void runInTransaction(boolean commit, Runnable action) {
        TransactionSynchronizationManager.initSynchronization();
        TransactionSynchronizationManager.setActualTransactionActive(true);
        try {
            action.run();
            assertTrue(requests.isEmpty(), "事务结束前不访问索引");
            List<TransactionSynchronization> synchronizations = TransactionSynchronizationManager.getSynchronizations();
            if (commit) {
                synchronizations.forEach(TransactionSynchronization::afterCommit);
            }
            synchronizations.forEach(synchronization -> synchronization.afterCompletion(commit
                    ? TransactionSynchronization.STATUS_COMMITTED : TransactionSynchronization.STATUS_ROLLED_BACK));
        } finally {
            TransactionSynchronizationManager.setActualTransactionActive(false);
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    public void testIndexChunks_deferredUntilCommit_writesCommittedContent() {
        AiKnowledgeChunkDO snapshot = chunk(1, "事务内的快照 SNAPSHOT", 0);

        runInTransaction(true, () -> {
            // 事务内返回 true 只表示已登记，提交后才写入
            assertTrue(indexer.indexChunks(knowledge("HYBRID"), Collections.singletonList(snapshot)));
            chunk(1, "提交时的内容 COMMITTED", 0);
        });

        List<JsonNode[]> docs = bulkDocs();
        assertEquals(1, docs.size());
        assertEquals("提交时的内容 COMMITTED", docs.get(0)[1].path("content").asText());
        verify(knowledgeMapper, never()).updateById(any(AiKnowledgeDO.class));
    }

    @Test
    public void testIndexChunks_rollback_notWritten() {
        runInTransaction(false, () -> assertTrue(
                indexer.indexChunks(knowledge("HYBRID"), Collections.singletonList(chunk(1, "abc", 0)))));

        assertTrue(requests.isEmpty(), "回滚后不写索引");
        verifyNoInteractions(knowledgeMapper);
        verify(chunkMapper, never()).selectByIds(anyCollection());
    }

    @Test
    public void testIndexChunks_failureAfterCommit_returnsTrueButMarksFailed() {
        bulkResponse = "{\"errors\":true,\"items\":[{\"index\":{\"status\":400,\"error\":{\"type\":\"mapper_parsing_exception\",\"reason\":\"bad\"}}}]}";

        runInTransaction(true, () -> assertTrue(
                indexer.indexChunks(knowledge("HYBRID"), Collections.singletonList(chunk(1, "abc", 0))),
                "事务内无法得知提交后的写入结果"));

        // 实际结果以提交后的回调为准：置为失败
        assertEquals(AiKnowledgeSearchIndexStatusEnum.FAILED, lastStatus());
        assertFalse(indexer.isAvailable());
    }

    @Test
    public void testIndexChunks_earlyChecksReturnFalse_evenInTransaction() {
        runInTransaction(true, () -> {
            assertFalse(indexer.indexChunks(knowledge("VECTOR"), Collections.singletonList(chunk(1, "abc", 0))));
            assertFalse(indexer.indexChunks(knowledge("HYBRID"), Collections.emptyList()));
            assertFalse(indexer.indexChunks(knowledge("HYBRID"), Collections.singletonList(new AiKnowledgeChunkDO())));
        });

        assertTrue(requests.isEmpty());
    }

    @Test
    public void testDeleteChunks_deferredUntilCommit() {
        runInTransaction(true, () -> indexer.deleteChunks(KNOWLEDGE_ID, Collections.singletonList(5L)));

        assertEquals(1, requestsOf("POST /yudao_ai1_knowledge_chunk/_delete_by_query").size());
    }

    @Test
    public void testDeleteChunks_rollback_notDeleted() {
        runInTransaction(false, () -> indexer.deleteChunks(KNOWLEDGE_ID, Collections.singletonList(5L)));

        assertTrue(requests.isEmpty(), "回滚后索引保持不变");
        verifyNoInteractions(knowledgeMapper);
    }

    @Test
    public void testDeleteChunks_failureAfterCommit_marksFailed() {
        server.stop(0);

        TransactionSynchronizationManager.initSynchronization();
        TransactionSynchronizationManager.setActualTransactionActive(true);
        try {
            indexer.deleteChunks(KNOWLEDGE_ID, Collections.singletonList(5L));
            verifyNoInteractions(knowledgeMapper);
            assertDoesNotThrow(() -> TransactionSynchronizationManager.getSynchronizations()
                    .forEach(TransactionSynchronization::afterCommit));
        } finally {
            TransactionSynchronizationManager.setActualTransactionActive(false);
            TransactionSynchronizationManager.clearSynchronization();
        }

        assertEquals(AiKnowledgeSearchIndexStatusEnum.FAILED, lastStatus());
    }

    @Test
    public void testDeleteKnowledge_failure_noStatusUpdate() {
        server.stop(0);

        assertDoesNotThrow(() -> indexer.deleteKnowledge(KNOWLEDGE_ID));

        // 知识库已删除：只标记不可用，不回写索引状态
        verifyNoInteractions(knowledgeMapper);
        assertFalse(indexer.isAvailable());
    }

    /**
     * 只有“实际事务”与“事务同步”同时启用才延后；缺任何一个都立即执行
     */
    @Test
    public void testWrite_withoutActualTransactionOrSynchronization_executesImmediately() {
        // 1. 只有事务同步、没有实际事务（例如 SUPPORTS 传播且外层无事务）
        TransactionSynchronizationManager.initSynchronization();
        try {
            assertTrue(indexer.indexChunks(knowledge("HYBRID"), Collections.singletonList(chunk(1, "abc", 0))));
            assertEquals(1, requestsOf("POST /_bulk").size());
            assertTrue(TransactionSynchronizationManager.getSynchronizations().isEmpty());
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }

        // 2. 只有实际事务标记、没有事务同步
        TransactionSynchronizationManager.setActualTransactionActive(true);
        try {
            indexer.deleteChunks(KNOWLEDGE_ID, Collections.singletonList(5L));
            indexer.deleteKnowledge(KNOWLEDGE_ID);
            assertEquals(2, requestsOf("POST /yudao_ai1_knowledge_chunk/_delete_by_query").size());
        } finally {
            TransactionSynchronizationManager.setActualTransactionActive(false);
        }
    }

    // ========== search ==========

    @Test
    public void testSearch_buildsIsolatedQuery_andParsesHits() {
        searchResponse = "{\"hits\":{\"hits\":["
                + "{\"_score\":8.5,\"_source\":{\"chunk_id\":11,\"document_id\":3}},"
                + "{\"_score\":2.0,\"_source\":{\"chunk_id\":12,\"document_id\":4}}]}}";

        List<AiKnowledgeKeywordHitBO> hits = indexer.search(knowledge("HYBRID"), "错误码 E1001", 5);

        assertEquals(2, hits.size());
        assertEquals(11L, hits.get(0).getChunkId());
        assertEquals(3L, hits.get(0).getDocumentId());
        assertEquals(8.5, hits.get(0).getScore());
        JsonNode body = JsonUtils.parseTree(requestsOf("POST /yudao_ai1_knowledge_chunk/_search").get(0));
        assertEquals(5, body.path("size").asInt());
        JsonNode filter = body.path("query").path("bool").path("filter");
        assertEquals(TENANT_ID, filter.get(0).path("term").path("tenant_id").asLong());
        assertEquals(KNOWLEDGE_ID, filter.get(1).path("term").path("knowledge_id").asLong());
        assertEquals(0, filter.get(2).path("term").path("status").asInt());
        assertEquals(3, filter.size());
        JsonNode match = body.path("query").path("bool").path("must").get(0).path("match").path("content");
        assertEquals("错误码 E1001", match.path("query").asText());
        assertTrue(match.path("minimum_should_match").isMissingNode(), "ik 分词不需要 minimum_should_match");
        assertEquals(2, body.path("query").path("bool").path("should").get(0).path("match_phrase").path("content").path("boost").asInt());
    }

    @Test
    public void testSearch_standardAnalyzer_requiresHalfOfTerms() {
        ikInstalled = false;

        indexer.search(knowledge("KEYWORD"), "合格证", 3);

        JsonNode match = JsonUtils.parseTree(requestsOf("POST /yudao_ai1_knowledge_chunk/_search").get(0))
                .path("query").path("bool").path("must").get(0).path("match").path("content");
        assertEquals("50%", match.path("minimum_should_match").asText());
    }

    @Test
    public void testSearch_blankQuery_returnsEmptyWithoutRequest() {
        assertTrue(indexer.search(knowledge("HYBRID"), "  ", 5).isEmpty());
        assertTrue(indexer.search(knowledge("HYBRID"), "abc", 0).isEmpty());

        assertTrue(requests.isEmpty());
    }

    @Test
    public void testSearch_blankQuery_disabledOrDown_returnsEmptyBeforeAvailabilityCheck() {
        // 先判断空白查询、非正数量，再判断可用性；经检索服务调用时由其先判断可用性
        es.setEnabled(false);
        assertTrue(indexer.search(knowledge("HYBRID"), "  ", 5).isEmpty());
        assertTrue(indexer.search(knowledge("HYBRID"), null, 5).isEmpty());

        es.setEnabled(true);
        server.stop(0);
        assertTrue(indexer.search(knowledge("HYBRID"), " ", 5).isEmpty());
        assertTrue(indexer.search(knowledge("HYBRID"), "abc", -1).isEmpty());

        assertTrue(requests.isEmpty());
    }

    @Test
    public void testSearch_noHit_returnsEmpty() {
        assertTrue(indexer.search(knowledge("KEYWORD"), "没有命中", 5).isEmpty());

        assertEquals(1, requestsOf("POST /yudao_ai1_knowledge_chunk/_search").size());
        assertTrue(indexer.isAvailable());
    }

    @Test
    public void testSearch_noTenant_filtersByKnowledgeAndStatusOnly() {
        AiKnowledgeDO noTenant = new AiKnowledgeDO().setId(KNOWLEDGE_ID).setRetrievalMode("HYBRID");

        indexer.search(noTenant, "abc", 5);

        JsonNode filter = JsonUtils.parseTree(requestsOf("POST /yudao_ai1_knowledge_chunk/_search").get(0))
                .path("query").path("bool").path("filter");
        assertEquals(2, filter.size());
        assertEquals(KNOWLEDGE_ID, filter.get(0).path("term").path("knowledge_id").asLong());
        assertEquals(0, filter.get(1).path("term").path("status").asInt());
    }

    /**
     * 混合检索的全文路在独立线程执行，线程的租户上下文不可信：检索、可用性判断、失败处理都不能访问数据库
     */
    @Test
    public void testSearch_successAndFailure_neverTouchMappers() {
        // 成功
        indexer.search(knowledge("HYBRID"), "abc", 5);
        // ES 返回错误
        searchStatus = 500;
        assertThrows(ServiceException.class, () -> indexer.search(knowledge("HYBRID"), "abc", 5));
        assertFalse(indexer.isAvailable());
        // 未启用
        es.setEnabled(false);
        assertThrows(ServiceException.class, () -> indexer.search(knowledge("HYBRID"), "abc", 5));
        assertFalse(indexer.isAvailable());

        verifyNoInteractions(chunkMapper, knowledgeMapper);
    }

    @Test
    public void testSearch_esDown_throwsUnavailable_withoutMapperAccess() {
        server.stop(0);

        ServiceException ex = assertThrows(ServiceException.class, () -> indexer.search(knowledge("KEYWORD"), "abc", 5));

        assertEquals(KNOWLEDGE_KEYWORD_INDEX_UNAVAILABLE.getCode(), ex.getCode());
        verifyNoInteractions(chunkMapper, knowledgeMapper);
    }

    @Test
    public void testSearch_disabled_throwsUnavailable() {
        es.setEnabled(false);

        ServiceException ex = assertThrows(ServiceException.class, () -> indexer.search(knowledge("HYBRID"), "abc", 5));

        assertEquals(KNOWLEDGE_KEYWORD_INDEX_UNAVAILABLE.getCode(), ex.getCode());
    }

    @Test
    public void testSearch_esError_throwsUnavailable_andMarksUnavailable() {
        searchStatus = 500;
        searchResponse = "{\"error\":\"boom\"}";

        ServiceException ex = assertThrows(ServiceException.class, () -> indexer.search(knowledge("HYBRID"), "abc", 5));

        assertEquals(KNOWLEDGE_KEYWORD_INDEX_UNAVAILABLE.getCode(), ex.getCode());
        assertFalse(indexer.isAvailable()); // 缓存期内保持不可用，供召回编排降级
    }

    // ========== rebuild ==========

    @Test
    public void testRebuild_success_overwriteThenCleanupStale() {
        when(knowledgeMapper.selectById(KNOWLEDGE_ID)).thenReturn(knowledge("HYBRID"));
        doReturn(Arrays.asList(chunk(1, "a", 0), chunk(2, "b", 0))).when(chunkMapper).selectList(any(LambdaQueryWrapperX.class));

        indexer.rebuild(KNOWLEDGE_ID);

        // 状态：构建中 → 就绪
        ArgumentCaptor<AiKnowledgeDO> captor = ArgumentCaptor.forClass(AiKnowledgeDO.class);
        verify(knowledgeMapper, times(2)).updateById(captor.capture());
        assertEquals(AiKnowledgeSearchIndexStatusEnum.BUILDING.getValue(), captor.getAllValues().get(0).getSearchIndexStatus());
        assertEquals(AiKnowledgeSearchIndexStatusEnum.READY.getValue(), captor.getAllValues().get(1).getSearchIndexStatus());
        // 覆盖写入：_id 为分段编号，build_stamp 为本次重建的戳记
        List<JsonNode[]> docs = bulkDocs();
        assertEquals("1", docs.get(0)[0].path("_id").asText());
        long stamp = docs.get(0)[1].path("build_stamp").asLong();
        assertEquals(stamp, docs.get(1)[1].path("build_stamp").asLong());
        // 清理：只删除本租户本库中早于本次戳记的文档，不删除整个索引
        JsonNode filter = JsonUtils.parseTree(requestsOf("POST /yudao_ai1_knowledge_chunk/_delete_by_query").get(0))
                .path("query").path("bool").path("filter");
        assertEquals(TENANT_ID, filter.get(0).path("term").path("tenant_id").asLong());
        assertEquals(KNOWLEDGE_ID, filter.get(1).path("term").path("knowledge_id").asLong());
        assertEquals(stamp, filter.get(2).path("range").path("build_stamp").path("lt").asLong());
        assertTrue(requests.stream().noneMatch(r -> r.startsWith("DELETE ")), "不删除整个索引");
        assertFalse(indexer.isRebuilding(KNOWLEDGE_ID));
    }

    @Test
    public void testRebuild_emptyKnowledge_readyAndClearsStale() {
        when(knowledgeMapper.selectById(KNOWLEDGE_ID)).thenReturn(knowledge("KEYWORD"));
        doReturn(Collections.emptyList()).when(chunkMapper).selectList(any(LambdaQueryWrapperX.class));

        indexer.rebuild(KNOWLEDGE_ID);

        assertEquals(AiKnowledgeSearchIndexStatusEnum.READY, lastStatus());
        assertTrue(requestsOf("POST /_bulk").isEmpty());
        assertEquals(1, requestsOf("POST /yudao_ai1_knowledge_chunk/_delete_by_query").size());
    }

    @Test
    public void testRebuild_noTenant_cleanupByKnowledgeOnly() {
        when(knowledgeMapper.selectById(KNOWLEDGE_ID))
                .thenReturn(new AiKnowledgeDO().setId(KNOWLEDGE_ID).setRetrievalMode("HYBRID"));
        doReturn(Collections.singletonList(chunk(1, "a", 0))).when(chunkMapper).selectList(any(LambdaQueryWrapperX.class));

        indexer.rebuild(KNOWLEDGE_ID);

        assertEquals(AiKnowledgeSearchIndexStatusEnum.READY, lastStatus());
        // 写入：库没有租户时取分段的租户；清理：只按知识库 + 戳记，不带租户条件
        List<JsonNode[]> docs = bulkDocs();
        assertEquals(TENANT_ID, docs.get(0)[1].path("tenant_id").asLong());
        JsonNode filter = JsonUtils.parseTree(requestsOf("POST /yudao_ai1_knowledge_chunk/_delete_by_query").get(0))
                .path("query").path("bool").path("filter");
        assertEquals(2, filter.size());
        assertEquals(KNOWLEDGE_ID, filter.get(0).path("term").path("knowledge_id").asLong());
        assertEquals(docs.get(0)[1].path("build_stamp").asLong(), filter.get(1).path("range").path("build_stamp").path("lt").asLong());
    }

    @Test
    public void testRebuild_failure_marksFailed_noCleanup_andRetry() {
        when(knowledgeMapper.selectById(KNOWLEDGE_ID)).thenReturn(knowledge("HYBRID"));
        doReturn(Collections.singletonList(chunk(1, "a", 0))).when(chunkMapper).selectList(any(LambdaQueryWrapperX.class));
        bulkResponse = "{\"errors\":true,\"items\":[{\"index\":{\"status\":500,\"error\":{\"type\":\"x\",\"reason\":\"y\"}}}]}";

        assertDoesNotThrow(() -> indexer.rebuild(KNOWLEDGE_ID));

        // 失败：置为失败，不清理已有文档
        assertEquals(AiKnowledgeSearchIndexStatusEnum.FAILED, lastStatus());
        assertTrue(requestsOf("POST /yudao_ai1_knowledge_chunk/_delete_by_query").isEmpty());
        assertFalse(indexer.isRebuilding(KNOWLEDGE_ID));

        // 可重试：恢复后再次重建成功
        bulkResponse = "{\"errors\":false,\"items\":[]}";
        indexer.rebuild(KNOWLEDGE_ID);
        assertEquals(AiKnowledgeSearchIndexStatusEnum.READY, lastStatus());
    }

    @Test
    public void testRebuild_editDuringBatch_writerWaitsThenWritesFresh() throws Exception {
        when(knowledgeMapper.selectById(KNOWLEDGE_ID)).thenReturn(knowledge("HYBRID"));
        AiKnowledgeChunkDO stale = chunk(1, "批次读到的旧内容 STALE", 0);
        AtomicReference<Thread> writer = new AtomicReference<>();
        // 交错：批次（持锁）读取后，另一个线程在同一秒提交了修改并写索引
        doAnswer(invocation -> {
            chunk(1, "批次读取后提交 EDITED", 0);
            Thread thread = new Thread(() -> indexer.indexChunks(knowledge("HYBRID"),
                    Collections.singletonList(dbChunks.get(1L))));
            thread.start();
            writer.set(thread);
            Thread.sleep(200);
            assertTrue(thread.isAlive(), "批次期间写入等待本库的锁");
            return Collections.singletonList(stale);
        }).when(chunkMapper).selectList(any(LambdaQueryWrapperX.class));

        indexer.rebuild(KNOWLEDGE_ID);
        writer.get().join(5000);

        // 最后一次写入分段 1 的是已提交的新内容，且 build_stamp 晚于重建戳记，不会被清理
        List<JsonNode[]> docs = bulkDocs();
        long stamp = docs.get(0)[1].path("build_stamp").asLong();
        JsonNode[] last = docs.get(docs.size() - 1);
        assertEquals("批次读取后提交 EDITED", last[1].path("content").asText());
        assertTrue(last[1].path("build_stamp").asLong() >= stamp);
        assertEquals(AiKnowledgeSearchIndexStatusEnum.READY, lastStatus());
    }

    @Test
    public void testRebuild_concurrentRequestIgnored() throws Exception {
        when(knowledgeMapper.selectById(KNOWLEDGE_ID)).thenReturn(knowledge("HYBRID"));
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        doAnswer(invocation -> {
            started.countDown();
            assertTrue(release.await(5, TimeUnit.SECONDS));
            return Collections.emptyList();
        }).when(chunkMapper).selectList(any(LambdaQueryWrapperX.class));

        Thread first = new Thread(() -> indexer.rebuild(KNOWLEDGE_ID));
        first.start();
        assertTrue(started.await(5, TimeUnit.SECONDS));
        assertTrue(indexer.isRebuilding(KNOWLEDGE_ID));
        indexer.rebuild(KNOWLEDGE_ID); // 重建中：忽略
        release.countDown();
        first.join(5000);

        verify(chunkMapper, times(1)).selectList(any(LambdaQueryWrapperX.class));
        assertFalse(indexer.isRebuilding(KNOWLEDGE_ID));
    }

    @Test
    public void testRebuild_disabled_marksFailed() {
        when(knowledgeMapper.selectById(KNOWLEDGE_ID)).thenReturn(knowledge("HYBRID"));
        es.setEnabled(false);

        indexer.rebuild(KNOWLEDGE_ID);

        assertEquals(AiKnowledgeSearchIndexStatusEnum.FAILED, lastStatus());
        assertTrue(requests.isEmpty());
    }

    @Test
    public void testRebuild_knowledgeNotExists_noop() {
        when(knowledgeMapper.selectById(KNOWLEDGE_ID)).thenReturn(null);

        indexer.rebuild(KNOWLEDGE_ID);

        verify(knowledgeMapper, never()).updateById(any(AiKnowledgeDO.class));
        assertTrue(requests.isEmpty());
    }

    // ========== 实际 Spring 事务 ==========

    /**
     * 在实际 Spring 事务中的写入时机测试
     *
     * 与外层用例的差异：需要 Spring 容器、H2 与真实 Mapper，事务由 {@link TransactionTemplate} 开启；外层用例不启动容器、Mapper 为 mock。
     * 复用外层的模拟 Elasticsearch 与 indexer，只把 indexer 的 Mapper 换成真实实现。
     * 验证写分段、删分段、删整库在提交后才访问索引，回滚时不访问；以及提交后的回调里读写数据库的实际结果。
     */
    @Nested
    class TransactionTest extends BaseDbUnitTest {

        private static final String BULK_FAILURE = "{\"errors\":true,\"items\":[{\"index\":{\"status\":400,"
                + "\"error\":{\"type\":\"mapper_parsing_exception\",\"reason\":\"bad\"}}}]}";

        // 真实 Mapper：与外层的 mock 同名，本类内使用的都是真实实现
        @Resource
        private AiKnowledgeChunkMapper chunkMapper;
        @Resource
        private AiKnowledgeMapper knowledgeMapper;
        @Resource
        private PlatformTransactionManager transactionManager;
        @Resource
        private DataSource dataSource;

        private TransactionTemplate transactionTemplate;
        private AiKnowledgeDO knowledge;

        @BeforeEach
        public void setUp() {
            ReflectionTestUtils.setField(indexer, "knowledgeMapper", knowledgeMapper);
            ReflectionTestUtils.setField(indexer, "chunkMapper", chunkMapper);
            transactionTemplate = new TransactionTemplate(transactionManager);

            // 已提交的知识库：混合检索，索引状态为就绪
            AiKnowledgeDO insert = new AiKnowledgeDO().setName("库").setUserId(1L).setPublicStatus(false).setStatus(0)
                    .setEmbeddingModelId(10L).setRetrievalMode("HYBRID")
                    .setSearchIndexStatus(AiKnowledgeSearchIndexStatusEnum.READY.getValue());
            knowledgeMapper.insert(insert);
            knowledge = knowledgeMapper.selectById(insert.getId());
        }

        private AiKnowledgeChunkDO insertChunk(String content) {
            AiKnowledgeChunkDO chunk = new AiKnowledgeChunkDO().setKnowledgeId(knowledge.getId()).setDocumentId(9L)
                    .setContent(content).setContentLength(content.length()).setTokens(content.length())
                    .setVectorId("").setRetrievalCount(0).setStatus(0).setSort(1)
                    .setContentHash(StrUtil.repeat("h", 64)).setSource(10);
            chunkMapper.insert(chunk);
            return chunk;
        }

        /**
         * 用两个独立连接读取已提交的索引状态：至少有一个不是刚才事务使用的连接，读不到未提交的数据
         */
        private List<Integer> committedIndexStatuses() throws SQLException {
            List<Integer> statuses = new ArrayList<>();
            try (Connection first = dataSource.getConnection(); Connection second = dataSource.getConnection()) {
                for (Connection connection : ImmutableList.of(first, second)) {
                    try (PreparedStatement statement = connection.prepareStatement(
                            "SELECT \"search_index_status\" FROM \"ai1_knowledge\" WHERE \"id\" = ?")) {
                        statement.setLong(1, knowledge.getId());
                        try (ResultSet resultSet = statement.executeQuery()) {
                            assertTrue(resultSet.next());
                            statuses.add(resultSet.getInt(1));
                        }
                    }
                }
            }
            return statuses;
        }

        // ========== 写分段 ==========

        @Test
        public void testIndexChunks_commit_writesAfterCommit() {
            AiKnowledgeChunkDO[] created = new AiKnowledgeChunkDO[1];

            transactionTemplate.executeWithoutResult(status -> {
                created[0] = insertChunk("事务内新增 INSERTED");
                // 事务内返回 true 只表示已登记
                assertTrue(indexer.indexChunks(knowledge, Collections.singletonList(created[0])));
                assertTrue(requests.isEmpty(), "提交前不访问索引");
            });

            List<JsonNode[]> docs = bulkDocs();
            assertEquals(1, docs.size());
            assertEquals(created[0].getId(), docs.get(0)[1].path("chunk_id").asLong());
            assertEquals("事务内新增 INSERTED", docs.get(0)[1].path("content").asText());
            assertEquals(knowledge.getId(), docs.get(0)[1].path("knowledge_id").asLong());
        }

        @Test
        public void testIndexChunks_updateInTransaction_writesCommittedContent() {
            AiKnowledgeChunkDO chunk = insertChunk("修改前 BEFORE");

            transactionTemplate.executeWithoutResult(status -> {
                chunkMapper.updateById(new AiKnowledgeChunkDO().setId(chunk.getId()).setContent("修改后 AFTER"));
                // 传入的是修改前的快照：提交后按编号重新读取
                assertTrue(indexer.indexChunks(knowledge, Collections.singletonList(chunk)));
                assertTrue(requests.isEmpty(), "提交前不访问索引");
            });

            assertEquals("修改后 AFTER", bulkDocs().get(0)[1].path("content").asText());
        }

        @Test
        public void testIndexChunks_rollback_notWritten() {
            Long[] chunkId = new Long[1];

            transactionTemplate.executeWithoutResult(status -> {
                AiKnowledgeChunkDO chunk = insertChunk("将被回滚 ROLLBACK");
                chunkId[0] = chunk.getId();
                assertTrue(indexer.indexChunks(knowledge, Collections.singletonList(chunk)));
                status.setRollbackOnly();
            });

            assertTrue(requests.isEmpty(), "回滚后不写索引");
            assertNull(chunkMapper.selectById(chunkId[0]));
        }

        @Test
        public void testIndexChunks_exceptionRollback_notWritten() {
            assertThrows(IllegalStateException.class, () -> transactionTemplate.executeWithoutResult(status -> {
                assertTrue(indexer.indexChunks(knowledge, Collections.singletonList(insertChunk("将被回滚 ROLLBACK"))));
                throw new IllegalStateException("业务异常");
            }));

            assertTrue(requests.isEmpty(), "回滚后不写索引");
        }

        @Test
        public void testIndexChunks_noTransaction_writesImmediately() {
            AiKnowledgeChunkDO chunk = insertChunk("没有事务 IMMEDIATE");

            assertTrue(indexer.indexChunks(knowledge, Collections.singletonList(chunk)));

            assertEquals("没有事务 IMMEDIATE", bulkDocs().get(0)[1].path("content").asText());
        }

        // ========== 删分段 ==========

        @Test
        public void testDeleteChunks_commit_deletesAfterCommit() {
            AiKnowledgeChunkDO chunk = insertChunk("将被删除");

            transactionTemplate.executeWithoutResult(status -> {
                chunkMapper.deleteById(chunk.getId());
                indexer.deleteChunks(knowledge.getId(), Collections.singletonList(chunk.getId()));
                assertTrue(requests.isEmpty(), "提交前不访问索引");
            });

            JsonNode filter = JsonUtils.parseTree(requestsOf("POST /yudao_ai1_knowledge_chunk/_delete_by_query").get(0))
                    .path("query").path("bool").path("filter");
            assertEquals(knowledge.getId(), filter.get(0).path("term").path("knowledge_id").asLong());
            assertEquals("[" + chunk.getId() + "]", filter.get(1).path("terms").path("chunk_id").toString());
            assertNull(chunkMapper.selectById(chunk.getId()));
        }

        @Test
        public void testDeleteChunks_rollback_notDeleted() {
            AiKnowledgeChunkDO chunk = insertChunk("回滚后保留");

            transactionTemplate.executeWithoutResult(status -> {
                chunkMapper.deleteById(chunk.getId());
                indexer.deleteChunks(knowledge.getId(), Collections.singletonList(chunk.getId()));
                status.setRollbackOnly();
            });

            assertTrue(requests.isEmpty(), "回滚后索引保持不变");
            assertNotNull(chunkMapper.selectById(chunk.getId()));
        }

        // ========== 删整库 ==========

        @Test
        public void testDeleteKnowledge_commit_deletesAfterCommit() {
            transactionTemplate.executeWithoutResult(status -> {
                indexer.deleteKnowledge(knowledge.getId());
                knowledgeMapper.deleteById(knowledge.getId());
                assertTrue(requests.isEmpty(), "提交前不访问索引");
            });

            JsonNode filter = JsonUtils.parseTree(requestsOf("POST /yudao_ai1_knowledge_chunk/_delete_by_query").get(0))
                    .path("query").path("bool").path("filter");
            assertEquals(1, filter.size());
            assertEquals(knowledge.getId(), filter.get(0).path("term").path("knowledge_id").asLong());
            assertNull(knowledgeMapper.selectById(knowledge.getId()));
        }

        @Test
        public void testDeleteKnowledge_rollback_notDeleted() {
            transactionTemplate.executeWithoutResult(status -> {
                indexer.deleteKnowledge(knowledge.getId());
                knowledgeMapper.deleteById(knowledge.getId());
                status.setRollbackOnly();
            });

            assertTrue(requests.isEmpty(), "回滚后索引保持不变");
            assertNotNull(knowledgeMapper.selectById(knowledge.getId()));
        }

        // ========== 提交后回调失败时的索引状态 ==========

        @Test
        public void testIndexChunks_failureAfterCommit_indexStatus() throws SQLException {
            bulkResponse = BULK_FAILURE;

            transactionTemplate.executeWithoutResult(status ->
                    assertTrue(indexer.indexChunks(knowledge, Collections.singletonList(insertChunk("写入失败")))));

            // 事务已提交、分段已入库；索引写入失败发生在提交后的回调里
            assertEquals(1, requestsOf("POST /_bulk").size());
            assertFalse(indexer.isAvailable());
            assertEquals(ImmutableList.of(AiKnowledgeSearchIndexStatusEnum.FAILED.getValue(), AiKnowledgeSearchIndexStatusEnum.FAILED.getValue()),
                    committedIndexStatuses(), "提交后的回调把索引状态置为失败，并已落库");
        }

        @Test
        public void testDeleteChunks_failureAfterCommit_indexStatus() throws SQLException {
            deleteStatus = 500;
            AiKnowledgeChunkDO chunk = insertChunk("删除索引失败");

            transactionTemplate.executeWithoutResult(status -> {
                chunkMapper.deleteById(chunk.getId());
                indexer.deleteChunks(knowledge.getId(), Collections.singletonList(chunk.getId()));
            });

            assertEquals(1, requestsOf("POST /yudao_ai1_knowledge_chunk/_delete_by_query").size());
            assertNull(chunkMapper.selectById(chunk.getId()));
            assertEquals(ImmutableList.of(AiKnowledgeSearchIndexStatusEnum.FAILED.getValue(), AiKnowledgeSearchIndexStatusEnum.FAILED.getValue()),
                    committedIndexStatuses(), "提交后的回调把索引状态置为失败，并已落库");
        }

        @Test
        public void testIndexChunks_failureWithoutTransaction_indexStatus() throws SQLException {
            bulkResponse = BULK_FAILURE;

            assertFalse(indexer.indexChunks(knowledge, Collections.singletonList(insertChunk("写入失败"))));

            assertEquals(ImmutableList.of(AiKnowledgeSearchIndexStatusEnum.FAILED.getValue(), AiKnowledgeSearchIndexStatusEnum.FAILED.getValue()),
                    committedIndexStatuses());
        }

    }

    // ========== 真实 Elasticsearch ==========

    /**
     * 真实 Elasticsearch 集成测试
     *
     * 默认跳过，仅在传入 -Dkb.es.url=http://127.0.0.1:19200 时运行，例如：
     * <pre>
     * docker run -d --name kb-es -p 127.0.0.1:19200:9200 -e discovery.type=single-node \
     *   -e xpack.security.enabled=false docker.elastic.co/elasticsearch/elasticsearch:8.5.3
     * </pre>
     * 与外层用例的差异：indexer 连接真实服务，每个用例使用独立的索引前缀，结束时删除该测试索引。
     * 复用外层的 indexer、mock Mapper 与分段表 dbChunks；库的全文索引状态用 statuses 模拟。
     */
    @Nested
    @EnabledIfSystemProperty(named = "kb.es.url", matches = ".+")
    class RealEsTest {

        private static final long KNOWLEDGE_A = 100L;
        private static final long KNOWLEDGE_B = 200L;

        private final Map<Long, Integer> statuses = new HashMap<>();

        @BeforeEach
        public void setUp() {
            es.setUris(System.getProperty("kb.es.url"));
            es.setIndexPrefix("kb_enh_it_" + System.currentTimeMillis());
            // 模拟数据库：库的全文索引状态（分段按编号读取已由外层打桩）
            when(knowledgeMapper.selectById(anyLong())).thenAnswer(invocation -> knowledge(invocation.getArgument(0)));
            when(knowledgeMapper.updateById(any(AiKnowledgeDO.class))).thenAnswer(invocation -> {
                AiKnowledgeDO update = invocation.getArgument(0);
                synchronized (statuses) {
                    statuses.put(update.getId(), update.getSearchIndexStatus());
                }
                return 1;
            });
        }

        @AfterEach
        public void tearDown() {
            new AiKnowledgeElasticsearchClient(es).deleteIndex();
        }

        private AiKnowledgeDO knowledge(long id) {
            AiKnowledgeDO knowledge = new AiKnowledgeDO().setId(id).setRetrievalMode("HYBRID");
            knowledge.setTenantId(TENANT_ID);
            return knowledge;
        }

        private AiKnowledgeChunkDO chunk(long knowledgeId, long id, String content, int status) {
            AiKnowledgeChunkDO chunk = new AiKnowledgeChunkDO().setId(id).setKnowledgeId(knowledgeId).setDocumentId(id / 10)
                    .setContent(content).setStatus(status).setSource(10);
            chunk.setUpdateTime(LocalDateTime.now());
            chunk.setTenantId(TENANT_ID);
            return chunk;
        }

        /**
         * 提交到「数据库」后写索引，与业务一致
         */
        private boolean save(long knowledgeId, AiKnowledgeChunkDO... chunks) {
            for (AiKnowledgeChunkDO chunk : chunks) {
                dbChunks.put(chunk.getId(), chunk);
            }
            return indexer.indexChunks(knowledge(knowledgeId), Arrays.asList(chunks));
        }

        private List<Long> search(long knowledgeId, String query) {
            return indexer.search(knowledge(knowledgeId), query, 10).stream()
                    .map(AiKnowledgeKeywordHitBO::getChunkId).collect(Collectors.toList());
        }

        private AiKnowledgeSearchIndexStatusEnum statusOf(long knowledgeId) {
            synchronized (statuses) {
                return AiKnowledgeSearchIndexStatusEnum.ofValue(statuses.get(knowledgeId));
            }
        }

        @Test
        public void testIndexSearchDeleteLifecycle() {
            assertTrue(indexer.isAvailable(), "需要可连接的 Elasticsearch");
            assertTrue(save(KNOWLEDGE_A,
                    chunk(KNOWLEDGE_A, 11, "错误码 E1001 表示请求超时，请重试", 0),
                    chunk(KNOWLEDGE_A, 12, "合格证列表页面展示全部证照", 0),
                    chunk(KNOWLEDGE_A, 13, "这条分段已停用，包含错误码 E1001", 1)));
            assertTrue(save(KNOWLEDGE_B, chunk(KNOWLEDGE_B, 21, "另一个知识库也有错误码 E1001", 0)));

            // 精确错误码命中；停用的不返回；其他知识库的不返回（隔离）
            assertEquals(Collections.singletonList(11L), search(KNOWLEDGE_A, "E1001"));
            assertEquals(Collections.singletonList(21L), search(KNOWLEDGE_B, "E1001"));
            assertEquals(12L, search(KNOWLEDGE_A, "合格证列表").get(0));

            // 编辑：同一分段更新内容
            assertTrue(save(KNOWLEDGE_A, chunk(KNOWLEDGE_A, 11, "错误码 E2002 表示权限不足", 0)));
            assertTrue(search(KNOWLEDGE_A, "E1001").isEmpty());
            assertEquals(Collections.singletonList(11L), search(KNOWLEDGE_A, "E2002"));

            // 调用方传入旧快照：锁内按数据库重新读取，不会覆盖已提交的新内容
            assertTrue(indexer.indexChunks(knowledge(KNOWLEDGE_A), Collections.singletonList(
                    chunk(KNOWLEDGE_A, 11, "旧内容 STALE9", 0))));
            assertTrue(search(KNOWLEDGE_A, "STALE9").isEmpty());
            assertEquals(Collections.singletonList(11L), search(KNOWLEDGE_A, "E2002"));

            // 启停：停用后检索不到
            save(KNOWLEDGE_A, chunk(KNOWLEDGE_A, 11, "错误码 E2002 表示权限不足", 1));
            assertTrue(search(KNOWLEDGE_A, "E2002").isEmpty());

            // 删除分段、删除知识库
            dbChunks.remove(12L);
            indexer.deleteChunks(KNOWLEDGE_A, Collections.singletonList(12L));
            assertTrue(search(KNOWLEDGE_A, "合格证列表").isEmpty());
            indexer.deleteKnowledge(KNOWLEDGE_B);
            assertTrue(search(KNOWLEDGE_B, "E1001").isEmpty());
        }

        /**
         * 重建：失败时置为失败、已有文档继续可检索；重试成功后覆盖为数据库内容，清理数据库已不存在的旧文档；其他知识库不受影响
         */
        @Test
        public void testRebuild_failureKeepsExisting_retryOverwritesAndCleans_isolated() {
            save(KNOWLEDGE_A, chunk(KNOWLEDGE_A, 11, "第一版 GENONE", 0), chunk(KNOWLEDGE_A, 13, "将被清理 GHOSTWORD", 0));
            save(KNOWLEDGE_B, chunk(KNOWLEDGE_B, 21, "另一个库 OTHERLIB", 0));
            // 数据库已变化但索引未同步（例如当时 ES 不可用）：11 改为新内容、13 已删除
            AiKnowledgeChunkDO v2 = chunk(KNOWLEDGE_A, 11, "第二版 GENTWO", 0);
            v2.setUpdateTime(LocalDateTime.now().plusSeconds(5));
            dbChunks.put(11L, v2);
            dbChunks.remove(13L);

            // 1. 重建失败：置为失败，已有文档继续可检索
            doThrow(new IllegalStateException("模拟读取分段时数据库故障")).when(chunkMapper).selectList(any(LambdaQueryWrapperX.class));
            indexer.rebuild(KNOWLEDGE_A);
            assertEquals(AiKnowledgeSearchIndexStatusEnum.FAILED, statusOf(KNOWLEDGE_A));
            assertEquals(ImmutableList.of(11L), search(KNOWLEDGE_A, "GENONE"));
            assertEquals(ImmutableList.of(13L), search(KNOWLEDGE_A, "GHOSTWORD"));

            // 2. 重试成功：覆盖为数据库内容，清理已不存在的分段；其他知识库不受影响
            doReturn(Collections.singletonList(v2)).when(chunkMapper).selectList(any(LambdaQueryWrapperX.class));
            indexer.rebuild(KNOWLEDGE_A);
            assertEquals(AiKnowledgeSearchIndexStatusEnum.READY, statusOf(KNOWLEDGE_A));
            assertEquals(ImmutableList.of(11L), search(KNOWLEDGE_A, "GENTWO"));
            assertTrue(search(KNOWLEDGE_A, "GENONE").isEmpty());
            assertTrue(search(KNOWLEDGE_A, "GHOSTWORD").isEmpty(), "数据库已不存在的分段被清理");
            assertEquals(ImmutableList.of(21L), search(KNOWLEDGE_B, "OTHERLIB"));
        }

        /**
         * 重建批次与增量写入、删除串行：批次读取后同一秒提交的编辑、删除，等批次写完后再执行，结果与数据库一致
         */
        @Test
        public void testRebuild_editAndDeleteDuringBatch_consistent() throws Exception {
            save(KNOWLEDGE_A, chunk(KNOWLEDGE_A, 11, "初始 INITONE", 0), chunk(KNOWLEDGE_A, 12, "将被删除 GHOSTWORD", 0));
            AiKnowledgeChunkDO staleOne = dbChunks.get(11L);
            AiKnowledgeChunkDO staleTwo = dbChunks.get(12L);
            AtomicReference<Thread> writer = new AtomicReference<>();
            doAnswer(invocation -> {
                AiKnowledgeChunkDO edited = chunk(KNOWLEDGE_A, 11, "批次后编辑 EDITWORD", 0);
                edited.setUpdateTime(staleOne.getUpdateTime()); // 同一秒：版本号相同，只能靠串行保证不被旧快照覆盖
                Thread thread = new Thread(() -> {
                    save(KNOWLEDGE_A, edited);
                    dbChunks.remove(12L);
                    indexer.deleteChunks(KNOWLEDGE_A, Collections.singletonList(12L));
                });
                thread.start();
                writer.set(thread);
                Thread.sleep(200);
                return Arrays.asList(staleOne, staleTwo);
            }).when(chunkMapper).selectList(any(LambdaQueryWrapperX.class));

            indexer.rebuild(KNOWLEDGE_A);
            writer.get().join(10000);

            assertEquals(AiKnowledgeSearchIndexStatusEnum.READY, statusOf(KNOWLEDGE_A));
            assertEquals(ImmutableList.of(11L), search(KNOWLEDGE_A, "EDITWORD"));
            assertTrue(search(KNOWLEDGE_A, "INITONE").isEmpty(), "批次中的旧快照已被随后的编辑覆盖");
            assertTrue(search(KNOWLEDGE_A, "GHOSTWORD").isEmpty(), "批次后删除的分段不会复活");
        }

    }

}
