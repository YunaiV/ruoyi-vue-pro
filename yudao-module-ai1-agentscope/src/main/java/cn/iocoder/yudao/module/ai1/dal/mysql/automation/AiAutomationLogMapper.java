package cn.iocoder.yudao.module.ai1.dal.mysql.automation;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.ai1.controller.admin.automation.vo.log.AiAutomationLogPageReqVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.automation.AiAutomationLogDO;
import org.apache.ibatis.annotations.Mapper;

import java.time.LocalDateTime;

/**
 * AI 定时任务执行记录 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface AiAutomationLogMapper extends BaseMapperX<AiAutomationLogDO> {

    default PageResult<AiAutomationLogDO> selectPage(AiAutomationLogPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<AiAutomationLogDO>()
                .eq(AiAutomationLogDO::getAutomationId, reqVO.getAutomationId())
                .eqIfPresent(AiAutomationLogDO::getStatus, reqVO.getStatus())
                .eqIfPresent(AiAutomationLogDO::getTriggerMode, reqVO.getTriggerMode())
                .orderByDesc(AiAutomationLogDO::getId));
    }

    default Long selectCountByAutomationIdAndStatusAndStartTimeGt(Long automationId, Integer status, LocalDateTime startTime) {
        return selectCount(new LambdaQueryWrapperX<AiAutomationLogDO>()
                .eq(AiAutomationLogDO::getAutomationId, automationId)
                .eq(AiAutomationLogDO::getStatus, status)
                .gt(AiAutomationLogDO::getStartTime, startTime));
    }

    default int updateByIdAndStatus(Long id, Integer whereStatus, AiAutomationLogDO updateObj) {
        return update(updateObj, new LambdaQueryWrapperX<AiAutomationLogDO>()
                .eq(AiAutomationLogDO::getId, id)
                .eq(AiAutomationLogDO::getStatus, whereStatus));
    }

    default int updateListByAutomationIdAndStatusAndStartTimeLe(Long automationId, Integer whereStatus,
                                                                LocalDateTime startTime, AiAutomationLogDO updateObj) {
        return update(updateObj, new LambdaQueryWrapperX<AiAutomationLogDO>()
                .eq(AiAutomationLogDO::getAutomationId, automationId)
                .eq(AiAutomationLogDO::getStatus, whereStatus)
                .le(AiAutomationLogDO::getStartTime, startTime));
    }

    default int updateListByStatusAndStartTimeLe(Integer whereStatus, LocalDateTime startTime, AiAutomationLogDO updateObj) {
        return update(updateObj, new LambdaQueryWrapperX<AiAutomationLogDO>()
                .eq(AiAutomationLogDO::getStatus, whereStatus)
                .le(AiAutomationLogDO::getStartTime, startTime));
    }

    default int deleteListByAutomationId(Long automationId) {
        return delete(AiAutomationLogDO::getAutomationId, automationId);
    }

}
