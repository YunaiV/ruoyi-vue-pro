package cn.iocoder.yudao.module.ai1.service.automation;

import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.extra.spring.SpringUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.quartz.core.util.CronUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.ai1.controller.admin.automation.vo.AiAutomationPageReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.automation.vo.AiAutomationSaveReqVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.automation.AiAutomationDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.automation.AiAutomationLogDO;
import cn.iocoder.yudao.module.ai1.dal.mysql.automation.AiAutomationMapper;
import cn.iocoder.yudao.module.ai1.enums.automation.AiAutomationLogStatusEnum;
import cn.iocoder.yudao.module.ai1.enums.automation.AiAutomationTargetTypeEnum;
import cn.iocoder.yudao.module.ai1.enums.automation.AiAutomationTriggerModeEnum;
import cn.iocoder.yudao.module.ai1.framework.ai.config.YudaoAiProperties;
import cn.iocoder.yudao.module.ai1.service.agent.AiAgentService;
import cn.iocoder.yudao.module.ai1.service.automation.executor.AiAutomationExecutor;
import cn.iocoder.yudao.module.ai1.service.channel.AiChannelService;
import cn.iocoder.yudao.module.ai1.service.workflow.AiWorkflowService;
import com.google.common.annotations.VisibleForTesting;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.*;

/**
 * AI 定时任务 Service 实现类
 *
 * 1. 任务属于创建它的用户，以该用户的身份执行；只能操作自己的任务
 * 2. 执行由 {@link AiAutomationExecutor} 异步完成；同一任务同时只执行一次：手动执行时报错，定时触发时跳过。
 *    写入执行记录前在短事务内锁定任务，提交后再派发
 * 3. 被定时任务使用的 Agent、工作流禁止删除，与「工作流已被 Agent 挂载」一致
 *
 * 定时触发的补偿窗口见 {@link YudaoAiProperties.Automation#getMisfireWindowMinutes()}
 *
 * @author 芋道源码
 */
@Service
@Validated
@Slf4j
public class AiAutomationServiceImpl implements AiAutomationService {

    @Resource
    private AiAutomationMapper automationMapper;

    @Resource
    private AiAutomationLogService automationLogService;

    @Resource
    private AiAgentService agentService;
    @Resource
    private AiWorkflowService workflowService;
    @Resource
    private AiChannelService channelService;

    @Resource
    private AiAutomationExecutor automationExecutor;

    @Resource
    private YudaoAiProperties aiProperties;

    // ========== 我的：增删改查、启停、执行 ==========

    @Override
    public Long createAutomation(AiAutomationSaveReqVO createReqVO, Long userId) {
        // 1. 校验
        validateAutomationForCreateOrUpdate(createReqVO, userId);

        // 2. 插入
        AiAutomationDO automation = buildAutomation(createReqVO).setUserId(userId);
        automationMapper.insert(automation);
        return automation.getId();
    }

    @Override
    public void updateAutomation(AiAutomationSaveReqVO updateReqVO, Long userId) {
        // 1. 校验
        validateAutomationOwner(updateReqVO.getId(), userId);
        validateAutomationForCreateOrUpdate(updateReqVO, userId);

        // 2. 更新：描述、触发输入、通知渠道允许置空
        automationMapper.updateForSave(buildAutomation(updateReqVO).setId(updateReqVO.getId()));
    }

    @Override
    public void updateAutomationStatus(Long id, Integer status, Long userId) {
        // 1. 校验
        validateAutomationOwner(id, userId);

        // 2. 更新状态
        automationMapper.updateById(new AiAutomationDO().setId(id).setStatus(status));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteAutomation(Long id, Long userId) {
        // 1. 校验
        validateAutomationOwner(id, userId);

        // 2. 删除任务与执行记录；执行中的记录由执行线程回写时忽略
        automationMapper.deleteById(id);
        automationLogService.deleteAutomationLogListByAutomationId(id);
    }

    /**
     * 校验定时任务存在
     */
    @VisibleForTesting
    AiAutomationDO validateAutomationExists(Long id) {
        AiAutomationDO automation = id != null ? automationMapper.selectById(id) : null;
        if (automation == null) {
            throw exception(AUTOMATION_NOT_EXISTS);
        }
        return automation;
    }

    /**
     * 校验任务属于该用户：不属于时按不存在处理，不暴露其他用户的任务
     */
    @VisibleForTesting
    AiAutomationDO validateAutomationOwner(Long id, Long userId) {
        AiAutomationDO automation = validateAutomationExists(id);
        if (ObjUtil.notEqual(automation.getUserId(), userId)) {
            throw exception(AUTOMATION_NOT_EXISTS);
        }
        return automation;
    }

    /**
     * 校验保存内容：Cron 合法；目标是自己可用的 Agent、已发布工作流；触发输入；通知渠道是自己已启用的
     */
    @VisibleForTesting
    void validateAutomationForCreateOrUpdate(AiAutomationSaveReqVO reqVO, Long userId) {
        // 1. Cron 表达式
        if (!CronUtils.isValid(reqVO.getCronExpression())) {
            throw exception(AUTOMATION_CRON_INVALID);
        }
        // 2. 目标与触发输入：Agent 需要消息文本；工作流需要 JSON 对象，可为空
        if (AiAutomationTargetTypeEnum.isAgent(reqVO.getTargetType())) {
            agentService.validateAgentUsable(reqVO.getTargetId(), userId);
            if (StrUtil.isBlank(reqVO.getInputPayload())) {
                throw exception(AUTOMATION_AGENT_INPUT_EMPTY);
            }
        } else {
            workflowService.validateWorkflowUsable(reqVO.getTargetId(), userId);
            if (StrUtil.isNotBlank(reqVO.getInputPayload()) && parseWorkflowInputs(reqVO.getInputPayload()) == null) {
                throw exception(AUTOMATION_INPUT_PAYLOAD_INVALID);
            }
        }
        // 3. 通知渠道
        if (reqVO.getNotifyChannelId() != null) {
            channelService.validateChannelUsable(reqVO.getNotifyChannelId(), userId);
        }
    }

    /**
     * 把保存请求转换成定时任务：Cron 去掉首尾空白，描述、触发输入为空时置空
     */
    private static AiAutomationDO buildAutomation(AiAutomationSaveReqVO reqVO) {
        return new AiAutomationDO().setName(reqVO.getName()).setDescription(StrUtil.emptyToNull(reqVO.getDescription()))
                .setCronExpression(reqVO.getCronExpression().trim()).setTargetType(reqVO.getTargetType())
                .setTargetId(reqVO.getTargetId()).setInputPayload(StrUtil.emptyToNull(StrUtil.trim(reqVO.getInputPayload())))
                .setNotifyChannelId(reqVO.getNotifyChannelId()).setStatus(reqVO.getStatus());
    }

    /**
     * 解析工作流的触发输入
     *
     * @param inputPayload 触发输入
     * @return 开始节点参数；为空时返回空 Map，不是 JSON 对象时返回 null
     */
    @SuppressWarnings("unchecked")
    public static Map<String, Object> parseWorkflowInputs(String inputPayload) {
        if (StrUtil.isBlank(inputPayload)) {
            return new LinkedHashMap<>();
        }
        if (!JsonUtils.isJsonObject(inputPayload)) {
            return null;
        }
        try {
            return JsonUtils.parseObject(inputPayload, Map.class);
        } catch (Exception e) {
            return null;
        }
    }

    @Override
    public AiAutomationDO getAutomation(Long id) {
        return automationMapper.selectById(id);
    }

    @Override
    public PageResult<AiAutomationDO> getAutomationPage(AiAutomationPageReqVO pageReqVO) {
        return automationMapper.selectPage(pageReqVO);
    }

    @Override
    public Long executeAutomation(Long id, Long userId) {
        // 1. 短事务内锁定任务，写入执行记录
        AiAutomationLogDO automationLog = getSelf().createManualAutomationLog(id, userId);

        // 2. 提交后异步执行
        dispatchAutomation(automationLog);
        return automationLog.getId();
    }

    /**
     * 写入手动执行的执行记录：锁定任务，与同一任务的定时触发、其它手动执行串行，同一任务同时只执行一次
     *
     * @param id     编号
     * @param userId 用户编号
     * @return 执行中的执行记录
     */
    @Transactional(rollbackFor = Exception.class)
    public AiAutomationLogDO createManualAutomationLog(Long id, Long userId) {
        // 1.1 锁定任务，校验归属
        AiAutomationDO automation = lockAutomation(id);
        if (automation == null || ObjUtil.notEqual(automation.getUserId(), userId)) {
            throw exception(AUTOMATION_NOT_EXISTS);
        }
        // 1.2 校验没有执行中的记录：超时仍没有回写的先收尾
        LocalDateTime now = LocalDateTime.now().withNano(0);
        automationLogService.updateStaleAutomationLogListFailed(id, now);
        if (automationLogService.isAutomationExecuting(id, now)) {
            throw exception(AUTOMATION_EXECUTING);
        }

        // 2. 写入执行记录
        return createAutomationLog(id, AiAutomationTriggerModeEnum.MANUAL.getMode(), now);
    }

    /**
     * 锁定定时任务：同一任务的手动执行、定时触发在事务内串行
     */
    private AiAutomationDO lockAutomation(Long id) {
        return id != null ? automationMapper.selectOneForUpdate(AiAutomationDO::getId, id) : null;
    }

    /**
     * 记录任务的最近一次执行时间，写入执行中的记录
     *
     * @param automationId 定时任务编号
     * @param triggerMode  触发方式
     * @param startTime    开始时间
     * @return 执行中的执行记录
     */
    private AiAutomationLogDO createAutomationLog(Long automationId, Integer triggerMode, LocalDateTime startTime) {
        // 1. 记录任务的最近一次执行时间
        automationMapper.updateById(new AiAutomationDO().setId(automationId).setLastExecuteTime(startTime));

        // 2. 写入执行中的记录
        return automationLogService.createAutomationLog(automationId, triggerMode, startTime);
    }

    /**
     * 事务提交后，把执行中的记录交给执行器异步执行；线程池拒绝时把记录收尾为失败
     */
    private void dispatchAutomation(AiAutomationLogDO automationLog) {
        try {
            automationExecutor.execute(TenantContextHolder.getTenantId(), automationLog.getId());
        } catch (TaskRejectedException e) {
            log.error("[dispatchAutomation][定时任务({}) 的执行记录({}) 派发被拒绝]", automationLog.getAutomationId(),
                    automationLog.getId(), e);
            updateAutomationLogFinished(automationLog, new AiAutomationLogDO()
                    .setStatus(AiAutomationLogStatusEnum.FAILED.getStatus()).setErrorMessage("执行线程繁忙，本次没有执行，请稍后重试"));
        }
    }

    // ========== 调度 ==========

    @Override
    public int triggerDueAutomations() {
        LocalDateTime now = LocalDateTime.now().withNano(0);
        // 1. 收尾超时仍没有回写的执行中记录：Job 按租户执行，只处理当前租户
        automationLogService.updateStaleAutomationLogListFailed(null, now);

        // 2. 逐个触发到点的任务
        int count = 0;
        List<AiAutomationDO> automations = automationMapper.selectListByStatus(CommonStatusEnum.ENABLE.getStatus());
        for (AiAutomationDO automation : automations) {
            try {
                if (triggerAutomationIfDue(automation, now)) {
                    count++;
                }
            } catch (Exception e) {
                log.error("[triggerDueAutomations][定时任务({}) 触发失败]", automation.getId(), e);
            }
        }
        return count;
    }

    /**
     * 到点时触发一次：先按扫描时读取的任务预判，到点时再锁定任务复核
     *
     * @param automation 扫描时读取的定时任务
     * @param now        当前时间
     * @return 是否触发
     */
    boolean triggerAutomationIfDue(AiAutomationDO automation, LocalDateTime now) {
        // 1.1 预判是否到点：没到点时不加锁
        if (!isAutomationDue(automation, now)) {
            return false;
        }
        // 1.2 短事务内锁定任务、复核，写入执行记录
        AiAutomationLogDO automationLog = getSelf().createCronAutomationLog(automation.getId(),
                automation.getLastExecuteTime(), now);
        if (automationLog == null) {
            return false;
        }

        // 2. 提交后异步执行
        dispatchAutomation(automationLog);
        return true;
    }

    /**
     * 写入定时触发的执行记录：锁定任务后按当前配置复核仍启用、已到点；上一次还在执行时跳过，不记录执行时间
     *
     * @param id                  编号
     * @param scanLastExecuteTime 扫描时读取的最近一次执行时间，可为空
     * @param now                 当前时间
     * @return 执行中的执行记录；没有触发时返回 null
     */
    @Transactional(rollbackFor = Exception.class)
    public AiAutomationLogDO createCronAutomationLog(Long id, LocalDateTime scanLastExecuteTime, LocalDateTime now) {
        // 1.1 锁定任务：扫描后最近一次执行时间已变化（其它实例触发、手动执行），交给下一轮按新值重新判断
        AiAutomationDO automation = lockAutomation(id);
        if (automation == null || ObjUtil.notEqual(automation.getLastExecuteTime(), scanLastExecuteTime)) {
            return null;
        }
        // 1.2 按当前配置复核：仍启用且已到点
        if (!CommonStatusEnum.isEnable(automation.getStatus()) || !isAutomationDue(automation, now)) {
            return null;
        }
        // 1.3 上一次还在执行时跳过本次：超时仍没有回写的先收尾
        automationLogService.updateStaleAutomationLogListFailed(id, now);
        if (automationLogService.isAutomationExecuting(id, now)) {
            log.warn("[createCronAutomationLog][定时任务({}) 上一次还在执行，跳过本次触发]", id);
            return null;
        }

        // 2. 写入执行记录
        return createAutomationLog(id, AiAutomationTriggerModeEnum.CRON.getMode(), now);
    }

    /**
     * 判断是否到点：Cron 在 (起点, now] 内有触发点；起点为最近一次执行时间（没有时为创建时间），且不早于补偿窗口
     */
    private boolean isAutomationDue(AiAutomationDO automation, LocalDateTime now) {
        LocalDateTime nextTime = CronUtils.getNextTime(automation.getCronExpression(), getTriggerBaseTime(automation, now));
        return nextTime != null && !nextTime.isAfter(now);
    }

    /**
     * 获得计算下一次触发时间的基准时间：最近一次执行时间，没有时取创建时间；
     * 早于错过触发的补偿窗口时取窗口起点，避免停机后补跑过多次
     */
    private LocalDateTime getTriggerBaseTime(AiAutomationDO automation, LocalDateTime now) {
        LocalDateTime baseTime = ObjUtil.defaultIfNull(automation.getLastExecuteTime(), automation.getCreateTime());
        LocalDateTime minBaseTime = now.minusMinutes(aiProperties.getAutomation().getMisfireWindowMinutes());
        return baseTime == null || baseTime.isBefore(minBaseTime) ? minBaseTime : baseTime;
    }

    @Override
    public boolean updateAutomationLogFinished(AiAutomationLogDO automationLog, AiAutomationLogDO updateObj) {
        // 1. 回写执行记录
        if (!automationLogService.updateAutomationLogFinished(automationLog, updateObj)) {
            return false;
        }
        // 2. 回写任务的最近一次执行状态
        automationMapper.updateById(new AiAutomationDO().setId(automationLog.getAutomationId())
                .setLastExecuteStatus(updateObj.getStatus()));
        return true;
    }

    // ========== 引用校验：删除 Agent、工作流时使用 ==========

    @Override
    public void validateAgentNotUsed(Long agentId) {
        AiAutomationDO automation = automationMapper.selectFirstByTargetTypeAndTargetId(
                AiAutomationTargetTypeEnum.AGENT.getType(), agentId);
        if (automation != null) {
            throw exception(AUTOMATION_AGENT_USED);
        }
    }

    @Override
    public void validateWorkflowNotUsed(Long workflowId) {
        AiAutomationDO automation = automationMapper.selectFirstByTargetTypeAndTargetId(
                AiAutomationTargetTypeEnum.WORKFLOW.getType(), workflowId);
        if (automation != null) {
            throw exception(AUTOMATION_WORKFLOW_USED);
        }
    }

    /**
     * 获得自身的代理对象，解决 AOP 生效问题
     *
     * @return 自己
     */
    private AiAutomationServiceImpl getSelf() {
        return SpringUtil.getBean(getClass());
    }

}
