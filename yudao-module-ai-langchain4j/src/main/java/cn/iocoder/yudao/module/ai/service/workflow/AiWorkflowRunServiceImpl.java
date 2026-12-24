package cn.iocoder.yudao.module.ai.service.workflow;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.map.MapUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.extra.spring.SpringUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.ai.controller.admin.workflow.vo.run.AiWorkflowNodeDebugReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.workflow.vo.run.AiWorkflowNodeDebugRespVO;
import cn.iocoder.yudao.module.ai.controller.admin.workflow.vo.run.AiWorkflowRunConfirmReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.workflow.vo.run.AiWorkflowRunPageReqVO;
import cn.iocoder.yudao.module.ai.dal.dataobject.workflow.AiWorkflowDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.workflow.AiWorkflowNodeRunDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.workflow.AiWorkflowRunDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.workflow.AiWorkflowVersionDO;
import cn.iocoder.yudao.module.ai.dal.mysql.workflow.AiWorkflowNodeRunMapper;
import cn.iocoder.yudao.module.ai.dal.mysql.workflow.AiWorkflowRunMapper;
import cn.iocoder.yudao.module.ai.enums.workflow.AiWorkflowNodeRunStatusEnum;
import cn.iocoder.yudao.module.ai.enums.workflow.AiWorkflowNodeTypeEnum;
import cn.iocoder.yudao.module.ai.enums.workflow.AiWorkflowRunStatusEnum;
import cn.iocoder.yudao.module.ai.service.workflow.engine.AiWorkflowRunExecutor;
import cn.iocoder.yudao.module.ai.service.workflow.graph.AiWorkflowGraphError;
import cn.iocoder.yudao.module.ai.service.workflow.graph.AiWorkflowGraphParser;
import cn.iocoder.yudao.module.ai.service.workflow.graph.AiWorkflowRunGraph;
import cn.iocoder.yudao.module.ai.service.workflow.graph.AiWorkflowRunGraphValidator;
import cn.iocoder.yudao.module.ai.service.workflow.node.impl.AiWorkflowConfirmNodeHandler;
import jakarta.annotation.Resource;
import com.google.common.annotations.VisibleForTesting;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.interceptor.TransactionAspectSupport;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.RejectedExecutionException;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.ai.enums.ErrorCodeConstants.*;

/**
 * AI 工作流运行 Service 实现类
 *
 * 调试、运行同步只做：校验工作流 → 完整校验图 → 插入运行（运行中，冗余保存本次使用的图）→ 提交到运行线程，然后立即返回运行编号；
 * 图校验不通过时不插入运行。执行过程见 {@link AiWorkflowRunExecutor}，执行过程中的读写也通过本 Service
 *
 * @author 芋道源码
 */
@Service
@Validated
@Slf4j
public class AiWorkflowRunServiceImpl implements AiWorkflowRunService {

    /**
     * 等待确认超时的失败原因
     */
    static final String CONFIRM_TIMEOUT_ERROR_MESSAGE = "等待确认超时";

    /**
     * 不支持单节点试跑的节点类型
     */
    private static final Set<AiWorkflowNodeTypeEnum> DEBUG_UNSUPPORTED_NODE_TYPES = EnumSet.of(
            AiWorkflowNodeTypeEnum.START, AiWorkflowNodeTypeEnum.LOOP, AiWorkflowNodeTypeEnum.CONFIRM);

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
        // 1. 校验工作流是自己的，并且已启用：草稿只有所有者可以调试
        AiWorkflowDO workflow = workflowService.validateWorkflowOwner(workflowId, userId);
        if (CommonStatusEnum.isDisable(workflow.getStatus())) {
            throw exception(WORKFLOW_DISABLED);
        }
        // 2. 运行请求中的图，而不是已保存的图：草稿调试不记录版本号，图保存到运行
        return createRun(workflowId, null, graph, inputs, userId);
    }

    @Override
    public Long executeWorkflow(Long workflowId, Map<String, Object> inputs, Long userId) {
        // 1. 校验工作流可以正式运行：启用、已发布，且属于该用户或已公开
        AiWorkflowDO workflow = workflowService.validateWorkflowUsable(workflowId, userId);
        AiWorkflowVersionDO version = workflowService.getWorkflowVersion(workflowId, workflow.getVersion());
        if (version == null) {
            throw exception(WORKFLOW_VERSION_NOT_EXISTS);
        }
        // 2. 运行线上版本的图：只记录版本号，不再保存图
        return createRun(workflowId, version.getVersion(), version.getGraph(), inputs, userId);
    }

    @Override
    public AiWorkflowNodeDebugRespVO debugWorkflowNode(AiWorkflowNodeDebugReqVO reqVO, Long userId) {
        // 1.1 校验工作流是自己的，并且已启用：与草稿调试一致
        AiWorkflowDO workflow = workflowService.validateWorkflowOwner(reqVO.getWorkflowId(), userId);
        if (CommonStatusEnum.isDisable(workflow.getStatus())) {
            throw exception(WORKFLOW_DISABLED);
        }
        // 1.2 校验节点存在，并且支持试跑：开始节点没有可试的，循环、人工确认依赖运行中的状态
        AiWorkflowRunGraph.Node node = AiWorkflowGraphParser.findNode(reqVO.getGraph(), reqVO.getNodeKey());
        if (node == null) {
            throw exception(WORKFLOW_GRAPH_INVALID, "节点(" + reqVO.getNodeKey() + ")不存在");
        }
        AiWorkflowNodeTypeEnum type = AiWorkflowNodeTypeEnum.valueOfType(node.getType());
        if (type == null || DEBUG_UNSUPPORTED_NODE_TYPES.contains(type)) {
            throw exception(WORKFLOW_NODE_DEBUG_NOT_SUPPORTED, type != null ? type.getName() : node.getType());
        }
        // 1.3 校验节点配置：与完整校验同一口径；只校验这个节点，不要求整图连通、其它节点有效
        List<AiWorkflowGraphError> errors = AiWorkflowRunGraphValidator.validateNodeConfig(node);
        if (CollUtil.isNotEmpty(errors)) {
            throw exception(WORKFLOW_GRAPH_INVALID, errors.get(0).getMessage());
        }

        // 2. 用手填的上游输出执行这个节点
        AiWorkflowRunExecutor.NodeDebugResult result = workflowRunExecutor.debugNode(TenantContextHolder.getRequiredTenantId(),
                userId, node, MapUtil.emptyIfNull(reqVO.getState()));
        return new AiWorkflowNodeDebugRespVO().setInputs(result.inputs()).setOutputs(result.outputs())
                .setErrorMessage(result.errorMessage()).setDuration(result.duration())
                .setStatus((result.success() ? AiWorkflowNodeRunStatusEnum.SUCCESS : AiWorkflowNodeRunStatusEnum.FAILED).getStatus());
    }

    /**
     * 创建运行并提交执行
     *
     * @param workflowId 工作流编号
     * @param version    正式运行使用的版本号；草稿调试为空
     * @param graph      本次运行使用的图 JSON
     * @param inputs     调用参数，可为空
     * @param userId     触发用户编号，可为空
     * @return 运行编号
     */
    private Long createRun(Long workflowId, Integer version, String graph, Map<String, Object> inputs, Long userId) {
        // 1. 完整校验图：不通过时不插入运行，只返回第一处错误，完整列表由校验接口返回
        AiWorkflowRunGraph runGraph = validateGraph(graph);

        // 2. 插入运行：正式运行只记录版本号，草稿调试保存本次运行使用的图；调用参数不限制大小，超出 inputs 列容量时由数据库拒绝
        AiWorkflowRunDO run = new AiWorkflowRunDO().setWorkflowId(workflowId).setVersion(version)
                .setGraph(version == null ? graph : null)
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
    @VisibleForTesting
    static AiWorkflowRunGraph validateGraph(String graph) {
        AiWorkflowRunGraphValidator.Result result = AiWorkflowRunGraphValidator.validate(graph);
        if (CollUtil.isNotEmpty(result.getErrors())) {
            throw exception(WORKFLOW_GRAPH_INVALID, result.getErrors().get(0).getMessage());
        }
        return result.getGraph();
    }

    @Override
    public void stopWorkflowRun(Long id) {
        // 1. 校验运行中、等待确认：不在停止的事务内，顺带处理的超时、残留运行已各自提交，不随停止失败回滚
        AiWorkflowRunDO run = validateWorkflowRunExists(id);
        if (!AiWorkflowRunStatusEnum.isRunning(run.getStatus())
                && !AiWorkflowRunStatusEnum.WAITING.getStatus().equals(run.getStatus())) {
            throw exception(WORKFLOW_RUN_NOT_RUNNING);
        }
        // 2. 先提交已取消
        getSelf().cancelWorkflowRun(run);
        // 3. 提交后再通知：本实例上执行时，中断正在等待的节点；其它实例在下一个节点开始前、节点结果写入前读到状态后停止
        workflowRunExecutor.cancel(id);
    }

    /**
     * 在一个事务中停止运行：运行从运行中 / 等待确认条件更新为已取消（先到者生效）并清空检查点，
     * 等待确认、运行中的节点运行一并改为已取消；之后运行线程的节点结果按「仍为运行中」条件写入，不会再改为成功、失败。
     *
     * 条件同时覆盖运行中、等待确认，而不是读取时的状态：读取后运行可能已在两者之间切换（提交确认、挂起），仍可停止
     *
     * @param run 运行，状态为运行中或等待确认
     * @throws ServiceException 已结束（运行结束、超时、清理先到）
     */
    @Transactional(rollbackFor = Exception.class)
    public void cancelWorkflowRun(AiWorkflowRunDO run) {
        LocalDateTime now = LocalDateTime.now();
        AiWorkflowRunDO updateObj = new AiWorkflowRunDO().setStatus(AiWorkflowRunStatusEnum.CANCELED.getStatus())
                .setErrorMessage(AiWorkflowRunExecutor.CANCELED_ERROR_MESSAGE).setEndTime(now)
                .setDuration(Duration.between(run.getStartTime(), now).toMillis());
        int updated = workflowRunMapper.updateForFinishByIdAndStatusIn(run.getId(), Arrays.asList(
                AiWorkflowRunStatusEnum.RUNNING.getStatus(), AiWorkflowRunStatusEnum.WAITING.getStatus()), updateObj);
        if (updated == 0) {
            throw exception(WORKFLOW_RUN_NOT_RUNNING);
        }
        finishNodeRuns(run.getId(), AiWorkflowNodeRunStatusEnum.CANCELED, AiWorkflowRunExecutor.CANCELED_ERROR_MESSAGE, now);
    }

    @Override
    public void confirmWorkflowRun(AiWorkflowRunConfirmReqVO reqVO, Long userId) {
        // 1.1 校验等待确认：查询时顺带处理超时
        AiWorkflowRunDO run = validateWorkflowRunExists(reqVO.getRunId());
        if (AiWorkflowRunStatusEnum.FAILED.getStatus().equals(run.getStatus())
                && CONFIRM_TIMEOUT_ERROR_MESSAGE.equals(run.getErrorMessage())) {
            throw exception(WORKFLOW_RUN_CONFIRM_EXPIRED);
        }
        if (!AiWorkflowRunStatusEnum.WAITING.getStatus().equals(run.getStatus()) || run.getCheckpoint() == null) {
            throw exception(WORKFLOW_RUN_NOT_WAITING);
        }
        // 1.2 校验节点、轮次正在等待确认
        Integer iterationIndex = ObjUtil.defaultIfNull(reqVO.getIterationIndex(), AiWorkflowNodeRunDO.ITERATION_INDEX_NONE);
        AiWorkflowNodeRunDO nodeRun = workflowNodeRunMapper.selectByRunIdAndNodeKeyAndIterationIndex(run.getId(), reqVO.getNodeKey(), iterationIndex);
        if (nodeRun == null || !AiWorkflowNodeRunStatusEnum.WAITING.getStatus().equals(nodeRun.getStatus())) {
            throw exception(WORKFLOW_RUN_NOT_WAITING);
        }
        // 1.3 校验表单值：按本次运行图中确认节点的字段
        AiWorkflowRunGraph runGraph = validateGraph(getWorkflowRunGraph(run));
        AiWorkflowRunGraph.Node node = runGraph.getNodeMap().get(reqVO.getNodeKey());
        if (node == null || !AiWorkflowNodeTypeEnum.CONFIRM.getType().equals(node.getType())) {
            throw exception(WORKFLOW_RUN_NOT_WAITING);
        }
        Map<String, Object> values = AiWorkflowConfirmNodeHandler.validateValues(node.getConfig(), reqVO.getValues());

        // 2. 改为运行中：运行从等待确认改为运行中（先到者生效），确认结果写入节点运行的输出；检查点保留到运行线程领取，
        // 期间进程中断时由启动时的恢复继续（见 AiWorkflowRunExecutor#cleanStaleRunList）
        Map<String, Object> outputs = AiWorkflowConfirmNodeHandler.buildOutputs(values, userId);
        getSelf().resumeWaitingRun(run.getId(), nodeRun.getId(), outputs);

        // 3. 从检查点继续：当前无法接受（例如说服务关闭中）时退回等待确认，可重新提交；期间已被停止、领取时不处理
        try {
            workflowRunExecutor.resume(run, runGraph, run.getCheckpoint());
        } catch (RejectedExecutionException ex) {
            if (getSelf().revertResumedRun(run.getId(), nodeRun.getId(), run.getCheckpoint())) {
                throw exception(WORKFLOW_EXECUTE_FAIL, "当前无法继续运行，请稍后重新提交");
            }
            log.warn("[confirmWorkflowRun][运行({}) 无法转交运行线程，且已不在待恢复状态]", run.getId());
        }
    }

    /**
     * 离开等待确认：运行从等待确认改为运行中（保留检查点），确认节点的节点运行改为运行中并写入确认结果
     *
     * @param runId     运行编号
     * @param nodeRunId 等待确认的节点运行编号
     * @param outputs   确认结果，恢复执行时作为确认节点的输出
     * @throws ServiceException 已被其它提交处理、已停止或已超时
     */
    @Transactional(rollbackFor = Exception.class)
    public void resumeWaitingRun(Long runId, Long nodeRunId, Map<String, Object> outputs) {
        int updated = workflowRunMapper.updateByIdAndStatus(runId, AiWorkflowRunStatusEnum.WAITING.getStatus(),
                new AiWorkflowRunDO().setStatus(AiWorkflowRunStatusEnum.RUNNING.getStatus()));
        if (updated == 0) {
            throw exception(WORKFLOW_RUN_NOT_WAITING);
        }
        updated = workflowNodeRunMapper.updateByIdAndStatus(nodeRunId, AiWorkflowNodeRunStatusEnum.WAITING.getStatus(),
                new AiWorkflowNodeRunDO().setStatus(AiWorkflowNodeRunStatusEnum.RUNNING.getStatus()).setOutputs(outputs));
        if (updated == 0) {
            throw exception(WORKFLOW_RUN_NOT_WAITING);
        }
    }

    /**
     * 提交确认后无法转交运行线程：退回等待确认，丢弃确认结果，可重新提交。
     * 只在运行仍为运行中、且检查点仍是本次的（未被领取）时退回；停止、启动时的恢复先到，或运行已进入下一次等待时不处理
     *
     * @param runId      运行编号
     * @param nodeRunId  确认节点的节点运行编号
     * @param checkpoint 本次等待的检查点 JSON
     * @return 是否退回
     */
    @Transactional(rollbackFor = Exception.class)
    public boolean revertResumedRun(Long runId, Long nodeRunId, String checkpoint) {
        int updated = workflowRunMapper.updateByIdAndStatusAndCheckpoint(runId, AiWorkflowRunStatusEnum.RUNNING.getStatus(),
                checkpoint, new AiWorkflowRunDO().setStatus(AiWorkflowRunStatusEnum.WAITING.getStatus()));
        if (updated == 0) {
            return false;
        }
        updated = workflowNodeRunMapper.updateForRevertByIdAndStatus(nodeRunId, AiWorkflowNodeRunStatusEnum.RUNNING.getStatus(),
                new AiWorkflowNodeRunDO().setStatus(AiWorkflowNodeRunStatusEnum.WAITING.getStatus()));
        if (updated == 0) {
            TransactionAspectSupport.currentTransactionStatus().setRollbackOnly();
            return false;
        }
        return true;
    }

    /**
     * 运行结束（停止、超时）时，把等待确认、运行中（循环节点）的节点运行一并结束
     */
    private void finishNodeRuns(Long runId, AiWorkflowNodeRunStatusEnum status, String errorMessage, LocalDateTime endTime) {
        AiWorkflowNodeRunDO updateObj = new AiWorkflowNodeRunDO().setStatus(status.getStatus())
                .setErrorMessage(errorMessage).setEndTime(endTime);
        workflowNodeRunMapper.updateListByRunIdAndStatus(runId, AiWorkflowNodeRunStatusEnum.WAITING.getStatus(), updateObj);
        workflowNodeRunMapper.updateListByRunIdAndStatus(runId, AiWorkflowNodeRunStatusEnum.RUNNING.getStatus(), updateObj);
    }

    /**
     * 获得自身的代理对象，解决类内调用时 AOP 不生效的问题
     *
     * @return 自己
     */
    private AiWorkflowRunServiceImpl getSelf() {
        return SpringUtil.getBean(getClass());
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
        // 2. 残留运行：超过判定时间且不在本实例执行时改为失败，再重新读取；未配置最长执行时长时不按时长判定。
        // 更新时间用于排除提交确认后恢复执行的运行（恢复时更新，开始时间仍是最初的）
        LocalDateTime staleRunStartTime = workflowRunExecutor.getStaleRunStartTime();
        if (staleRunStartTime != null && AiWorkflowRunStatusEnum.isRunning(run.getStatus())
                && run.getStartTime().isBefore(staleRunStartTime)
                && (run.getUpdateTime() == null || run.getUpdateTime().isBefore(staleRunStartTime))
                && !workflowRunExecutor.isLocalRunning(id)) {
            workflowRunExecutor.failStaleRun(run);
            run = workflowRunMapper.selectById(id);
        }
        // 3. 等待确认超时：改为失败，再重新读取
        if (AiWorkflowRunStatusEnum.WAITING.getStatus().equals(run.getStatus()) && getSelf().expireWorkflowRunIfTimeout(run)) {
            run = workflowRunMapper.selectById(id);
        }
        return run;
    }

    @Override
    public AiWorkflowRunDO validateWorkflowRunAccessible(Long id, Long userId, boolean manage) {
        AiWorkflowRunDO run = validateWorkflowRunExists(id);
        // 管理员、触发用户本人
        if (manage || (userId != null && ObjUtil.equal(run.getUserId(), userId))) {
            return run;
        }
        // 工作流的所有者：可以查看、处理他人在自己工作流上触发的运行
        AiWorkflowDO workflow = workflowService.getWorkflow(run.getWorkflowId());
        if (workflow != null && userId != null && ObjUtil.equal(workflow.getUserId(), userId)) {
            return run;
        }
        throw exception(WORKFLOW_RUN_NOT_OWNER);
    }

    @Override
    public String getWorkflowRunGraph(AiWorkflowRunDO run) {
        // 草稿调试：图保存在运行上
        if (run.getVersion() == null) {
            return run.getGraph();
        }
        // 正式运行：按版本号读取，版本发布后不可修改、删除工作流时保留
        AiWorkflowVersionDO version = workflowService.getWorkflowVersion(run.getWorkflowId(), run.getVersion());
        return version != null ? version.getGraph() : null;
    }

    @Override
    public List<AiWorkflowNodeRunDO> getWorkflowNodeRunSummaryList(Long runId) {
        return workflowNodeRunMapper.selectSummaryListByRunId(runId);
    }

    @Override
    public AiWorkflowNodeRunDO getWorkflowNodeRun(Long runId, String nodeKey, Integer iterationIndex) {
        validateWorkflowRunExists(runId);
        AiWorkflowNodeRunDO nodeRun = workflowNodeRunMapper.selectByRunIdAndNodeKeyAndIterationIndex(runId, nodeKey,
                ObjUtil.defaultIfNull(iterationIndex, AiWorkflowNodeRunDO.ITERATION_INDEX_NONE));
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
    public List<AiWorkflowRunDO> getWorkflowRunListByStatus(Integer status) {
        return workflowRunMapper.selectListByStatus(status);
    }

    @Override
    public List<AiWorkflowRunDO> getWorkflowRunListToResume() {
        return workflowRunMapper.selectListByStatusAndCheckpointNotNull(AiWorkflowRunStatusEnum.RUNNING.getStatus());
    }

    @Override
    public boolean claimWorkflowRunResume(Long id, String checkpoint) {
        return workflowRunMapper.updateCheckpointToNullByIdAndStatusAndCheckpoint(id, AiWorkflowRunStatusEnum.RUNNING.getStatus(), checkpoint) > 0;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean waitWorkflowRun(Long runId, String checkpoint, AiWorkflowNodeRunDO nodeRun) {
        // 运行改为等待确认、写入检查点、插入等待确认的节点运行在同一事务中：中途中断时都不提交，按残留运行处理
        int updated = workflowRunMapper.updateByIdAndStatus(runId, AiWorkflowRunStatusEnum.RUNNING.getStatus(),
                new AiWorkflowRunDO().setStatus(AiWorkflowRunStatusEnum.WAITING.getStatus()).setCheckpoint(checkpoint));
        if (updated == 0) {
            return false;
        }
        workflowNodeRunMapper.insert(nodeRun);
        return true;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean expireWorkflowRunIfTimeout(AiWorkflowRunDO run) {
        // 1. 当前等待确认的节点运行未超时：不处理。运行改为等待确认与插入该节点运行在同一事务中，
        // 读不到说明本次等待已被提交确认或停止，同样不处理（截止时间缺失时视为超时）
        if (!AiWorkflowRunStatusEnum.WAITING.getStatus().equals(run.getStatus())) {
            return false;
        }
        AiWorkflowNodeRunDO nodeRun = workflowNodeRunMapper.selectFirstByRunIdAndStatus(run.getId(),
                AiWorkflowNodeRunStatusEnum.WAITING.getStatus());
        if (nodeRun == null) {
            return false;
        }
        LocalDateTime now = LocalDateTime.now();
        Long expireTime = MapUtil.getLong(nodeRun.getInputs(), AiWorkflowConfirmNodeHandler.INPUT_EXPIRE_TIME);
        if (expireTime != null && System.currentTimeMillis() < expireTime) {
            return false;
        }
        // 2.1 超时：运行改为失败并清空检查点。与提交确认、停止的加锁顺序一致（先运行、再节点运行）
        int updated = workflowRunMapper.updateForFinishByIdAndStatus(run.getId(), AiWorkflowRunStatusEnum.WAITING.getStatus(),
                new AiWorkflowRunDO().setStatus(AiWorkflowRunStatusEnum.FAILED.getStatus())
                        .setErrorMessage(CONFIRM_TIMEOUT_ERROR_MESSAGE).setEndTime(now)
                        .setDuration(Duration.between(run.getStartTime(), now).toMillis()));
        if (updated == 0) {
            return false;
        }
        // 2.2 绑定本次等待：读到的节点运行已不在等待确认，说明运行在此期间已提交确认、又在下一个确认节点挂起，回滚，不终结新的等待
        AiWorkflowNodeRunDO nodeRunUpdateObj = new AiWorkflowNodeRunDO().setStatus(AiWorkflowNodeRunStatusEnum.FAILED.getStatus())
                .setErrorMessage(CONFIRM_TIMEOUT_ERROR_MESSAGE).setEndTime(now);
        if (workflowNodeRunMapper.updateByIdAndStatus(nodeRun.getId(), AiWorkflowNodeRunStatusEnum.WAITING.getStatus(), nodeRunUpdateObj) == 0) {
            TransactionAspectSupport.currentTransactionStatus().setRollbackOnly();
            return false;
        }
        // 2.3 其它运行中的节点运行（例如说循环节点）一并改为失败
        finishNodeRuns(run.getId(), AiWorkflowNodeRunStatusEnum.FAILED, CONFIRM_TIMEOUT_ERROR_MESSAGE, now);
        log.info("[expireWorkflowRunIfTimeout][运行({}) 等待确认超时，已改为失败]", run.getId());
        return true;
    }

    @Override
    public void updateWorkflowRunCheckpoint(Long id, String checkpoint) {
        workflowRunMapper.updateCheckpointById(id, checkpoint);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int finishWorkflowNodeRun(Long runId, Long id, AiWorkflowNodeRunDO updateObj) {
        // 1. 锁住仍为运行中的运行：停止（先运行、再节点运行）未提交时在此等待，提交后条件不再命中
        int updated = workflowRunMapper.updateByIdAndStatus(runId, AiWorkflowRunStatusEnum.RUNNING.getStatus(),
                new AiWorkflowRunDO().setStatus(AiWorkflowRunStatusEnum.RUNNING.getStatus()));
        if (updated == 0) {
            return 0;
        }
        // 2. 节点运行的结果：只在仍为运行中时写入
        return workflowNodeRunMapper.updateByIdAndStatus(id, AiWorkflowNodeRunStatusEnum.RUNNING.getStatus(), updateObj);
    }

    @Override
    public AiWorkflowNodeRunDO getWorkflowNodeRunByRunIdAndNodeKeyAndIterationIndex(Long runId, String nodeKey, Integer iterationIndex) {
        return workflowNodeRunMapper.selectByRunIdAndNodeKeyAndIterationIndex(runId, nodeKey, iterationIndex);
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
    public int updateWorkflowNodeRunListByRunIdAndStatus(Long runId, Integer whereStatus, AiWorkflowNodeRunDO updateObj) {
        return workflowNodeRunMapper.updateListByRunIdAndStatus(runId, whereStatus, updateObj);
    }

}
