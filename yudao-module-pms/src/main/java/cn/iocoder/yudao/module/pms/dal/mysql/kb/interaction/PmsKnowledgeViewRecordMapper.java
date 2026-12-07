package cn.iocoder.yudao.module.pms.dal.mysql.kb.interaction;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.pms.dal.dataobject.kb.interaction.PmsKnowledgeViewRecordDO;
import org.apache.ibatis.annotations.Mapper;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

/**
 * PMS 知识最近浏览记录 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface PmsKnowledgeViewRecordMapper extends BaseMapperX<PmsKnowledgeViewRecordDO> {

    default List<PmsKnowledgeViewRecordDO> selectListByUserIdAndCreateTimeAfter(
            Long userId, LocalDateTime beginTime) {
        return selectList(new LambdaQueryWrapperX<PmsKnowledgeViewRecordDO>()
                .eq(PmsKnowledgeViewRecordDO::getUserId, userId)
                .ge(PmsKnowledgeViewRecordDO::getCreateTime, beginTime)
                .orderByDesc(PmsKnowledgeViewRecordDO::getCreateTime)
                .orderByDesc(PmsKnowledgeViewRecordDO::getId));
    }

    /**
     * 再次浏览同一对象时，更新浏览记录当前所属的知识库和最近浏览时间（最近浏览时间存放在 createTime）
     *
     * 用户、类型、对象三列没有唯一约束，并发首次浏览可能留下多条，这里按条件一并更新
     *
     * @param libraryId 对象当前所属的知识库编号
     * @param createTime 最近浏览时间
     * @param userId 用户编号
     * @param type 对象类型
     * @param entityId 对象编号
     * @return 影响行数，0 表示还没有浏览记录
     */
    default int updateListLibraryIdAndCreateTimeByUserIdAndTypeAndEntityId(
            Long libraryId, LocalDateTime createTime, Long userId, Integer type, Long entityId) {
        PmsKnowledgeViewRecordDO updateObj = new PmsKnowledgeViewRecordDO().setLibraryId(libraryId);
        updateObj.setCreateTime(createTime);
        return update(updateObj,
                new LambdaQueryWrapperX<PmsKnowledgeViewRecordDO>()
                        .eq(PmsKnowledgeViewRecordDO::getUserId, userId)
                        .eq(PmsKnowledgeViewRecordDO::getType, type)
                        .eq(PmsKnowledgeViewRecordDO::getEntityId, entityId));
    }

    default void deleteListByLibraryId(Long libraryId) {
        delete(PmsKnowledgeViewRecordDO::getLibraryId, libraryId);
    }

    default void deleteListByTypesAndEntityIds(Collection<Integer> types, Collection<Long> entityIds) {
        delete(new LambdaQueryWrapperX<PmsKnowledgeViewRecordDO>()
                .in(PmsKnowledgeViewRecordDO::getType, types)
                .in(PmsKnowledgeViewRecordDO::getEntityId, entityIds));
    }

    default void updateListLibraryIdByTypesAndEntityIds(Long libraryId, Collection<Integer> types,
                                                        Collection<Long> entityIds) {
        update(new PmsKnowledgeViewRecordDO().setLibraryId(libraryId),
                new LambdaQueryWrapperX<PmsKnowledgeViewRecordDO>()
                        .in(PmsKnowledgeViewRecordDO::getType, types)
                        .in(PmsKnowledgeViewRecordDO::getEntityId, entityIds));
    }

}
