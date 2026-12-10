package cn.iocoder.yudao.module.pms.dal.mysql.kb.content;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.pms.dal.dataobject.kb.content.PmsKnowledgeFolderDO;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.util.Collection;
import java.util.List;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;

/**
 * PMS 知识库文件夹 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface PmsKnowledgeFolderMapper extends BaseMapperX<PmsKnowledgeFolderDO> {

    /**
     * 在指定的内容权限编号中，查询仍被未删除的文件夹引用的编号；只查 permissionId 列
     *
     * @param permissionIds 内容权限编号集合
     * @return 仍被文件夹引用的内容权限编号集合
     */
    default Set<Long> selectExistingPermissionIdSet(Collection<Long> permissionIds) {
        return convertSet(selectList(new LambdaQueryWrapperX<PmsKnowledgeFolderDO>()
                .in(PmsKnowledgeFolderDO::getPermissionId, permissionIds)
                .select(PmsKnowledgeFolderDO::getPermissionId)), PmsKnowledgeFolderDO::getPermissionId);
    }

    default List<PmsKnowledgeFolderDO> selectListByLibraryIdAndStatus(Long libraryId, Integer status) {
        return selectList(new LambdaQueryWrapperX<PmsKnowledgeFolderDO>()
                .eq(PmsKnowledgeFolderDO::getLibraryId, libraryId)
                .eq(PmsKnowledgeFolderDO::getStatus, status)
                .orderByAsc(PmsKnowledgeFolderDO::getCreateTime)
                .orderByAsc(PmsKnowledgeFolderDO::getId));
    }

    default List<PmsKnowledgeFolderDO> selectListByLibraryId(Long libraryId) {
        return selectList(new LambdaQueryWrapperX<PmsKnowledgeFolderDO>()
                .eq(PmsKnowledgeFolderDO::getLibraryId, libraryId)
                .orderByAsc(PmsKnowledgeFolderDO::getId));
    }

    default List<PmsKnowledgeFolderDO> selectListByParentIds(Collection<Long> parentIds) {
        return selectList(new LambdaQueryWrapperX<PmsKnowledgeFolderDO>()
                .in(PmsKnowledgeFolderDO::getParentId, parentIds));
    }

    /**
     * 把一批文件夹从回收站恢复：写入指定状态，并清空删除人和删除时间
     *
     * @param ids 文件夹编号集合
     * @param status 恢复后的状态
     * @return 影响行数
     */
    default int updateRestoredByIds(Collection<Long> ids, Integer status) {
        return update(new LambdaUpdateWrapper<PmsKnowledgeFolderDO>()
                .set(PmsKnowledgeFolderDO::getStatus, status)
                .set(PmsKnowledgeFolderDO::getDeleteUserId, null)
                .set(PmsKnowledgeFolderDO::getDeleteTime, null)
                .in(PmsKnowledgeFolderDO::getId, ids));
    }

}
