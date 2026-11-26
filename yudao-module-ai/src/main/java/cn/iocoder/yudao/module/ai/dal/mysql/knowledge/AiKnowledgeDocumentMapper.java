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

    default void updateNameAndChunkRule(Long id, String name, AiKnowledgeDocumentDO rule) {
        update(null, new LambdaUpdateWrapper<AiKnowledgeDocumentDO>()
                .eq(AiKnowledgeDocumentDO::getId, id)
                .set(AiKnowledgeDocumentDO::getName, name)
                .set(AiKnowledgeDocumentDO::getChunkStrategy, rule.getChunkStrategy())
                .set(AiKnowledgeDocumentDO::getChunkMaxTokens, rule.getChunkMaxTokens())
                .set(AiKnowledgeDocumentDO::getChunkOverlapTokens, rule.getChunkOverlapTokens())
                .set(AiKnowledgeDocumentDO::getDelimiter, rule.getDelimiter())
                .set(AiKnowledgeDocumentDO::getChunkRegex, rule.getChunkRegex())
                .set(AiKnowledgeDocumentDO::getChunkModelId, rule.getChunkModelId()));
    }

    /**
     * 条件更新：仅当文档不在处理中（待处理、解析中、处理中）、或处理中但最后更新早于 staleBefore（任务已丢失）时才更新
     *
     * 用于重新处理、重新分段入口的 CAS，避免并发提交导致两个任务同时删除、重建分段
     *
     * @return 更新行数；0 表示文档正在处理中（或已被删除）
     */
    // TODO @AI：还是传入 statuses 把（符合的？）。以及 staleBefore 改成 minUpdateTime
    default int updateByIdIfNotProcessing(AiKnowledgeDocumentDO update, LocalDateTime staleBefore) {
        return update(update, new LambdaUpdateWrapper<AiKnowledgeDocumentDO>()
                .eq(AiKnowledgeDocumentDO::getId, update.getId())
                .and(w -> w.notIn(AiKnowledgeDocumentDO::getProcessStatus, AiKnowledgeProcessStatusEnum.PENDING.getValue(),
                                AiKnowledgeProcessStatusEnum.PARSING.getValue(), AiKnowledgeProcessStatusEnum.PROCESSING.getValue())
                        .or().lt(AiKnowledgeDocumentDO::getUpdateTime, staleBefore)));
    }

    /**
     * 清空覆盖导入的待替换旧文档编号
     */
    default void updateReplaceDocumentIdToNull(Long id) {
        update(null, new LambdaUpdateWrapper<AiKnowledgeDocumentDO>()
                .eq(AiKnowledgeDocumentDO::getId, id)
                .set(AiKnowledgeDocumentDO::getReplaceDocumentId, null));
    }

    /**
     * 处理心跳：刷新更新时间，避免长时间处理被误判为任务丢失
     */
    // TODO @AI：这里可以使用 id，entity 方法么？
    default void updateTouch(Long id) {
        update(null, new LambdaUpdateWrapper<AiKnowledgeDocumentDO>()
                .eq(AiKnowledgeDocumentDO::getId, id)
                .set(AiKnowledgeDocumentDO::getUpdateTime, LocalDateTime.now()));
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
