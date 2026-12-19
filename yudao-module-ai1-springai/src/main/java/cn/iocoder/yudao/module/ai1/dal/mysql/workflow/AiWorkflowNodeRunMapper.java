package cn.iocoder.yudao.module.ai1.dal.mysql.workflow;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.ai1.dal.dataobject.workflow.AiWorkflowNodeRunDO;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * AI 工作流节点运行 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface AiWorkflowNodeRunMapper extends BaseMapperX<AiWorkflowNodeRunDO> {

    /**
     * 查询运行的节点摘要：不读输入、输出快照，按开始时间（再按编号）升序
     */
    default List<AiWorkflowNodeRunDO> selectSummaryListByRunId(Long runId) {
        return selectList(new LambdaQueryWrapperX<AiWorkflowNodeRunDO>()
                .select(AiWorkflowNodeRunDO::getId, AiWorkflowNodeRunDO::getRunId, AiWorkflowNodeRunDO::getNodeKey,
                        AiWorkflowNodeRunDO::getIterationIndex, AiWorkflowNodeRunDO::getStatus,
                        AiWorkflowNodeRunDO::getErrorMessage, AiWorkflowNodeRunDO::getRetryCount,
                        AiWorkflowNodeRunDO::getStartTime, AiWorkflowNodeRunDO::getEndTime, AiWorkflowNodeRunDO::getDuration)
                .eq(AiWorkflowNodeRunDO::getRunId, runId)
                .orderByAsc(AiWorkflowNodeRunDO::getStartTime).orderByAsc(AiWorkflowNodeRunDO::getId));
    }

    /**
     * 查询节点运行：含输入、输出快照
     */
    default AiWorkflowNodeRunDO selectByRunIdAndNodeKeyAndIterationIndex(Long runId, String nodeKey, Integer iterationIndex) {
        return selectOne(AiWorkflowNodeRunDO::getRunId, runId, AiWorkflowNodeRunDO::getNodeKey, nodeKey,
                AiWorkflowNodeRunDO::getIterationIndex, iterationIndex);
    }

    /**
     * 查询运行下指定状态的第一个节点运行：含输入、输出快照，用于取等待确认的节点
     */
    default AiWorkflowNodeRunDO selectFirstByRunIdAndStatus(Long runId, Integer status) {
        return selectFirstOne(new LambdaQueryWrapperX<AiWorkflowNodeRunDO>()
                .eq(AiWorkflowNodeRunDO::getRunId, runId).eq(AiWorkflowNodeRunDO::getStatus, status)
                .orderByAsc(AiWorkflowNodeRunDO::getId));
    }

    /**
     * 条件更新：只在状态仍为 whereStatus 时更新
     *
     * @return 更新条数：0 表示状态已变化
     */
    default int updateByIdAndStatus(Long id, Integer whereStatus, AiWorkflowNodeRunDO updateObj) {
        return update(updateObj, new LambdaUpdateWrapper<AiWorkflowNodeRunDO>()
                .eq(AiWorkflowNodeRunDO::getId, id).eq(AiWorkflowNodeRunDO::getStatus, whereStatus));
    }

    /**
     * 退回场景的条件更新：写入 updateObj，并清空输出（丢弃已提交的确认结果）；只在状态仍为 whereStatus 时更新
     *
     * @return 更新条数：0 表示状态已变化
     */
    default int updateForRevertByIdAndStatus(Long id, Integer whereStatus, AiWorkflowNodeRunDO updateObj) {
        return update(updateObj, new LambdaUpdateWrapper<AiWorkflowNodeRunDO>()
                .set(AiWorkflowNodeRunDO::getOutputs, null)
                .eq(AiWorkflowNodeRunDO::getId, id).eq(AiWorkflowNodeRunDO::getStatus, whereStatus));
    }

    /**
     * 条件更新运行下状态仍为 whereStatus 的节点运行
     *
     * @return 更新条数
     */
    default int updateListByRunIdAndStatus(Long runId, Integer whereStatus, AiWorkflowNodeRunDO updateObj) {
        return update(updateObj, new LambdaUpdateWrapper<AiWorkflowNodeRunDO>()
                .eq(AiWorkflowNodeRunDO::getRunId, runId).eq(AiWorkflowNodeRunDO::getStatus, whereStatus));
    }

}
