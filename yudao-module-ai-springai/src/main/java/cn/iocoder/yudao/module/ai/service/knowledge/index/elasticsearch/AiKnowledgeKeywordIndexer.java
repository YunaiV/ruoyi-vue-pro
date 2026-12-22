package cn.iocoder.yudao.module.ai.service.knowledge.index.elasticsearch;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.map.MapUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.common.util.object.ObjectUtils;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.mybatis.core.util.JdbcUtils;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import cn.iocoder.yudao.module.ai.dal.dataobject.knowledge.AiKnowledgeChunkDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.knowledge.AiKnowledgeDO;
import cn.iocoder.yudao.module.ai.dal.mysql.knowledge.AiKnowledgeChunkMapper;
import cn.iocoder.yudao.module.ai.dal.mysql.knowledge.AiKnowledgeMapper;
import cn.iocoder.yudao.module.ai.enums.knowledge.AiKnowledgeChunkSourceEnum;
import cn.iocoder.yudao.module.ai.enums.knowledge.AiKnowledgeRetrievalModeEnum;
import cn.iocoder.yudao.module.ai.enums.knowledge.AiKnowledgeSearchIndexStatusEnum;
import cn.iocoder.yudao.module.ai.framework.ai.config.YudaoAiProperties;
import cn.iocoder.yudao.module.ai.service.knowledge.index.elasticsearch.AiKnowledgeElasticsearchClient.ElasticsearchException;
import cn.iocoder.yudao.module.ai.service.knowledge.search.bo.AiKnowledgeKeywordHitBO;
import com.fasterxml.jackson.databind.JsonNode;
import javax.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.module.ai.enums.ErrorCodeConstants.KNOWLEDGE_KEYWORD_INDEX_UNAVAILABLE;

/**
 * AI 知识库全文（Elasticsearch BM25）索引：写入、删除、重建与检索，并持有唯一的 Elasticsearch 客户端
 *
 * 索引策略：部署级单索引 {@code {index-prefix}_chunk}，文档 _id 为分段编号，字段 tenant_id / knowledge_id 用于隔离过滤；
 * 写入带外部版本号（分段更新时间），build_stamp 为写入时间。
 *
 * 一致性（单实例，按知识库加锁）：
 * 1. 写入、删除在数据库事务提交后执行，并在锁内重新读取已提交的分段，同一个库的写入串行，
 *    后写入的一定是更新的数据，不依赖版本号（同一秒内版本号相同）；
 * 2. 重建按批覆盖写入（每批在锁内读取并写入），再删除该库 build_stamp 早于本次重建的旧文档；
 *    重建期间原有文档继续可检索，失败时不做清理、置为失败，可重试。
 * 多实例部署时各实例的锁互不感知，需要外部分布式锁，当前不处理。
 *
 * 写入类方法在 ES 未启用或不可用时不抛异常（仅记录并把库的 search_index_status 置为失败）；
 * 检索在不可用时抛出业务异常，由召回编排决定降级。
 * 检索、连通检查只访问 Elasticsearch 与内存状态，不读取线程的租户上下文，也不访问数据库：
 * 混合检索的全文路在独立线程执行，该线程的租户上下文不可信。
 *
 * @author 芋道源码
 */
@Component
@Slf4j
public class AiKnowledgeKeywordIndexer {

    /**
     * 连通状态缓存时长
     */
    private static final long AVAILABLE_CACHE_MILLIS = 30_000L;
    /**
     * 重建时每批读取、写入的分段数
     */
    private static final int REBUILD_BATCH_SIZE = 200;

    /**
     * 每个知识库的写入锁，同一个库的写入、删除、重建批次串行
     */
    private final Map<Long, ReentrantLock> locks = new ConcurrentHashMap<>();
    /**
     * 本实例正在重建的知识库，避免同一个库并发重建
     */
    private final Set<Long> rebuilding = ConcurrentHashMap.newKeySet();

    @Resource
    private AiKnowledgeChunkMapper chunkMapper;
    @Resource
    private AiKnowledgeMapper knowledgeMapper;

    @Resource
    private YudaoAiProperties aiProperties;

    // TODO @AI：注释
    private volatile AiKnowledgeElasticsearchClient elasticsearchClient;
    // TODO @AI：注释
    private volatile boolean elasticsearchAvailable;
    // TODO @AI：注释
    private volatile long elasticsearchCheckMillis;

    // ========== 状态 ==========

    /**
     * 读取 Elasticsearch 的部署配置
     */
    private YudaoAiProperties.Knowledge.Elasticsearch getElasticsearchConfig() {
        return aiProperties.getKnowledge().getElasticsearch();
    }

    /**
     * 是否在配置中启用了 Elasticsearch
     */
    private boolean isEsEnabled() {
        return Boolean.TRUE.equals(getElasticsearchConfig().getEnabled());
    }

    /**
     * 获得 Elasticsearch 客户端：首次使用时创建，之后复用
     */
    private AiKnowledgeElasticsearchClient getClient() {
        if (elasticsearchClient == null) {
            synchronized (this) {
                if (elasticsearchClient == null) {
                    elasticsearchClient = new AiKnowledgeElasticsearchClient(getElasticsearchConfig());
                }
            }
        }
        return elasticsearchClient;
    }

    /**
     * 获得知识库的写入锁，不存在时创建
     */
    private ReentrantLock lockOf(Long knowledgeId) {
        return locks.computeIfAbsent(knowledgeId, id -> new ReentrantLock());
    }

    /**
     * ES 是否可用：已启用且最近一次连通检查成功（缓存，约 30 秒刷新）
     *
     * @return 是否可用
     */
    // TODO @AI：方法内注释；
    public boolean isAvailable() {
        if (!isEsEnabled()) {
            return false;
        }
        long now = System.currentTimeMillis();
        if (now - elasticsearchCheckMillis > AVAILABLE_CACHE_MILLIS) {
            elasticsearchAvailable = getClient().ping();
            elasticsearchCheckMillis = now;
        }
        return elasticsearchAvailable;
    }

    // TODO @AI：注释
    private void markUnavailable() {
        elasticsearchAvailable = false;
        elasticsearchCheckMillis = System.currentTimeMillis();
    }

    /**
     * 本实例是否正在重建该库的全文索引
     *
     * @param knowledgeId 知识库编号
     * @return 是否重建中
     */
    public boolean isRebuilding(Long knowledgeId) {
        return rebuilding.contains(knowledgeId);
    }

    // ========== 写入 ==========

    /**
     * 写入分段：停用的分段同样写入（带 status），查询时过滤
     *
     * 实际事务与事务同步同时启用时，登记到事务提交后写入（回滚则不写）；否则立即写入
     *
     * @param knowledge 知识库
     * @param chunks    分段列表
     * @return 1. 提前跳过返回 false：未启用、分段为空或没有编号、知识库不是全文 / 混合模式；
     *         2. 立即写入时返回实际结果：全部写入成功为 true，失败为 false；
     *         3. 登记到事务提交后写入时返回 true：只表示已登记，实际结果以提交后的回调及库的索引状态为准
     */
    // TODO @AI：方法内注释；
    public boolean indexChunks(AiKnowledgeDO knowledge, List<AiKnowledgeChunkDO> chunks) {
        // 只有全文、混合模式的知识库才维护索引；向量模式切换到全文 / 混合时，由 rebuild 全量构建
        if (!isEsEnabled() || CollUtil.isEmpty(chunks) || !needIndex(knowledge)) {
            return false;
        }
        Set<Long> chunkIds = convertSet(chunks, AiKnowledgeChunkDO::getId);
        chunkIds.remove(null);
        // TODO @AI：CollUtil 去判断；
        if (chunkIds.isEmpty()) {
            return false;
        }
        // 在事务提交后写入：写入时读取的是已提交的数据，回滚的修改不会进入索引
        boolean[] result = {true};
        JdbcUtils.executeAfterCommit(() -> result[0] = doIndexChunks(knowledge, chunkIds));
        return result[0];
    }

    // TODO @AI：方法内注释；方法注释；
    private boolean doIndexChunks(AiKnowledgeDO knowledge, Set<Long> chunkIds) {
        ReentrantLock lock = lockOf(knowledge.getId());
        lock.lock();
        try {
            AiKnowledgeElasticsearchClient client = getClient();
            client.ensureIndex();
            // 锁内重新读取已提交的分段：同一个库的写入串行，后写入的一定是更新的数据
            List<AiKnowledgeChunkDO> latest = chunkMapper.selectByIds(chunkIds);
            writeChunks(client, knowledge.getTenantId(), latest, System.currentTimeMillis(), true);
            elasticsearchAvailable = true;
            return true;
        } catch (Exception ex) {
            log.warn("[doIndexChunks][knowledgeId({}) 写入全文索引失败({})]", knowledge.getId(), ex.getMessage());
            getClient().resetIndexReady();
            markUnavailable();
            updateIndexStatus(knowledge.getId(), AiKnowledgeSearchIndexStatusEnum.FAILED);
            return false;
        } finally {
            lock.unlock();
        }
    }

    // TODO @AI：方法内注释；方法注释；
    private static boolean needIndex(AiKnowledgeDO knowledge) {
        return ObjectUtils.equalsAny(knowledge.getRetrievalMode(),
                AiKnowledgeRetrievalModeEnum.KEYWORD.getValue(), AiKnowledgeRetrievalModeEnum.HYBRID.getValue());
    }

    // TODO @AI：方法内注释；方法注释；
    private void writeChunks(AiKnowledgeElasticsearchClient client, Long tenantId, List<AiKnowledgeChunkDO> chunks,
                             long buildStamp, boolean refresh) {
        List<String> lines = new ArrayList<>(chunks.size() * 2);
        for (AiKnowledgeChunkDO chunk : chunks) {
            if (chunk.getId() == null || StrUtil.isBlank(chunk.getContent())) {
                continue;
            }
            Map<String, Object> action = new LinkedHashMap<>();
            action.put("_index", client.getIndex());
            action.put("_id", String.valueOf(chunk.getId()));
            action.put("version", toVersion(chunk.getUpdateTime()));
            action.put("version_type", "external_gte");
            lines.add(JsonUtils.toJsonString(Collections.singletonMap("index", action)));

            // TODO @AI：方法注释？
            Map<String, Object> doc = new LinkedHashMap<>();
            doc.put("tenant_id", tenantId != null ? tenantId : chunk.getTenantId());
            doc.put("knowledge_id", chunk.getKnowledgeId());
            doc.put("document_id", chunk.getDocumentId());
            doc.put("chunk_id", chunk.getId());
            doc.put("status", chunk.getStatus() != null ? chunk.getStatus() : CommonStatusEnum.ENABLE.getStatus());
            doc.put("source", chunk.getSource() != null ? chunk.getSource() : AiKnowledgeChunkSourceEnum.TEXT.getValue());
            doc.put("build_stamp", buildStamp);
            doc.put("content", chunk.getContent());
            lines.add(JsonUtils.toJsonString(doc));
        }
        int conflicts = client.bulk(lines, refresh);
        if (conflicts > 0) {
            log.warn("[writeChunks][分段数({}) 因版本过期被忽略]", conflicts);
        }
    }

    // TODO @AI：方法内注释；方法注释；
    private static long toVersion(LocalDateTime updateTime) {
        if (updateTime == null) {
            return System.currentTimeMillis();
        }
        return updateTime.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
    }

    // TODO @AI：方法内注释；方法注释；
    /**
     * 删除分段的全文索引：实际事务与事务同步同时启用时，登记到事务提交后删除（回滚则不删）；否则立即删除
     *
     * @param knowledgeId 知识库编号
     * @param chunkIds    分段编号
     */
    public void deleteChunks(Long knowledgeId, Collection<Long> chunkIds) {
        if (!isEsEnabled() || CollUtil.isEmpty(chunkIds)) {
            return;
        }
        List<Long> ids = new ArrayList<>(chunkIds);
        // 在事务提交后删除：回滚时索引保持不变
        JdbcUtils.executeAfterCommit(() -> doDeleteChunks(knowledgeId, ids));
    }

    // TODO @AI：方法内注释；方法注释；
    private void doDeleteChunks(Long knowledgeId, List<Long> chunkIds) {
        ReentrantLock lock = lockOf(knowledgeId);
        lock.lock();
        try {
            getClient().deleteByQuery(buildBoolFilterQuery(Arrays.asList(
                    buildClause("term", "knowledge_id", knowledgeId),
                    buildClause("terms", "chunk_id", chunkIds))));
        } catch (Exception ex) {
            log.warn("[doDeleteChunks][knowledgeId({}) 删除全文索引失败({})]", knowledgeId, ex.getMessage());
            markUnavailable();
            updateIndexStatus(knowledgeId, AiKnowledgeSearchIndexStatusEnum.FAILED);
        } finally {
            lock.unlock();
        }
    }

    /**
     * 删除知识库的全部全文索引：实际事务与事务同步同时启用时，登记到事务提交后删除（回滚则不删）；否则立即删除
     *
     * @param knowledgeId 知识库编号
     */
    // TODO @AI：方法内注释；方法注释；
    public void deleteKnowledge(Long knowledgeId) {
        if (!isEsEnabled()) {
            return;
        }
        JdbcUtils.executeAfterCommit(() -> {
            ReentrantLock lock = lockOf(knowledgeId);
            lock.lock();
            try {
                getClient().deleteByQuery(buildBoolFilterQuery(Collections.singletonList(
                        buildClause("term", "knowledge_id", knowledgeId))));
            } catch (Exception ex) {
                log.warn("[deleteKnowledge][knowledgeId({}) 删除全文索引失败({})]", knowledgeId, ex.getMessage());
                markUnavailable();
            } finally {
                lock.unlock();
            }
        });
    }

    // ========== 检索 ==========

    /**
     * BM25 检索：只返回该知识库内启用的分段；不可用时抛出业务异常
     *
     * @param knowledge 知识库
     * @param query     查询语句
     * @param topN      最多返回条数
     * @return 命中，按分数降序
     */
    // TODO @AI：方法内注释；方法注释；
    public List<AiKnowledgeKeywordHitBO> search(AiKnowledgeDO knowledge, String query, int topN) {
        if (StrUtil.isBlank(query) || topN <= 0) {
            return Collections.emptyList();
        }
        if (!isAvailable()) {
            throw exception(KNOWLEDGE_KEYWORD_INDEX_UNAVAILABLE);
        }
        AiKnowledgeElasticsearchClient client = getClient();
        try {
            client.ensureIndex();
            JsonNode hits = client.search(buildSearchBody(client, knowledge, query, topN));
            List<AiKnowledgeKeywordHitBO> result = new ArrayList<>();
            for (JsonNode hit : hits) {
                JsonNode source = hit.path("_source");
                result.add(new AiKnowledgeKeywordHitBO().setChunkId(source.path("chunk_id").asLong())
                        .setDocumentId(source.path("document_id").asLong())
                        .setScore(hit.path("_score").asDouble()));
            }
            return result;
        } catch (ElasticsearchException ex) {
            log.warn("[search][knowledgeId({}) 全文检索失败({})]", knowledge.getId(), ex.getMessage());
            markUnavailable();
            throw exception(KNOWLEDGE_KEYWORD_INDEX_UNAVAILABLE);
        }
    }

    // TODO @AI：方法内注释；方法注释；
    private static Map<String, Object> buildSearchBody(AiKnowledgeElasticsearchClient client, AiKnowledgeDO knowledge,
                                                       String query, int topN) {
        List<Object> filter = new ArrayList<>();
        if (knowledge.getTenantId() != null) {
            filter.add(buildClause("term", "tenant_id", knowledge.getTenantId()));
        }
        filter.add(buildClause("term", "knowledge_id", knowledge.getId()));
        filter.add(buildClause("term", "status", CommonStatusEnum.ENABLE.getStatus()));

        Map<String, Object> match = new LinkedHashMap<>();
        match.put("query", query);
        match.put("operator", "or");
        if (!AiKnowledgeElasticsearchClient.ANALYZER_IK.equals(client.getAnalyzer())) {
            match.put("minimum_should_match", "50%"); // standard 对中文按字切分，要求至少一半的字命中，降低噪声
        }
        Map<String, Object> bool = new LinkedHashMap<>();
        bool.put("filter", filter);
        bool.put("must", Collections.singletonList(buildClause("match", "content", match)));
        bool.put("should", Collections.singletonList(buildClause("match_phrase", "content",
                MapUtil.<String, Object>builder().put("query", query).put("boost", 2).build())));

        // TODO @AI：方法注释？
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("size", Math.min(topN, 1000));
        body.put("_source", Arrays.asList("chunk_id", "document_id"));
        body.put("query", Collections.singletonMap("bool", bool));
        return body;
    }

    // ========== 重建 ==========

    /**
     * 重建知识库全文索引（同步，调用方放到异步线程）：置为构建中 → 按 MySQL 分段分批覆盖写入 → 删除未覆盖的旧文档 → 就绪；
     * 失败置为失败（已有文档继续可检索），可重试。同一实例内同一个库不会并发重建
     *
     * 知识库的读取与状态回写使用调用线程的租户上下文，调用方需要带着该库的租户调用
     *
     * @param knowledgeId 知识库编号
     */
    // TODO @AI：方法内注释；方法注释；
    public void rebuild(Long knowledgeId) {
        AiKnowledgeDO knowledge = knowledgeMapper.selectById(knowledgeId);
        if (knowledge == null) {
            return;
        }
        if (!rebuilding.add(knowledgeId)) {
            log.info("[rebuild][knowledgeId({}) 正在重建中，忽略本次请求]", knowledgeId);
            return;
        }
        try {
            if (!isAvailable()) {
                updateIndexStatus(knowledgeId, AiKnowledgeSearchIndexStatusEnum.FAILED);
                return;
            }
            updateIndexStatus(knowledgeId, AiKnowledgeSearchIndexStatusEnum.BUILDING);
            try {
                TenantUtils.execute(knowledge.getTenantId(), () -> doRebuild(knowledge));
                elasticsearchAvailable = true;
                updateIndexStatus(knowledgeId, AiKnowledgeSearchIndexStatusEnum.READY);
            } catch (Exception ex) {
                // 不标记为不可用：写入失败不一定是连通问题，避免阻止立即重试；连通性由 isAvailable 的缓存检查
                log.error("[rebuild][knowledgeId({}) 重建全文索引失败]", knowledgeId, ex);
                getClient().resetIndexReady();
                updateIndexStatus(knowledgeId, AiKnowledgeSearchIndexStatusEnum.FAILED);
            }
        } finally {
            rebuilding.remove(knowledgeId);
        }
    }

    // TODO @AI：方法内注释；方法注释；
    private void doRebuild(AiKnowledgeDO knowledge) {
        AiKnowledgeElasticsearchClient client = getClient();
        client.ensureIndex();
        Long knowledgeId = knowledge.getId();
        ReentrantLock lock = lockOf(knowledgeId);
        // 1. 按批覆盖写入：每批在锁内读取并写入，与增量写入、删除串行，不会用旧数据覆盖新数据
        long stamp = System.currentTimeMillis();
        long lastId = 0L;
        while (true) {
            List<AiKnowledgeChunkDO> batch;
            lock.lock();
            try {
                batch = chunkMapper.selectList(new LambdaQueryWrapperX<AiKnowledgeChunkDO>()
                        .eq(AiKnowledgeChunkDO::getKnowledgeId, knowledgeId)
                        .gt(AiKnowledgeChunkDO::getId, lastId)
                        .orderByAsc(AiKnowledgeChunkDO::getId)
                        .last("LIMIT " + REBUILD_BATCH_SIZE));
                if (CollUtil.isNotEmpty(batch)) {
                    writeChunks(client, knowledge.getTenantId(), batch, stamp, false);
                }
            } finally {
                lock.unlock();
            }
            if (CollUtil.isEmpty(batch)) {
                break;
            }
            lastId = batch.get(batch.size() - 1).getId();
            if (batch.size() < REBUILD_BATCH_SIZE) {
                break;
            }
        }
        client.refresh();

        // 2. 删除该库本次重建没有覆盖到的旧文档（数据库中已不存在的分段）；重建期间的增量写入 build_stamp 更新，不受影响
        List<Object> filter = new ArrayList<>();
        if (knowledge.getTenantId() != null) {
            filter.add(buildClause("term", "tenant_id", knowledge.getTenantId()));
        }
        filter.add(buildClause("term", "knowledge_id", knowledgeId));
        filter.add(buildClause("range", "build_stamp", Collections.singletonMap("lt", stamp)));
        client.deleteByQuery(buildBoolFilterQuery(filter));
    }

    /**
     * 构建单字段的查询子句，例如 {"term": {"knowledge_id": 1}}
     *
     * @param type  子句类型：term、terms、range、match 等
     * @param field 字段名
     * @param value 条件
     * @return 查询子句
     */
    private static Map<String, Object> buildClause(String type, String field, Object value) {
        return Collections.singletonMap(type, Collections.singletonMap(field, value));
    }

    /**
     * 构建只有过滤条件的 bool 查询：{"bool": {"filter": [...]}}
     *
     * @param filter 过滤条件
     * @return 查询
     */
    private static Map<String, Object> buildBoolFilterQuery(List<?> filter) {
        return Collections.singletonMap("bool", Collections.singletonMap("filter", filter));
    }

    // TODO @AI：方法内注释；方法注释；
    private void updateIndexStatus(Long knowledgeId, AiKnowledgeSearchIndexStatusEnum status) {
        try {
            knowledgeMapper.updateById(new AiKnowledgeDO().setId(knowledgeId).setSearchIndexStatus(status.getValue()));
        } catch (Exception ex) {
            log.warn("[updateIndexStatus][knowledgeId({}) 更新索引状态失败({})]", knowledgeId, ex.getMessage());
        }
    }

}
