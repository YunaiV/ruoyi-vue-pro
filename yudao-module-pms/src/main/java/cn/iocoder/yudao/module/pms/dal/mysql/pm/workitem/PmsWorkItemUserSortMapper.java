package cn.iocoder.yudao.module.pms.dal.mysql.pm.workitem;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.pms.dal.dataobject.pm.workitem.PmsWorkItemUserSortDO;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * PMS 工作项个人排序 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface PmsWorkItemUserSortMapper extends BaseMapperX<PmsWorkItemUserSortDO> {

    default List<PmsWorkItemUserSortDO> selectListByProjectIdAndUserId(Long projectId, Long userId) {
        return selectList(new LambdaQueryWrapperX<PmsWorkItemUserSortDO>()
                .eq(PmsWorkItemUserSortDO::getProjectId, projectId)
                .eq(PmsWorkItemUserSortDO::getUserId, userId)
                .orderByAsc(PmsWorkItemUserSortDO::getSort)
                .orderByAsc(PmsWorkItemUserSortDO::getId));
    }

    /**
     * 物理删除用户在项目下的全部个人排序
     *
     * 个人排序无需保留删除历史，物理删除避免重复排序时逻辑删除记录发生唯一键冲突
     *
     * @param projectId 项目编号
     * @param userId 用户编号
     */
    @Delete("DELETE FROM pms_work_item_user_sort WHERE project_id = #{projectId} AND user_id = #{userId}")
    void deleteListByProjectIdAndUserId(@Param("projectId") Long projectId, @Param("userId") Long userId);

    /**
     * 物理删除工作项在全部用户下的个人排序，原因同 {@link #deleteListByProjectIdAndUserId(Long, Long)}
     *
     * @param workItemId 工作项编号
     */
    @Delete("DELETE FROM pms_work_item_user_sort WHERE work_item_id = #{workItemId}")
    void deleteListByWorkItemId(@Param("workItemId") Long workItemId);

    /**
     * 物理删除项目下的全部个人排序，原因同 {@link #deleteListByProjectIdAndUserId(Long, Long)}
     *
     * @param projectId 项目编号
     */
    @Delete("DELETE FROM pms_work_item_user_sort WHERE project_id = #{projectId}")
    void deleteListByProjectId(@Param("projectId") Long projectId);

}
