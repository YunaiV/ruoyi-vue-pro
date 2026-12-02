package cn.iocoder.yudao.module.ai1.service.workflow.engine;

import cn.hutool.core.exceptions.ExceptionUtil;
import cn.hutool.core.thread.ThreadFactoryBuilder;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import cn.iocoder.yudao.module.ai1.dal.dataobject.workflow.AiWorkflowNodeRunDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.workflow.AiWorkflowRunDO;
import cn.iocoder.yudao.module.ai1.dal.mysql.workflow.AiWorkflowNodeRunMapper;
import cn.iocoder.yudao.module.ai1.dal.mysql.workflow.AiWorkflowRunMapper;
import cn.iocoder.yudao.module.ai1.enums.workflow.AiWorkflowNodeRunStatusEnum;
import cn.iocoder.yudao.module.ai1.enums.workflow.AiWorkflowNodeTypeEnum;
import cn.iocoder.yudao.module.ai1.enums.workflow.AiWorkflowRunStatusEnum;
import cn.iocoder.yudao.module.ai1.framework.ai.config.YudaoAiProperties;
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
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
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
 *    成功结果写库失败时节点失败，不再推进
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
     * 运行输出的最大字节数（UTF-8），超出时运行失败
     */
    // TODO @AI：是不是按照我们之前说的，不限制噢？
    static final int RUN_OUTPUT_MAX_BYTES = 1024 * 1024;
    /**
     * 错误信息的最大长度
     */
    // TODO @AI：是不是按照我们之前说的，不限制噢？
    static final int ERROR_MESSAGE_MAX_LENGTH = 1024;
    /**
     * 残留运行的判定余量：开始时间早于（最长执行时长 + 余量）仍在运行中，视为执行实例中断
     */
    // TODO @AI：这个时间，对齐的哪个？
    static final Duration STALE_RUN_GRACE = Duration.ofMinutes(5);

    /**
     * 运行结束时，等待分支线程退出的最长时间
     */
    // TODO @AI：这个时间，对齐的哪个？
    static final Duration BRANCH_AWAIT_TIMEOUT = Duration.ofSeconds(30);

    // TODO @AI：注释；
    static final String STALE_RUN_ERROR_MESSAGE = "执行实例中断，请重新运行";
    // TODO @AI：注释；
        public static final String CANCELED_ERROR_MESSAGE = "运行已停止";
    // TODO @AI：注释；
    static final String BRANCH_ABORTED_ERROR_MESSAGE = "其它并行分支失败，已取消";

    // TODO @AI：这个是不是在 parser 里面，应该抽过去噢；
    /**
     * 顺序链分支编成子图后，在主图中的节点编号前缀，完整编号为 branch(首个节点编号)
     *
     * 1. 用户节点编号只含字母、数字、下划线、中划线，不含括号，不会与之冲突
     * 2. 不能以 "__" 开头：LangGraph4j 的 Node 校验会拒绝 "__" 前缀（保留给 __START__、__END__），编译时抛 GraphStateException
     */
    private static final String BRANCH_GRAPH_NODE_PREFIX = "branch";

    // TODO @AI：不应该调用 mapper，而是通过 service；
    @Resource
    private AiWorkflowRunMapper workflowRunMapper;
    @Resource
    private AiWorkflowNodeRunMapper workflowNodeRunMapper;

    @Resource
    private YudaoAiProperties aiProperties;

    @Resource
    private List<AiWorkflowNodeHandler> nodeHandlers;
    // TODO @AI：注释
    private Map<String, AiWorkflowNodeHandler> nodeHandlerMap;
    // TODO @AI：注释
    private ThreadPoolExecutor runExecutor;
    // TODO @AI：注释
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
    // TODO @AI：方法内注释；
    public void cancel(Long runId) {
        RunHandle handle = runHandleMap.get(runId);
        if (handle == null) {
            return;
        }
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
    // TODO @AI：方法内注释；
    public void failStaleRun(AiWorkflowRunDO run) {
        LocalDateTime now = LocalDateTime.now();
        // TODO @AI：updateObj 先声明出来哈。
        int updated = workflowRunMapper.updateByIdAndStatus(run.getId(), AiWorkflowRunStatusEnum.RUNNING.getStatus(),
                new AiWorkflowRunDO().setStatus(AiWorkflowRunStatusEnum.FAILED.getStatus())
                        .setErrorMessage(STALE_RUN_ERROR_MESSAGE).setEndTime(now)
                        .setDuration(Duration.between(run.getStartTime(), now).toMillis()));
        if (updated > 0) {
            // TODO @AI：updateObj 先声明出来哈。
            workflowNodeRunMapper.updateByRunIdAndStatus(run.getId(), AiWorkflowNodeRunStatusEnum.RUNNING.getStatus(),
                    new AiWorkflowNodeRunDO().setStatus(AiWorkflowNodeRunStatusEnum.FAILED.getStatus())
                            .setErrorMessage(STALE_RUN_ERROR_MESSAGE).setEndTime(now));
            log.warn("[failStaleRun][运行({}) 执行实例中断，已改为失败]", run.getId());
        }
    }

    /**
     * 服务启动时，清理残留运行：只处理开始时间早于（最长执行时长 + 余量）的，避免误伤其它实例上正在执行的运行；
     * 未配置最长执行时长时跳过
     */
    // TODO @AI：方法内注释；
    // TODO @AI：s 要改成 List 结尾；
    @EventListener(ApplicationReadyEvent.class)
    public void cleanStaleRuns() {
        LocalDateTime staleRunStartTime = getStaleRunStartTime();
        if (staleRunStartTime == null) {
            log.info("[cleanStaleRuns][未配置工作流运行最长时长，跳过按时长清理残留的工作流运行]");
            return;
        }
        try {
            TenantUtils.executeIgnore(() -> workflowRunMapper.selectListByStatusAndStartTimeLt(
                            AiWorkflowRunStatusEnum.RUNNING.getStatus(), staleRunStartTime)
                    .forEach(run -> TenantUtils.execute(run.getTenantId(), () -> failStaleRun(run))));
        } catch (Exception ex) {
            // 运行表未创建等情况，只记录日志，不影响启动
            log.error("[cleanStaleRuns][清理残留的工作流运行失败]", ex);
        }
    }

    // ========== 执行 ==========

    // TODO @AI：方法内注释；方法注释；
    void execute(AiWorkflowRunDO run, AiWorkflowRunGraph graph) {
        // 截止时间：配置了最长执行时长才计算，否则不限
        Duration runTimeout = aiProperties.getWorkflow().getRunTimeout();
        long deadline = isRunTimeoutEnabled(runTimeout)
                ? run.getStartTime().plus(runTimeout).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
                : RunHandle.NO_DEADLINE;
        RunHandle handle = new RunHandle(run, deadline);
        runHandleMap.put(run.getId(), handle);
        AiWorkflowCheckpointSaver checkpointSaver = new AiWorkflowCheckpointSaver(run.getId(), workflowRunMapper, null);
        RunnableConfig runnableConfig = null;
        try {
            // 1. 编译；有并行分叉时，为每个分叉指定本运行的分支线程池
            CompiledGraph<AgentState> compiledGraph = compile(graph, handle, checkpointSaver);
            RunnableConfig.Builder configBuilder = RunnableConfig.builder().threadId("wf-run-" + run.getId());
            if (!graph.forkMap().isEmpty()) {
                handle.branchExecutor = createBranchExecutor();
                graph.forkMap().keySet().forEach(forkNodeId ->
                        configBuilder.addParallelNodeExecutor(forkNodeId, handle.branchExecutor));
            }
            runnableConfig = configBuilder.build();

            // 2. 逐步推进，取最后一步的状态
            Map<String, Object> input = new HashMap<>();
            input.put(AiWorkflowRunGraph.STATE_PARAMS_KEY,
                    run.getInputs() != null ? new LinkedHashMap<>(run.getInputs()) : new LinkedHashMap<>());
            AgentState lastState = null;
            for (NodeOutput<AgentState> output : compiledGraph.stream(GraphInput.args(input), runnableConfig)) {
                lastState = output.state();
            }

            // 3. 成功：结束节点的输出即运行输出
            Object output = lastState != null ? lastState.data().get(graph.endNodeId()) : null;
            if (!(output instanceof Map<?, ?>)) {
                throw new RunFailedException("结束节点(" + graph.endNodeId() + ")没有输出");
            }
            @SuppressWarnings("unchecked")
            Map<String, Object> outputMap = (Map<String, Object>) output;
            if (JsonUtils.toJsonString(outputMap).getBytes(StandardCharsets.UTF_8).length > RUN_OUTPUT_MAX_BYTES) {
                throw new RunFailedException("结束节点的输出超过 1 MB");
            }
            finishRun(handle, AiWorkflowRunStatusEnum.SUCCESS, outputMap, null);
        } catch (Throwable ex) {
            // 1. 并行分支：先让其它分支停下并等分支线程退出，保证节点运行都已结束，再写运行结果
            handle.aborted = true;
            handle.cancelNodeFutures();
            awaitBranchExecutor(handle);
            // 2. 已停止：库中状态已由停止接口写入
            if (handle.canceled) {
                log.info("[execute][运行({}) 已停止]", run.getId());
                return;
            }
            // 3. 失败：并行时以首个失败的分支为准（官方并行节点可能先收到其它分支的取消）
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
     */
    // TODO @AI：方法内注释；方法注释；
    private CompiledGraph<AgentState> compile(AiWorkflowRunGraph graph, RunHandle handle,
                                              AiWorkflowCheckpointSaver checkpointSaver) throws GraphStateException {
        Map<String, List<String>> branchMap = graph.getBranchMap();
        StateGraph<AgentState> stateGraph = new StateGraph<>(AgentState::new);
        // 1.1 分支外的节点
        for (AiWorkflowRunGraph.Node node : graph.nodeMap().values()) {
            if (!branchMap.containsKey(node.id())) {
                stateGraph.addNode(node.id(), buildNodeAction(handle, node));
            }
        }
        // 1.2 并行分支
        for (AiWorkflowRunGraph.Fork fork : graph.forkMap().values()) {
            for (List<String> branch : fork.branches()) {
                if (branch.size() == 1) {
                    stateGraph.addNode(branch.get(0), buildNodeAction(handle, graph.nodeMap().get(branch.get(0))));
                } else {
                    stateGraph.addNode(getBranchGraphNodeId(branch), compileBranch(graph, branch, handle));
                }
            }
        }

        // 2.1 分支外节点的出边
        stateGraph.addEdge(StateGraph.START, graph.startNodeId());
        for (AiWorkflowRunGraph.Node node : graph.nodeMap().values()) {
            if (branchMap.containsKey(node.id())) {
                continue;
            }
            List<AiWorkflowRunGraph.Edge> outgoing = graph.outgoingMap().get(node.id());
            AiWorkflowRunGraph.Fork fork = graph.forkMap().get(node.id());
            if (node.id().equals(graph.endNodeId())) {
                stateGraph.addEdge(node.id(), StateGraph.END);
            } else if (AiWorkflowNodeTypeEnum.CONDITION.getType().equals(node.type())) {
                // 条件分支：出口（case:分支编号 / default）→ 唯一的下一个节点
                Map<String, String> mappings = new LinkedHashMap<>();
                outgoing.forEach(edge -> mappings.put(edge.sourceHandle(), edge.target()));
                stateGraph.addConditionalEdges(node.id(), AsyncEdgeAction.edge_async(state ->
                        AiWorkflowRunGraph.getConditionHandle(state.data().get(node.id()))), mappings);
            } else if (fork != null) {
                // 并行分叉：同一节点多条边，官方编译为并行节点
                for (List<String> branch : fork.branches()) {
                    stateGraph.addEdge(node.id(), getBranchGraphNodeId(branch));
                }
            } else {
                stateGraph.addEdge(node.id(), outgoing.get(0).target());
            }
        }
        // 2.2 每个分支连向汇合节点
        for (AiWorkflowRunGraph.Fork fork : graph.forkMap().values()) {
            for (List<String> branch : fork.branches()) {
                stateGraph.addEdge(getBranchGraphNodeId(branch), fork.joinNodeId());
            }
        }
        return stateGraph.compile(CompileConfig.builder().checkpointSaver(checkpointSaver)
                .recursionLimit(graph.nodeMap().size() + 10).build());
    }

    /**
     * 把顺序链分支编成子图：START → n1 → … → nk → END。子图不挂 Saver、不设中断，结束后由官方并行节点按 key 合并状态
     */
    // TODO @AI：方法内注释；方法注释；
    private CompiledGraph<AgentState> compileBranch(AiWorkflowRunGraph graph, List<String> branch,
                                                    RunHandle handle) throws GraphStateException {
        StateGraph<AgentState> branchGraph = new StateGraph<>(AgentState::new);
        for (String id : branch) {
            branchGraph.addNode(id, buildNodeAction(handle, graph.nodeMap().get(id)));
        }
        branchGraph.addEdge(StateGraph.START, branch.get(0));
        for (int i = 0; i < branch.size() - 1; i++) {
            branchGraph.addEdge(branch.get(i), branch.get(i + 1));
        }
        branchGraph.addEdge(branch.get(branch.size() - 1), StateGraph.END);
        return branchGraph.compile(CompileConfig.builder().recursionLimit(branch.size() + 5).build());
    }

    // TODO @AI：方法内注释；方法注释；
    private AsyncNodeAction<AgentState> buildNodeAction(RunHandle handle, AiWorkflowRunGraph.Node node) {
        return AsyncNodeAction.node_async(state -> runNode(handle, node, state));
    }

    /**
     * @return 分支在主图中的节点编号：1 个节点时为该节点，顺序链时为子图节点
     */
    static String getBranchGraphNodeId(List<String> branch) {
        return branch.size() == 1 ? branch.get(0) : BRANCH_GRAPH_NODE_PREFIX + "(" + branch.get(0) + ")";
    }

    // TODO @AI：方法内注释；方法注释；
    private ThreadPoolExecutor createBranchExecutor() {
        return createExecutor(aiProperties.getWorkflow().getBranchConcurrency(), "ai-workflow-branch-", 30);
    }

    /**
     * 关闭本运行的分支线程池，并等待分支线程退出：其它分支的下一个节点开始前会停止，正在等待的节点已被取消
     */
    // TODO @AI：方法内注释；方法注释；
    private void awaitBranchExecutor(RunHandle handle) {
        ThreadPoolExecutor executor = handle.branchExecutor;
        if (executor == null) {
            return;
        }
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

    // TODO @AI：方法内注释；方法注释；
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
            AiWorkflowNodeHandler nodeHandler = nodeHandlerMap.get(node.type());
            LocalDateTime startTime = LocalDateTime.now();
            AiWorkflowNodeRunDO nodeRun = new AiWorkflowNodeRunDO().setRunId(handle.run.getId()).setNodeKey(node.id())
                    .setIterationIndex(AiWorkflowNodeRunDO.ITERATION_INDEX_NONE)
                    .setStatus(AiWorkflowNodeRunStatusEnum.RUNNING.getStatus()).setRetryCount(0).setStartTime(startTime);
            workflowNodeRunMapper.insert(nodeRun);

            // 2. 执行
            AiWorkflowNodeContext context = new AiWorkflowNodeContext(handle.run.getId(), handle.run.getTenantId(),
                    handle.run.getUserId(), node, new HashMap<>(state.data()));
            Map<String, Object> input = null;
            int[] retryCount = {0};
            try {
                input = nodeHandler.buildInput(context);
                AiWorkflowNodeResult result = executeNode(handle, nodeHandler, context, input, retryCount);
                Map<String, Object> output = result.output() != null ? result.output() : new LinkedHashMap<>();
                Map<String, Object> recordInput = result.input() != null ? result.input() : input;
                // 成功结果写库失败（例如说被数据库拒绝）时节点失败、不进入下游；失败收尾不再带上同一输入
                input = null;
                updateNodeRun(nodeRun, AiWorkflowNodeRunStatusEnum.SUCCESS, recordInput, output, null, retryCount[0]);
                Map<String, Object> update = new HashMap<>();
                update.put(node.id(), output);
                return update;
            } catch (RunCanceledException ex) {
                finishNodeRun(nodeRun, AiWorkflowNodeRunStatusEnum.CANCELED, input, null, handle.getAbortMessage(), retryCount[0]);
                throw ex;
            } catch (Throwable ex) {
                if (handle.isAborted()) {
                    finishNodeRun(nodeRun, AiWorkflowNodeRunStatusEnum.CANCELED, input, null, handle.getAbortMessage(), retryCount[0]);
                    throw new RunCanceledException();
                }
                String message = ex instanceof RunFailedException ? ex.getMessage() : buildErrorMessage(ex);
                if (!(ex instanceof ServiceException) && !(ex instanceof RunFailedException)) {
                    log.warn("[runNode][运行({}) 节点({}) 执行失败]", handle.run.getId(), node.id(), ex);
                }
                finishNodeRun(nodeRun, AiWorkflowNodeRunStatusEnum.FAILED, input, null, message, retryCount[0]);
                // 记录首个失败，并取消其它并行分支正在等待的节点
                String runMessage = "节点(" + node.id() + ")执行失败：" + message;
                handle.fail(runMessage);
                throw new RunFailedException(runMessage);
            }
        });
    }

    /**
     * 执行节点：没有超时的节点直接在运行线程中执行；否则提交到节点线程，带超时等待，失败按配置重试
     *
     * 业务异常（模型不存在、参数不合法等）重试也不会成功，不重试
     */
    // TODO @AI：方法内注释；方法注释；
    private AiWorkflowNodeResult executeNode(RunHandle handle, AiWorkflowNodeHandler nodeHandler,
                                             AiWorkflowNodeContext context, Map<String, Object> input, int[] retryCount) throws Throwable {
        Integer timeoutSeconds = nodeHandler.getTimeoutSeconds(context.node());
        if (timeoutSeconds == null) {
            return nodeHandler.execute(context, input);
        }
        int maxRetries = nodeHandler.getMaxRetries(context.node());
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
            Throwable error;
            Future<AiWorkflowNodeResult> future;
            try {
                future = nodeExecutor.submit(() -> TenantUtils.execute(context.tenantId(),
                        () -> nodeHandler.execute(context, input)));
            } catch (RejectedExecutionException ex) {
                throw new RunFailedException("节点线程已满，请稍后再试");
            }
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
            if (handle.isAborted()) {
                throw new RunCanceledException();
            }
            if (attempt >= maxRetries) {
                throw error;
            }
            log.info("[executeNode][运行({}) 节点({}) 第 {} 次失败，重试：{}]", context.runId(), context.node().id(),
                    attempt + 1, buildErrorMessage(error));
        }
    }

    /**
     * 节点开始前检查：已停止（本实例取消标记或库中状态）、其它并行分支已失败，则停止推进；超过最长执行时长则运行失败
     */
    // TODO @AI：方法内注释；方法注释；
    private void checkContinue(RunHandle handle) {
        if (handle.isAborted()) {
            throw new RunCanceledException();
        }
        Integer status = workflowRunMapper.selectStatusById(handle.run.getId());
        if (!AiWorkflowRunStatusEnum.isRunning(status)) {
            handle.canceled = true;
            throw new RunCanceledException();
        }
        if (handle.hasDeadline() && System.currentTimeMillis() >= handle.deadline) {
            throw new RunFailedException("超过最长执行时长（" + aiProperties.getWorkflow().getRunTimeout().toMinutes() + " 分钟）");
        }
    }

    /**
     * 失败、取消时结束节点运行：写库失败只记录日志，不影响运行的失败、取消流程
     */
    // TODO @AI：方法内注释；方法注释；
    private void finishNodeRun(AiWorkflowNodeRunDO nodeRun, AiWorkflowNodeRunStatusEnum status, Map<String, Object> input,
                               Map<String, Object> output, String errorMessage, int retryCount) {
        try {
            updateNodeRun(nodeRun, status, input, output, errorMessage, retryCount);
        } catch (Exception ex) {
            log.error("[finishNodeRun][运行({}) 节点({}) 更新节点运行失败]", nodeRun.getRunId(), nodeRun.getNodeKey(), ex);
        }
    }

    // TODO @AI：方法内注释；方法注释；
    private void updateNodeRun(AiWorkflowNodeRunDO nodeRun, AiWorkflowNodeRunStatusEnum status, Map<String, Object> input,
                               Map<String, Object> output, String errorMessage, int retryCount) {
        LocalDateTime endTime = LocalDateTime.now();
        workflowNodeRunMapper.updateByIdAndStatus(nodeRun.getId(), AiWorkflowNodeRunStatusEnum.RUNNING.getStatus(),
                new AiWorkflowNodeRunDO().setStatus(status.getStatus())
                        .setInputs(input).setOutputs(output)
                        .setErrorMessage(StrUtil.maxLength(errorMessage, ERROR_MESSAGE_MAX_LENGTH - 3))
                        .setRetryCount(retryCount).setEndTime(endTime)
                        .setDuration(Duration.between(nodeRun.getStartTime(), endTime).toMillis()));
    }

    /**
     * 结束运行：只在仍为运行中时更新，停止（已取消）先到者生效
     */
    // TODO @AI：方法内注释；方法注释；
    private void finishRun(RunHandle handle, AiWorkflowRunStatusEnum status, Map<String, Object> output, String errorMessage) {
        LocalDateTime endTime = LocalDateTime.now();
        try {
            // TODO @AI：new 处来一个对象先？
            int updated = workflowRunMapper.updateByIdAndStatus(handle.run.getId(), AiWorkflowRunStatusEnum.RUNNING.getStatus(),
                    new AiWorkflowRunDO().setStatus(status.getStatus()).setOutputs(output)
                            .setErrorMessage(StrUtil.maxLength(errorMessage, ERROR_MESSAGE_MAX_LENGTH - 3))
                            .setEndTime(endTime).setDuration(Duration.between(handle.run.getStartTime(), endTime).toMillis()));
            if (updated == 0) {
                log.info("[finishRun][运行({}) 已不在运行中（已停止或已被清理），忽略结果({})]", handle.run.getId(), status);
            }
        } catch (Exception ex) {
            log.error("[finishRun][运行({}) 更新运行结果失败]", handle.run.getId(), ex);
        }
    }

    // ========== 工具方法 ==========

    // TODO @AI：方法内注释；
    private static String buildErrorMessage(Throwable ex) {
        if (ex instanceof ServiceException serviceException) {
            return serviceException.getMessage();
        }
        ServiceException serviceException = (ServiceException) ExceptionUtil.getCausedBy(ex, ServiceException.class);
        if (serviceException != null) {
            return serviceException.getMessage();
        }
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
