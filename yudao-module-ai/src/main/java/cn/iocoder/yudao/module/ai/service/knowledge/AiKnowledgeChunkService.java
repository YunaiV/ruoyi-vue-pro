package cn.iocoder.yudao.module.ai.service.knowledge;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.ai.controller.admin.knowledge.vo.chunk.AiKnowledgeChunkPageReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.knowledge.vo.chunk.AiKnowledgeChunkSaveReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.knowledge.vo.chunk.AiKnowledgeChunkUpdateStatusReqVO;
import cn.iocoder.yudao.module.ai.dal.dataobject.knowledge.AiKnowledgeChunkDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.knowledge.AiKnowledgeDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.knowledge.AiKnowledgeDocumentDO;
import org.springframework.scheduling.annotation.Async;

import java.util.Collection;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;

// TODO @AI：s 改成 List 方法名。其它类似也是噢；
/**
 * AI 知识库分段 Service 接口
 *
 * @author xiaoxin
 */
public interface AiKnowledgeChunkService {

    /**
     * 获取知识库分段详情
     *
     * @param id 分段编号
     * @return 分段详情
     */
    AiKnowledgeChunkDO getKnowledgeChunk(Long id);

    /**
     * 校验知识库分段是否存在
     *
     * @param id 分段编号
     * @return 分段详情
     */
    AiKnowledgeChunkDO validateKnowledgeChunkExists(Long id);

    /**
     * 获取知识库分段列表
     *
     * @param ids 分段编号列表
     * @return 分段列表
     */
    List<AiKnowledgeChunkDO> getKnowledgeChunkList(Collection<Long> ids);

    /**
     * 获取知识库分段 Map
     *
     * @param ids 分段编号列表
     * @return 分段 Map
     */
    default Map<Long, AiKnowledgeChunkDO> getKnowledgeChunkMap(Collection<Long> ids) {
        return convertMap(getKnowledgeChunkList(ids), AiKnowledgeChunkDO::getId);
    }

    /**
     * 获取分段分页
     *
     * @param pageReqVO 分页查询
     * @return 分段分页
     */
    PageResult<AiKnowledgeChunkDO> getKnowledgeChunkPage(AiKnowledgeChunkPageReqVO pageReqVO);

    /**
     * 创建知识库分段：文档必须处理完成；保存后向量化并写入全文索引
     *
     * @param createReqVO 创建信息
     * @return 分段编号
     */
    Long createKnowledgeChunk(AiKnowledgeChunkSaveReqVO createReqVO);

    /**
     * 更新分段的内容：重新向量化并更新全文索引
     *
     * @param reqVO 更新内容
     */
    void updateKnowledgeChunk(AiKnowledgeChunkSaveReqVO reqVO);

    /**
     * 更新分段的状态：禁用即从向量与全文索引移除
     *
     * @param reqVO 更新内容
     */
    void updateKnowledgeChunkStatus(AiKnowledgeChunkUpdateStatusReqVO reqVO);

    /**
     * 删除知识库分段
     *
     * @param id 分段编号
     */
    void deleteKnowledgeChunk(Long id);

    /**
     * 根据文档编号删除分段：含向量、全文索引，并清空图片关联；不更新文档的分段数（调用方负责）
     *
     * @param documentId 文档编号
     */
    void deleteKnowledgeChunkByDocumentId(Long documentId);

    /**
     * 在一个事务里批量写入文档的分段，并按文档未删除的分段总数更新 chunk_count
     *
     * @param document  文档
     * @param contents  分段内容，按顺序
     * @param source    来源，{@link cn.iocoder.yudao.module.ai.enums.knowledge.AiKnowledgeChunkSourceEnum}
     * @return 写入的分段，与 contents 一一对应（空白内容会被跳过，因此可能少于 contents）
     */
    List<AiKnowledgeChunkDO> createChunks(AiKnowledgeDocumentDO document, List<String> contents, Integer source);

    // TODO @AI：这个是不是对应的 index 方法？没必要转发噢？
    /**
     * 向量化并写入全文索引：向量失败抛异常；全文索引失败只记录（由全文索引的状态与重建兜底）
     *
     * @param knowledge 知识库
     * @param chunks    分段
     */
    void indexChunks(AiKnowledgeDO knowledge, List<AiKnowledgeChunkDO> chunks);

    // TODO @AI：这个是不是对应的 index 方法？没必要转发噢？
    /**
     * 重新索引知识库下的所有启用分段：向量重新写入，并按检索模式重建全文索引
     *
     * @param knowledgeId         知识库编号
     * @param oldEmbeddingModelId 更换前的向量模型编号，用于清理旧向量；未更换传 null
     */
    void reindexKnowledgeChunkByKnowledgeId(Long knowledgeId, Long oldEmbeddingModelId);

    // TODO @AI：这个是不是对应的 index 方法？没必要转发噢？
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

}
