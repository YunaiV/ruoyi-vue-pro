package cn.iocoder.yudao.module.ai1.service.knowledge;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.ai1.controller.admin.knowledge.vo.chunk.AiKnowledgeChunkPageReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.knowledge.vo.chunk.AiKnowledgeChunkSaveReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.knowledge.vo.chunk.AiKnowledgeChunkUpdateStatusReqVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.knowledge.AiKnowledgeChunkDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.knowledge.AiKnowledgeDocumentDO;

import java.util.Collection;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;

/**
 * AI 知识库分段 Service 接口
 *
 * @author xiaoxin
 */
public interface AiKnowledgeChunkService {

    /**
     * 查询知识库分段
     *
     * @param id 分段编号
     * @return 分段
     */
    AiKnowledgeChunkDO getKnowledgeChunk(Long id);

    /**
     * 校验知识库分段是否存在
     *
     * @param id 分段编号
     * @return 分段
     */
    AiKnowledgeChunkDO validateKnowledgeChunkExists(Long id);

    /**
     * 按编号查询知识库分段列表
     *
     * @param ids 分段编号列表
     * @return 分段列表
     */
    List<AiKnowledgeChunkDO> getKnowledgeChunkList(Collection<Long> ids);

    /**
     * 按向量编号查询知识库分段列表
     *
     * @param vectorIds 向量编号列表
     * @return 分段列表
     */
    List<AiKnowledgeChunkDO> getKnowledgeChunkListByVectorIds(Collection<String> vectorIds);

    /**
     * 查询同一文档内、排序落在区间内的启用的文本分段，用于检索时扩展邻近上下文
     *
     * @param documentId 文档编号
     * @param minSort    最小排序（含）
     * @param maxSort    最大排序（含）
     * @return 分段列表
     */
    List<AiKnowledgeChunkDO> getKnowledgeChunkNeighborList(Long documentId, Integer minSort, Integer maxSort);

    /**
     * 知识库分段的召回次数加 1
     *
     * @param ids 分段编号列表
     */
    void updateKnowledgeChunkRetrievalCountIncr(Collection<Long> ids);

    /**
     * 查询指定编号的知识库分段 Map
     *
     * @param ids 分段编号列表
     * @return 分段 Map
     */
    default Map<Long, AiKnowledgeChunkDO> getKnowledgeChunkMap(Collection<Long> ids) {
        return convertMap(getKnowledgeChunkList(ids), AiKnowledgeChunkDO::getId);
    }

    /**
     * 查询知识库分段分页
     *
     * @param pageReqVO 分页查询
     * @return 分段分页
     */
    PageResult<AiKnowledgeChunkDO> getKnowledgeChunkPage(AiKnowledgeChunkPageReqVO pageReqVO);

    /**
     * 新增知识库分段：文档必须处理完成；保存后向量化并写入全文索引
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
    void deleteKnowledgeChunkListByDocumentId(Long documentId);

    /**
     * 在一个事务里批量写入文档的分段，并按文档未删除的分段总数更新 chunk_count
     *
     * @param document  文档
     * @param contents  分段内容，按顺序
     * @param source    来源，{@link cn.iocoder.yudao.module.ai1.enums.knowledge.AiKnowledgeChunkSourceEnum}
     * @return 写入的分段，与 contents 一一对应（空白内容会被跳过，因此可能少于 contents）
     */
    List<AiKnowledgeChunkDO> createKnowledgeChunkList(AiKnowledgeDocumentDO document, List<String> contents, Integer source);

}
