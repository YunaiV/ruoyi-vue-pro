package cn.iocoder.yudao.module.ai1.service.workflow;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.ai1.controller.admin.workflow.vo.run.AiWorkflowRunPageReqVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.workflow.AiWorkflowDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.workflow.AiWorkflowNodeRunDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.workflow.AiWorkflowRunDO;
import cn.iocoder.yudao.module.ai1.dal.mysql.workflow.AiWorkflowNodeRunMapper;
import cn.iocoder.yudao.module.ai1.dal.mysql.workflow.AiWorkflowRunMapper;
import cn.iocoder.yudao.module.ai1.enums.workflow.AiWorkflowRunStatusEnum;
import cn.iocoder.yudao.module.ai1.service.workflow.engine.AiWorkflowRunExecutor;
import cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowRunGraph;
import cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowRunGraphValidator;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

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
 * 调试、运行同步只做：校验工作流 → 完整校验图 → 插入运行（运行中，冗余保存本次使用的图）→ 提交到运行线程，然后立即返回运行编号；
 * 图校验不通过时不插入运行。执行过程见 {@link AiWorkflowRunExecutor}，执行过程中的读写也通过本 Service
 *
 * @author 芋道源码
 */
@Service
@Slf4j
public class AiWorkflowRunServiceImpl implements AiWorkflowRunService {

    @Resource
    private AiWorkflowRunMapper workflowRunMapper;
    @Resource
    private AiWorkflowNodeRunMapper workflowNodeRunMapper;

    @Resource
    private AiWorkflowService workflowService;

    @Resource
    private AiWorkflowRunExecutor workflowRunExecutor;

    @Override
    public Long debugWorkflow(Long workflowId, String graph, Map<String, Object> inputs, Long userId) {
        // 1. 校验工作流可以运行
        validateWorkflowRunnable(workflowId);
        // 2. 运行请求中的图，而不是已保存的图
        return createRun(workflowId, graph, inputs, userId);
    }

    @Override
    public Long executeWorkflow(Long workflowId, Map<String, Object> inputs, Long userId) {
        // 1. 校验工作流可以运行
        AiWorkflowDO workflow = validateWorkflowRunnable(workflowId);
        // 2. 运行已保存的图
        return createRun(workflowId, workflow.getGraph(), inputs, userId);
    }

    /**
     * 校验工作流可以运行：存在并且已启用
     *
     * @param workflowId 工作流编号
     * @return 工作流
     */
    private AiWorkflowDO validateWorkflowRunnable(Long workflowId) {
        // 1. 校验存在
        AiWorkflowDO workflow = workflowService.validateWorkflowExists(workflowId);
        // 2. 校验启用
        if (CommonStatusEnum.isDisable(workflow.getStatus())) {
            throw exception(WORKFLOW_DISABLED);
        }
        return workflow;
    }

    /**
     * 创建运行并提交执行
     *
     * @param workflowId 工作流编号
     * @param graph      本次运行使用的图 JSON
     * @param inputs     调用参数，可为空
     * @param userId     触发用户编号，可为空
     * @return 运行编号
     */
    private Long createRun(Long workflowId, String graph, Map<String, Object> inputs, Long userId) {
        // 1. 完整校验图：不通过时不插入运行，只返回第一处错误，完整列表由校验接口返回
        AiWorkflowRunGraph runGraph = validateGraph(graph);

        // 2. 插入运行：冗余保存本次运行使用的图；调用参数不限制大小，超出 inputs 列容量时由数据库拒绝
        AiWorkflowRunDO run = new AiWorkflowRunDO().setWorkflowId(workflowId).setGraph(graph)
                .setStatus(AiWorkflowRunStatusEnum.RUNNING.getStatus()).setUserId(userId)
                .setInputs(inputs != null ? new LinkedHashMap<>(inputs) : new LinkedHashMap<>())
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
            AiWorkflowRunDO updateObj = new AiWorkflowRunDO().setStatus(AiWorkflowRunStatusEnum.FAILED.getStatus())
                    .setErrorMessage(serviceException.getMessage()).setEndTime(now)
                    .setDuration(Duration.between(run.getStartTime(), now).toMillis());
            workflowRunMapper.updateByIdAndStatus(run.getId(), AiWorkflowRunStatusEnum.RUNNING.getStatus(), updateObj);
            throw serviceException;
        }
        return run.getId();
    }

    /**
     * 完整校验图
     *
     * @param graph 图 JSON
     * @return 校验通过的运行图
     * @throws ServiceException 不通过时，带上第一处错误
     */
    private static AiWorkflowRunGraph validateGraph(String graph) {
        AiWorkflowRunGraphValidator.Result result = AiWorkflowRunGraphValidator.validate(graph);
        if (CollUtil.isNotEmpty(result.getErrors())) {
            throw exception(WORKFLOW_GRAPH_INVALID, result.getErrors().get(0).getMessage());
        }
        return result.getGraph();
    }

    @Override
    public void stopWorkflowRun(Long id) {
        // 1.1 校验运行中
        AiWorkflowRunDO run = validateWorkflowRunExists(id);
        if (!AiWorkflowRunStatusEnum.isRunning(run.getStatus())) {
            throw exception(WORKFLOW_RUN_NOT_RUNNING);
        }
        // 1.2 条件更新为已取消：运行结束与停止先到者生效
        LocalDateTime now = LocalDateTime.now();
        AiWorkflowRunDO updateObj = new AiWorkflowRunDO().setStatus(AiWorkflowRunStatusEnum.CANCELED.getStatus())
                .setErrorMessage(AiWorkflowRunExecutor.CANCELED_ERROR_MESSAGE).setEndTime(now)
                .setDuration(Duration.between(run.getStartTime(), now).toMillis());
        int updated = workflowRunMapper.updateByIdAndStatus(id, AiWorkflowRunStatusEnum.RUNNING.getStatus(), updateObj);
        if (updated == 0) {
            throw exception(WORKFLOW_RUN_NOT_RUNNING);
        }

        // 2. 本实例上执行时，中断正在等待的节点；其它实例在下一个节点开始前读到状态后停止
        workflowRunExecutor.cancel(id);
    }

    /**
     * 获得运行，并校验存在；顺带处理残留运行（执行实例中断后不会再结束的运行）
     *
     * @param id 运行编号
     * @return 运行；残留运行已改为失败
     */
    @Override
    public AiWorkflowRunDO validateWorkflowRunExists(Long id) {
        // 1. 校验存在
        AiWorkflowRunDO run = workflowRunMapper.selectById(id);
        if (run == null) {
            throw exception(WORKFLOW_RUN_NOT_EXISTS);
        }
        // 2. 残留运行：超过判定时间且不在本实例执行时改为失败，再重新读取；未配置最长执行时长时不按时长判定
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
    public List<AiWorkflowNodeRunDO> getWorkflowNodeRunSummaryList(Long runId) {
        return workflowNodeRunMapper.selectSummaryListByRunId(runId);
    }

    @Override
    public AiWorkflowNodeRunDO getWorkflowNodeRun(Long runId, String nodeKey) {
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

    // ========== 执行过程的读写：供执行器、检查点 Saver 使用 ==========

    @Override
    public int updateWorkflowRunByIdAndStatus(Long id, Integer whereStatus, AiWorkflowRunDO updateObj) {
        return workflowRunMapper.updateByIdAndStatus(id, whereStatus, updateObj);
    }

    @Override
    public Integer getWorkflowRunStatus(Long id) {
        return workflowRunMapper.selectStatusById(id);
    }

    @Override
    public List<AiWorkflowRunDO> getWorkflowRunListByStatusAndStartTimeLt(Integer status, LocalDateTime startTime) {
        return workflowRunMapper.selectListByStatusAndStartTimeLt(status, startTime);
    }

    @Override
    public void updateWorkflowRunCheckpoint(Long id, String checkpoint) {
        workflowRunMapper.updateCheckpointById(id, checkpoint);
    }

    @Override
    public Long createWorkflowNodeRun(AiWorkflowNodeRunDO nodeRun) {
        workflowNodeRunMapper.insert(nodeRun);
        return nodeRun.getId();
    }

    @Override
    public int updateWorkflowNodeRunByIdAndStatus(Long id, Integer whereStatus, AiWorkflowNodeRunDO updateObj) {
        return workflowNodeRunMapper.updateByIdAndStatus(id, whereStatus, updateObj);
    }

    @Override
    public int updateWorkflowNodeRunByRunIdAndStatus(Long runId, Integer whereStatus, AiWorkflowNodeRunDO updateObj) {
        return workflowNodeRunMapper.updateByRunIdAndStatus(runId, whereStatus, updateObj);
    }

}
