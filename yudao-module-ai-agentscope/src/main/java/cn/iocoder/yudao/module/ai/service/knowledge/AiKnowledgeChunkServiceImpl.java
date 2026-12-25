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
import cn.iocoder.yudao.module.ai.service.knowledge.index.AiKnowledgeIndexService;
import jakarta.annotation.Resource;
import cn.iocoder.yudao.module.ai.framework.ai.core.token.AiTokenCountEstimator;
import com.google.common.annotations.VisibleForTesting;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.module.ai.enums.ErrorCodeConstants.*;

/**
 * AI 知识库分段 Service 实现类
 *
 * @author xiaoxin
 */
@Service
@Validated
public class AiKnowledgeChunkServiceImpl implements AiKnowledgeChunkService {

    @Resource
    private AiKnowledgeChunkMapper chunkMapper;
    @Resource
    private AiKnowledgeDocumentMapper documentMapper;

    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private AiKnowledgeService knowledgeService;
    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private AiKnowledgeIndexService knowledgeIndexService;
    @Resource
    private AiKnowledgeDocumentImageService knowledgeDocumentImageService;

    @Resource
    private AiTokenCountEstimator tokenCountEstimator;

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
    public List<AiKnowledgeChunkDO> getKnowledgeChunkListByVectorIds(Collection<String> vectorIds) {
        if (CollUtil.isEmpty(vectorIds)) {
            return Collections.emptyList();
        }
        return chunkMapper.selectListByVectorIds(vectorIds);
    }

    @Override
    public List<AiKnowledgeChunkDO> getKnowledgeChunkNeighborList(Long documentId, Integer minSort, Integer maxSort) {
        return chunkMapper.selectListNeighbor(documentId, minSort, maxSort,
                AiKnowledgeChunkSourceEnum.TEXT.getValue(), CommonStatusEnum.ENABLE.getStatus());
    }

    @Override
    public void updateKnowledgeChunkListRetrievalCountIncr(Collection<Long> ids) {
        if (CollUtil.isEmpty(ids)) {
            return;
        }
        chunkMapper.updateRetrievalCountIncrByIds(ids);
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
        knowledgeIndexService.indexKnowledgeChunkList(knowledge, Collections.singletonList(chunk));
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
        knowledgeIndexService.deleteKnowledgeChunkVectorList(knowledge, Collections.singletonList(oldChunk));

        // 3.1 更新分段
        chunkMapper.updateById(new AiKnowledgeChunkDO().setId(oldChunk.getId()).setContent(reqVO.getContent())
                .setContentLength(reqVO.getContent().length())
                .setTokens(tokenCountEstimator.estimate(reqVO.getContent()))
                .setContentHash(DigestUtil.sha256Hex(reqVO.getContent())));
        // 3.2 重新向量化，必须开启状态；全文索引始终同步（停用的分段带 status 写入）
        knowledgeIndexService.reindexKnowledgeChunk(knowledge, oldChunk);
    }

    @Override
    public void updateKnowledgeChunkStatus(AiKnowledgeChunkUpdateStatusReqVO reqVO) {
        // 1. 校验
        AiKnowledgeChunkDO chunk = validateKnowledgeChunkExists(reqVO.getId());
        AiKnowledgeDO knowledge = knowledgeService.validateKnowledgeExists(chunk.getKnowledgeId());
        knowledgeIndexService.validateKnowledgeVectorStore(knowledge); // 向量库不可用时提前失败，不更新状态

        // 2. 更新状态
        chunkMapper.updateById(new AiKnowledgeChunkDO().setId(reqVO.getId()).setStatus(reqVO.getStatus()));

        // 3. 更新向量与全文索引：按更新后的状态，启用则写入向量，停用则删除向量；全文索引始终同步
        knowledgeIndexService.reindexKnowledgeChunk(knowledge, chunk);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteKnowledgeChunk(Long id) {
        // 1. 校验分段存在
        AiKnowledgeChunkDO chunk = validateKnowledgeChunkExists(id);
        knowledgeService.validateKnowledgeExists(chunk.getKnowledgeId());

        // 2. 删除分段记录，并维护文档分段数
        chunkMapper.deleteById(id);
        refreshChunkCount(chunk.getDocumentId());

        // 3. 删除向量、全文索引（事务提交后才删除），清空图片关联
        knowledgeIndexService.deleteKnowledgeChunkIndexList(chunk.getKnowledgeId(), Collections.singletonList(chunk));
        knowledgeDocumentImageService.updateKnowledgeDocumentImageListChunkIdToNullByChunkIds(Collections.singletonList(id));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteKnowledgeChunkListByDocumentId(Long documentId) {
        // 1. 查询需要删除的分段
        List<AiKnowledgeChunkDO> chunks = chunkMapper.selectListByDocumentId(documentId);
        if (CollUtil.isEmpty(chunks)) {
            return;
        }
        List<Long> chunkIds = convertList(chunks, AiKnowledgeChunkDO::getId);

        // 2. 批量删除分段记录
        chunkMapper.deleteByIds(chunkIds);

        // 3. 删除向量存储中的分段、全文索引（知识库已不存在时仍删除全文索引，事务提交后才删除），清空图片关联
        knowledgeIndexService.deleteKnowledgeChunkIndexList(chunks.get(0).getKnowledgeId(), chunks);
        knowledgeDocumentImageService.updateKnowledgeDocumentImageListChunkIdToNullByChunkIds(chunkIds);
    }

    // ========== 处理链路 ==========

    @Override
    @Transactional(rollbackFor = Exception.class)
    public List<AiKnowledgeChunkDO> createKnowledgeChunkList(AiKnowledgeDocumentDO document, List<String> contents, Integer source) {
        if (CollUtil.isEmpty(contents)) {
            return Collections.emptyList();
        }
        // 1. 构建分段：序号接在文档已有分段之后，空白内容跳过
        int sort = chunkMapper.selectMaxSortByDocumentId(document.getId());
        List<AiKnowledgeChunkDO> chunks = new ArrayList<>(contents.size());
        for (String content : contents) {
            if (StrUtil.isBlank(content)) {
                continue;
            }
            chunks.add(buildChunk(document, content, source, ++sort));
        }

        // 2. 批量入库，并更新文档的分段数
        chunkMapper.insertBatch(chunks);
        refreshChunkCount(document.getId());
        return chunks;
    }

    /**
     * 创建单个分段，并更新文档的分段数
     */
    private AiKnowledgeChunkDO createChunk(AiKnowledgeDocumentDO document, String content, Integer source, int sort) {
        // 1. 入库
        AiKnowledgeChunkDO chunk = buildChunk(document, content, source, sort);
        chunkMapper.insert(chunk);

        // 2. 更新文档的分段数
        refreshChunkCount(document.getId());
        return chunk;
    }

    /**
     * 构建待插入的分段：启用、未向量化，并计算 Token 数与内容哈希
     */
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

    // ========== 校验 ==========

    @Override
    public AiKnowledgeChunkDO validateKnowledgeChunkExists(Long id) {
        AiKnowledgeChunkDO chunk = chunkMapper.selectById(id);
        if (chunk == null) {
            throw exception(KNOWLEDGE_CHUNK_NOT_EXISTS);
        }
        return chunk;
    }

    /**
     * 校验文档存在
     */
    @VisibleForTesting
    AiKnowledgeDocumentDO validateDocumentExists(Long documentId) {
        AiKnowledgeDocumentDO document = documentMapper.selectById(documentId);
        if (document == null) {
            throw exception(KNOWLEDGE_DOCUMENT_NOT_EXISTS);
        }
        return document;
    }

    /**
     * 校验分段内容的 Token 数不超过文档的分段上限
     *
     * @param content  分段内容
     * @param document 文档
     */
    @VisibleForTesting
    void validateTokens(String content, AiKnowledgeDocumentDO document) {
        int tokens = tokenCountEstimator.estimate(content);
        if (document.getChunkMaxTokens() != null && tokens > document.getChunkMaxTokens()) {
            throw exception(KNOWLEDGE_CHUNK_CONTENT_TOO_LONG, tokens, document.getChunkMaxTokens());
        }
    }

}
