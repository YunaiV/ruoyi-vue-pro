package cn.iocoder.yudao.module.ai1.service.automation.executor;

import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import cn.iocoder.yudao.module.ai1.dal.dataobject.automation.AiAutomationDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.automation.AiAutomationLogDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.workflow.AiWorkflowRunDO;
import cn.iocoder.yudao.module.ai1.dal.mysql.automation.AiAutomationMapper;
import cn.iocoder.yudao.module.ai1.enums.automation.AiAutomationLogStatusEnum;
import cn.iocoder.yudao.module.ai1.enums.automation.AiAutomationTargetTypeEnum;
import cn.iocoder.yudao.module.ai1.enums.workflow.AiWorkflowRunStatusEnum;
import cn.iocoder.yudao.module.ai1.service.automation.AiAutomationLogService;
import cn.iocoder.yudao.module.ai1.service.automation.AiAutomationServiceImpl;
import cn.iocoder.yudao.module.ai1.service.channel.AiChannelService;
import cn.iocoder.yudao.module.ai1.service.workflow.AiWorkflowRunService;
import com.google.common.annotations.VisibleForTesting;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Collections;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.AUTOMATION_INPUT_PAYLOAD_INVALID;

/**
 * AI 定时任务执行器：在任务所属租户下，以任务所属用户的身份异步执行一次
 *
 * 1. 工作流：正式运行线上版本，触发输入作为开始节点参数，等待运行结束；运行到人工确认节点时记为成功，不再等待
 * 2. Agent：交给 {@link AiAutomationAgentRunner} 新建会话、发送触发输入并等待本轮回复结束
 * 3. 回写执行记录，以及任务的最近一次执行状态；配置了通知渠道时推送结果，推送失败不改变执行状态，失败原因追加到摘要末尾
 * 4. 执行前、推送前确认执行记录仍是执行中：已被删除、被超时收尾时跳过，陈旧的执行不覆盖新的状态
 *
 * @author 芋道源码
 */
@Component
@Slf4j
public class AiAutomationExecutor {

    // TODO @AI：看看哪些要加到 ai properties 配置项里的；
    /**
     * 执行超时：工作流运行、Agent 回复超过该时长仍没有结束时停止，记为失败
     */
    public static final long TIMEOUT_MILLIS = Duration.ofMinutes(30).toMillis();
    /**
     * 执行中记录的过期余量：开始时间早于「超时 + 余量」仍是执行中的记录（实例重启等原因没有回写），不再阻止下一次执行
     */
    public static final long STALE_MARGIN_MILLIS = Duration.ofMinutes(5).toMillis();
    /**
     * 等待工作流运行结束时，查询运行状态的间隔
     */
    static final long POLL_INTERVAL_MS = 1000L;
    /**
     * 输出摘要、失败原因的最大字数
     */
    static final int SUMMARY_MAX_LENGTH = 2000;
    /**
     * Agent 会话标题的前缀：后接任务名称
     */
    static final String SESSION_TITLE_PREFIX = "定时任务 · ";
    /**
     * Agent 会话标题的最大长度：与会话自动生成的标题一致
     */
    static final int SESSION_TITLE_MAX_LENGTH = 50;

    // TODO @AI：不要直接调用 mapper；
    @Resource
    private AiAutomationMapper automationMapper;

    @Resource
    private AiAutomationLogService automationLogService;

    @Resource
    private AiWorkflowRunService workflowRunService;
    @Resource
    private AiChannelService channelService;

    // TODO @AI：为什么只有 agentrunner，没 workflowrunner？
    @Resource
    private AiAutomationAgentRunner agentRunner;

    /**
     * 异步执行一次定时任务
     *
     * @param tenantId 租户编号
     * @param logId    执行中的执行记录编号
     */
    @Async
    public void execute(Long tenantId, Long logId) {
        TenantUtils.execute(tenantId, () -> executeInTenant(logId));
    }

    /**
     * 在任务所属租户下执行一次：执行目标、推送通知、回写执行记录
     *
     * @param logId 执行中的执行记录编号
     */
    @VisibleForTesting
    public void executeInTenant(Long logId) {
        // 1.1 校验记录仍是执行中、任务仍存在：派发后被删除、被收尾时不再执行
        AiAutomationLogDO automationLog = automationLogService.getAutomationLog(logId);
        if (automationLog == null || isNotRunning(automationLog)) {
            log.warn("[executeInTenant][执行记录({}) 不存在或已不是执行中，跳过执行]", logId);
            return;
        }
        AiAutomationDO automation = automationMapper.selectById(automationLog.getAutomationId());
        if (automation == null) {
            log.warn("[executeInTenant][定时任务({}) 不存在，跳过执行记录({})]", automationLog.getAutomationId(), logId);
            return;
        }
        // 1.2 执行目标
        AiAutomationLogDO updateObj = new AiAutomationLogDO();
        try {
            if (AiAutomationTargetTypeEnum.isWorkflow(automation.getTargetType())) {
                executeWorkflow(automation, updateObj);
            } else {
                executeAgent(automation, updateObj);
            }
        } catch (Throwable e) {
            log.error("[executeInTenant][定时任务({}) 执行记录({}) 执行异常]", automation.getId(), logId, e);
            updateObj.setStatus(AiAutomationLogStatusEnum.FAILED.getStatus())
                    .setErrorMessage(StrUtil.maxLength(StrUtil.blankToDefault(e.getMessage(), e.getClass().getSimpleName()),
                            SUMMARY_MAX_LENGTH));
        }

        // 2. 推送通知：推送前确认记录仍是执行中，已被删除、收尾时不推送也不回写；推送失败只追加到摘要末尾
        AiAutomationLogDO currentLog = automationLogService.getAutomationLog(logId);
        if (currentLog == null || isNotRunning(currentLog)) {
            log.warn("[executeInTenant][定时任务({}) 的执行记录({}) 已不是执行中，跳过推送和回写]", automation.getId(), logId);
            return;
        }
        notifyChannel(automation, updateObj);

        // 3. 回写执行记录，以及任务的最近一次执行状态
        if (!updateAutomationLogFinished(automationLog, updateObj)) {
            log.warn("[executeInTenant][定时任务({}) 的执行记录({}) 已不是执行中，忽略回写]", automation.getId(), logId);
        }
    }

    /**
     * 回写执行结束：只更新仍是执行中的记录，记录已被删除、收尾时忽略；回写成功时更新任务的最近一次执行状态
     *
     * @param automationLog 执行中的执行记录
     * @param updateObj     执行结果
     * @return 是否回写
     */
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

    /**
     * 判断执行记录已不是执行中：已结束，或被超时收尾
     */
    private static boolean isNotRunning(AiAutomationLogDO automationLog) {
        return ObjUtil.notEqual(automationLog.getStatus(), AiAutomationLogStatusEnum.RUNNING.getStatus());
    }

    // ========== 工作流 ==========

    /**
     * 执行工作流目标：运行线上版本并等待结束，结果写入执行记录的更新对象
     */
    private void executeWorkflow(AiAutomationDO automation, AiAutomationLogDO updateObj) {
        // 1. 正式运行线上版本：触发输入作为开始节点参数
        Map<String, Object> inputs = AiAutomationServiceImpl.parseWorkflowInputs(automation.getInputPayload());
        if (inputs == null) {
            throw exception(AUTOMATION_INPUT_PAYLOAD_INVALID);
        }
        Long runId = workflowRunService.executeWorkflow(automation.getTargetId(), inputs, automation.getUserId());
        updateObj.setRefWorkflowRunId(runId);

        // 2. 等待运行结束：超时、被中断时停止这次运行
        long deadline = System.currentTimeMillis() + TIMEOUT_MILLIS;
        Integer status = workflowRunService.getWorkflowRunStatus(runId);
        while (AiWorkflowRunStatusEnum.isRunning(status)) {
            if (System.currentTimeMillis() >= deadline) {
                stopWorkflowRunQuietly(runId);
                updateObj.setStatus(AiAutomationLogStatusEnum.FAILED.getStatus()).setErrorMessage(StrUtil.format(
                        "工作流运行超过 {} 分钟没有结束，已停止（运行编号 {}）", Duration.ofMillis(TIMEOUT_MILLIS).toMinutes(), runId));
                return;
            }
            try {
                Thread.sleep(POLL_INTERVAL_MS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                stopWorkflowRunQuietly(runId);
                updateObj.setStatus(AiAutomationLogStatusEnum.FAILED.getStatus())
                        .setErrorMessage(StrUtil.format("执行被中断，工作流运行已停止（运行编号 {}）", runId));
                return;
            }
            status = workflowRunService.getWorkflowRunStatus(runId);
        }

        // 3. 按运行结果回填
        fillWorkflowResult(workflowRunService.validateWorkflowRunExists(runId), updateObj);
    }

    /**
     * 按工作流运行结果回填执行记录：成功时摘要为输出的 JSON；等待人工确认时记为成功
     */
    static void fillWorkflowResult(AiWorkflowRunDO run, AiAutomationLogDO updateObj) {
        if (AiWorkflowRunStatusEnum.SUCCESS.getStatus().equals(run.getStatus())) {
            updateObj.setStatus(AiAutomationLogStatusEnum.SUCCESS.getStatus()).setOutputSummary(StrUtil.maxLength(
                    JsonUtils.toJsonString(run.getOutputs() != null ? run.getOutputs() : Collections.emptyMap()), SUMMARY_MAX_LENGTH));
        } else if (AiWorkflowRunStatusEnum.WAITING.getStatus().equals(run.getStatus())) {
            updateObj.setStatus(AiAutomationLogStatusEnum.SUCCESS.getStatus())
                    .setOutputSummary(StrUtil.format("等待人工确认（运行编号 {}）", run.getId()));
        } else if (AiWorkflowRunStatusEnum.CANCELED.getStatus().equals(run.getStatus())) {
            updateObj.setStatus(AiAutomationLogStatusEnum.FAILED.getStatus())
                    .setErrorMessage(StrUtil.format("工作流运行已停止（运行编号 {}）", run.getId()));
        } else {
            updateObj.setStatus(AiAutomationLogStatusEnum.FAILED.getStatus()).setErrorMessage(StrUtil.maxLength(
                    StrUtil.format("工作流运行失败（运行编号 {}）：{}", run.getId(),
                            StrUtil.blankToDefault(run.getErrorMessage(), "未知原因")), SUMMARY_MAX_LENGTH));
        }
    }

    /**
     * 停止工作流运行；失败只记日志，不影响本次执行结果
     */
    private void stopWorkflowRunQuietly(Long runId) {
        try {
            workflowRunService.stopWorkflowRun(runId);
        } catch (Exception e) {
            log.warn("[stopWorkflowRunQuietly][停止工作流运行({}) 失败：{}]", runId, e.getMessage());
        }
    }

    // ========== Agent ==========

    /**
     * 执行 Agent 目标：新建会话发送触发输入并等待回复结束，结果写入执行记录的更新对象
     */
    private void executeAgent(AiAutomationDO automation, AiAutomationLogDO updateObj) {
        String title = StrUtil.sub(SESSION_TITLE_PREFIX + automation.getName(), 0, SESSION_TITLE_MAX_LENGTH);
        AiAutomationAgentRunner.Result result = agentRunner.run(automation.getTargetId(), automation.getUserId(),
                title, automation.getInputPayload(), TIMEOUT_MILLIS);
        updateObj.setRefSessionId(result.sessionId())
                .setStatus(result.success() ? AiAutomationLogStatusEnum.SUCCESS.getStatus() : AiAutomationLogStatusEnum.FAILED.getStatus())
                .setOutputSummary(StrUtil.maxLength(StrUtil.emptyToNull(result.text()), SUMMARY_MAX_LENGTH))
                .setErrorMessage(result.success() ? null : StrUtil.maxLength(
                        StrUtil.blankToDefault(result.errorMessage(), "未知原因"), SUMMARY_MAX_LENGTH));
    }

    // ========== 通知 ==========

    /**
     * 推送「任务名 + 状态 + 摘要」到通知渠道；推送失败不改变执行状态，失败原因追加到摘要末尾
     */
    private void notifyChannel(AiAutomationDO automation, AiAutomationLogDO updateObj) {
        if (automation.getNotifyChannelId() == null) {
            return;
        }
        AiAutomationLogStatusEnum status = AiAutomationLogStatusEnum.valueOf(updateObj.getStatus());
        String title = StrUtil.format("定时任务「{}」执行{}", automation.getName(), status != null ? status.getName() : "结束");
        String content = AiAutomationLogStatusEnum.SUCCESS == status
                ? StrUtil.blankToDefault(updateObj.getOutputSummary(), "（没有输出）")
                : StrUtil.blankToDefault(updateObj.getErrorMessage(), "未知原因");
        try {
            channelService.sendChannelMessage(automation.getNotifyChannelId(), automation.getUserId(), title, content);
        } catch (Exception e) {
            log.warn("[notifyChannel][定时任务({}) 推送到渠道({}) 失败：{}]", automation.getId(),
                    automation.getNotifyChannelId(), e.getMessage());
            String notice = "通知推送失败：" + StrUtil.blankToDefault(e.getMessage(), e.getClass().getSimpleName());
            updateObj.setOutputSummary(StrUtil.isEmpty(updateObj.getOutputSummary()) ? notice
                    : updateObj.getOutputSummary() + "\n\n" + notice);
        }
    }

}
