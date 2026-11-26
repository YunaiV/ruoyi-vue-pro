package cn.iocoder.yudao.module.ai.dal.mysql.knowledge;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.ai.controller.admin.knowledge.vo.document.AiKnowledgeDocumentPageReqVO;
import cn.iocoder.yudao.module.ai.dal.dataobject.knowledge.AiKnowledgeDocumentDO;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import cn.iocoder.yudao.module.ai.enums.knowledge.AiKnowledgeProcessStatusEnum;
import org.apache.ibatis.annotations.Mapper;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * AI 知识库文档 Mapper
 *
 * @author xiaoxin
 */
@Mapper
public interface AiKnowledgeDocumentMapper extends BaseMapperX<AiKnowledgeDocumentDO> {

    default PageResult<AiKnowledgeDocumentDO> selectPage(AiKnowledgeDocumentPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<AiKnowledgeDocumentDO>()
                .eqIfPresent(AiKnowledgeDocumentDO::getKnowledgeId, reqVO.getKnowledgeId())
                .likeIfPresent(AiKnowledgeDocumentDO::getName, reqVO.getName())
                .eqIfPresent(AiKnowledgeDocumentDO::getProcessStatus, reqVO.getProcessStatus())
                .orderByDesc(AiKnowledgeDocumentDO::getId));
    }

    default void updateRetrievalCountIncr(Collection<Long> ids) {
        if (CollUtil.isEmpty(ids)) {
            return;
        }
        update(new LambdaUpdateWrapper<AiKnowledgeDocumentDO>()
                .setSql(" retrieval_count = retrieval_count + 1")
                .in(AiKnowledgeDocumentDO::getId, ids));
    }

    default List<AiKnowledgeDocumentDO> selectListByStatus(Integer status) {
        return selectList(AiKnowledgeDocumentDO::getStatus, status);
    }

    default List<AiKnowledgeDocumentDO> selectListByKnowledgeId(Long knowledgeId) {
        return selectList(AiKnowledgeDocumentDO::getKnowledgeId, knowledgeId);
    }

    default List<AiKnowledgeDocumentDO> selectListByKnowledgeIdAndProcessStatus(Long knowledgeId, Integer processStatus) {
        return selectList(AiKnowledgeDocumentDO::getKnowledgeId, knowledgeId,
                AiKnowledgeDocumentDO::getProcessStatus, processStatus);
    }

    default List<AiKnowledgeDocumentDO> selectListByKnowledgeIdAndName(Long knowledgeId, String name) {
        return selectList(AiKnowledgeDocumentDO::getKnowledgeId, knowledgeId, AiKnowledgeDocumentDO::getName, name);
    }

    default List<AiKnowledgeDocumentDO> selectListByKnowledgeIdAndContentHash(Long knowledgeId, String contentHash) {
        return selectList(AiKnowledgeDocumentDO::getKnowledgeId, knowledgeId,
                AiKnowledgeDocumentDO::getContentHash, contentHash);
    }

    default Long selectCountByKnowledgeIdAndProcessStatus(Long knowledgeId, Integer processStatus) {
        return selectCount(new LambdaQueryWrapperX<AiKnowledgeDocumentDO>()
                .eq(AiKnowledgeDocumentDO::getKnowledgeId, knowledgeId)
                .eq(AiKnowledgeDocumentDO::getProcessStatus, processStatus));
    }

    /**
     * 按知识库统计文档数与分段数（仅处理完成的文档）
     *
     * @return 每行：knowledgeId、documentCount、chunkCount
     */
    default List<Map<String, Object>> selectStatsList(Collection<Long> knowledgeIds, Integer processStatus) {
        if (CollUtil.isEmpty(knowledgeIds)) {
            return Collections.emptyList();
        }
        return selectMaps(new QueryWrapper<AiKnowledgeDocumentDO>()
                .select("knowledge_id AS knowledgeId", "COUNT(*) AS documentCount",
                        "COALESCE(SUM(chunk_count), 0) AS chunkCount")
                .in("knowledge_id", knowledgeIds)
                .eq("process_status", processStatus)
                .groupBy("knowledge_id"));
    }

}
