package cn.iocoder.yudao.module.ai1.service.automation.executor;

import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import cn.iocoder.yudao.module.ai1.dal.dataobject.automation.AiAutomationDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.automation.AiAutomationLogDO;
import cn.iocoder.yudao.module.ai1.enums.automation.AiAutomationLogStatusEnum;
import cn.iocoder.yudao.module.ai1.enums.automation.AiAutomationTargetTypeEnum;
import cn.iocoder.yudao.module.ai1.framework.ai.config.YudaoAiProperties;
import cn.iocoder.yudao.module.ai1.service.automation.AiAutomationLogService;
import cn.iocoder.yudao.module.ai1.service.automation.AiAutomationService;
import cn.iocoder.yudao.module.ai1.service.automation.AiAutomationServiceImpl;
import cn.iocoder.yudao.module.ai1.service.channel.AiChannelService;
import com.google.common.annotations.VisibleForTesting;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Lazy;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.TimeUnit;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.AUTOMATION_INPUT_PAYLOAD_INVALID;

/**
 * AI 定时任务执行器：在任务所属租户下，以任务所属用户的身份异步执行一次
 *
 * 1. 工作流：交给 {@link AiAutomationWorkflowRunner} 正式运行线上版本，触发输入作为开始节点参数，等待运行结束
 * 2. Agent：交给 {@link AiAutomationAgentRunner} 新建会话、发送触发输入并等待本轮回复结束
 * 3. 回写执行记录，以及任务的最近一次执行状态；配置了通知渠道时推送结果，推送失败不改变执行状态，失败原因追加到摘要末尾
 * 4. 执行前、推送前确认执行记录仍是执行中：已被删除、被超时收尾时跳过，陈旧的执行不覆盖新的状态
 *
 * 执行超时见 {@link YudaoAiProperties.Automation#getExecuteTimeoutMinutes()}
 *
 * @author 芋道源码
 */
@Component
@Slf4j
public class AiAutomationExecutor {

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

    @Resource
    @Lazy // 延迟加载，避免循环依赖：定时任务派发执行时依赖本类
    private AiAutomationService automationService;
    @Resource
    private AiAutomationLogService automationLogService;
    @Resource
    private AiChannelService channelService;

    @Resource
    private AiAutomationWorkflowRunner workflowRunner;
    @Resource
    private AiAutomationAgentRunner agentRunner;

    @Resource
    private YudaoAiProperties aiProperties;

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
        AiAutomationDO automation = automationService.getAutomation(automationLog.getAutomationId());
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
        if (!automationService.updateAutomationLogFinished(automationLog, updateObj)) {
            log.warn("[executeInTenant][定时任务({}) 的执行记录({}) 已不是执行中，忽略回写]", automation.getId(), logId);
        }
    }

    /**
     * 判断执行记录已不是执行中：已结束，或被超时收尾
     */
    private static boolean isNotRunning(AiAutomationLogDO automationLog) {
        return ObjUtil.notEqual(automationLog.getStatus(), AiAutomationLogStatusEnum.RUNNING.getStatus());
    }

    /**
     * 获得执行超时，单位：毫秒
     */
    private long getTimeoutMillis() {
        return TimeUnit.MINUTES.toMillis(aiProperties.getAutomation().getExecuteTimeoutMinutes());
    }

    /**
     * 按执行结果回填执行记录的状态、摘要、失败原因：摘要、失败原因超出最大字数时截断
     *
     * @param updateObj    执行记录的更新对象
     * @param success      是否成功
     * @param text         结果文本，可为空
     * @param errorMessage 失败原因，成功时忽略
     */
    private static void fillResult(AiAutomationLogDO updateObj, boolean success, String text, String errorMessage) {
        updateObj.setStatus(success ? AiAutomationLogStatusEnum.SUCCESS.getStatus() : AiAutomationLogStatusEnum.FAILED.getStatus())
                .setOutputSummary(StrUtil.maxLength(StrUtil.emptyToNull(text), SUMMARY_MAX_LENGTH))
                .setErrorMessage(success ? null : StrUtil.maxLength(
                        StrUtil.blankToDefault(errorMessage, "未知原因"), SUMMARY_MAX_LENGTH));
    }

    // ========== 工作流 ==========

    /**
     * 执行工作流目标：触发输入作为开始节点参数，运行并等待结束，结果写入执行记录的更新对象
     */
    private void executeWorkflow(AiAutomationDO automation, AiAutomationLogDO updateObj) {
        Map<String, Object> inputs = AiAutomationServiceImpl.parseWorkflowInputs(automation.getInputPayload());
        if (inputs == null) {
            throw exception(AUTOMATION_INPUT_PAYLOAD_INVALID);
        }
        AiAutomationWorkflowRunner.Result result = workflowRunner.run(automation.getTargetId(), automation.getUserId(),
                inputs, getTimeoutMillis());
        updateObj.setRefWorkflowRunId(result.getRunId());
        fillResult(updateObj, result.isSuccess(), result.getText(), result.getErrorMessage());
    }

    // ========== Agent ==========

    /**
     * 执行 Agent 目标：新建会话发送触发输入并等待回复结束，结果写入执行记录的更新对象
     */
    private void executeAgent(AiAutomationDO automation, AiAutomationLogDO updateObj) {
        String title = StrUtil.sub(SESSION_TITLE_PREFIX + automation.getName(), 0, SESSION_TITLE_MAX_LENGTH);
        AiAutomationAgentRunner.Result result = agentRunner.run(automation.getTargetId(), automation.getUserId(),
                title, automation.getInputPayload(), getTimeoutMillis());
        updateObj.setRefSessionId(result.getSessionId());
        fillResult(updateObj, result.isSuccess(), result.getText(), result.getErrorMessage());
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
