package cn.iocoder.yudao.module.ai.service.knowledge;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.digest.DigestUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.ai.controller.admin.knowledge.vo.chunk.AiKnowledgeChunkPageReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.knowledge.vo.chunk.AiKnowledgeChunkSaveReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.knowledge.vo.chunk.AiKnowledgeChunkUpdateStatusReqVO;
import cn.iocoder.yudao.module.ai.dal.dataobject.knowledge.AiKnowledgeChunkDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.knowledge.AiKnowledgeDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.knowledge.AiKnowledgeDocumentDO;
import cn.iocoder.yudao.module.ai.dal.mysql.knowledge.AiKnowledgeChunkMapper;
import cn.iocoder.yudao.module.ai.dal.mysql.knowledge.AiKnowledgeDocumentMapper;
import cn.iocoder.yudao.module.ai.enums.knowledge.AiKnowledgeChunkSourceEnum;
import cn.iocoder.yudao.module.ai.enums.knowledge.AiKnowledgeProcessStatusEnum;
import cn.iocoder.yudao.module.ai.enums.knowledge.AiKnowledgeRetrievalModeEnum;
import cn.iocoder.yudao.module.ai.service.knowledge.index.AiKnowledgeKeywordIndexer;
import cn.iocoder.yudao.module.ai.service.model.AiModelService;
import com.google.common.collect.ImmutableMap;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.document.Document;
import org.springframework.ai.tokenizer.TokenCountEstimator;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.module.ai.enums.ErrorCodeConstants.*;

/**
 * AI 知识库分段 Service 实现类
 *
 * @author xiaoxin
 */
@Service
@Slf4j
public class AiKnowledgeChunkServiceImpl implements AiKnowledgeChunkService {

    public static final String VECTOR_STORE_METADATA_KNOWLEDGE_ID = "knowledgeId";
    public static final String VECTOR_STORE_METADATA_DOCUMENT_ID = "documentId";
    public static final String VECTOR_STORE_METADATA_CHUNK_ID = "chunkId";

    public static final Map<String, Class<?>> VECTOR_STORE_METADATA_TYPES = ImmutableMap.of(
            VECTOR_STORE_METADATA_KNOWLEDGE_ID, String.class,
            VECTOR_STORE_METADATA_DOCUMENT_ID, String.class,
            VECTOR_STORE_METADATA_CHUNK_ID, String.class);

    // TODO @AI：批次可以更大么？
    /**
     * 每批向量化的分段数
     */
    private static final int VECTOR_BATCH_SIZE = 10;

    @Resource
    private AiKnowledgeChunkMapper chunkMapper;
    @Resource
    private AiKnowledgeDocumentMapper documentMapper;

    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private AiKnowledgeService knowledgeService;
    @Resource
    private AiModelService modelService;
    @Resource
    private AiKnowledgeKeywordIndexer keywordIndexer;
    @Resource
    private AiKnowledgeDocumentImageService documentImageService;

    @Resource
    private TokenCountEstimator tokenCountEstimator;

    // ========== 查询 ==========

    @Override
    public AiKnowledgeChunkDO getKnowledgeChunk(Long id) {
        return chunkMapper.selectById(id);
    }

    @Override
    public List<AiKnowledgeChunkDO> getKnowledgeChunkList(Collection<Long> ids) {
        if (CollUtil.isEmpty(ids)) {
            return Collections.emptyList();
        }
        return chunkMapper.selectByIds(ids);
    }

    @Override
    public PageResult<AiKnowledgeChunkDO> getKnowledgeChunkPage(AiKnowledgeChunkPageReqVO pageReqVO) {
        return chunkMapper.selectPage(pageReqVO);
    }

    // ========== 增删改 ==========

    @Override
    public Long createKnowledgeChunk(AiKnowledgeChunkSaveReqVO createReqVO) {
        // 1.1 校验文档存在，且处理完成
        AiKnowledgeDocumentDO document = validateDocumentExists(createReqVO.getDocumentId());
        if (ObjUtil.notEqual(document.getProcessStatus(), AiKnowledgeProcessStatusEnum.COMPLETED.getValue())) {
            throw exception(KNOWLEDGE_DOCUMENT_NOT_COMPLETED);
        }
        // 1.2 获取知识库信息
        AiKnowledgeDO knowledge = knowledgeService.validateKnowledgeExists(document.getKnowledgeId());
        // 1.3 校验 token 数
        validateTokens(createReqVO.getContent(), document);

        // 2. 保存分段，同一事务维护分段数
        AiKnowledgeChunkDO chunk = createChunk(document, createReqVO.getContent(), AiKnowledgeChunkSourceEnum.TEXT.getValue(),
                chunkMapper.selectMaxSortByDocumentId(document.getId()) + 1);

        // 3. 向量化 + 全文索引
        indexChunks(knowledge, Collections.singletonList(chunk));
        return chunk.getId();
    }

    @Override
    public void updateKnowledgeChunk(AiKnowledgeChunkSaveReqVO reqVO) {
        // 1. 校验
        AiKnowledgeChunkDO oldChunk = validateKnowledgeChunkExists(reqVO.getId());
        AiKnowledgeDO knowledge = knowledgeService.validateKnowledgeExists(oldChunk.getKnowledgeId());
        AiKnowledgeDocumentDO document = validateDocumentExists(oldChunk.getDocumentId());
        validateTokens(reqVO.getContent(), document);

        // 2. 删除旧向量
        VectorStore vectorStore = getVectorStore(knowledge);
        deleteVectors(vectorStore, Collections.singletonList(oldChunk));

        // 3.1 更新分段
        chunkMapper.updateById(new AiKnowledgeChunkDO().setId(oldChunk.getId()).setContent(reqVO.getContent())
                .setContentLength(reqVO.getContent().length())
                .setTokens(tokenCountEstimator.estimate(reqVO.getContent()))
                .setContentHash(DigestUtil.sha256Hex(reqVO.getContent())));
        // 3.2 重新向量化，必须开启状态；全文索引始终同步（停用的分段带 status 写入）
        AiKnowledgeChunkDO newChunk = chunkMapper.selectById(oldChunk.getId());
        if (CommonStatusEnum.isEnable(newChunk.getStatus())) {
            writeVectors(vectorStore, knowledge, Collections.singletonList(newChunk));
        }
        keywordIndexer.indexChunks(knowledge, Collections.singletonList(chunkMapper.selectById(oldChunk.getId())));
    }

    @Override
    public void updateKnowledgeChunkStatus(AiKnowledgeChunkUpdateStatusReqVO reqVO) {
        // 1. 校验
        AiKnowledgeChunkDO chunk = validateKnowledgeChunkExists(reqVO.getId());
        AiKnowledgeDO knowledge = knowledgeService.validateKnowledgeExists(chunk.getKnowledgeId());
        VectorStore vectorStore = getVectorStore(knowledge);

        // 2. 更新状态
        chunkMapper.updateById(new AiKnowledgeChunkDO().setId(reqVO.getId()).setStatus(reqVO.getStatus()));

        // 3. 更新向量与全文索引：按更新后的状态重新读取
        AiKnowledgeChunkDO updated = chunkMapper.selectById(chunk.getId());
        if (CommonStatusEnum.isEnable(reqVO.getStatus())) {
            writeVectors(vectorStore, knowledge, Collections.singletonList(updated));
        } else {
            deleteVectors(vectorStore, Collections.singletonList(chunk));
        }
        keywordIndexer.indexChunks(knowledge, Collections.singletonList(chunkMapper.selectById(chunk.getId())));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteKnowledgeChunk(Long id) {
        // 1. 校验分段存在
        AiKnowledgeChunkDO chunk = validateKnowledgeChunkExists(id);
        AiKnowledgeDO knowledge = knowledgeService.validateKnowledgeExists(chunk.getKnowledgeId());

        // 2. 删除分段记录，并维护文档分段数
        chunkMapper.deleteById(id);
        refreshChunkCount(chunk.getDocumentId());

        // 3. 删除向量、全文索引，清空图片关联
        deleteVectors(getVectorStore(knowledge), Collections.singletonList(chunk));
        keywordIndexer.deleteChunks(chunk.getKnowledgeId(), Collections.singletonList(id));
        documentImageService.clearChunk(Collections.singletonList(id));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteKnowledgeChunkByDocumentId(Long documentId) {
        // 1. 查询需要删除的分段
        List<AiKnowledgeChunkDO> chunks = chunkMapper.selectListByDocumentId(documentId);
        if (CollUtil.isEmpty(chunks)) {
            return;
        }
        List<Long> chunkIds = convertList(chunks, AiKnowledgeChunkDO::getId);

        // 2. 批量删除分段记录
        chunkMapper.deleteByIds(chunkIds);

        // 3. 删除向量存储中的分段、全文索引，清空图片关联
        AiKnowledgeDO knowledge = knowledgeService.getKnowledge(chunks.get(0).getKnowledgeId());
        if (knowledge != null) {
            deleteVectors(getVectorStore(knowledge), chunks);
        }
        keywordIndexer.deleteChunks(chunks.get(0).getKnowledgeId(), chunkIds);
        documentImageService.clearChunk(chunkIds);
    }

    // ========== 处理链路 ==========

    // TODO @AI：方法内注释？然后看看要不要拿来急需要空行？
    @Override
    @Transactional(rollbackFor = Exception.class)
    public List<AiKnowledgeChunkDO> createChunks(AiKnowledgeDocumentDO document, List<String> contents, Integer source) {
        if (CollUtil.isEmpty(contents)) {
            return Collections.emptyList();
        }
        int sort = chunkMapper.selectMaxSortByDocumentId(document.getId());
        List<AiKnowledgeChunkDO> chunks = new ArrayList<>(contents.size());
        for (String content : contents) {
            if (StrUtil.isBlank(content)) {
                continue;
            }
            chunks.add(buildChunk(document, content, source, ++sort));
        }
        chunkMapper.insertBatch(chunks);
        refreshChunkCount(document.getId());
        return chunks;
    }

    // TODO @AI：方法内注释？然后看看要不要拿来急需要空行？
    private AiKnowledgeChunkDO createChunk(AiKnowledgeDocumentDO document, String content, Integer source, int sort) {
        AiKnowledgeChunkDO chunk = buildChunk(document, content, source, sort);
        chunkMapper.insert(chunk);
        refreshChunkCount(document.getId());
        return chunk;
    }

    private AiKnowledgeChunkDO buildChunk(AiKnowledgeDocumentDO document, String content, Integer source, int sort) {
        return new AiKnowledgeChunkDO().setKnowledgeId(document.getKnowledgeId()).setDocumentId(document.getId())
                .setContent(content).setContentLength(content.length())
                .setVectorId(AiKnowledgeChunkDO.VECTOR_ID_EMPTY)
                .setTokens(tokenCountEstimator.estimate(content))
                .setRetrievalCount(0).setStatus(CommonStatusEnum.ENABLE.getStatus())
                .setSort(sort).setContentHash(DigestUtil.sha256Hex(content)).setSource(source);
    }

    /**
     * 按文档未删除的分段总数（含停用）更新 chunk_count
     */
    private void refreshChunkCount(Long documentId) {
        documentMapper.updateById(new AiKnowledgeDocumentDO().setId(documentId)
                .setChunkCount(chunkMapper.selectCountByDocumentId(documentId).intValue()));
    }

    @Override
    public void indexChunks(AiKnowledgeDO knowledge, List<AiKnowledgeChunkDO> chunks) {
        if (CollUtil.isEmpty(chunks)) {
            return;
        }
        // 1. 向量化：仅启用的分段
        writeVectors(getVectorStore(knowledge), knowledge, chunks);
        // 2. 全文索引：重新读取，保证版本（updateTime）与库一致；失败只记录
        if (isKeywordRequired(knowledge)) {
            List<AiKnowledgeChunkDO> latest = chunkMapper.selectByIds(convertList(chunks, AiKnowledgeChunkDO::getId));
            if (!keywordIndexer.indexChunks(knowledge, latest)) {
                log.warn("[indexChunks][知识库({}) 全文索引写入失败，可在知识库中重建索引]", knowledge.getId());
            }
        }
    }

    /**
     * 是否需要写全文索引：只有全文、混合模式才维护；向量模式不写（避免每次都误报“全文索引失败”），
     * 切换到全文 / 混合时由知识库更新触发全量重建
     */
    private boolean isKeywordRequired(AiKnowledgeDO knowledge) {
        return isKeywordMode(knowledge) && keywordIndexer.isAvailable();
    }

    // TODO @AI：方法注释；
    private static boolean isKeywordMode(AiKnowledgeDO knowledge) {
        AiKnowledgeRetrievalModeEnum mode = AiKnowledgeRetrievalModeEnum.ofValue(knowledge.getRetrievalMode());
        // TODO @AI：可以直接多个相等判断；其它类似的也是，简化下；
        return mode == AiKnowledgeRetrievalModeEnum.KEYWORD || mode == AiKnowledgeRetrievalModeEnum.HYBRID;
    }

    @Override
    public void reindexKnowledgeChunkByKnowledgeId(Long knowledgeId, Long oldEmbeddingModelId) {
        // 1.1 校验知识库存在
        AiKnowledgeDO knowledge = knowledgeService.validateKnowledgeExists(knowledgeId);
        // 1.2 更换了向量模型：先清理旧向量模型下的向量
        List<AiKnowledgeChunkDO> chunks = chunkMapper.selectListByKnowledgeId(knowledgeId);
        if (oldEmbeddingModelId != null && ObjUtil.notEqual(oldEmbeddingModelId, knowledge.getEmbeddingModelId())) {
            try {
                deleteVectors(modelService.getOrCreateVectorStore(oldEmbeddingModelId, VECTOR_STORE_METADATA_TYPES), chunks);
            } catch (Exception ex) {
                log.warn("[reindexKnowledgeChunkByKnowledgeId][知识库({}) 清理旧向量失败]", knowledgeId, ex);
            }
        }

        // 2. 当前向量库：启用的分段重写向量
        VectorStore vectorStore = getVectorStore(knowledge);
        List<AiKnowledgeChunkDO> enabled = new ArrayList<>();
        for (AiKnowledgeChunkDO chunk : chunks) {
            deleteVectors(vectorStore, Collections.singletonList(chunk));
            if (CommonStatusEnum.isEnable(chunk.getStatus())) {
                enabled.add(chunk);
            }
        }
        writeVectors(vectorStore, knowledge, enabled);

        // 3. 全文索引重建（同步，已在异步线程中）
        if (isKeywordRequired(knowledge)) {
            keywordIndexer.rebuild(knowledgeId);
        }
        log.info("[reindexKnowledgeChunkByKnowledgeId][知识库({}) 重新索引完成，共处理 {} 个分段]", knowledgeId, enabled.size());
    }

    // ========== 向量 ==========

    // TODO @AI：方法注释；
    private void writeVectors(VectorStore vectorStore, AiKnowledgeDO knowledge, List<AiKnowledgeChunkDO> chunks) {
        List<AiKnowledgeChunkDO> enabled = convertList(chunks,
                chunk -> CommonStatusEnum.isEnable(chunk.getStatus()) ? chunk : null);
        for (List<AiKnowledgeChunkDO> batch : CollUtil.split(enabled, VECTOR_BATCH_SIZE)) {
            // 1. 向量存储
            // 为什么要 toString 呢？因为部分 VectorStore 实现，不支持 Long 类型，例如说 QdrantVectorStore
            List<Document> documents = new ArrayList<>(batch.size());
            for (AiKnowledgeChunkDO chunk : batch) {
                String vectorId = UUID.randomUUID().toString();
                documents.add(Document.builder().id(vectorId).text(chunk.getContent()).metadata(new HashMap<>(Map.of(
                        VECTOR_STORE_METADATA_KNOWLEDGE_ID, chunk.getKnowledgeId().toString(),
                        VECTOR_STORE_METADATA_DOCUMENT_ID, chunk.getDocumentId().toString(),
                        VECTOR_STORE_METADATA_CHUNK_ID, chunk.getId().toString()))).build());
                chunk.setVectorId(vectorId);
            }
            vectorStore.add(documents);
            // 2. 回写向量编号
            chunkMapper.updateBatch(convertList(batch, chunk ->
                    new AiKnowledgeChunkDO().setId(chunk.getId()).setVectorId(chunk.getVectorId())));
        }
    }

    // TODO @AI：方法注释；
    private void deleteVectors(VectorStore vectorStore, List<AiKnowledgeChunkDO> chunks) {
        List<AiKnowledgeChunkDO> withVector = convertList(chunks,
                chunk -> StrUtil.isNotEmpty(chunk.getVectorId()) ? chunk : null);
        if (CollUtil.isEmpty(withVector)) {
            return;
        }
        // 1. 清空向量编号（分段记录已删除时，更新为空操作）
        chunkMapper.updateBatch(convertList(withVector, chunk -> new AiKnowledgeChunkDO().setId(chunk.getId())
                .setVectorId(AiKnowledgeChunkDO.VECTOR_ID_EMPTY)));
        // 2. 删除向量
        vectorStore.delete(convertList(withVector, AiKnowledgeChunkDO::getVectorId));
        withVector.forEach(chunk -> chunk.setVectorId(AiKnowledgeChunkDO.VECTOR_ID_EMPTY));
    }

    private VectorStore getVectorStore(AiKnowledgeDO knowledge) {
        return modelService.getOrCreateVectorStore(knowledge.getEmbeddingModelId(), VECTOR_STORE_METADATA_TYPES);
    }

    // ========== 校验 ==========

    @Override
    public AiKnowledgeChunkDO validateKnowledgeChunkExists(Long id) {
        AiKnowledgeChunkDO chunk = chunkMapper.selectById(id);
        if (chunk == null) {
            throw exception(KNOWLEDGE_CHUNK_NOT_EXISTS);
        }
        return chunk;
    }

    private AiKnowledgeDocumentDO validateDocumentExists(Long documentId) {
        AiKnowledgeDocumentDO document = documentMapper.selectById(documentId);
        if (document == null) {
            throw exception(KNOWLEDGE_DOCUMENT_NOT_EXISTS);
        }
        return document;
    }

    // TODO @AI：方法注释；
    private void validateTokens(String content, AiKnowledgeDocumentDO document) {
        int tokens = tokenCountEstimator.estimate(content);
        if (document.getChunkMaxTokens() != null && tokens > document.getChunkMaxTokens()) {
            throw exception(KNOWLEDGE_CHUNK_CONTENT_TOO_LONG, tokens, document.getChunkMaxTokens());
        }
    }

}
