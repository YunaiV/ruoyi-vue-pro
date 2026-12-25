package cn.iocoder.yudao.module.pms.dal.mysql.pm.workitem;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.pms.dal.dataobject.pm.workitem.PmsWorkItemStatusDO;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.util.Collection;
import java.util.List;

/**
 * PMS 工作项看板状态 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface PmsWorkItemStatusMapper extends BaseMapperX<PmsWorkItemStatusDO> {

    default List<PmsWorkItemStatusDO> selectListByProjectIdAndWorkItemType(Long projectId, Integer workItemType) {
        return selectList(new LambdaQueryWrapperX<PmsWorkItemStatusDO>()
                .eq(PmsWorkItemStatusDO::getProjectId, projectId)
                .eq(PmsWorkItemStatusDO::getWorkItemType, workItemType)
                .orderByAsc(PmsWorkItemStatusDO::getSort)
                .orderByAsc(PmsWorkItemStatusDO::getId));
    }

    default PmsWorkItemStatusDO selectDefaultByProjectIdAndWorkItemType(Long projectId, Integer workItemType) {
        return selectOne(new LambdaQueryWrapperX<PmsWorkItemStatusDO>()
                .eq(PmsWorkItemStatusDO::getProjectId, projectId)
                .eq(PmsWorkItemStatusDO::getWorkItemType, workItemType)
                .eq(PmsWorkItemStatusDO::getDefaultStatus, true));
    }

    default PmsWorkItemStatusDO selectByProjectIdAndWorkItemTypeAndName(Long projectId, Integer workItemType,
                                                                        String name) {
        return selectOne(new LambdaQueryWrapperX<PmsWorkItemStatusDO>()
                .eq(PmsWorkItemStatusDO::getProjectId, projectId)
                .eq(PmsWorkItemStatusDO::getWorkItemType, workItemType)
                .eq(PmsWorkItemStatusDO::getName, name));
    }

    /**
     * 切换项目下某种工作项类型的初始状态：先把该类型的全部状态置为非初始，再把指定状态置为初始
     *
     * @param projectId 项目编号
     * @param workItemType 工作项类型
     * @param defaultStatusId 新的初始状态编号
     */
    default void updateListDefaultStatusByProjectIdAndWorkItemType(Long projectId, Integer workItemType,
                                                                   Long defaultStatusId) {
        PmsWorkItemStatusDO nonDefaultUpdateObj = new PmsWorkItemStatusDO().setDefaultStatus(false);
        update(nonDefaultUpdateObj, new LambdaUpdateWrapper<PmsWorkItemStatusDO>()
                .eq(PmsWorkItemStatusDO::getProjectId, projectId)
                .eq(PmsWorkItemStatusDO::getWorkItemType, workItemType));
        PmsWorkItemStatusDO defaultUpdateObj = new PmsWorkItemStatusDO().setDefaultStatus(true);
        update(defaultUpdateObj, new LambdaUpdateWrapper<PmsWorkItemStatusDO>()
                .eq(PmsWorkItemStatusDO::getId, defaultStatusId)
                .eq(PmsWorkItemStatusDO::getProjectId, projectId)
                .eq(PmsWorkItemStatusDO::getWorkItemType, workItemType));
    }

    default void deleteListByProjectId(Long projectId) {
        delete(PmsWorkItemStatusDO::getProjectId, projectId);
    }

    default void updateListBoardNameByProjectIdAndWorkItemType(Long projectId, Integer workItemType, String boardName) {
        update(null, new LambdaUpdateWrapper<PmsWorkItemStatusDO>()
                .set(PmsWorkItemStatusDO::getBoardName, boardName)
                .eq(PmsWorkItemStatusDO::getProjectId, projectId)
                .eq(PmsWorkItemStatusDO::getWorkItemType, workItemType));
    }

    default void updateBoardNameByIds(Collection<Long> ids, String boardName) {
        update(null, new LambdaUpdateWrapper<PmsWorkItemStatusDO>()
                .set(PmsWorkItemStatusDO::getBoardName, boardName)
                .in(PmsWorkItemStatusDO::getId, ids));
    }

}
