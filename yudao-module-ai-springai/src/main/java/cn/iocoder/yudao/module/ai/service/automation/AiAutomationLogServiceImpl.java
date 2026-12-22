package cn.iocoder.yudao.module.ai.service.automation;

import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.ai.controller.admin.automation.vo.log.AiAutomationLogPageReqVO;
import cn.iocoder.yudao.module.ai.dal.dataobject.automation.AiAutomationDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.automation.AiAutomationLogDO;
import cn.iocoder.yudao.module.ai.dal.mysql.automation.AiAutomationLogMapper;
import cn.iocoder.yudao.module.ai.dal.mysql.automation.AiAutomationMapper;
import cn.iocoder.yudao.module.ai.enums.automation.AiAutomationLogStatusEnum;
import cn.iocoder.yudao.module.ai.framework.ai.config.YudaoAiProperties;
import jakarta.annotation.Resource;
import com.google.common.annotations.VisibleForTesting;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;
import java.time.LocalDateTime;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.ai.enums.ErrorCodeConstants.AUTOMATION_NOT_EXISTS;

/**
 * AI 定时任务执行记录 Service 实现类
 *
 * 归属按所属定时任务的用户判断：读取任务表，不依赖 {@link AiAutomationService}，避免与它循环依赖
 *
 * @author 芋道源码
 */
@Service
@Validated
public class AiAutomationLogServiceImpl implements AiAutomationLogService {

    /**
     * 执行中记录的过期余量：开始时间早于「执行超时 + 余量」仍是执行中的，视为没有回写（实例重启等原因）
     */
    private static final Duration STALE_MARGIN = Duration.ofMinutes(5);

    @Resource
    private AiAutomationLogMapper automationLogMapper;
    @Resource
    private AiAutomationMapper automationMapper;

    @Resource
    private YudaoAiProperties aiProperties;

    @Override
    public AiAutomationLogDO createAutomationLog(Long automationId, Integer triggerMode, LocalDateTime startTime) {
        AiAutomationLogDO automationLog = new AiAutomationLogDO().setAutomationId(automationId)
                .setTriggerMode(triggerMode).setStatus(AiAutomationLogStatusEnum.RUNNING.getStatus())
                .setStartTime(startTime);
        automationLogMapper.insert(automationLog);
        return automationLog;
    }

    @Override
    public boolean updateAutomationLogFinished(AiAutomationLogDO automationLog, AiAutomationLogDO updateObj) {
        LocalDateTime endTime = LocalDateTime.now();
        updateObj.setEndTime(endTime).setDurationMs(Duration.between(automationLog.getStartTime(), endTime).toMillis());
        return automationLogMapper.updateByIdAndStatus(automationLog.getId(), AiAutomationLogStatusEnum.RUNNING.getStatus(),
                updateObj) > 0;
    }

    @Override
    public void updateStaleAutomationLogListFailed(Long automationId, LocalDateTime now) {
        Duration staleDuration = getStaleDuration();
        AiAutomationLogDO updateObj = new AiAutomationLogDO().setStatus(AiAutomationLogStatusEnum.FAILED.getStatus())
                .setEndTime(now).setErrorMessage(StrUtil.format("执行超过 {} 分钟没有回写结果（可能是实例重启），已记为失败",
                        staleDuration.toMinutes()));
        LocalDateTime staleTime = now.minus(staleDuration);
        Integer runningStatus = AiAutomationLogStatusEnum.RUNNING.getStatus();
        if (automationId != null) {
            automationLogMapper.updateListByAutomationIdAndStatusAndStartTimeLe(automationId, runningStatus, staleTime, updateObj);
        } else {
            automationLogMapper.updateListByStatusAndStartTimeLe(runningStatus, staleTime, updateObj);
        }
    }

    @Override
    public void deleteAutomationLogListByAutomationId(Long automationId) {
        automationLogMapper.deleteListByAutomationId(automationId);
    }

    @Override
    public boolean isAutomationExecuting(Long automationId, LocalDateTime now) {
        return automationLogMapper.selectCountByAutomationIdAndStatusAndStartTimeGt(automationId,
                AiAutomationLogStatusEnum.RUNNING.getStatus(), now.minus(getStaleDuration())) > 0;
    }

    /**
     * 获得执行中记录的过期时长：执行超时 + 余量
     */
    private Duration getStaleDuration() {
        return Duration.ofMinutes(aiProperties.getAutomation().getExecuteTimeoutMinutes()).plus(STALE_MARGIN);
    }

    @Override
    public AiAutomationLogDO getAutomationLog(Long id) {
        return automationLogMapper.selectById(id);
    }

    @Override
    public AiAutomationLogDO getAutomationLog(Long id, Long userId) {
        AiAutomationLogDO automationLog = automationLogMapper.selectById(id);
        if (automationLog == null) {
            return null;
        }
        AiAutomationDO automation = automationMapper.selectById(automationLog.getAutomationId());
        return automation != null && ObjUtil.equal(automation.getUserId(), userId) ? automationLog : null;
    }

    @Override
    public PageResult<AiAutomationLogDO> getAutomationLogPage(AiAutomationLogPageReqVO pageReqVO, Long userId) {
        validateAutomationOwner(pageReqVO.getAutomationId(), userId);
        return automationLogMapper.selectPage(pageReqVO);
    }

    /**
     * 校验任务属于该用户：不存在、不属于时都按不存在处理，不暴露其他用户的任务
     */
    @VisibleForTesting
    void validateAutomationOwner(Long automationId, Long userId) {
        AiAutomationDO automation = automationId != null ? automationMapper.selectById(automationId) : null;
        if (automation == null || ObjUtil.notEqual(automation.getUserId(), userId)) {
            throw exception(AUTOMATION_NOT_EXISTS);
        }
    }

}
