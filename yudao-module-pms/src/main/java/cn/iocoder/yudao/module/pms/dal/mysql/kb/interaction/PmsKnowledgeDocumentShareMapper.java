package cn.iocoder.yudao.module.pms.dal.mysql.kb.interaction;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.pms.dal.dataobject.kb.interaction.PmsKnowledgeDocumentShareDO;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.util.Collection;

/**
 * PMS 知识库文档分享 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface PmsKnowledgeDocumentShareMapper extends BaseMapperX<PmsKnowledgeDocumentShareDO> {

    default PmsKnowledgeDocumentShareDO selectByDocumentId(Long documentId) {
        return selectOne(new LambdaQueryWrapperX<PmsKnowledgeDocumentShareDO>()
                .eq(PmsKnowledgeDocumentShareDO::getDocumentId, documentId));
    }

    default PmsKnowledgeDocumentShareDO selectByToken(String token) {
        return selectOne(new LambdaQueryWrapperX<PmsKnowledgeDocumentShareDO>()
                .eq(PmsKnowledgeDocumentShareDO::getToken, token));
    }

    /**
     * 重新开启分享：按更新对象写入新的令牌、成员和状态，并清空关闭人和关闭时间
     *
     * @param updateObj 更新对象，必须带编号
     * @return 影响行数
     */
    default int updateReopenedById(PmsKnowledgeDocumentShareDO updateObj) {
        return update(updateObj, new LambdaUpdateWrapper<PmsKnowledgeDocumentShareDO>()
                .set(PmsKnowledgeDocumentShareDO::getCloseUserId, null)
                .set(PmsKnowledgeDocumentShareDO::getCloseTime, null)
                .eq(PmsKnowledgeDocumentShareDO::getId, updateObj.getId()));
    }

    default void deleteListByDocumentIds(Collection<Long> documentIds) {
        delete(new LambdaQueryWrapperX<PmsKnowledgeDocumentShareDO>()
                .in(PmsKnowledgeDocumentShareDO::getDocumentId, documentIds));
    }

}
