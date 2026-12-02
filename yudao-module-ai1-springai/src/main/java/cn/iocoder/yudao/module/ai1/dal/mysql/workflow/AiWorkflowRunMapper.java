package cn.iocoder.yudao.module.ai1.dal.mysql.workflow;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.ai1.controller.admin.workflow.vo.run.AiWorkflowRunPageReqVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.workflow.AiWorkflowRunDO;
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

    // TODO @AI：“列表不返回图、入参、输出”写到注释里；
    default PageResult<AiWorkflowRunDO> selectPage(AiWorkflowRunPageReqVO reqVO) {
        // 列表不返回图、入参、输出
        return selectPage(reqVO, new LambdaQueryWrapperX<AiWorkflowRunDO>()
                .eqIfPresent(AiWorkflowRunDO::getWorkflowId, reqVO.getWorkflowId())
                .eqIfPresent(AiWorkflowRunDO::getStatus, reqVO.getStatus())
                .betweenIfPresent(AiWorkflowRunDO::getStartTime, reqVO.getStartTime())
                .orderByDesc(AiWorkflowRunDO::getId)
                .select(AiWorkflowRunDO::getId, AiWorkflowRunDO::getWorkflowId, AiWorkflowRunDO::getStatus,
                        AiWorkflowRunDO::getUserId, AiWorkflowRunDO::getErrorMessage, AiWorkflowRunDO::getStartTime,
                        AiWorkflowRunDO::getEndTime, AiWorkflowRunDO::getDuration, AiWorkflowRunDO::getCreateTime));
    }

    default int updateByIdAndStatus(Long id, Integer whereStatus, AiWorkflowRunDO updateObj) {
        return update(updateObj, new LambdaUpdateWrapper<AiWorkflowRunDO>()
                .eq(AiWorkflowRunDO::getId, id).eq(AiWorkflowRunDO::getStatus, whereStatus));
    }

    default Integer selectStatusById(Long id) {
        AiWorkflowRunDO run = selectOne(new LambdaQueryWrapperX<AiWorkflowRunDO>()
                .select(AiWorkflowRunDO::getId, AiWorkflowRunDO::getStatus)
                .eq(AiWorkflowRunDO::getId, id));
        return run != null ? run.getStatus() : null;
    }

    /**
     * 更新检查点，checkpoint 为空时清空
     */
    default void updateCheckpointById(Long id, String checkpoint) {
        update(null, new LambdaUpdateWrapper<AiWorkflowRunDO>()
                .set(AiWorkflowRunDO::getCheckpoint, checkpoint)
                .eq(AiWorkflowRunDO::getId, id));
    }

    // TODO @AI：只查询指定字段，需要写下类注释。说明下不查询这个；
    default List<AiWorkflowRunDO> selectListByStatusAndStartTimeLt(Integer status, LocalDateTime startTime) {
        return selectList(new LambdaQueryWrapperX<AiWorkflowRunDO>()
                .select(AiWorkflowRunDO::getId, AiWorkflowRunDO::getStatus, AiWorkflowRunDO::getStartTime, AiWorkflowRunDO::getTenantId)
                .eq(AiWorkflowRunDO::getStatus, status)
                .lt(AiWorkflowRunDO::getStartTime, startTime));
    }

}
