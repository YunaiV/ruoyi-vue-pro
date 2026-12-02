package cn.iocoder.yudao.module.ai1.service.workflow;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.ai1.controller.admin.workflow.vo.run.AiWorkflowRunPageReqVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.workflow.AiWorkflowDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.workflow.AiWorkflowNodeRunDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.workflow.AiWorkflowRunDO;
import cn.iocoder.yudao.module.ai1.dal.mysql.workflow.AiWorkflowMapper;
import cn.iocoder.yudao.module.ai1.dal.mysql.workflow.AiWorkflowNodeRunMapper;
import cn.iocoder.yudao.module.ai1.dal.mysql.workflow.AiWorkflowRunMapper;
import cn.iocoder.yudao.module.ai1.enums.workflow.AiWorkflowRunStatusEnum;
import cn.iocoder.yudao.module.ai1.service.workflow.engine.AiWorkflowRunExecutor;
import cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowRunGraph;
import cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowRunGraphValidator;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.RejectedExecutionException;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.*;

/**
 * AI 工作流运行 Service 实现类
 *
 * 调试、运行同步只做：校验工作流 → 校验入参大小 → 完整校验图 → 插入运行（运行中，冗余保存本次使用的图）→ 提交到运行线程，然后立即返回运行编号；
 * 图校验不通过时不插入运行。执行过程见 {@link AiWorkflowRunExecutor}
 *
 * @author 芋道源码
 */
@Service
@Slf4j
public class AiWorkflowRunServiceImpl implements AiWorkflowRunService {

    /**
     * 调用参数的最大字节数（UTF-8 JSON）
     */
    // TODO @AI：是不是不校验噢；
    private static final int INPUT_MAX_BYTES = 64 * 1024;

    // TODO @AI：只允许调用自己的；！
    @Resource
    private AiWorkflowMapper workflowMapper;
    @Resource
    private AiWorkflowRunMapper workflowRunMapper;
    @Resource
    private AiWorkflowNodeRunMapper workflowNodeRunMapper;

    @Resource
    private AiWorkflowRunExecutor workflowRunExecutor;

    // TODO @AI：方法内注释；
    @Override
    public Long debugWorkflow(Long workflowId, String graph, Map<String, Object> inputs, Long userId) {
        validateWorkflowRunnable(workflowId);
        return createRun(workflowId, graph, inputs, userId);
    }

    // TODO @AI：方法内注释；
    @Override
    public Long executeWorkflow(Long workflowId, Map<String, Object> inputs, Long userId) {
        AiWorkflowDO workflow = validateWorkflowRunnable(workflowId);
        return createRun(workflowId, workflow.getGraph(), inputs, userId);
    }

    // TODO @AI：方法内注释；方法注释；
    private AiWorkflowDO validateWorkflowRunnable(Long workflowId) {
        AiWorkflowDO workflow = workflowMapper.selectById(workflowId);
        if (workflow == null) {
            throw exception(WORKFLOW_NOT_EXISTS);
        }
        if (CommonStatusEnum.isDisable(workflow.getStatus())) {
            throw exception(WORKFLOW_DISABLED);
        }
        return workflow;
    }

    // TODO @AI：方法内注释；方法注释；
    private Long createRun(Long workflowId, String graph, Map<String, Object> inputs, Long userId) {
        // 1.1 校验入参大小
        Map<String, Object> input = inputs != null ? new LinkedHashMap<>(inputs) : new LinkedHashMap<>();
        if (JsonUtils.toJsonString(input).getBytes(StandardCharsets.UTF_8).length > INPUT_MAX_BYTES) {
            throw exception(WORKFLOW_RUN_INPUT_TOO_LARGE, INPUT_MAX_BYTES / 1024);
        }
        // 1.2 完整校验图：不通过时不插入运行，只返回第一处错误，完整列表由校验接口返回
        AiWorkflowRunGraph runGraph = validateGraph(graph);

        // 2. 插入运行：冗余保存本次运行使用的图
        AiWorkflowRunDO run = new AiWorkflowRunDO().setWorkflowId(workflowId).setGraph(graph)
                .setStatus(AiWorkflowRunStatusEnum.RUNNING.getStatus()).setUserId(userId).setInputs(input)
                .setStartTime(LocalDateTime.now());
        // 租户拦截器只改写插入 SQL，不回填 DO；运行线程按 run.tenantId 恢复租户上下文，所以这里显式取当前请求的租户
        run.setTenantId(TenantContextHolder.getRequiredTenantId());
        workflowRunMapper.insert(run);

        // 3. 提交到运行线程：配置了并发上限时排队等待；当前无法接受（例如服务关闭中）时运行改为失败
        try {
            workflowRunExecutor.submit(run, runGraph);
        } catch (RejectedExecutionException ex) {
            ServiceException serviceException = exception(WORKFLOW_EXECUTE_FAIL, "当前无法接受新的运行，请稍后再试");
            LocalDateTime now = LocalDateTime.now();
            workflowRunMapper.updateByIdAndStatus(run.getId(), AiWorkflowRunStatusEnum.RUNNING.getStatus(),
                    new AiWorkflowRunDO().setStatus(AiWorkflowRunStatusEnum.FAILED.getStatus())
                            .setErrorMessage(serviceException.getMessage()).setEndTime(now)
                            .setDuration(Duration.between(run.getStartTime(), now).toMillis()));
            throw serviceException;
        }
        return run.getId();
    }

    // TODO @AI：方法内注释；方法注释；
    private static AiWorkflowRunGraph validateGraph(String graph) {
        AiWorkflowRunGraphValidator.Result result = AiWorkflowRunGraphValidator.validate(graph);
        if (CollUtil.isNotEmpty(result.errors())) {
            throw exception(WORKFLOW_GRAPH_INVALID, result.errors().get(0).message());
        }
        return result.graph();
    }

    @Override
    public void stopWorkflowRun(Long id) {
        // 1. 条件更新为已取消：运行结束与停止先到者生效
        AiWorkflowRunDO run = validateWorkflowRunExists(id);
        if (!AiWorkflowRunStatusEnum.isRunning(run.getStatus())) {
            throw exception(WORKFLOW_RUN_NOT_RUNNING);
        }
        LocalDateTime now = LocalDateTime.now();
        // TODO @AI：是不是单独 updateObj 之后，再 update；
        int updated = workflowRunMapper.updateByIdAndStatus(id, AiWorkflowRunStatusEnum.RUNNING.getStatus(),
                new AiWorkflowRunDO().setStatus(AiWorkflowRunStatusEnum.CANCELED.getStatus())
                        .setErrorMessage(AiWorkflowRunExecutor.CANCELED_ERROR_MESSAGE).setEndTime(now)
                        .setDuration(Duration.between(run.getStartTime(), now).toMillis()));
        if (updated == 0) {
            throw exception(WORKFLOW_RUN_NOT_RUNNING);
        }

        // 2. 本实例上执行时，中断正在等待的节点；其它实例在下一个节点开始前读到状态后停止
        workflowRunExecutor.cancel(id);
    }

    // TODO @AI：方法内注释；方法注释；
    @Override
    public AiWorkflowRunDO validateWorkflowRunExists(Long id) {
        AiWorkflowRunDO run = workflowRunMapper.selectById(id);
        if (run == null) {
            throw exception(WORKFLOW_RUN_NOT_EXISTS);
        }
        // 残留运行：执行实例中断后不会再结束，超过判定时间且不在本实例执行时改为失败；未配置最长执行时长时不按时长判定
        LocalDateTime staleRunStartTime = workflowRunExecutor.getStaleRunStartTime();
        if (staleRunStartTime != null && AiWorkflowRunStatusEnum.isRunning(run.getStatus())
                && run.getStartTime().isBefore(staleRunStartTime)
                && !workflowRunExecutor.isLocalRunning(id)) {
            workflowRunExecutor.failStaleRun(run);
            run = workflowRunMapper.selectById(id);
        }
        return run;
    }

    @Override
    public List<AiWorkflowNodeRunDO> getNodeRunSummaryList(Long runId) {
        return workflowNodeRunMapper.selectSummaryListByRunId(runId);
    }

    @Override
    public AiWorkflowNodeRunDO getNodeRun(Long runId, String nodeKey) {
        validateWorkflowRunExists(runId);
        AiWorkflowNodeRunDO nodeRun = workflowNodeRunMapper.selectByRunIdAndNodeKey(runId, nodeKey,
                AiWorkflowNodeRunDO.ITERATION_INDEX_NONE);
        if (nodeRun == null) {
            throw exception(WORKFLOW_NODE_RUN_NOT_EXISTS);
        }
        return nodeRun;
    }

    @Override
    public PageResult<AiWorkflowRunDO> getWorkflowRunPage(AiWorkflowRunPageReqVO pageReqVO) {
        return workflowRunMapper.selectPage(pageReqVO);
    }

}
