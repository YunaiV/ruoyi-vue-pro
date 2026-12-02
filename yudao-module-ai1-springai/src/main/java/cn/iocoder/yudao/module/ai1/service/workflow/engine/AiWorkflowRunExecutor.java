package cn.iocoder.yudao.module.ai1.service.workflow.engine;

import cn.hutool.core.exceptions.ExceptionUtil;
import cn.hutool.core.thread.ThreadFactoryBuilder;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import cn.iocoder.yudao.module.ai1.dal.dataobject.workflow.AiWorkflowNodeRunDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.workflow.AiWorkflowRunDO;
import cn.iocoder.yudao.module.ai1.enums.workflow.AiWorkflowNodeRunStatusEnum;
import cn.iocoder.yudao.module.ai1.enums.workflow.AiWorkflowNodeTypeEnum;
import cn.iocoder.yudao.module.ai1.enums.workflow.AiWorkflowRunStatusEnum;
import cn.iocoder.yudao.module.ai1.framework.ai.config.YudaoAiProperties;
import cn.iocoder.yudao.module.ai1.service.workflow.AiWorkflowRunService;
import cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowGraphParser;
import cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowRunGraph;
import cn.iocoder.yudao.module.ai1.service.workflow.node.AiWorkflowNodeContext;
import cn.iocoder.yudao.module.ai1.service.workflow.node.AiWorkflowNodeHandler;
import cn.iocoder.yudao.module.ai1.service.workflow.node.AiWorkflowNodeResult;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.bsc.langgraph4j.CompileConfig;
import org.bsc.langgraph4j.CompiledGraph;
import org.bsc.langgraph4j.GraphInput;
import org.bsc.langgraph4j.GraphStateException;
import org.bsc.langgraph4j.NodeOutput;
import org.bsc.langgraph4j.RunnableConfig;
import org.bsc.langgraph4j.StateGraph;
import org.bsc.langgraph4j.action.AsyncEdgeAction;
import org.bsc.langgraph4j.action.AsyncNodeAction;
import org.bsc.langgraph4j.state.AgentState;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Lazy;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.SynchronousQueue;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;

/**
 * AI 工作流运行执行器：把校验通过的运行图编译为 LangGraph4j 图，在运行线程中逐步推进，并把运行、节点的状态写库
 *
 * 1. 线程：每个运行占用一个运行线程直到结束；有超时的节点（大模型、知识检索）提交到节点线程，运行线程带超时等待结果。
 *    并发数见 {@link YudaoAiProperties.Workflow}，默认不限；配置上限时，运行、并行分支超出的按提交顺序排队，节点线程满时节点直接失败
 * 2. 节点包装：插入节点运行（运行中）→ 解析引用得到输入 → 执行（超时、重试）→ 更新为成功 / 失败 / 已取消，完整记录输入、输出；
 *    成功结果写库失败时节点失败，不再推进；运行、节点运行的读写都通过 {@link AiWorkflowRunService}
 * 3. 停止：协作式。每个节点开始前检查本实例的取消标记与库中的运行状态（跨实例也能生效）；本实例正在等待的节点线程会被中断
 * 4. 条件分支：节点输出命中的分支，条件边据此路由到唯一的下一个节点；未命中出口上的节点不执行、不写节点运行
 * 5. 并行分叉：用 LangGraph4j 官方并行节点（同一节点多条边）执行，顺序链分支编成子图挂为一个节点；
 *    每个运行一个分支线程池（addParallelNodeExecutor）；全部分支完成后由官方并行节点一次合并状态，再执行汇合节点。
 *    官方并行节点任一分支失败时只让整步失败，不取消其它分支，所以由这里补上：记录首个失败、取消全部在途节点、
 *    其它分支的下一个节点不再开始（记为已取消），等分支线程都退出后再写运行失败
 * 6. 检查点：每个运行一个 {@link AiWorkflowCheckpointSaver}（官方 AbstractCheckpointSaver），内存只留最新一个；
 *    挂起时写库、可从库中恢复。本阶段没有会挂起的节点（人工确认在后续阶段），运行结束即释放
 * 7. 租户：运行线程、分支线程、节点线程都在运行所属租户内执行，不依赖线程上下文透传
 *
 * 未实现：人工确认的挂起 / 恢复业务、跨实例中断正在执行的节点（其它实例只在下一个节点开始前读到停止）
 *
 * @author 芋道源码
 */
@Component
@Slf4j
public class AiWorkflowRunExecutor {

    /**
     * 错误信息的最大长度：运行、节点运行的 error_message 列容量
     *
     * 不是业务上限：失败、取消的收尾写库失败时只能记录日志，运行会停在运行中，所以按列容量截断；
     * 列改为大文本（不限长度）后可以去掉
     */
    static final int ERROR_MESSAGE_MAX_LENGTH = 1024;
    /**
     * 残留运行的判定余量：开始时间早于（最长执行时长 + 余量）仍在运行中，视为执行实例中断
     *
     * 不对齐某个配置，是经验值：覆盖到达截止时间后的收尾（等待分支线程退出最多 {@link #BRANCH_AWAIT_TIMEOUT}、写库）
     * 与多实例之间的时钟偏差，避免把其它实例上正在收尾的运行误判为残留。只在配置了最长执行时长时使用
     */
    static final Duration STALE_RUN_GRACE = Duration.ofMinutes(5);

    /**
     * 运行结束时，等待分支线程退出的最长时间
     *
     * 不对齐某个配置，是兜底值：此时在途节点已被取消（中断节点线程），分支线程正常会很快退出；
     * 超时后强制中断，避免运行线程一直等待
     */
    static final Duration BRANCH_AWAIT_TIMEOUT = Duration.ofSeconds(30);

    /**
     * 残留运行的失败原因：执行实例中断（例如说服务重启）后，运行不会再结束
     */
    static final String STALE_RUN_ERROR_MESSAGE = "执行实例中断，请重新运行";
    /**
     * 停止的原因：运行、被中止的节点运行都记录它
     */
    public static final String CANCELED_ERROR_MESSAGE = "运行已停止";
    /**
     * 并行分支中，因其它分支失败而被中止的节点运行的原因
     */
    static final String BRANCH_ABORTED_ERROR_MESSAGE = "其它并行分支失败，已取消";

    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private AiWorkflowRunService workflowRunService;

    @Resource
    private YudaoAiProperties aiProperties;

    @Resource
    private List<AiWorkflowNodeHandler> nodeHandlers;
    /**
     * 节点处理器，key 为节点类型
     */
    private Map<AiWorkflowNodeTypeEnum, AiWorkflowNodeHandler> nodeHandlerMap;
    /**
     * 运行线程池：每个运行占用一个线程直到结束，线程数上限见 {@link YudaoAiProperties.Workflow#getWorkerCount()}
     */
    private ThreadPoolExecutor runExecutor;
    /**
     * 节点线程池：有超时的节点在这里执行，运行线程带超时等待，线程数上限见 {@link YudaoAiProperties.Workflow#getNodeThreadMax()}
     */
    private ThreadPoolExecutor nodeExecutor;

    /**
     * 本实例正在执行的运行，key 为运行编号
     */
    private final Map<Long, RunHandle> runHandleMap = new ConcurrentHashMap<>();

    @PostConstruct
    public void init() {
        nodeHandlerMap = convertMap(nodeHandlers, AiWorkflowNodeHandler::getType);
        YudaoAiProperties.Workflow config = aiProperties.getWorkflow();
        runExecutor = createExecutor(config.getWorkerCount(), "ai-workflow-run-", 60);
        nodeExecutor = createNodeExecutor(config.getNodeThreadMax());
    }

    /**
     * 创建排队的线程池：运行线程、分支线程
     *
     * @param limit            线程数上限：为正数时最多 limit 个线程，超出的任务按提交顺序（FIFO）排队，队列不设上限；为 0 时不限
     * @param namePrefix       线程名前缀
     * @param keepAliveSeconds 空闲线程的存活时间（秒）
     */
    static ThreadPoolExecutor createExecutor(int limit, String namePrefix, long keepAliveSeconds) {
        ThreadFactory threadFactory = buildThreadFactory(namePrefix);
        if (limit <= 0) {
            return new ThreadPoolExecutor(0, Integer.MAX_VALUE, keepAliveSeconds, TimeUnit.SECONDS,
                    new SynchronousQueue<>(), threadFactory);
        }
        ThreadPoolExecutor executor = new ThreadPoolExecutor(limit, limit, keepAliveSeconds, TimeUnit.SECONDS,
                new LinkedBlockingQueue<>(), threadFactory);
        executor.allowCoreThreadTimeOut(true);
        return executor;
    }

    /**
     * 创建节点线程池：直接交接（SynchronousQueue），不排队，节点的超时从开始执行算起
     *
     * @param limit 线程数上限：为正数时最多 limit 个线程，满时拒绝，节点失败；为 0 时不限
     */
    static ThreadPoolExecutor createNodeExecutor(int limit) {
        return new ThreadPoolExecutor(0, limit > 0 ? limit : Integer.MAX_VALUE, 60, TimeUnit.SECONDS,
                new SynchronousQueue<>(), buildThreadFactory("ai-workflow-node-"));
    }

    private static ThreadFactory buildThreadFactory(String namePrefix) {
        return ThreadFactoryBuilder.create().setNamePrefix(namePrefix).setDaemon(true).build();
    }

    @PreDestroy
    public void destroy() {
        runExecutor.shutdownNow();
        nodeExecutor.shutdownNow();
    }

    // ========== 提交与停止 ==========

    /**
     * 提交运行到运行线程
     *
     * @param run   运行，已插入数据库
     * @param graph 校验通过的运行图
     * @throws RejectedExecutionException 运行线程池已关闭（服务停止中）
     */
    public void submit(AiWorkflowRunDO run, AiWorkflowRunGraph graph) {
        runExecutor.execute(() -> TenantUtils.execute(run.getTenantId(), () -> execute(run, graph)));
    }

    /**
     * 停止本实例上的运行：设置取消标记，并中断全部正在等待的节点线程（并行分支时可能有多个）。库中状态由调用方先行更新
     *
     * @param runId 运行编号
     */
    public void cancel(Long runId) {
        // 不在本实例执行时忽略：执行所在的实例在下一个节点开始前读到库中状态后停止
        RunHandle handle = runHandleMap.get(runId);
        if (handle == null) {
            return;
        }
        // 先设置标记，后续节点不再开始；再中断正在等待的节点线程
        handle.canceled = true;
        handle.cancelNodeFutures();
    }

    /**
     * @param runId 运行编号
     * @return 是否在本实例上执行
     */
    public boolean isLocalRunning(Long runId) {
        return runHandleMap.containsKey(runId);
    }

    /**
     * @return 残留运行的判定时间：开始时间早于它仍在运行中的运行，视为执行实例中断；
     *         未配置最长执行时长（0）时返回 null，表示不按时长判定，避免误把长时间运行判为残留
     */
    public LocalDateTime getStaleRunStartTime() {
        Duration runTimeout = aiProperties.getWorkflow().getRunTimeout();
        if (!isRunTimeoutEnabled(runTimeout)) {
            return null;
        }
        return LocalDateTime.now().minus(runTimeout).minus(STALE_RUN_GRACE);
    }

    /**
     * @return 是否配置了最长执行时长：为正数时才计算截止时间、按时长判定残留运行
     */
    private static boolean isRunTimeoutEnabled(Duration runTimeout) {
        return runTimeout != null && runTimeout.compareTo(Duration.ZERO) > 0;
    }

    /**
     * 把残留运行改为失败：运行中的节点同时改为失败
     *
     * @param run 运行
     */
    public void failStaleRun(AiWorkflowRunDO run) {
        // 1. 运行改为失败：只在仍为运行中时更新，已结束、已停止的不处理
        LocalDateTime now = LocalDateTime.now();
        AiWorkflowRunDO updateObj = new AiWorkflowRunDO().setStatus(AiWorkflowRunStatusEnum.FAILED.getStatus())
                .setErrorMessage(STALE_RUN_ERROR_MESSAGE).setEndTime(now)
                .setDuration(Duration.between(run.getStartTime(), now).toMillis());
        int updated = workflowRunService.updateWorkflowRunByIdAndStatus(run.getId(),
                AiWorkflowRunStatusEnum.RUNNING.getStatus(), updateObj);
        if (updated == 0) {
            return;
        }
        // 2. 运行中的节点同时改为失败
        AiWorkflowNodeRunDO nodeRunUpdateObj = new AiWorkflowNodeRunDO().setStatus(AiWorkflowNodeRunStatusEnum.FAILED.getStatus())
                .setErrorMessage(STALE_RUN_ERROR_MESSAGE).setEndTime(now);
        workflowRunService.updateWorkflowNodeRunByRunIdAndStatus(run.getId(), AiWorkflowNodeRunStatusEnum.RUNNING.getStatus(),
                nodeRunUpdateObj);
        log.warn("[failStaleRun][运行({}) 执行实例中断，已改为失败]", run.getId());
    }

    /**
     * 服务启动时，清理残留运行：只处理开始时间早于（最长执行时长 + 余量）的，避免误伤其它实例上正在执行的运行；
     * 未配置最长执行时长时跳过
     */
    @EventListener(ApplicationReadyEvent.class)
    public void cleanStaleRunList() {
        // 1. 未配置最长执行时长：无法区分残留与长时间运行，跳过
        LocalDateTime staleRunStartTime = getStaleRunStartTime();
        if (staleRunStartTime == null) {
            log.info("[cleanStaleRunList][未配置工作流运行最长时长，跳过按时长清理残留的工作流运行]");
            return;
        }
        // 2. 跨租户查询残留运行，再在各自租户内改为失败
        try {
            TenantUtils.executeIgnore(() -> workflowRunService.getWorkflowRunListByStatusAndStartTimeLt(
                            AiWorkflowRunStatusEnum.RUNNING.getStatus(), staleRunStartTime)
                    .forEach(run -> TenantUtils.execute(run.getTenantId(), () -> failStaleRun(run))));
        } catch (Exception ex) {
            // 运行表未创建等情况，只记录日志，不影响启动
            log.error("[cleanStaleRunList][清理残留的工作流运行失败]", ex);
        }
    }

    // ========== 执行 ==========

    /**
     * 在运行线程中执行一个运行：编译 → 逐步推进 → 写运行结果；结束后释放本运行的分支线程池、检查点
     *
     * 1. 成功：结束节点的输出即运行输出
     * 2. 失败：以首个失败的节点为准（并行时其它分支被取消）；停止时库中状态已由停止接口写入，这里不再写
     *
     * @param run   运行
     * @param graph 校验通过的运行图
     */
    void execute(AiWorkflowRunDO run, AiWorkflowRunGraph graph) {
        // 1.1 截止时间：配置了最长执行时长才计算，否则不限
        Duration runTimeout = aiProperties.getWorkflow().getRunTimeout();
        long deadline = isRunTimeoutEnabled(runTimeout)
                ? run.getStartTime().plus(runTimeout).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
                : RunHandle.NO_DEADLINE;
        // 1.2 登记执行句柄，供停止接口取消；每个运行一个检查点 Saver
        RunHandle handle = new RunHandle(run, deadline);
        runHandleMap.put(run.getId(), handle);
        AiWorkflowCheckpointSaver checkpointSaver = new AiWorkflowCheckpointSaver(run.getId(), workflowRunService, null);
        RunnableConfig runnableConfig = null;
        try {
            // 2.1 编译；有并行分叉时，为每个分叉指定本运行的分支线程池
            CompiledGraph<AgentState> compiledGraph = compile(graph, handle, checkpointSaver);
            RunnableConfig.Builder configBuilder = RunnableConfig.builder().threadId("wf-run-" + run.getId());
            if (!graph.getForkMap().isEmpty()) {
                handle.branchExecutor = createBranchExecutor();
                graph.getForkMap().keySet().forEach(forkNodeId ->
                        configBuilder.addParallelNodeExecutor(forkNodeId, handle.branchExecutor));
            }
            runnableConfig = configBuilder.build();

            // 2.2 逐步推进，取最后一步的状态
            Map<String, Object> input = new HashMap<>();
            input.put(AiWorkflowRunGraph.STATE_PARAMS_KEY,
                    run.getInputs() != null ? new LinkedHashMap<>(run.getInputs()) : new LinkedHashMap<>());
            AgentState lastState = null;
            for (NodeOutput<AgentState> output : compiledGraph.stream(GraphInput.args(input), runnableConfig)) {
                lastState = output.state();
            }

            // 2.3 成功：结束节点的输出即运行输出，不限制大小
            Object output = lastState != null ? lastState.data().get(graph.getEndNodeId()) : null;
            if (!(output instanceof Map<?, ?>)) {
                throw new RunFailedException("结束节点(" + graph.getEndNodeId() + ")没有输出");
            }
            @SuppressWarnings("unchecked")
            Map<String, Object> outputs = (Map<String, Object>) output;
            finishRun(handle, AiWorkflowRunStatusEnum.SUCCESS, outputs, null);
        } catch (Throwable ex) {
            // 3.1 并行分支：先让其它分支停下并等分支线程退出，保证节点运行都已结束，再写运行结果
            handle.aborted = true;
            handle.cancelNodeFutures();
            awaitBranchExecutor(handle);
            // 3.2 已停止：库中状态已由停止接口写入
            if (handle.canceled) {
                log.info("[execute][运行({}) 已停止]", run.getId());
                return;
            }
            // 3.3 失败：并行时以首个失败的分支为准（官方并行节点可能先收到其它分支的取消）
            String message = handle.failedMessage;
            if (message == null) {
                if (ExceptionUtil.getCausedBy(ex, RunCanceledException.class) != null) {
                    log.info("[execute][运行({}) 已停止]", run.getId());
                    return;
                }
                RunFailedException failedException = (RunFailedException) ExceptionUtil.getCausedBy(ex, RunFailedException.class);
                message = failedException != null ? failedException.getMessage() : buildErrorMessage(ex);
                if (failedException == null) {
                    log.error("[execute][运行({}) 执行异常]", run.getId(), ex);
                }
            }
            finishRun(handle, AiWorkflowRunStatusEnum.FAILED, null, message);
        } finally {
            // 4. 释放本运行的资源：分支线程池、检查点、执行句柄
            awaitBranchExecutor(handle);
            releaseCheckpoints(checkpointSaver, runnableConfig);
            runHandleMap.remove(run.getId());
        }
    }

    /**
     * 编译为 LangGraph4j 图
     *
     * 1. 节点：分支外的节点、只有 1 个节点的分支直接挂；顺序链分支编成子图，挂为主图的一个节点
     * 2. 边：条件分支用条件边；分叉节点连向每个分支（官方据此生成并行节点），每个分支再连向同一个汇合节点
     *
     * @param graph           运行图
     * @param handle          执行句柄
     * @param checkpointSaver 本运行的检查点 Saver，只挂在主图上
     * @return 编译后的图
     */
    private CompiledGraph<AgentState> compile(AiWorkflowRunGraph graph, RunHandle handle,
                                              AiWorkflowCheckpointSaver checkpointSaver) throws GraphStateException {
        Map<String, List<String>> branchMap = graph.getBranchMap();
        StateGraph<AgentState> stateGraph = new StateGraph<>(AgentState::new);
        // 1.1 分支外的节点
        for (AiWorkflowRunGraph.Node node : graph.getNodeMap().values()) {
            if (!branchMap.containsKey(node.getId())) {
                stateGraph.addNode(node.getId(), buildNodeAction(handle, node));
            }
        }
        // 1.2 并行分支
        for (AiWorkflowRunGraph.Fork fork : graph.getForkMap().values()) {
            for (List<String> branch : fork.getBranches()) {
                if (branch.size() == 1) {
                    stateGraph.addNode(branch.get(0), buildNodeAction(handle, graph.getNodeMap().get(branch.get(0))));
                } else {
                    stateGraph.addNode(AiWorkflowGraphParser.getBranchGraphNodeId(branch), compileBranch(graph, branch, handle));
                }
            }
        }

        // 2.1 分支外节点的出边
        stateGraph.addEdge(StateGraph.START, graph.getStartNodeId());
        for (AiWorkflowRunGraph.Node node : graph.getNodeMap().values()) {
            if (branchMap.containsKey(node.getId())) {
                continue;
            }
            List<AiWorkflowRunGraph.Edge> outgoing = graph.getOutgoingMap().get(node.getId());
            AiWorkflowRunGraph.Fork fork = graph.getForkMap().get(node.getId());
            if (node.getId().equals(graph.getEndNodeId())) {
                stateGraph.addEdge(node.getId(), StateGraph.END);
            } else if (AiWorkflowNodeTypeEnum.CONDITION.getType().equals(node.getType())) {
                // 条件分支：出口（case:分支编号 / default）→ 唯一的下一个节点
                Map<String, String> mappings = new LinkedHashMap<>();
                outgoing.forEach(edge -> mappings.put(edge.getSourceHandle(), edge.getTarget()));
                stateGraph.addConditionalEdges(node.getId(), AsyncEdgeAction.edge_async(state ->
                        AiWorkflowRunGraph.getConditionHandle(state.data().get(node.getId()))), mappings);
            } else if (fork != null) {
                // 并行分叉：同一节点多条边，官方编译为并行节点
                for (List<String> branch : fork.getBranches()) {
                    stateGraph.addEdge(node.getId(), AiWorkflowGraphParser.getBranchGraphNodeId(branch));
                }
            } else {
                // 普通节点：唯一的下一个节点
                stateGraph.addEdge(node.getId(), outgoing.get(0).getTarget());
            }
        }
        // 2.2 每个分支连向汇合节点
        for (AiWorkflowRunGraph.Fork fork : graph.getForkMap().values()) {
            for (List<String> branch : fork.getBranches()) {
                stateGraph.addEdge(AiWorkflowGraphParser.getBranchGraphNodeId(branch), fork.getJoinNodeId());
            }
        }
        // 3. 编译：递归上限按节点数放宽，图无环，不会真正触达
        return stateGraph.compile(CompileConfig.builder().checkpointSaver(checkpointSaver)
                .recursionLimit(graph.getNodeMap().size() + 10).build());
    }

    /**
     * 把顺序链分支编成子图：START → n1 → … → nk → END。子图不挂 Saver、不设中断，结束后由官方并行节点按 key 合并状态
     *
     * @param graph  运行图
     * @param branch 分支的节点编号，按执行顺序
     * @param handle 执行句柄
     * @return 编译后的子图
     */
    private CompiledGraph<AgentState> compileBranch(AiWorkflowRunGraph graph, List<String> branch,
                                                    RunHandle handle) throws GraphStateException {
        // 1. 节点
        StateGraph<AgentState> branchGraph = new StateGraph<>(AgentState::new);
        for (String id : branch) {
            branchGraph.addNode(id, buildNodeAction(handle, graph.getNodeMap().get(id)));
        }
        // 2. 边：按顺序首尾相连
        branchGraph.addEdge(StateGraph.START, branch.get(0));
        for (int i = 0; i < branch.size() - 1; i++) {
            branchGraph.addEdge(branch.get(i), branch.get(i + 1));
        }
        branchGraph.addEdge(branch.get(branch.size() - 1), StateGraph.END);
        return branchGraph.compile(CompileConfig.builder().recursionLimit(branch.size() + 5).build());
    }

    /**
     * 构建 LangGraph4j 节点动作：在调用线程（运行线程或分支线程）中同步执行节点包装 {@link #runNode}
     */
    private AsyncNodeAction<AgentState> buildNodeAction(RunHandle handle, AiWorkflowRunGraph.Node node) {
        return AsyncNodeAction.node_async(state -> runNode(handle, node, state));
    }

    /**
     * 创建本运行的分支线程池：并发数见 {@link YudaoAiProperties.Workflow#getBranchConcurrency()}，超出的分支排队
     */
    private ThreadPoolExecutor createBranchExecutor() {
        return createExecutor(aiProperties.getWorkflow().getBranchConcurrency(), "ai-workflow-branch-", 30);
    }

    /**
     * 关闭本运行的分支线程池，并等待分支线程退出：其它分支的下一个节点开始前会停止，正在等待的节点已被取消
     *
     * 运行结束的异常处理与 finally 都会调用，第二次调用时线程池已终止，立即返回
     *
     * @param handle 执行句柄；没有并行分叉时没有分支线程池，直接返回
     */
    private void awaitBranchExecutor(RunHandle handle) {
        ThreadPoolExecutor executor = handle.branchExecutor;
        if (executor == null) {
            return;
        }
        // 不再接受新分支，等待已提交的分支退出；超时或被中断时强制中断
        executor.shutdown();
        try {
            if (!executor.awaitTermination(BRANCH_AWAIT_TIMEOUT.toMillis(), TimeUnit.MILLISECONDS)) {
                log.warn("[awaitBranchExecutor][运行({}) 分支线程未在 {} 内退出，强制中断]", handle.run.getId(), BRANCH_AWAIT_TIMEOUT);
                executor.shutdownNow();
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            executor.shutdownNow();
        }
    }

    /**
     * 释放本运行的检查点：正常结束时官方已释放，失败、停止时由这里释放；释放失败只记录日志
     *
     * @param checkpointSaver 检查点 Saver
     * @param runnableConfig  运行配置；编译前失败时为空，没有检查点，直接返回
     */
    private void releaseCheckpoints(AiWorkflowCheckpointSaver checkpointSaver, RunnableConfig runnableConfig) {
        if (runnableConfig == null) {
            return;
        }
        try {
            checkpointSaver.release(runnableConfig);
        } catch (Exception ex) {
            log.error("[releaseCheckpoints][运行({}) 释放检查点失败]", runnableConfig.threadId().orElse(null), ex);
        }
    }

    /**
     * 节点包装：在运行所属租户内执行单个节点，并记录节点运行
     *
     * @return 状态更新：节点编号 → 节点输出
     */
    private Map<String, Object> runNode(RunHandle handle, AiWorkflowRunGraph.Node node, AgentState state) {
        return TenantUtils.execute(handle.run.getTenantId(), () -> {
            // 1. 开始前：检查停止、最长执行时长
            checkContinue(handle);
            AiWorkflowNodeHandler nodeHandler = nodeHandlerMap.get(AiWorkflowNodeTypeEnum.valueOfType(node.getType()));
            LocalDateTime startTime = LocalDateTime.now();
            AiWorkflowNodeRunDO nodeRun = new AiWorkflowNodeRunDO().setRunId(handle.run.getId()).setNodeKey(node.getId())
                    .setIterationIndex(AiWorkflowNodeRunDO.ITERATION_INDEX_NONE)
                    .setStatus(AiWorkflowNodeRunStatusEnum.RUNNING.getStatus()).setRetryCount(0).setStartTime(startTime);
            workflowRunService.createWorkflowNodeRun(nodeRun);

            // 2. 执行
            AiWorkflowNodeContext context = new AiWorkflowNodeContext(handle.run.getId(), handle.run.getTenantId(),
                    handle.run.getUserId(), node, new HashMap<>(state.data()));
            Map<String, Object> inputs = null;
            int[] retryCount = {0};
            try {
                // 2.1 成功：记录输入、输出，输出写入状态供后续节点引用
                inputs = nodeHandler.buildInputs(context);
                AiWorkflowNodeResult result = executeNode(handle, nodeHandler, context, inputs, retryCount);
                Map<String, Object> outputs = result.getOutputs() != null ? result.getOutputs() : new LinkedHashMap<>();
                Map<String, Object> recordInputs = result.getInputs() != null ? result.getInputs() : inputs;
                // 成功结果写库失败（例如说被数据库拒绝）时节点失败、不进入下游；失败收尾不再带上同一输入
                inputs = null;
                updateNodeRun(nodeRun, AiWorkflowNodeRunStatusEnum.SUCCESS, recordInputs, outputs, null, retryCount[0]);
                Map<String, Object> update = new HashMap<>();
                update.put(node.getId(), outputs);
                return update;
            } catch (RunCanceledException ex) {
                // 2.2 已停止、其它分支失败：节点记为已取消
                finishNodeRun(nodeRun, AiWorkflowNodeRunStatusEnum.CANCELED, inputs, null, handle.getAbortMessage(), retryCount[0]);
                throw ex;
            } catch (Throwable ex) {
                // 2.3 执行中被中止（例如说等待中被中断）：同已取消
                if (handle.isAborted()) {
                    finishNodeRun(nodeRun, AiWorkflowNodeRunStatusEnum.CANCELED, inputs, null, handle.getAbortMessage(), retryCount[0]);
                    throw new RunCanceledException();
                }
                // 2.4 失败：业务异常、已知失败不打堆栈
                String message = ex instanceof RunFailedException ? ex.getMessage() : buildErrorMessage(ex);
                if (!(ex instanceof ServiceException) && !(ex instanceof RunFailedException)) {
                    log.warn("[runNode][运行({}) 节点({}) 执行失败]", handle.run.getId(), node.getId(), ex);
                }
                finishNodeRun(nodeRun, AiWorkflowNodeRunStatusEnum.FAILED, inputs, null, message, retryCount[0]);
                // 记录首个失败，并取消其它并行分支正在等待的节点
                String runMessage = "节点(" + node.getId() + ")执行失败：" + message;
                handle.fail(runMessage);
                throw new RunFailedException(runMessage);
            }
        });
    }

    /**
     * 执行节点：没有超时的节点直接在运行线程中执行；否则提交到节点线程，带超时等待，失败按配置重试
     *
     * 业务异常（模型不存在、参数不合法等）重试也不会成功，不重试
     *
     * @param handle      执行句柄
     * @param nodeHandler 节点处理器
     * @param context     上下文
     * @param inputs      {@link AiWorkflowNodeHandler#buildInputs} 的结果
     * @param retryCount  输出参数：已重试次数，失败时也用于记录
     * @return 执行结果
     * @throws Throwable 最后一次失败的异常；已停止时为 {@link RunCanceledException}
     */
    private AiWorkflowNodeResult executeNode(RunHandle handle, AiWorkflowNodeHandler nodeHandler,
                                             AiWorkflowNodeContext context, Map<String, Object> inputs, int[] retryCount) throws Throwable {
        // 1. 没有超时：直接在运行线程中执行，不重试
        Integer timeoutSeconds = nodeHandler.getTimeoutSeconds(context.getNode());
        if (timeoutSeconds == null) {
            return nodeHandler.execute(context, inputs);
        }
        // 2. 有超时：提交到节点线程，带超时等待，失败按配置重试
        int maxRetries = nodeHandler.getMaxRetries(context.getNode());
        long timeoutMillis = timeoutSeconds * 1000L;
        for (int attempt = 0; ; attempt++) {
            retryCount[0] = attempt;
            // 节点超时；配置了最长执行时长时，不超过运行剩余时长
            long waitMillis = timeoutMillis;
            if (handle.hasDeadline()) {
                long remainingMillis = handle.deadline - System.currentTimeMillis();
                if (remainingMillis <= 0) {
                    throw new RunFailedException("超过最长执行时长");
                }
                waitMillis = Math.min(timeoutMillis, remainingMillis);
            }
            // 2.1 提交到节点线程：线程满时直接失败，不排队
            Throwable error;
            Future<AiWorkflowNodeResult> future;
            try {
                future = nodeExecutor.submit(() -> TenantUtils.execute(context.getTenantId(),
                        () -> nodeHandler.execute(context, inputs)));
            } catch (RejectedExecutionException ex) {
                throw new RunFailedException("节点线程已满，请稍后再试");
            }
            // 2.2 登记后等待结果，停止时可以中断它
            handle.nodeFutures.add(future);
            try {
                // 登记前已停止（停止时还没登记，取消不到它）
                if (handle.isAborted()) {
                    future.cancel(true);
                }
                return future.get(waitMillis, TimeUnit.MILLISECONDS);
            } catch (TimeoutException ex) {
                future.cancel(true);
                if (waitMillis < timeoutMillis) {
                    throw new RunFailedException("超过最长执行时长");
                }
                error = new RunFailedException("执行超时（" + timeoutSeconds + " 秒）");
            } catch (CancellationException ex) {
                throw handle.isAborted() ? new RunCanceledException() : ex;
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                future.cancel(true);
                throw new RunCanceledException();
            } catch (ExecutionException ex) {
                error = ex.getCause() != null ? ex.getCause() : ex;
                if (error instanceof ServiceException) {
                    throw error;
                }
            } finally {
                handle.nodeFutures.remove(future);
            }
            // 2.3 失败：已停止时不再重试；未超过重试次数时重试
            if (handle.isAborted()) {
                throw new RunCanceledException();
            }
            if (attempt >= maxRetries) {
                throw error;
            }
            log.info("[executeNode][运行({}) 节点({}) 第 {} 次失败，重试：{}]", context.getRunId(), context.getNode().getId(),
                    attempt + 1, buildErrorMessage(error));
        }
    }

    /**
     * 节点开始前检查：已停止（本实例取消标记或库中状态）、其它并行分支已失败，则停止推进；超过最长执行时长则运行失败
     *
     * @param handle 执行句柄
     * @throws RunCanceledException 已停止、其它并行分支已失败
     * @throws RunFailedException   超过最长执行时长
     */
    private void checkContinue(RunHandle handle) {
        // 1. 本实例：取消标记、其它并行分支已失败
        if (handle.isAborted()) {
            throw new RunCanceledException();
        }
        // 2. 库中状态：其它实例上调用了停止、或已被清理为失败
        Integer status = workflowRunService.getWorkflowRunStatus(handle.run.getId());
        if (!AiWorkflowRunStatusEnum.isRunning(status)) {
            handle.canceled = true;
            throw new RunCanceledException();
        }
        // 3. 最长执行时长：未配置时不限
        if (handle.hasDeadline() && System.currentTimeMillis() >= handle.deadline) {
            throw new RunFailedException("超过最长执行时长（" + aiProperties.getWorkflow().getRunTimeout().toMinutes() + " 分钟）");
        }
    }

    /**
     * 失败、取消时结束节点运行：写库失败只记录日志，不影响运行的失败、取消流程
     *
     * 参数同 {@link #updateNodeRun}
     */
    private void finishNodeRun(AiWorkflowNodeRunDO nodeRun, AiWorkflowNodeRunStatusEnum status, Map<String, Object> inputs,
                               Map<String, Object> outputs, String errorMessage, int retryCount) {
        try {
            updateNodeRun(nodeRun, status, inputs, outputs, errorMessage, retryCount);
        } catch (Exception ex) {
            // 不抛出：调用方随后会抛出本节点的失败、取消，由运行收尾
            log.error("[finishNodeRun][运行({}) 节点({}) 更新节点运行失败]", nodeRun.getRunId(), nodeRun.getNodeKey(), ex);
        }
    }

    /**
     * 结束节点运行：只在仍为运行中时更新；输入、输出完整保存，不限制大小，写库失败时抛出异常
     *
     * @param nodeRun      节点运行
     * @param status       结束状态
     * @param inputs       输入快照，可为空
     * @param outputs      输出，可为空
     * @param errorMessage 失败、取消的原因，按 {@link #ERROR_MESSAGE_MAX_LENGTH} 截断
     * @param retryCount   重试次数
     */
    private void updateNodeRun(AiWorkflowNodeRunDO nodeRun, AiWorkflowNodeRunStatusEnum status, Map<String, Object> inputs,
                               Map<String, Object> outputs, String errorMessage, int retryCount) {
        LocalDateTime endTime = LocalDateTime.now();
        AiWorkflowNodeRunDO updateObj = new AiWorkflowNodeRunDO().setStatus(status.getStatus())
                .setInputs(inputs).setOutputs(outputs)
                .setErrorMessage(StrUtil.maxLength(errorMessage, ERROR_MESSAGE_MAX_LENGTH - 3))
                .setRetryCount(retryCount).setEndTime(endTime)
                .setDuration(Duration.between(nodeRun.getStartTime(), endTime).toMillis());
        workflowRunService.updateWorkflowNodeRunByIdAndStatus(nodeRun.getId(), AiWorkflowNodeRunStatusEnum.RUNNING.getStatus(), updateObj);
    }

    /**
     * 结束运行：只在仍为运行中时更新，停止（已取消）先到者生效
     *
     * 成功结果写库失败（例如说输出超过 outputs 列容量）时改为失败，避免运行一直停在运行中；失败结果写库失败只记录日志
     *
     * @param handle       执行句柄
     * @param status       结束状态：成功、失败
     * @param outputs      运行输出，仅成功时有值
     * @param errorMessage 失败原因，按 {@link #ERROR_MESSAGE_MAX_LENGTH} 截断
     */
    private void finishRun(RunHandle handle, AiWorkflowRunStatusEnum status, Map<String, Object> outputs, String errorMessage) {
        LocalDateTime endTime = LocalDateTime.now();
        AiWorkflowRunDO updateObj = new AiWorkflowRunDO().setStatus(status.getStatus()).setOutputs(outputs)
                .setErrorMessage(StrUtil.maxLength(errorMessage, ERROR_MESSAGE_MAX_LENGTH - 3))
                .setEndTime(endTime).setDuration(Duration.between(handle.run.getStartTime(), endTime).toMillis());
        try {
            int updated = workflowRunService.updateWorkflowRunByIdAndStatus(handle.run.getId(),
                    AiWorkflowRunStatusEnum.RUNNING.getStatus(), updateObj);
            if (updated == 0) {
                log.info("[finishRun][运行({}) 已不在运行中（已停止或已被清理），忽略结果({})]", handle.run.getId(), status);
            }
        } catch (Exception ex) {
            log.error("[finishRun][运行({}) 更新运行结果({})失败]", handle.run.getId(), status, ex);
            if (status == AiWorkflowRunStatusEnum.SUCCESS) {
                finishRun(handle, AiWorkflowRunStatusEnum.FAILED, null, "运行输出写入失败：" + buildErrorMessage(ex));
            }
        }
    }

    // ========== 工具方法 ==========

    /**
     * 构建失败原因：优先取业务异常（含被包装的）的提示，否则取根因的「类名: 消息」
     */
    private static String buildErrorMessage(Throwable ex) {
        // 1. 业务异常：直接取提示
        if (ex instanceof ServiceException serviceException) {
            return serviceException.getMessage();
        }
        // 2. 被包装的业务异常（例如说 ExecutionException、LangGraph4j 的 CompletionException）
        ServiceException serviceException = (ServiceException) ExceptionUtil.getCausedBy(ex, ServiceException.class);
        if (serviceException != null) {
            return serviceException.getMessage();
        }
        // 3. 其它：根因的「类名: 消息」，为空时取类名
        return StrUtil.blankToDefault(ExceptionUtil.getRootCauseMessage(ex), ex.getClass().getSimpleName());
    }

    /**
     * 本实例上一次运行的执行句柄
     */
    private static class RunHandle {

        /**
         * 没有截止时间：未配置最长执行时长
         */
        private static final long NO_DEADLINE = Long.MAX_VALUE;

        private final AiWorkflowRunDO run;
        /**
         * 最长执行时长的截止时间戳（毫秒）；未配置最长执行时长时为 {@link #NO_DEADLINE}
         */
        private final long deadline;
        /**
         * 是否已停止（停止接口、或节点开始前读到库中已不在运行中）
         */
        private volatile boolean canceled;
        /**
         * 首个失败节点的运行失败原因；并行时其它分支据此停止
         */
        private volatile String failedMessage;
        /**
         * 是否已中止推进：执行出现异常后，让仍在执行的并行分支停止
         */
        private volatile boolean aborted;
        /**
         * 正在等待的节点线程任务：串行时至多一个，并行分支时每个分支各一个
         */
        private final Set<Future<?>> nodeFutures = ConcurrentHashMap.newKeySet();
        /**
         * 并行分支线程池，有并行分叉时创建，运行结束时关闭
         */
        private volatile ThreadPoolExecutor branchExecutor;

        private RunHandle(AiWorkflowRunDO run, long deadline) {
            this.run = run;
            this.deadline = deadline;
        }

        private boolean hasDeadline() {
            return deadline != NO_DEADLINE;
        }

        private boolean isAborted() {
            return canceled || aborted || failedMessage != null;
        }

        /**
         * @return 被中止的节点记录的原因
         */
        private String getAbortMessage() {
            return canceled || failedMessage == null ? CANCELED_ERROR_MESSAGE : BRANCH_ABORTED_ERROR_MESSAGE;
        }

        /**
         * 记录首个失败，并取消全部正在等待的节点
         */
        private synchronized void fail(String message) {
            if (failedMessage == null) {
                failedMessage = message;
            }
            cancelNodeFutures();
        }

        private void cancelNodeFutures() {
            nodeFutures.forEach(future -> future.cancel(true));
        }

    }

    /**
     * 运行已停止：不再推进后续节点
     */
    static class RunCanceledException extends RuntimeException {

        RunCanceledException() {
            super(CANCELED_ERROR_MESSAGE, null, false, false);
        }

    }

    /**
     * 运行失败：消息即运行的失败原因
     */
    static class RunFailedException extends RuntimeException {

        RunFailedException(String message) {
            super(message, null, false, false);
        }

    }

}
