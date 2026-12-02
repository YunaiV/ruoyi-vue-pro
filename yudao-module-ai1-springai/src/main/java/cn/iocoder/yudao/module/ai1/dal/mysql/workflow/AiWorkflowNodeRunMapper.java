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
     * 获得运行的节点摘要：不读输入、输出快照，按开始时间（再按编号）升序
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

    default AiWorkflowNodeRunDO selectByRunIdAndNodeKey(Long runId, String nodeKey, Integer iterationIndex) {
        return selectOne(AiWorkflowNodeRunDO::getRunId, runId, AiWorkflowNodeRunDO::getNodeKey, nodeKey,
                AiWorkflowNodeRunDO::getIterationIndex, iterationIndex);
    }

    default int updateByIdAndStatus(Long id, Integer whereStatus, AiWorkflowNodeRunDO updateObj) {
        return update(updateObj, new LambdaUpdateWrapper<AiWorkflowNodeRunDO>()
                .eq(AiWorkflowNodeRunDO::getId, id).eq(AiWorkflowNodeRunDO::getStatus, whereStatus));
    }

    default int updateByRunIdAndStatus(Long runId, Integer whereStatus, AiWorkflowNodeRunDO updateObj) {
        return update(updateObj, new LambdaUpdateWrapper<AiWorkflowNodeRunDO>()
                .eq(AiWorkflowNodeRunDO::getRunId, runId).eq(AiWorkflowNodeRunDO::getStatus, whereStatus));
    }

}
