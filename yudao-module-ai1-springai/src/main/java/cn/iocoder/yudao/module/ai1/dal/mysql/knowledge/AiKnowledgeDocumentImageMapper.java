package cn.iocoder.yudao.module.ai1.dal.mysql.knowledge;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.ai1.dal.dataobject.knowledge.AiKnowledgeDocumentImageDO;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.util.Collection;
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
        // TODO DONE @AI：mapper 不做这个判断，交给 service 噢；空集合的判断已挪到 AiKnowledgeDocumentImageServiceImpl
        return selectList(new LambdaQueryWrapperX<AiKnowledgeDocumentImageDO>()
                .in(AiKnowledgeDocumentImageDO::getChunkId, chunkIds)
                .orderByAsc(AiKnowledgeDocumentImageDO::getSort)
                .orderByAsc(AiKnowledgeDocumentImageDO::getId));
    }

    default Long selectCountByDocumentId(Long documentId) {
        return selectCount(AiKnowledgeDocumentImageDO::getDocumentId, documentId);
    }

    default int deleteListByDocumentId(Long documentId) {
        return delete(AiKnowledgeDocumentImageDO::getDocumentId, documentId);
    }

    default int deleteListByKnowledgeId(Long knowledgeId) {
        return delete(AiKnowledgeDocumentImageDO::getKnowledgeId, knowledgeId);
    }

    /**
     * 清空分段关联：chunk_id 置空（BaseMapperX 的 updateById 忽略 null，必须显式 set null）
     */
    default int updateListChunkIdToNullByChunkIds(Collection<Long> chunkIds) {
        return update(null, new LambdaUpdateWrapper<AiKnowledgeDocumentImageDO>()
                .in(AiKnowledgeDocumentImageDO::getChunkId, chunkIds)
                .set(AiKnowledgeDocumentImageDO::getChunkId, null));
    }

}
