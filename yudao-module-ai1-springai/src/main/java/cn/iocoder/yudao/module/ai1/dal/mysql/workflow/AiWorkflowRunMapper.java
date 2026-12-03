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
import java.util.List;

/**
 * AI 工作流运行 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface AiWorkflowRunMapper extends BaseMapperX<AiWorkflowRunDO> {

    /**
     * 获得运行分页：只查询列表展示的字段，不查询图、入参、输出、检查点等大字段
     */
    default PageResult<AiWorkflowRunDO> selectPage(AiWorkflowRunPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<AiWorkflowRunDO>()
                .eqIfPresent(AiWorkflowRunDO::getWorkflowId, reqVO.getWorkflowId())
                .eqIfPresent(AiWorkflowRunDO::getStatus, reqVO.getStatus())
                .betweenIfPresent(AiWorkflowRunDO::getStartTime, reqVO.getStartTime())
                .orderByDesc(AiWorkflowRunDO::getId)
                .select(AiWorkflowRunDO::getId, AiWorkflowRunDO::getWorkflowId, AiWorkflowRunDO::getStatus,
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

    default int updateByIdAndStatusAndClearCheckpoint(Long id, Integer whereStatus, AiWorkflowRunDO updateObj) {
        return update(updateObj, new LambdaUpdateWrapper<AiWorkflowRunDO>()
                .set(AiWorkflowRunDO::getCheckpoint, null)
                .eq(AiWorkflowRunDO::getId, id).eq(AiWorkflowRunDO::getStatus, whereStatus));
    }

    /**
     * 获得指定状态的运行列表：只查询编号、状态、开始时间、租户编号，用于启动时清理等待确认超时的运行
     */
    default List<AiWorkflowRunDO> selectListByStatus(Integer status) {
        return selectList(new LambdaQueryWrapperX<AiWorkflowRunDO>()
                .select(AiWorkflowRunDO::getId, AiWorkflowRunDO::getStatus, AiWorkflowRunDO::getStartTime, AiWorkflowRunDO::getTenantId)
                .eq(AiWorkflowRunDO::getStatus, status));
    }

    /**
     * 获得状态：只查询编号、状态，不读取其它字段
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
     * 写入（非空）只在运行中时生效：停止、超时、清理先到时不再留下检查点；清空不限状态
     */
    default void updateCheckpointById(Long id, String checkpoint) {
        update(null, new LambdaUpdateWrapper<AiWorkflowRunDO>()
                .set(AiWorkflowRunDO::getCheckpoint, checkpoint)
                .eq(AiWorkflowRunDO::getId, id)
                .eq(checkpoint != null, AiWorkflowRunDO::getStatus, AiWorkflowRunStatusEnum.RUNNING.getStatus()));
    }

    /**
     * 获得指定状态、开始时间与更新时间都早于 startTime 的运行，用于清理残留运行；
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
