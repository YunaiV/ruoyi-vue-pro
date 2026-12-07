package cn.iocoder.yudao.module.pms.dal.mysql.pm.workitem;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.pms.dal.dataobject.pm.workitem.PmsWorkItemWorkLogDO;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

/**
 * PMS 工作项工时记录 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface PmsWorkItemWorkLogMapper extends BaseMapperX<PmsWorkItemWorkLogDO> {

    default List<PmsWorkItemWorkLogDO> selectListByWorkItemId(Long workItemId) {
        return selectList(new LambdaQueryWrapperX<PmsWorkItemWorkLogDO>()
                .eq(PmsWorkItemWorkLogDO::getWorkItemId, workItemId)
                .orderByDesc(PmsWorkItemWorkLogDO::getCreateTime)
                .orderByDesc(PmsWorkItemWorkLogDO::getId));
    }

    default List<PmsWorkItemWorkLogDO> selectListByWorkItemIds(Collection<Long> workItemIds) {
        return selectList(new LambdaQueryWrapperX<PmsWorkItemWorkLogDO>()
                .in(PmsWorkItemWorkLogDO::getWorkItemId, workItemIds)
                .orderByAsc(PmsWorkItemWorkLogDO::getCreateTime)
                .orderByAsc(PmsWorkItemWorkLogDO::getId));
    }

    default List<PmsWorkItemWorkLogDO> selectListByProjectIdAndCreateTimeBetween(
            Long projectId, LocalDateTime beginTime, LocalDateTime endTime) {
        return selectList(new LambdaQueryWrapperX<PmsWorkItemWorkLogDO>()
                .eq(PmsWorkItemWorkLogDO::getProjectId, projectId)
                .between(PmsWorkItemWorkLogDO::getCreateTime, beginTime, endTime)
                .orderByAsc(PmsWorkItemWorkLogDO::getCreateTime)
                .orderByAsc(PmsWorkItemWorkLogDO::getId));
    }

    /**
     * 表单保存工时记录：说明为空时显式写成 null（updateById 默认跳过 null，清不掉旧值）
     *
     * @param updateObj 更新对象，必须带编号
     * @return 影响行数
     */
    default int updateForSave(PmsWorkItemWorkLogDO updateObj) {
        return update(updateObj, new LambdaUpdateWrapper<PmsWorkItemWorkLogDO>()
                .set(updateObj.getDescription() == null, PmsWorkItemWorkLogDO::getDescription, null)
                .eq(PmsWorkItemWorkLogDO::getId, updateObj.getId()));
    }

    default void deleteListByProjectId(Long projectId) {
        delete(PmsWorkItemWorkLogDO::getProjectId, projectId);
    }

    default void deleteListByWorkItemId(Long workItemId) {
        delete(PmsWorkItemWorkLogDO::getWorkItemId, workItemId);
    }

}
