package cn.iocoder.yudao.module.ai1.service.automation.executor;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.ai1.dal.dataobject.workflow.AiWorkflowRunDO;
import cn.iocoder.yudao.module.ai1.enums.workflow.AiWorkflowRunStatusEnum;
import cn.iocoder.yudao.module.ai1.service.workflow.AiWorkflowRunService;
import jakarta.annotation.Resource;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Collections;
import java.util.Map;

/**
 * AI 定时任务的工作流执行器：以任务所属用户的身份正式运行工作流的线上版本，等待运行结束
 *
 * 1. 运行走 {@link AiWorkflowRunService#executeWorkflow(Long, Map, Long)}：与页面正式运行同一套校验与执行
 * 2. 运行到人工确认节点时记为成功，不再等待确认结果
 * 3. 运行超时、被中断时停止这次运行，记为失败
 *
 * @author 芋道源码
 */
@Component
@Slf4j
public class AiAutomationWorkflowRunner {

    /**
     * 等待运行结束时，查询运行状态的间隔
     */
    static final long POLL_INTERVAL_MS = 1000L;

    @Resource
    private AiWorkflowRunService workflowRunService;

    /**
     * 正式运行工作流的线上版本，等待运行结束
     *
     * @param workflowId    工作流编号
     * @param userId        用户编号：以该用户的身份运行
     * @param inputs        开始节点参数
     * @param timeoutMillis 等待运行结束的超时，单位：毫秒
     * @return 执行结果；不抛出业务异常
     */
    public Result run(Long workflowId, Long userId, Map<String, Object> inputs, long timeoutMillis) {
        // 1. 正式运行线上版本
        Long runId;
        try {
            runId = workflowRunService.executeWorkflow(workflowId, inputs, userId);
        } catch (ServiceException e) {
            return Result.fail(null, e.getMessage());
        }

        // 2. 等待运行结束：超时、被中断时停止这次运行
        long deadline = System.currentTimeMillis() + timeoutMillis;
        Integer status = workflowRunService.getWorkflowRunStatus(runId);
        while (AiWorkflowRunStatusEnum.isRunning(status)) {
            if (System.currentTimeMillis() >= deadline) {
                stopQuietly(runId);
                return Result.fail(runId, StrUtil.format("工作流运行超过 {} 分钟没有结束，已停止（运行编号 {}）",
                        Duration.ofMillis(timeoutMillis).toMinutes(), runId));
            }
            try {
                Thread.sleep(POLL_INTERVAL_MS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                stopQuietly(runId);
                return Result.fail(runId, StrUtil.format("执行被中断，工作流运行已停止（运行编号 {}）", runId));
            }
            status = workflowRunService.getWorkflowRunStatus(runId);
        }

        // 3. 按运行结果返回
        try {
            return buildResult(workflowRunService.validateWorkflowRunExists(runId));
        } catch (ServiceException e) {
            return Result.fail(runId, e.getMessage());
        }
    }

    /**
     * 按工作流运行的最终状态构建执行结果：成功时文本为输出的 JSON；等待人工确认时记为成功
     *
     * @param run 工作流运行
     * @return 执行结果
     */
    static Result buildResult(AiWorkflowRunDO run) {
        if (AiWorkflowRunStatusEnum.SUCCESS.getStatus().equals(run.getStatus())) {
            return new Result(run.getId(), true,
                    JsonUtils.toJsonString(run.getOutputs() != null ? run.getOutputs() : Collections.emptyMap()), null);
        }
        if (AiWorkflowRunStatusEnum.WAITING.getStatus().equals(run.getStatus())) {
            return new Result(run.getId(), true, StrUtil.format("等待人工确认（运行编号 {}）", run.getId()), null);
        }
        if (AiWorkflowRunStatusEnum.CANCELED.getStatus().equals(run.getStatus())) {
            return Result.fail(run.getId(), StrUtil.format("工作流运行已停止（运行编号 {}）", run.getId()));
        }
        return Result.fail(run.getId(), StrUtil.format("工作流运行失败（运行编号 {}）：{}", run.getId(),
                StrUtil.blankToDefault(run.getErrorMessage(), "未知原因")));
    }

    /**
     * 停止工作流运行；失败只记日志，不影响本次执行结果
     *
     * @param runId 工作流运行编号
     */
    private void stopQuietly(Long runId) {
        try {
            workflowRunService.stopWorkflowRun(runId);
        } catch (Exception e) {
            log.warn("[stopQuietly][停止工作流运行({}) 失败：{}]", runId, e.getMessage());
        }
    }

    /**
     * 工作流执行结果
     */
    @Data
    @AllArgsConstructor
    public static class Result {

        /**
         * 工作流运行编号；运行没有启动成功时为空
         */
        private Long runId;
        /**
         * 是否成功：运行成功，或运行到人工确认节点
         */
        private boolean success;
        /**
         * 结果文本：成功时为输出的 JSON，等待人工确认时为提示；失败时为空
         */
        private String text;
        /**
         * 失败原因，成功时为空
         */
        private String errorMessage;

        public static Result fail(Long runId, String errorMessage) {
            return new Result(runId, false, null, errorMessage);
        }

    }

}
