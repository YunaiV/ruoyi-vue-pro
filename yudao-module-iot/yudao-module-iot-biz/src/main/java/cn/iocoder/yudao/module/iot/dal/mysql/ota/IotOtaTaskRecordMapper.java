package cn.iocoder.yudao.module.iot.dal.mysql.ota;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.iot.controller.admin.ota.vo.task.record.IotOtaTaskRecordPageReqVO;
import cn.iocoder.yudao.module.iot.dal.dataobject.ota.IotOtaTaskRecordDO;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Set;

/**
 * IoT OTA 升级任务记录 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface IotOtaTaskRecordMapper extends BaseMapperX<IotOtaTaskRecordDO> {

    /**
     * 按固件编号、任务编号查询升级记录，用于按设备统计升级状态
     *
     * 只查询 deviceId、status 两列，返回的 DO 其它字段都是 null，调用方只能使用这两个字段
     *
     * @param firmwareId 固件编号，为空时不作为条件
     * @param taskId     任务编号，为空时不作为条件
     * @return 升级记录列表（只有 deviceId、status）
     */
    default List<IotOtaTaskRecordDO> selectListByFirmwareIdAndTaskId(Long firmwareId, Long taskId) {
        return selectList(new LambdaQueryWrapperX<IotOtaTaskRecordDO>()
                .eqIfPresent(IotOtaTaskRecordDO::getFirmwareId, firmwareId)
                .eqIfPresent(IotOtaTaskRecordDO::getTaskId, taskId)
                .select(IotOtaTaskRecordDO::getDeviceId, IotOtaTaskRecordDO::getStatus));
    }

    default PageResult<IotOtaTaskRecordDO> selectPage(IotOtaTaskRecordPageReqVO pageReqVO) {
        return selectPage(pageReqVO, new LambdaQueryWrapperX<IotOtaTaskRecordDO>()
                .eqIfPresent(IotOtaTaskRecordDO::getTaskId, pageReqVO.getTaskId())
                .eqIfPresent(IotOtaTaskRecordDO::getStatus, pageReqVO.getStatus()));
    }

    default List<IotOtaTaskRecordDO> selectListByTaskIdAndStatuses(Long taskId, Collection<Integer> statuses) {
        return selectList(new LambdaQueryWrapperX<IotOtaTaskRecordDO>()
                .eq(IotOtaTaskRecordDO::getTaskId, taskId)
                .in(IotOtaTaskRecordDO::getStatus, statuses));
    }

    default Long selectCountByTaskIdAndStatuses(Long taskId, Collection<Integer> statuses) {
        return selectCount(new LambdaQueryWrapperX<IotOtaTaskRecordDO>()
                .eq(IotOtaTaskRecordDO::getTaskId, taskId)
                .in(IotOtaTaskRecordDO::getStatus, statuses));
    }

    default int updateByIdAndStatus(Long id, Integer status,
                                    IotOtaTaskRecordDO updateObj) {
        return update(updateObj, new LambdaUpdateWrapper<IotOtaTaskRecordDO>()
                .eq(IotOtaTaskRecordDO::getId, id)
                .eq(IotOtaTaskRecordDO::getStatus, status));
    }

    default int updateByIdAndStatuses(Long id, Collection<Integer> whereStatuses,
                                      IotOtaTaskRecordDO updateObj) {
        return update(updateObj, new LambdaUpdateWrapper<IotOtaTaskRecordDO>()
                .eq(IotOtaTaskRecordDO::getId, id)
                .in(IotOtaTaskRecordDO::getStatus, whereStatuses));
    }

    /**
     * 按一组编号批量更新升级记录，只更新写入时状态仍在 whereStatuses 内的记录
     *
     * 状态条件是写入时的守卫：编号是先查出来的，写入时状态已经变到 whereStatuses 以外的记录不更新；
     * 状态变了、但仍在 whereStatuses 内的记录，照常更新
     *
     * @param ids           升级记录编号
     * @param whereStatuses 允许更新的当前状态
     * @param updateObj     更新内容
     */
    default void updateByIdsAndStatuses(Collection<Long> ids, Collection<Integer> whereStatuses,
                                        IotOtaTaskRecordDO updateObj) {
        update(updateObj, new LambdaUpdateWrapper<IotOtaTaskRecordDO>()
                .in(IotOtaTaskRecordDO::getId, ids)
                .in(IotOtaTaskRecordDO::getStatus, whereStatuses));
    }

    default List<IotOtaTaskRecordDO> selectListByDeviceIdsAndStatuses(Set<Long> deviceIds, Set<Integer> statuses) {
        if (CollUtil.isEmpty(deviceIds)) {
            return Collections.emptyList();
        }
        return selectList(new LambdaQueryWrapperX<IotOtaTaskRecordDO>()
                .in(IotOtaTaskRecordDO::getDeviceId, deviceIds)
                .inIfPresent(IotOtaTaskRecordDO::getStatus, statuses));
    }

    default List<IotOtaTaskRecordDO> selectListByDeviceIdAndStatuses(Long deviceId, Set<Integer> statuses) {
        return selectList(new LambdaQueryWrapperX<IotOtaTaskRecordDO>()
                .eqIfPresent(IotOtaTaskRecordDO::getDeviceId, deviceId)
                .inIfPresent(IotOtaTaskRecordDO::getStatus, statuses));
    }

    default List<IotOtaTaskRecordDO> selectListByStatus(Integer status) {
        return selectList(IotOtaTaskRecordDO::getStatus, status);
    }

}
