package cn.iocoder.yudao.module.pms.dal.mysql.pm.workitem;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.pms.dal.dataobject.pm.workitem.PmsWorkItemBoardDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * PMS 工作项看板列 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface PmsWorkItemBoardMapper extends BaseMapperX<PmsWorkItemBoardDO> {

    default List<PmsWorkItemBoardDO> selectListByProjectIdAndWorkItemType(Long projectId, Integer workItemType) {
        return selectList(new LambdaQueryWrapperX<PmsWorkItemBoardDO>()
                .eq(PmsWorkItemBoardDO::getProjectId, projectId)
                .eq(PmsWorkItemBoardDO::getWorkItemType, workItemType)
                .orderByAsc(PmsWorkItemBoardDO::getSort)
                .orderByAsc(PmsWorkItemBoardDO::getId));
    }

    default void deleteListByProjectIdAndWorkItemType(Long projectId, Integer workItemType) {
        delete(new LambdaQueryWrapperX<PmsWorkItemBoardDO>()
                .eq(PmsWorkItemBoardDO::getProjectId, projectId)
                .eq(PmsWorkItemBoardDO::getWorkItemType, workItemType));
    }

    default void deleteListByProjectId(Long projectId) {
        delete(PmsWorkItemBoardDO::getProjectId, projectId);
    }

}
