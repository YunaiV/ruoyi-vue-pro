package cn.iocoder.yudao.module.ai1.service.knowledge.index;

import cn.iocoder.yudao.module.ai1.controller.admin.knowledge.vo.chunk.AiKnowledgeChunkSplitReqVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.knowledge.AiKnowledgeChunkDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.knowledge.AiKnowledgeDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.knowledge.AiKnowledgeDocumentDO;
import cn.iocoder.yudao.module.ai1.service.knowledge.index.bo.AiKnowledgeDocumentParseRespBO;
import org.springframework.scheduling.annotation.Async;

import java.util.List;

/**
 * AI 知识库索引 Service 接口：文档处理、分段索引、知识库索引
 *
 * @author 芋道源码
 */
public interface AiKnowledgeIndexService {

    // ========== 文档处理 ==========

    /**
     * 解析文档：下载 {@link AiKnowledgeDocumentDO#getUrl()} 指向的文件并解析；不修改入参，也不入库
     *
     * @param knowledge 知识库，读取 parseConfig
     * @param document  文档（至少含 url、name）
     * @param useCache  是否使用解析缓存；重新解析时传 false，并刷新缓存
     * @return 解析结果
     */
    AiKnowledgeDocumentParseRespBO parseKnowledgeDocument(AiKnowledgeDO knowledge, AiKnowledgeDocumentDO document, boolean useCache);

    /**
     * 处理文档
     *
     * @param documentId 文档编号
     * @param reparse    是否重新解析：true 为重新解析 + 重切，false 为仅重切（沿用已解析正文，正文为空时仍会解析）
     */
    void processKnowledgeDocument(Long documentId, boolean reparse);

    /**
     * 【异步】处理文档
     *
     * @param documentId 文档编号
     * @param reparse    是否重新解析
     */
    @Async
    default void processKnowledgeDocumentAsync(Long documentId, boolean reparse) {
        processKnowledgeDocument(documentId, reparse);
    }

    // ========== 分段索引 ==========

    /**
     * 新分段写入索引：启用的分段向量化并回写向量编号；检索模式为全文、混合，且全文检索可用时，再写入全文索引
     *
     * @param knowledge 知识库
     * @param chunks    分段
     */
    void indexKnowledgeChunkList(AiKnowledgeDO knowledge, List<AiKnowledgeChunkDO> chunks);

    /**
     * 校验知识库的向量库可用：向量模型不存在、已停用等情况抛出业务异常
     *
     * 用于分段启停前，保证向量库不可用时不更新分段状态
     *
     * @param knowledge 知识库
     */
    void validateKnowledgeVectorStore(AiKnowledgeDO knowledge);

    /**
     * 删除分段的向量，并清空分段上的向量编号；不处理全文索引
     *
     * 用于修改分段内容前先删除旧向量，保存后再调用 {@link #reindexKnowledgeChunk(AiKnowledgeDO, AiKnowledgeChunkDO)}
     *
     * @param knowledge 知识库
     * @param chunks    分段
     */
    void deleteKnowledgeChunkVectorList(AiKnowledgeDO knowledge, List<AiKnowledgeChunkDO> chunks);

    /**
     * 分段修改内容、启停之后，按库里最新的分段重新同步索引：启用则写入向量，停用则删除向量；全文索引始终尝试同步
     *
     * @param knowledge 知识库
     * @param chunk     修改前的分段，用于定位旧向量
     */
    void reindexKnowledgeChunk(AiKnowledgeDO knowledge, AiKnowledgeChunkDO chunk);

    /**
     * 删除分段的索引：向量与全文索引；知识库已不存在时只删除全文索引
     *
     * @param knowledgeId 知识库编号
     * @param chunks      分段
     */
    void deleteKnowledgeChunkIndexList(Long knowledgeId, List<AiKnowledgeChunkDO> chunks);

    // ========== 知识库索引 ==========

    /**
     * 重新索引知识库下的所有启用分段：向量重新写入，并按检索模式重建全文索引
     *
     * @param knowledgeId         知识库编号
     * @param oldEmbeddingModelId 更换前的向量模型编号，用于清理旧向量；未更换传 null
     */
    void reindexKnowledgeChunkByKnowledgeId(Long knowledgeId, Long oldEmbeddingModelId);

    /**
     * 【异步】重新索引知识库下的所有启用分段
     *
     * @param knowledgeId         知识库编号
     * @param oldEmbeddingModelId 更换前的向量模型编号，未更换传 null
     */
    @Async
    default void reindexKnowledgeChunkByKnowledgeIdAsync(Long knowledgeId, Long oldEmbeddingModelId) {
        reindexKnowledgeChunkByKnowledgeId(knowledgeId, oldEmbeddingModelId);
    }

    /**
     * 重建知识库的全文索引（同步）：全文检索不可用时把索引状态置为失败
     *
     * 归属、检索模式的校验，以及置为“构建中”由知识库 Service 负责
     *
     * @param knowledgeId 知识库编号
     */
    void rebuildKnowledgeKeywordIndex(Long knowledgeId);

    /**
     * 【异步】重建知识库的全文索引
     *
     * @param knowledgeId 知识库编号
     */
    @Async
    default void rebuildKnowledgeKeywordIndexAsync(Long knowledgeId) {
        rebuildKnowledgeKeywordIndex(knowledgeId);
    }

    // ========== 预览 ==========

    /**
     * 按分段规则预览分段：解析 URL 后分段，不落库
     *
     * @param reqVO 预览请求
     * @return 分段预览（content、contentLength、tokens、sort 有值）
     */
    List<AiKnowledgeChunkDO> previewKnowledgeChunkList(AiKnowledgeChunkSplitReqVO reqVO);

    /**
     * 预估智能分段需要调用模型的次数：只解析（走解析缓存），不调用模型
     *
     * @param reqVO 预览请求
     * @return 预计调用次数；非智能分段为 0
     */
    int estimateKnowledgeChunkSplitModelCallCount(AiKnowledgeChunkSplitReqVO reqVO);

}
