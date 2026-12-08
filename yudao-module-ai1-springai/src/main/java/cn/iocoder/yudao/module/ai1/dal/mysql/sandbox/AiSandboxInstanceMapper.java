package cn.iocoder.yudao.module.ai1.dal.mysql.sandbox;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.ai1.controller.admin.sandbox.vo.instance.AiSandboxInstancePageReqVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.sandbox.AiSandboxInstanceDO;
import cn.iocoder.yudao.module.ai1.enums.sandbox.AiSandboxInstanceStatusEnum;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

/**
 * AI 沙箱实例 Mapper：状态流转按预期状态条件更新，更新行数为 0 表示已被其它操作改变
 *
 * @author 芋道源码
 */
@Mapper
public interface AiSandboxInstanceMapper extends BaseMapperX<AiSandboxInstanceDO> {

    default PageResult<AiSandboxInstanceDO> selectPage(AiSandboxInstancePageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<AiSandboxInstanceDO>()
                .eqIfPresent(AiSandboxInstanceDO::getSandboxConfigId, reqVO.getSandboxConfigId())
                .eqIfPresent(AiSandboxInstanceDO::getStatus, reqVO.getStatus())
                .orderByDesc(AiSandboxInstanceDO::getId));
    }

    default List<AiSandboxInstanceDO> selectListBySandboxConfigIdsAndStatusNot(Collection<Long> sandboxConfigIds, Integer status) {
        return selectList(new LambdaQueryWrapperX<AiSandboxInstanceDO>()
                .in(AiSandboxInstanceDO::getSandboxConfigId, sandboxConfigIds)
                .ne(AiSandboxInstanceDO::getStatus, status));
    }

    default List<AiSandboxInstanceDO> selectListByStatusAndLastActiveTimeLe(Integer status, LocalDateTime lastActiveTime) {
        return selectList(new LambdaQueryWrapperX<AiSandboxInstanceDO>()
                .eq(AiSandboxInstanceDO::getStatus, status)
                .le(AiSandboxInstanceDO::getLastActiveTime, lastActiveTime)
                .orderByAsc(AiSandboxInstanceDO::getLastActiveTime));
    }


    default List<AiSandboxInstanceDO> selectListByStatusAndContainerIdNotNull(Integer status) {
        return selectList(new LambdaQueryWrapperX<AiSandboxInstanceDO>()
                .eq(AiSandboxInstanceDO::getStatus, status)
                .isNotNull(AiSandboxInstanceDO::getContainerId));
    }

    /**
     * 进入「初始化」：已回收时在原实例上重建，或「使用中」的容器已不存在时重建；清空容器编号并写入活跃时间
     *
     * @param whereStatus      预期状态
     * @param whereContainerId 预期容器编号，为空时要求容器编号为空
     */
    default int updateInitializingByIdAndStatusAndContainerId(Long id, Integer whereStatus, String whereContainerId) {
        return update(new LambdaUpdateWrapper<AiSandboxInstanceDO>()
                .eq(AiSandboxInstanceDO::getId, id)
                .eq(AiSandboxInstanceDO::getStatus, whereStatus)
                .eq(whereContainerId != null, AiSandboxInstanceDO::getContainerId, whereContainerId)
                .isNull(whereContainerId == null, AiSandboxInstanceDO::getContainerId)
                .set(AiSandboxInstanceDO::getStatus, AiSandboxInstanceStatusEnum.INITIALIZING.getStatus())
                .set(AiSandboxInstanceDO::getContainerId, null)
                .set(AiSandboxInstanceDO::getLastActiveTime, LocalDateTime.now()));
    }

    /**
     * 初始化成功：写入容器编号，转为「使用中」并写入活跃时间；只在仍为「初始化中」时生效
     *
     * @return 更新行数；为 0 表示实例已被回收或重建
     */
    default int updateActiveByIdAndInitializing(Long id, String containerId) {
        return update(new LambdaUpdateWrapper<AiSandboxInstanceDO>()
                .eq(AiSandboxInstanceDO::getId, id)
                .eq(AiSandboxInstanceDO::getStatus, AiSandboxInstanceStatusEnum.INITIALIZING.getStatus())
                .set(AiSandboxInstanceDO::getStatus, AiSandboxInstanceStatusEnum.ACTIVE.getStatus())
                .set(AiSandboxInstanceDO::getContainerId, containerId)
                .set(AiSandboxInstanceDO::getLastActiveTime, LocalDateTime.now()));
    }

    /**
     * 开始使用已有容器、本轮执行收尾：只刷新活跃时间，状态保持「使用中」；只在仍为「使用中」时生效
     *
     * @param whereContainerId 预期容器编号；为空时要求容器编号为空（Runner 实例没有容器）
     * @return 更新行数；为 0 表示容器已被回收或更换
     */
    default int updateLastActiveTimeByIdAndActiveAndContainerId(Long id, String whereContainerId) {
        return update(new LambdaUpdateWrapper<AiSandboxInstanceDO>()
                .eq(AiSandboxInstanceDO::getId, id)
                .eq(AiSandboxInstanceDO::getStatus, AiSandboxInstanceStatusEnum.ACTIVE.getStatus())
                .eq(whereContainerId != null, AiSandboxInstanceDO::getContainerId, whereContainerId)
                .isNull(whereContainerId == null, AiSandboxInstanceDO::getContainerId)
                .set(AiSandboxInstanceDO::getLastActiveTime, LocalDateTime.now()));
    }

    /**
     * 转为「已回收」（认领），不刷新活跃时间；容器编号保留，直到容器确认删除后再清空，
     * 便于删除失败或进程中断后按它重试，不丢失容器标识
     *
     * @param whereStatus          预期状态
     * @param whereContainerId     预期容器编号，为空时不限制
     * @param whereLastActiveTime  预期活跃时间，为空时不限制；回收 Job 用它确认候选读出之后没有新的执行开始使用
     */
    default int updateRecycledByIdAndStatusAndContainerIdAndLastActiveTime(Long id, Integer whereStatus,
                                                                           String whereContainerId, LocalDateTime whereLastActiveTime) {
        return update(new LambdaUpdateWrapper<AiSandboxInstanceDO>()
                .eq(AiSandboxInstanceDO::getId, id)
                .eq(AiSandboxInstanceDO::getStatus, whereStatus)
                .eq(whereContainerId != null, AiSandboxInstanceDO::getContainerId, whereContainerId)
                .eq(whereLastActiveTime != null, AiSandboxInstanceDO::getLastActiveTime, whereLastActiveTime)
                .set(AiSandboxInstanceDO::getStatus, AiSandboxInstanceStatusEnum.RECYCLED.getStatus()));
    }

    /**
     * 已回收实例的容器确认删除后，清空容器编号：只在仍为已回收、且容器编号未变时生效
     */
    default int updateContainerIdToNullByIdAndRecycledAndContainerId(Long id, String whereContainerId) {
        return update(new LambdaUpdateWrapper<AiSandboxInstanceDO>()
                .eq(AiSandboxInstanceDO::getId, id)
                .eq(AiSandboxInstanceDO::getStatus, AiSandboxInstanceStatusEnum.RECYCLED.getStatus())
                .eq(AiSandboxInstanceDO::getContainerId, whereContainerId)
                .set(AiSandboxInstanceDO::getContainerId, null));
    }

    /**
     * 写入工作目录快照；为空时清空（目录清理完成）
     */
    default void updateWorkspacePathById(Long id, String workspacePath) {
        update(new LambdaUpdateWrapper<AiSandboxInstanceDO>()
                .eq(AiSandboxInstanceDO::getId, id)
                .set(AiSandboxInstanceDO::getWorkspacePath, workspacePath));
    }

}
