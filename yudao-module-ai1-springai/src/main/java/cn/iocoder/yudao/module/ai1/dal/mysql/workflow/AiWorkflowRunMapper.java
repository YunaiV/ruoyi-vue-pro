package cn.iocoder.yudao.module.ai1.dal.mysql.workflow;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.ai1.controller.admin.workflow.vo.run.AiWorkflowRunPageReqVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.workflow.AiWorkflowRunDO;
import cn.iocoder.yudao.module.ai1.enums.workflow.AiWorkflowRunStatusEnum;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.Collections;
import java.util.List;

/**
 * AI 工作流运行 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface AiWorkflowRunMapper extends BaseMapperX<AiWorkflowRunDO> {

    /**
     * 查询运行分页：只查询编号、工作流编号、版本号、状态、用户编号、失败原因、开始与结束时间、耗时、创建时间，
     * 不查询图、入参、输出、检查点等大字段
     */
    default PageResult<AiWorkflowRunDO> selectPage(AiWorkflowRunPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<AiWorkflowRunDO>()
                .eqIfPresent(AiWorkflowRunDO::getWorkflowId, reqVO.getWorkflowId())
                .eqIfPresent(AiWorkflowRunDO::getStatus, reqVO.getStatus())
                .eqIfPresent(AiWorkflowRunDO::getUserId, reqVO.getUserId())
                .eqIfPresent(AiWorkflowRunDO::getVersion, reqVO.getVersion())
                .betweenIfPresent(AiWorkflowRunDO::getStartTime, reqVO.getStartTime())
                .isNull(Boolean.TRUE.equals(reqVO.getDebug()), AiWorkflowRunDO::getVersion)
                .isNotNull(Boolean.FALSE.equals(reqVO.getDebug()), AiWorkflowRunDO::getVersion)
                .orderByDesc(AiWorkflowRunDO::getId)
                .select(AiWorkflowRunDO::getId, AiWorkflowRunDO::getWorkflowId, AiWorkflowRunDO::getVersion, AiWorkflowRunDO::getStatus,
                        AiWorkflowRunDO::getUserId, AiWorkflowRunDO::getErrorMessage, AiWorkflowRunDO::getStartTime,
                        AiWorkflowRunDO::getEndTime, AiWorkflowRunDO::getDuration, AiWorkflowRunDO::getCreateTime));
    }

    /**
     * 条件更新：只在状态仍为 whereStatus 时更新
     *
     * @return 更新条数：0 表示状态已变化
     */
    default int updateByIdAndStatus(Long id, Integer whereStatus, AiWorkflowRunDO updateObj) {
        return update(updateObj, new LambdaUpdateWrapper<AiWorkflowRunDO>()
                .eq(AiWorkflowRunDO::getId, id).eq(AiWorkflowRunDO::getStatus, whereStatus));
    }

    /**
     * 结束场景（停止、超时）的条件更新：写入 updateObj，并清空检查点；只在状态仍为 whereStatus 时更新
     *
     * @return 更新条数：0 表示状态已变化
     */
    default int updateForFinishByIdAndStatus(Long id, Integer whereStatus, AiWorkflowRunDO updateObj) {
        return updateForFinishByIdAndStatusIn(id, Collections.singletonList(whereStatus), updateObj);
    }

    /**
     * 结束场景（停止、超时）的条件更新：写入 updateObj，并清空检查点；只在状态仍为 whereStatuses 之一时更新
     *
     * @return 更新条数：0 表示状态已变化
     */
    default int updateForFinishByIdAndStatusIn(Long id, Collection<Integer> whereStatuses, AiWorkflowRunDO updateObj) {
        return update(updateObj, new LambdaUpdateWrapper<AiWorkflowRunDO>()
                .set(AiWorkflowRunDO::getCheckpoint, null)
                .eq(AiWorkflowRunDO::getId, id).in(AiWorkflowRunDO::getStatus, whereStatuses));
    }

    /**
     * 条件更新：只在状态仍为 whereStatus、并且检查点仍是 whereCheckpoint（本次提交确认对应的、还没领取恢复）时更新。
     * 按检查点整份内容绑定（每次挂起的检查点编号不同）：运行已进入下一次等待时不会命中
     *
     * @return 更新条数：0 表示状态已变化、检查点已被领取或已是下一次等待的
     */
    default int updateByIdAndStatusAndCheckpoint(Long id, Integer whereStatus, String whereCheckpoint, AiWorkflowRunDO updateObj) {
        return update(updateObj, new LambdaUpdateWrapper<AiWorkflowRunDO>()
                .eq(AiWorkflowRunDO::getId, id).eq(AiWorkflowRunDO::getStatus, whereStatus)
                .eq(AiWorkflowRunDO::getCheckpoint, whereCheckpoint));
    }

    /**
     * 清空检查点：只在状态仍为 whereStatus、并且检查点仍是 whereCheckpoint 时清空，用于领取恢复（先到者生效）。
     * 按检查点整份内容绑定：滞后的恢复请求不会领取、清空下一次等待的检查点
     *
     * @return 更新条数：0 表示状态已变化、检查点已被领取或已是下一次等待的
     */
    default int updateCheckpointToNullByIdAndStatusAndCheckpoint(Long id, Integer whereStatus, String whereCheckpoint) {
        return update(null, new LambdaUpdateWrapper<AiWorkflowRunDO>()
                .set(AiWorkflowRunDO::getCheckpoint, null)
                .eq(AiWorkflowRunDO::getId, id).eq(AiWorkflowRunDO::getStatus, whereStatus)
                .eq(AiWorkflowRunDO::getCheckpoint, whereCheckpoint));
    }

    /**
     * 查询指定状态、并且有检查点的运行列表：运行中且有检查点，即已提交确认、还没领取恢复的运行
     */
    default List<AiWorkflowRunDO> selectListByStatusAndCheckpointNotNull(Integer status) {
        return selectList(new LambdaQueryWrapperX<AiWorkflowRunDO>()
                .eq(AiWorkflowRunDO::getStatus, status)
                .isNotNull(AiWorkflowRunDO::getCheckpoint));
    }

    /**
     * 查询指定状态的运行列表：只查询编号、状态、开始时间、租户编号，用于启动时清理等待确认超时的运行
     */
    default List<AiWorkflowRunDO> selectListByStatus(Integer status) {
        return selectList(new LambdaQueryWrapperX<AiWorkflowRunDO>()
                .select(AiWorkflowRunDO::getId, AiWorkflowRunDO::getStatus, AiWorkflowRunDO::getStartTime, AiWorkflowRunDO::getTenantId)
                .eq(AiWorkflowRunDO::getStatus, status));
    }

    /**
     * 查询状态：只查询编号、状态，不读取其它字段
     *
     * @return 状态；不存在时为 null
     */
    default Integer selectStatusById(Long id) {
        AiWorkflowRunDO run = selectOne(new LambdaQueryWrapperX<AiWorkflowRunDO>()
                .select(AiWorkflowRunDO::getId, AiWorkflowRunDO::getStatus)
                .eq(AiWorkflowRunDO::getId, id));
        return run != null ? run.getStatus() : null;
    }

    /**
     * 更新检查点，checkpoint 为空时清空
     *
     * 写入（非空）只在运行中时生效：停止、超时、清理先到时不再留下检查点；清空不限状态。
     * 挂起时的检查点不走这里，与改为等待确认在同一条更新中写入
     */
    default void updateCheckpointById(Long id, String checkpoint) {
        update(null, new LambdaUpdateWrapper<AiWorkflowRunDO>()
                .set(AiWorkflowRunDO::getCheckpoint, checkpoint)
                .eq(AiWorkflowRunDO::getId, id)
                .eq(checkpoint != null, AiWorkflowRunDO::getStatus, AiWorkflowRunStatusEnum.RUNNING.getStatus()));
    }

    /**
     * 查询指定状态、开始时间与更新时间都早于 startTime 的运行，用于清理残留运行；
     * 更新时间用于排除提交确认后恢复执行的运行（恢复时更新，开始时间仍是最初的）
     *
     * 只查询编号、状态、开始时间、租户编号：不查询图、入参、输出、检查点等大字段，返回的 DO 只能用于按编号更新
     */
    default List<AiWorkflowRunDO> selectListByStatusAndStartTimeLt(Integer status, LocalDateTime startTime) {
        return selectList(new LambdaQueryWrapperX<AiWorkflowRunDO>()
                .select(AiWorkflowRunDO::getId, AiWorkflowRunDO::getStatus, AiWorkflowRunDO::getStartTime, AiWorkflowRunDO::getTenantId)
                .eq(AiWorkflowRunDO::getStatus, status)
                .lt(AiWorkflowRunDO::getStartTime, startTime)
                .lt(AiWorkflowRunDO::getUpdateTime, startTime));
    }

}
