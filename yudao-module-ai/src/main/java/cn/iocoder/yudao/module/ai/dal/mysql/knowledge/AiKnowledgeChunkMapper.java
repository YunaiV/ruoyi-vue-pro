package cn.iocoder.yudao.module.ai.dal.mysql.knowledge;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.collection.CollectionUtils;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.ai.controller.admin.knowledge.vo.chunk.AiKnowledgeChunkPageReqVO;
import cn.iocoder.yudao.module.ai.dal.dataobject.knowledge.AiKnowledgeChunkDO;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.util.Collection;
import java.util.Collections;
import java.util.List;

/**
 * AI 知识库分段 Mapper
 *
 * @author xiaoxin
 */
@Mapper
public interface AiKnowledgeChunkMapper extends BaseMapperX<AiKnowledgeChunkDO> {

    default PageResult<AiKnowledgeChunkDO> selectPage(AiKnowledgeChunkPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<AiKnowledgeChunkDO>()
                .eq(AiKnowledgeChunkDO::getDocumentId, reqVO.getDocumentId())
                .eqIfPresent(AiKnowledgeChunkDO::getId, reqVO.getId())
                .likeIfPresent(AiKnowledgeChunkDO::getContent, reqVO.getContent())
                .eqIfPresent(AiKnowledgeChunkDO::getStatus, reqVO.getStatus())
                .orderByAsc(AiKnowledgeChunkDO::getSort)
                .orderByAsc(AiKnowledgeChunkDO::getId));
    }

    default List<AiKnowledgeChunkDO> selectListByVectorIds(Collection<String> vectorIds) {
        // TODO @AI：mapper 不做这个判断，交给 service 噢；
        if (CollUtil.isEmpty(vectorIds)) {
            return Collections.emptyList();
        }
        return selectList(new LambdaQueryWrapperX<AiKnowledgeChunkDO>()
                .in(AiKnowledgeChunkDO::getVectorId, vectorIds)
                .orderByDesc(AiKnowledgeChunkDO::getId));
    }

    default List<AiKnowledgeChunkDO> selectListByDocumentId(Long documentId) {
        return selectList(new LambdaQueryWrapperX<AiKnowledgeChunkDO>()
                .eq(AiKnowledgeChunkDO::getDocumentId, documentId)
                .orderByAsc(AiKnowledgeChunkDO::getSort)
                .orderByAsc(AiKnowledgeChunkDO::getId));
    }

    default List<AiKnowledgeChunkDO> selectListByKnowledgeId(Long knowledgeId) {
        return selectList(AiKnowledgeChunkDO::getKnowledgeId, knowledgeId);
    }


    // TODO @AI：不用；就是完整查询。。。不会有性能的问题哈；（本身不是高概率的情况；）
    default List<Long> selectIdListByKnowledgeId(Long knowledgeId) {
        return CollectionUtils.convertList(selectList(new LambdaQueryWrapperX<AiKnowledgeChunkDO>()
                .select(AiKnowledgeChunkDO::getId)
                .eq(AiKnowledgeChunkDO::getKnowledgeId, knowledgeId)), AiKnowledgeChunkDO::getId);
    }

    default List<AiKnowledgeChunkDO> selectListByKnowledgeIdAndStatus(Long knowledgeId, Integer status) {
        return selectList(AiKnowledgeChunkDO::getKnowledgeId, knowledgeId,
                AiKnowledgeChunkDO::getStatus, status);
    }

    /**
     * 查询同一文档内、sort 落在区间内的启用的文本分段（邻近上下文）
     */
    default List<AiKnowledgeChunkDO> selectListNeighbor(Long documentId, Integer minSort, Integer maxSort,
                                                        Integer source, Integer status) {
        return selectList(new LambdaQueryWrapperX<AiKnowledgeChunkDO>()
                .eq(AiKnowledgeChunkDO::getDocumentId, documentId)
                .ge(AiKnowledgeChunkDO::getSort, minSort)
                .le(AiKnowledgeChunkDO::getSort, maxSort)
                .eq(AiKnowledgeChunkDO::getSource, source)
                .eq(AiKnowledgeChunkDO::getStatus, status)
                .orderByAsc(AiKnowledgeChunkDO::getSort)
                .orderByAsc(AiKnowledgeChunkDO::getId));
    }

    default Integer selectMaxSortByDocumentId(Long documentId) {
        AiKnowledgeChunkDO chunk = selectFirstOne(new LambdaQueryWrapperX<AiKnowledgeChunkDO>()
                .eq(AiKnowledgeChunkDO::getDocumentId, documentId)
                .orderByDesc(AiKnowledgeChunkDO::getSort));
        return chunk != null && chunk.getSort() != null ? chunk.getSort() : 0;
    }

    default Long selectCountByDocumentId(Long documentId) {
        return selectCount(AiKnowledgeChunkDO::getDocumentId, documentId);
    }

    default void updateRetrievalCountIncrByIds(Collection<Long> ids) {
        // TODO @AI：mapper 不做这个判断，交给 service 噢；
        if (CollUtil.isEmpty(ids)) {
            return;
        }
        // TODO @AI：incr 噢；
        update(new LambdaUpdateWrapper<AiKnowledgeChunkDO>()
                .setSql(" retrieval_count = retrieval_count + 1")
                .in(AiKnowledgeChunkDO::getId, ids));
    }

}
