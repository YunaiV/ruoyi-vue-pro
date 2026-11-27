package cn.iocoder.yudao.module.ai.dal.mysql.knowledge;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.ai.dal.dataobject.knowledge.AiKnowledgeDocumentImageDO;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.util.Collection;
import java.util.Collections;
import java.util.List;

/**
 * AI 知识库文档图片 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface AiKnowledgeDocumentImageMapper extends BaseMapperX<AiKnowledgeDocumentImageDO> {

    default List<AiKnowledgeDocumentImageDO> selectListByDocumentId(Long documentId) {
        return selectList(new LambdaQueryWrapperX<AiKnowledgeDocumentImageDO>()
                .eq(AiKnowledgeDocumentImageDO::getDocumentId, documentId)
                .orderByAsc(AiKnowledgeDocumentImageDO::getSort)
                .orderByAsc(AiKnowledgeDocumentImageDO::getId));
    }

    default List<AiKnowledgeDocumentImageDO> selectListByKnowledgeId(Long knowledgeId) {
        return selectList(new LambdaQueryWrapperX<AiKnowledgeDocumentImageDO>()
                .eq(AiKnowledgeDocumentImageDO::getKnowledgeId, knowledgeId)
                .orderByAsc(AiKnowledgeDocumentImageDO::getId));
    }

    default List<AiKnowledgeDocumentImageDO> selectListByChunkIds(Collection<Long> chunkIds) {
        // TODO @AI：mapper 不做这个判断，交给 service 噢；
        if (CollUtil.isEmpty(chunkIds)) {
            return Collections.emptyList();
        }
        return selectList(new LambdaQueryWrapperX<AiKnowledgeDocumentImageDO>()
                .in(AiKnowledgeDocumentImageDO::getChunkId, chunkIds)
                .orderByAsc(AiKnowledgeDocumentImageDO::getSort)
                .orderByAsc(AiKnowledgeDocumentImageDO::getId));
    }

    default Long selectCountByDocumentId(Long documentId) {
        return selectCount(AiKnowledgeDocumentImageDO::getDocumentId, documentId);
    }

    default int deleteByDocumentId(Long documentId) {
        return delete(AiKnowledgeDocumentImageDO::getDocumentId, documentId);
    }

    default int deleteByKnowledgeId(Long knowledgeId) {
        return delete(AiKnowledgeDocumentImageDO::getKnowledgeId, knowledgeId);
    }

    // TODO @AI：chunkId 可以改成 entity 么？甚至复用 update 批量更新方法？
    default int updateChunkIdByIds(Collection<Long> ids, Long chunkId) {
        // TODO @AI：mapper 不做这个判断，交给 service 噢；
        if (CollUtil.isEmpty(ids)) {
            return 0;
        }
        return update(new AiKnowledgeDocumentImageDO().setChunkId(chunkId),
                new LambdaQueryWrapperX<AiKnowledgeDocumentImageDO>().in(AiKnowledgeDocumentImageDO::getId, ids));
    }

    /**
     * 清空分段关联：chunk_id 置空（BaseMapperX 的 updateById 忽略 null，必须显式 set null）
     */
    // TODO @AI：还是得 update 开头；保持风格一致；检查下 ai 模块，有没不遵守的；都调整过来；
    default int clearChunkIdByChunkIds(Collection<Long> chunkIds) {
        // TODO @AI：mapper 不做这个判断，交给 service 噢；
        if (CollUtil.isEmpty(chunkIds)) {
            return 0;
        }
        return update(null, new LambdaUpdateWrapper<AiKnowledgeDocumentImageDO>()
                .in(AiKnowledgeDocumentImageDO::getChunkId, chunkIds)
                .set(AiKnowledgeDocumentImageDO::getChunkId, null));
    }

}
