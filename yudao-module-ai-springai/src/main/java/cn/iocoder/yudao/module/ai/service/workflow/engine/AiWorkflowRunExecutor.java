package cn.iocoder.yudao.module.ai.service.workflow.engine;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.exceptions.ExceptionUtil;
import cn.hutool.core.thread.ThreadFactoryBuilder;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import cn.iocoder.yudao.module.ai.dal.dataobject.workflow.AiWorkflowNodeRunDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.workflow.AiWorkflowRunDO;
import cn.iocoder.yudao.module.ai.enums.workflow.AiWorkflowNodeRunStatusEnum;
import cn.iocoder.yudao.module.ai.enums.workflow.AiWorkflowNodeTypeEnum;
import cn.iocoder.yudao.module.ai.enums.workflow.AiWorkflowRunStatusEnum;
import cn.iocoder.yudao.module.ai.framework.ai.config.YudaoAiProperties;
import cn.iocoder.yudao.module.ai.service.workflow.AiWorkflowRunService;
import cn.iocoder.yudao.module.ai.service.workflow.graph.AiWorkflowGraphParser;
import cn.iocoder.yudao.module.ai.service.workflow.graph.AiWorkflowRunGraph;
import cn.iocoder.yudao.module.ai.service.workflow.graph.AiWorkflowRunGraphValidator;
import cn.iocoder.yudao.module.ai.service.workflow.node.AiWorkflowNodeContext;
import cn.iocoder.yudao.module.ai.service.workflow.node.AiWorkflowNodeHandler;
import cn.iocoder.yudao.module.ai.service.workflow.node.AiWorkflowNodeResult;
import com.alibaba.fastjson2.JSON;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import jakarta.annotation.Resource;
import lombok.Value;
import lombok.experimental.Accessors;
import lombok.extern.slf4j.Slf4j;
import org.bsc.async.AsyncGenerator;
import org.bsc.langgraph4j.CompileConfig;
import org.bsc.langgraph4j.CompiledGraph;
import org.bsc.langgraph4j.GraphInput;
import org.bsc.langgraph4j.GraphResult;
import org.bsc.langgraph4j.GraphStateException;
import org.bsc.langgraph4j.NodeOutput;
import org.bsc.langgraph4j.RunnableConfig;
import org.bsc.langgraph4j.StateGraph;
import org.bsc.langgraph4j.action.AsyncEdgeAction;
import org.bsc.langgraph4j.action.AsyncNodeAction;
import org.bsc.langgraph4j.checkpoint.Checkpoint;
import org.bsc.langgraph4j.state.AgentState;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Lazy;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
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
import static cn.iocoder.yudao.module.ai.enums.ErrorCodeConstants.WORKFLOW_NODE_OUTPUT_INVALID;

/**
 * AI 工作流运行执行器：把校验通过的运行图编译为 LangGraph4j 图，在运行线程中逐步推进，并把运行、节点的状态写库
 *
 * 1. 线程：每个运行占用一个运行线程直到结束；有超时的节点（大模型、知识检索）提交到节点线程，运行线程带超时等待结果。
 *    并发数见 {@link YudaoAiProperties.Workflow}，默认不限；配置上限时，运行、并行分支超出的按提交顺序排队，节点线程满时节点直接失败
 * 2. 节点包装：插入节点运行（运行中）→ 解析引用得到输入 → 执行（超时、重试）→ 更新为成功 / 失败 / 已取消，完整记录输入、输出；
 *    成功结果写库失败时节点失败，不再推进；运行、节点运行的读写都通过 {@link AiWorkflowRunService}
 * 3. 停止：协作式。停止接口先在一个事务中提交运行、运行中节点运行的已取消，再通知本实例的执行句柄；
 *    每个节点开始前检查本实例的取消标记与库中的运行状态（跨实例也能生效）；节点结果（成功、失败）与运行状态在同一事务中
 *    按「先运行、再节点运行」条件写入，与停止串行，停止之后不会再写成功、失败；本实例正在等待的节点线程会被中断
 * 4. 条件分支：节点输出命中的分支，条件边据此路由到唯一的下一个节点；未命中出口上的节点不执行、不写节点运行
 * 5. 并行分叉：用 LangGraph4j 官方并行节点（同一节点多条边）执行，顺序链分支编成子图挂为一个节点；
 *    每个运行一个分支线程池（addParallelNodeExecutor）；全部分支完成后由官方并行节点一次合并状态，再执行汇合节点。
 *    官方并行节点任一分支失败时只让整步失败，不取消其它分支，所以由这里补上：记录首个失败、取消全部在途节点、
 *    其它分支的下一个节点不再开始（记为已取消），等分支线程都退出后再写运行失败
 * 6. 检查点：每个运行一个 {@link AiWorkflowCheckpointSaver}（官方 AbstractCheckpointSaver），内存只留最新一个；
 *    挂起时写库、可从库中恢复；运行结束即释放
 * 7. 租户：运行线程、分支线程、节点线程都在运行所属租户内执行，不依赖线程上下文透传
 * 8. 循环：用 LangGraph4j 原生回边编译，循环节点 → 循环体入口 → … → 出口 → 循环节点，循环节点按进度路由进入循环体或离开，
 *    进度保存在状态的 __loop__:循环节点编号 中（随检查点持久化）。每轮开始前清空循环体内节点的上一轮输出；
 *    体内节点每轮写一条节点运行（iteration_index 为轮次），循环节点自身一条（-1），全部轮次结束时写入收集的输出
 * 9. 人工确认：编译时对确认节点设置 interruptBefore。执行到确认节点前挂起：在一个事务中运行改为等待确认、写入检查点、插入等待确认的节点运行，
 *    释放运行线程。提交确认时运行改为运行中、确认结果写入确认节点的节点运行，库中检查点保留；{@link #resume} 的运行线程开始时先领取
 *    （库中检查点仍是本请求带的才清空，先到者生效，滞后请求领取不到下一次等待的），再从检查点继续（可以换实例），
 *    确认结果经状态的 __confirm__ 交给确认节点。
 *    挂起事务提交前中断的，同执行中途中断；领取前进程中断（重启、排队中停机）的，启动时由 {@link #resumeConfirmedRunList} 再恢复；
 *    领取之后中断的不重放（已执行的节点可能有副作用），按残留运行处理
 *
 * 未实现：跨实例中断正在执行的节点（其它实例只在下一个节点开始前读到停止）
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
     * 服务停止时，等待运行线程收尾的最长时间
     *
     * 不对齐某个配置，是兜底值：运行线程已被中断，正常很快把运行改为失败；超时后不再等待，避免拖慢停机，未收尾的按残留运行处理
     */
    static final Duration SHUTDOWN_AWAIT_TIMEOUT = Duration.ofSeconds(10);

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

    /**
     * 循环节点的条件边出口：进入循环体
     */
    private static final String LOOP_HANDLE_BODY = "body";
    /**
     * 循环节点的条件边出口：离开循环
     */
    private static final String LOOP_HANDLE_EXIT = "exit";
    /**
     * 循环进度的字段：items 本次遍历的元素、index 当前轮次（未开始为 -1）、collected 各输出逐轮收集的值、done 是否已结束、
     * nodeRunId 循环节点的节点运行编号、startTime 循环开始时间（毫秒时间戳）
     */
    private static final String LOOP_ITEMS = "items";
    /**
     * 循环状态的字段：当前轮次下标
     */
    private static final String LOOP_INDEX = "index";
    /**
     * 循环状态的字段：已收集的结果
     */
    private static final String LOOP_COLLECTED = "collected";
    /**
     * 循环状态的字段：是否已结束
     */
    private static final String LOOP_DONE = "done";
    /**
     * 循环状态的字段：节点运行编号
     */
    private static final String LOOP_NODE_RUN_ID = "nodeRunId";
    /**
     * 循环状态的字段：开始时间
     */
    private static final String LOOP_START_TIME = "startTime";
    /**
     * 人工确认提交内容的字段，见 {@link #buildConfirmSubmission}：nodeRunId 确认节点的节点运行编号、nodeKey 节点编号、
     * iterationIndex 轮次、startTime 节点运行开始时间（毫秒时间戳）、outputs 确认结果（即确认节点的输出）
     */
    public static final String CONFIRM_NODE_RUN_ID = "nodeRunId";
    /**
     * 人工确认状态的字段：节点标识
     */
    public static final String CONFIRM_NODE_KEY = "nodeKey";
    /**
     * 人工确认状态的字段：循环轮次下标
     */
    public static final String CONFIRM_ITERATION_INDEX = "iterationIndex";
    /**
     * 人工确认状态的字段：开始时间
     */
    public static final String CONFIRM_START_TIME = "startTime";
    /**
     * 人工确认状态的字段：节点输出
     */
    public static final String CONFIRM_OUTPUTS = "outputs";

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

    /**
     * 初始化：按节点类型索引节点处理器，按配置创建运行线程池、节点线程池
     */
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

    /**
     * 创建守护线程的线程工厂，避免线程池阻止 JVM 退出
     *
     * @param namePrefix 线程名前缀
     * @return 线程工厂
     */
    private static ThreadFactory buildThreadFactory(String namePrefix) {
        return ThreadFactoryBuilder.create().setNamePrefix(namePrefix).setDaemon(true).build();
    }

    /**
     * 关闭：中断运行线程、节点线程，并在限定时间内等待运行线程收尾
     */
    @PreDestroy
    public void destroy() {
        runExecutor.shutdownNow();
        nodeExecutor.shutdownNow();
        // 等运行线程收尾（被中断的运行改为失败）后再继续关闭，避免数据源先关闭、运行停在运行中；超时后不再等待，由残留清理兜底
        try {
            if (!runExecutor.awaitTermination(SHUTDOWN_AWAIT_TIMEOUT.toMillis(), TimeUnit.MILLISECONDS)) {
                log.warn("[destroy][等待工作流运行线程收尾超时({}) 秒]", SHUTDOWN_AWAIT_TIMEOUT.getSeconds());
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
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
        runExecutor.execute(() -> TenantUtils.execute(run.getTenantId(), () -> execute(run, graph, null)));
    }

    /**
     * 提交确认后，从库中的检查点继续执行：调用方已把运行从等待确认改为运行中（保留库中检查点）、
     * 确认节点运行改为运行中并写入确认结果
     *
     * 运行线程开始时先领取（清空库中检查点，先到者生效）；领取不到说明已被停止、或已由其它实例恢复，不再执行
     *
     * @param run            运行
     * @param graph          校验通过的运行图（本次运行冗余保存的图）
     * @param checkpointJson 挂起时写库的检查点 JSON
     * @throws RejectedExecutionException 运行线程池已关闭（服务停止中）
     */
    public void resume(AiWorkflowRunDO run, AiWorkflowRunGraph graph, String checkpointJson) {
        ResumeRequest resumeRequest = new ResumeRequest(checkpointJson, LocalDateTime.now());
        runExecutor.execute(() -> TenantUtils.execute(run.getTenantId(), () -> execute(run, graph, resumeRequest)));
    }

    /**
     * 获得已提交确认、等待恢复的确认节点运行：检查点的下一个节点即确认节点，其节点运行为运行中、并已写入确认结果
     *
     * @param runId          运行编号
     * @param graph          运行图
     * @param checkpointJson 库中的检查点 JSON
     * @return 节点运行；不是已提交确认的状态（例如说挂起写库的中途）时为 null
     */
    private AiWorkflowNodeRunDO getConfirmedNodeRun(Long runId, AiWorkflowRunGraph graph, String checkpointJson) {
        Checkpoint checkpoint = AiWorkflowCheckpointSaver.decode(checkpointJson);
        AiWorkflowRunGraph.Node node = graph.getNodeMap().get(checkpoint.getNextNodeId());
        if (node == null || !AiWorkflowNodeTypeEnum.CONFIRM.getType().equals(node.getType())) {
            return null;
        }
        AiWorkflowNodeRunDO nodeRun = workflowRunService.getWorkflowNodeRunByRunIdAndNodeKeyAndIterationIndex(runId, node.getId(),
                getIterationIndex(node, checkpoint.getState()));
        if (nodeRun == null || !AiWorkflowNodeRunStatusEnum.RUNNING.getStatus().equals(nodeRun.getStatus())
                || nodeRun.getOutputs() == null) {
            return null;
        }
        return nodeRun;
    }

    /**
     * 构建人工确认的提交内容，恢复执行时写入状态的 {@link AiWorkflowRunGraph#STATE_CONFIRM_KEY}
     *
     * @param nodeRun 已提交确认的节点运行，输出为确认结果
     * @return 提交内容
     */
    private static Map<String, Object> buildConfirmSubmission(AiWorkflowNodeRunDO nodeRun) {
        Map<String, Object> submission = new LinkedHashMap<>();
        submission.put(CONFIRM_NODE_RUN_ID, nodeRun.getId());
        submission.put(CONFIRM_NODE_KEY, nodeRun.getNodeKey());
        submission.put(CONFIRM_ITERATION_INDEX, nodeRun.getIterationIndex());
        submission.put(CONFIRM_START_TIME, nodeRun.getStartTime().atZone(ZoneId.systemDefault()).toInstant().toEpochMilli());
        submission.put(CONFIRM_OUTPUTS, nodeRun.getOutputs());
        return submission;
    }

    /**
     * 停止本实例上的运行：设置取消标记，并中断全部正在等待的节点线程（并行分支时可能有多个）。库中状态由调用方先行提交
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
        if (failRunningRun(run, STALE_RUN_ERROR_MESSAGE)) {
            log.warn("[failStaleRun][运行({}) 执行实例中断，已改为失败]", run.getId());
        }
    }

    /**
     * 不在本实例执行的运行改为失败：只在仍为运行中时更新，已结束、已停止的不处理；运行中的节点同时改为失败
     *
     * @param run          运行
     * @param errorMessage 失败原因
     * @return 是否改为失败
     */
    private boolean failRunningRun(AiWorkflowRunDO run, String errorMessage) {
        // 1. 运行改为失败
        LocalDateTime now = LocalDateTime.now();
        AiWorkflowRunDO updateObj = new AiWorkflowRunDO().setStatus(AiWorkflowRunStatusEnum.FAILED.getStatus())
                .setErrorMessage(errorMessage).setEndTime(now)
                .setDuration(Duration.between(run.getStartTime(), now).toMillis());
        int updated = workflowRunService.updateWorkflowRunByIdAndStatus(run.getId(),
                AiWorkflowRunStatusEnum.RUNNING.getStatus(), updateObj);
        if (updated == 0) {
            return false;
        }
        // 2. 运行中的节点同时改为失败
        AiWorkflowNodeRunDO nodeRunUpdateObj = new AiWorkflowNodeRunDO().setStatus(AiWorkflowNodeRunStatusEnum.FAILED.getStatus())
                .setErrorMessage(errorMessage).setEndTime(now);
        workflowRunService.updateWorkflowNodeRunListByRunIdAndStatus(run.getId(), AiWorkflowNodeRunStatusEnum.RUNNING.getStatus(),
                nodeRunUpdateObj);
        return true;
    }

    /**
     * 服务启动时，清理残留运行：只处理开始时间早于（最长执行时长 + 余量）的，避免误伤其它实例上正在执行的运行；
     * 未配置最长执行时长时跳过。之后恢复已提交确认、还没开始恢复执行的运行，见 {@link #resumeConfirmedRunList}
     */
    @EventListener(ApplicationReadyEvent.class)
    public void cleanStaleRunList() {
        // 1. 等待确认已超时的运行改为失败：没有定时任务，启动时扫描一次，其余在提交确认、查看详情时判断
        try {
            TenantUtils.executeIgnore(() -> workflowRunService.getWorkflowRunListByStatus(AiWorkflowRunStatusEnum.WAITING.getStatus())
                    .forEach(run -> TenantUtils.execute(run.getTenantId(), () -> workflowRunService.expireWorkflowRunIfTimeout(run))));
        } catch (Exception ex) {
            log.error("[cleanStaleRunList][清理等待确认超时的工作流运行失败]", ex);
        }
        // 2. 残留运行：跨租户查询，再在各自租户内改为失败；未配置最长执行时长时无法区分残留与长时间运行，跳过
        LocalDateTime staleRunStartTime = getStaleRunStartTime();
        if (staleRunStartTime == null) {
            log.info("[cleanStaleRunList][未配置工作流运行最长时长，跳过按时长清理残留的工作流运行]");
        } else {
            try {
                TenantUtils.executeIgnore(() -> workflowRunService.getWorkflowRunListByStatusAndStartTimeLt(
                                AiWorkflowRunStatusEnum.RUNNING.getStatus(), staleRunStartTime)
                        .forEach(run -> TenantUtils.execute(run.getTenantId(), () -> failStaleRun(run))));
            } catch (Exception ex) {
                // 运行表未创建等情况，只记录日志，不影响启动
                log.error("[cleanStaleRunList][清理残留的工作流运行失败]", ex);
            }
        }
        // 3. 已提交确认、还没开始恢复执行的运行：再恢复
        resumeConfirmedRunList();
    }

    /**
     * 恢复已提交确认、还没开始恢复执行的运行：提交确认后、运行线程领取前进程中断（例如说重启、排队中停机）时，
     * 运行停在运行中，库中检查点与确认节点运行中的确认结果都保留。多个实例同时启动时各自提交，由领取保证只执行一次
     */
    void resumeConfirmedRunList() {
        List<AiWorkflowRunDO> runs;
        try {
            runs = TenantUtils.executeIgnore(() -> workflowRunService.getWorkflowRunListToResume());
        } catch (Exception ex) {
            log.error("[resumeConfirmedRunList][查询待恢复的工作流运行失败]", ex);
            return;
        }
        for (AiWorkflowRunDO run : runs) {
            try {
                TenantUtils.execute(run.getTenantId(), () -> resumeConfirmedRun(run));
            } catch (Exception ex) {
                log.error("[resumeConfirmedRunList][运行({}) 恢复失败]", run.getId(), ex);
            }
        }
    }

    /**
     * 启动时恢复一个带检查点的运行：运行图不通过校验时改为失败；检查点无法解析时转交运行线程改为失败；
     * 只有已提交确认的才转交运行线程从检查点继续，其余跳过
     *
     * @param run 运行
     */
    private void resumeConfirmedRun(AiWorkflowRunDO run) {
        // 1. 运行图：创建时已校验，当前校验不通过时无法恢复，改为失败
        AiWorkflowRunGraphValidator.Result result = AiWorkflowRunGraphValidator.validate(workflowRunService.getWorkflowRunGraph(run));
        if (CollUtil.isNotEmpty(result.getErrors())) {
            failRunningRun(run, "运行图校验不通过，无法恢复：" + result.getErrors().get(0).getMessage());
            return;
        }
        // 2. 检查点无法解析：转交运行线程，按本检查点领取成功后改为失败（同恢复执行时的坏检查点）；已被停止、领取时不处理
        try {
            AiWorkflowCheckpointSaver.decode(run.getCheckpoint());
        } catch (Exception ex) {
            log.warn("[resumeConfirmedRun][运行({}) 检查点无法解析，转交运行线程改为失败]", run.getId(), ex);
            resume(run, result.getGraph(), run.getCheckpoint());
            return;
        }
        // 3. 只恢复已提交确认的：没有确认结果（例如说挂起与写检查点还不在同一事务时，中途中断留下的）不恢复
        if (getConfirmedNodeRun(run.getId(), result.getGraph(), run.getCheckpoint()) == null) {
            log.warn("[resumeConfirmedRun][运行({}) 有检查点但没有已提交的确认，跳过]", run.getId());
            return;
        }
        resume(run, result.getGraph(), run.getCheckpoint());
        log.info("[resumeConfirmedRun][运行({}) 已提交确认，重新提交恢复执行]", run.getId());
    }

    // ========== 执行 ==========

    /**
     * 在运行线程中执行一个运行：编译 → 逐步推进 → 写运行结果；结束后释放本运行的分支线程池、检查点
     *
     * 1. 成功：结束节点的输出即运行输出
     * 2. 失败：以首个失败的节点为准（并行时其它分支被取消）；停止时库中状态已由停止接口写入，这里不再写
     * 3. 挂起：执行到人工确认节点前，运行改为等待确认，见 {@link #suspend}
     *
     * @param run           运行
     * @param graph         校验通过的运行图
     * @param resumeRequest 提交确认后的恢复请求；新运行为 null
     */
    void execute(AiWorkflowRunDO run, AiWorkflowRunGraph graph, ResumeRequest resumeRequest) {
        // 0. 恢复执行：先领取（库中检查点仍是本请求带的才清空，先到者生效）。领取不到说明已被停止、已由其它实例恢复，
        // 或本请求已滞后（运行已进入下一次等待）；领取出错时保持待恢复，由下次启动再恢复
        if (resumeRequest != null) {
            try {
                if (!workflowRunService.claimWorkflowRunResume(run.getId(), resumeRequest.getCheckpointJson())) {
                    log.info("[execute][运行({}) 已不在待恢复状态（已停止、已由其它实例恢复或请求已滞后），不再执行]", run.getId());
                    return;
                }
            } catch (Exception ex) {
                log.error("[execute][运行({}) 领取恢复失败，待下次启动时恢复]", run.getId(), ex);
                return;
            }
        }
        // 1.1 截止时间：配置了最长执行时长才计算，否则不限；恢复执行从提交恢复时起算（含排队），不含等待确认的时间
        Duration runTimeout = aiProperties.getWorkflow().getRunTimeout();
        LocalDateTime baseTime = resumeRequest != null ? resumeRequest.getResumeTime() : run.getStartTime();
        long deadline = isRunTimeoutEnabled(runTimeout)
                ? baseTime.plus(runTimeout).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
                : RunHandle.NO_DEADLINE;
        // 1.2 登记执行句柄，供停止接口取消
        RunHandle handle = new RunHandle(run, deadline);
        runHandleMap.put(run.getId(), handle);
        AiWorkflowCheckpointSaver checkpointSaver = null;
        RunnableConfig runnableConfig = null;
        try {
            // 2.0 每个运行一个检查点 Saver，恢复时带上库中的检查点：解析失败（坏检查点）时运行失败，句柄由收尾移除
            checkpointSaver = new AiWorkflowCheckpointSaver(run.getId(), workflowRunService,
                    resumeRequest != null ? resumeRequest.getCheckpointJson() : null);
            // 2.1 编译；有并行分叉时，为每个分叉指定本运行的分支线程池
            CompiledGraph<AgentState> compiledGraph = compile(graph, handle, checkpointSaver);
            RunnableConfig.Builder configBuilder = RunnableConfig.builder().threadId("wf-run-" + run.getId());
            if (!graph.getForkMap().isEmpty()) {
                handle.branchExecutor = createBranchExecutor();
                graph.getForkMap().keySet().forEach(forkNodeId ->
                        configBuilder.addParallelNodeExecutor(forkNodeId, handle.branchExecutor));
            }
            runnableConfig = configBuilder.build();

            // 2.2 逐步推进，取最后一步的状态：新运行从调用参数开始；恢复时从检查点继续，提交内容（确认结果）写入状态
            GraphInput graphInput;
            if (resumeRequest != null) {
                AiWorkflowNodeRunDO confirmedNodeRun = getConfirmedNodeRun(run.getId(), graph, resumeRequest.getCheckpointJson());
                if (confirmedNodeRun == null) {
                    throw new RunFailedException("没有找到已提交的确认，无法继续运行");
                }
                Map<String, Object> resumeInput = new HashMap<>();
                resumeInput.put(AiWorkflowRunGraph.STATE_CONFIRM_KEY, buildConfirmSubmission(confirmedNodeRun));
                graphInput = GraphInput.resume(resumeInput);
            } else {
                Map<String, Object> input = new HashMap<>();
                input.put(AiWorkflowRunGraph.STATE_PARAMS_KEY,
                        run.getInputs() != null ? new LinkedHashMap<>(run.getInputs()) : new LinkedHashMap<>());
                graphInput = GraphInput.args(input);
            }
            AgentState lastState = null;
            AsyncGenerator<NodeOutput<AgentState>> generator = compiledGraph.stream(graphInput, runnableConfig);
            for (NodeOutput<AgentState> output : generator) {
                lastState = output.state();
            }
            // 运行线程被中断（例如说服务停止时关闭线程池）：官方流式执行会提前结束，不能当作成功或挂起，按中断收尾
            if (Thread.currentThread().isInterrupted()) {
                throw new RunCanceledException();
            }

            // 2.3 挂起：执行到人工确认节点前中断，运行改为等待确认，不写运行结果
            if (GraphResult.from(generator).isInterruptionMetadata()) {
                suspend(handle, graph, checkpointSaver);
                return;
            }

            // 2.4 成功：结束节点的输出即运行输出，不限制大小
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
            // 3.2 已停止：库中状态已由停止接口写入；仍在运行中的节点（例如说循环节点）改为已取消
            if (handle.canceled) {
                log.info("[execute][运行({}) 已停止]", run.getId());
                finishRunningNodeRuns(handle, AiWorkflowNodeRunStatusEnum.CANCELED, CANCELED_ERROR_MESSAGE);
                return;
            }
            // 3.3 失败：并行时以首个失败的分支为准（官方并行节点可能先收到其它分支的取消）
            String message = handle.failedMessage;
            if (message == null) {
                if (ExceptionUtil.getCausedBy(ex, RunCanceledException.class) != null) {
                    // 没有停止（取消标记未设置）却被中止：运行线程被中断（例如说服务停止时关闭线程池），按失败收尾，不停在运行中；
                    // 与停止并发时，失败按「仍为运行中」条件写入，已取消先到者生效。清除中断标记，避免收尾写库时取连接被中断
                    log.warn("[execute][运行({}) 运行线程被中断，改为失败]", run.getId());
                    Thread.interrupted();
                    message = STALE_RUN_ERROR_MESSAGE;
                } else {
                    RunFailedException failedException = (RunFailedException) ExceptionUtil.getCausedBy(ex, RunFailedException.class);
                    message = failedException != null ? failedException.getMessage() : buildErrorMessage(ex);
                    if (failedException == null) {
                        log.error("[execute][运行({}) 执行异常]", run.getId(), ex);
                    }
                }
            }
            finishRunningNodeRuns(handle, AiWorkflowNodeRunStatusEnum.FAILED, message);
            finishRun(handle, AiWorkflowRunStatusEnum.FAILED, null, message);
        } finally {
            // 4. 释放本运行的资源：分支线程池、检查点（挂起成功时保留库中的检查点）、执行句柄。
            // 句柄只移除自己的：挂起后到这里之间，提交确认可能已在本实例恢复执行并登记了新句柄
            awaitBranchExecutor(handle);
            if (!handle.suspended) {
                releaseCheckpoints(checkpointSaver, runnableConfig);
            }
            runHandleMap.remove(run.getId(), handle);
        }
    }

    /**
     * 挂起：执行到人工确认节点前中断，Saver 只记录检查点。在一个事务中把运行从运行中改为等待确认并写入检查点、插入等待确认的节点运行
     *
     * 运行已不在运行中（停止先到）时不挂起，不写检查点；准备确认节点的输入失败时运行失败。
     * 事务提交前进程中断时三者都不留下，运行停在运行中、没有检查点，同执行中途中断，按残留运行处理（不自动重放）
     *
     * @param handle          执行句柄
     * @param graph           运行图
     * @param checkpointSaver 检查点 Saver，取挂起时的检查点
     */
    private void suspend(RunHandle handle, AiWorkflowRunGraph graph, AiWorkflowCheckpointSaver checkpointSaver) {
        // 1. 挂起时的检查点：下一个节点即确认节点
        Checkpoint checkpoint = checkpointSaver.getInterruptedCheckpoint();
        AiWorkflowRunGraph.Node node = checkpoint != null ? graph.getNodeMap().get(checkpoint.getNextNodeId()) : null;
        if (node == null || !AiWorkflowNodeTypeEnum.CONFIRM.getType().equals(node.getType())) {
            throw new IllegalStateException("运行(" + handle.run.getId() + ") 挂起的位置不是人工确认节点");
        }
        // 2. 确认节点的输入：提示内容、表单字段、截止时间
        Map<String, Object> state = new HashMap<>(checkpoint.getState());
        AiWorkflowNodeHandler nodeHandler = nodeHandlerMap.get(AiWorkflowNodeTypeEnum.CONFIRM);
        Map<String, Object> inputs = TenantUtils.execute(handle.run.getTenantId(), () -> nodeHandler.buildInputs(
                new AiWorkflowNodeContext(handle.run.getId(), handle.run.getTenantId(), handle.run.getUserId(), node, state)));
        // 3. 运行改为等待确认并写入检查点、插入节点运行；停止先到时不挂起
        AiWorkflowNodeRunDO nodeRun = new AiWorkflowNodeRunDO().setRunId(handle.run.getId()).setNodeKey(node.getId())
                .setIterationIndex(getIterationIndex(node, state))
                .setStatus(AiWorkflowNodeRunStatusEnum.WAITING.getStatus()).setInputs(inputs).setRetryCount(0)
                .setStartTime(LocalDateTime.now());
        if (!workflowRunService.waitWorkflowRun(handle.run.getId(), AiWorkflowCheckpointSaver.encode(checkpoint), nodeRun)) {
            log.info("[suspend][运行({}) 已不在运行中，不再等待确认]", handle.run.getId());
            finishRunningNodeRuns(handle, AiWorkflowNodeRunStatusEnum.CANCELED, CANCELED_ERROR_MESSAGE);
            return;
        }
        handle.suspended = true;
        log.info("[suspend][运行({}) 在节点({}) 第({}) 轮等待确认]", handle.run.getId(), node.getId(), nodeRun.getIterationIndex());
    }

    /**
     * 运行结束（失败、停止）时，把仍在运行中的节点运行（例如说循环节点自身）一并结束；写库失败只记录日志
     *
     * @param handle       执行句柄
     * @param status       结束状态
     * @param errorMessage 原因
     */
    private void finishRunningNodeRuns(RunHandle handle, AiWorkflowNodeRunStatusEnum status, String errorMessage) {
        try {
            workflowRunService.updateWorkflowNodeRunListByRunIdAndStatus(handle.run.getId(), AiWorkflowNodeRunStatusEnum.RUNNING.getStatus(),
                    new AiWorkflowNodeRunDO().setStatus(status.getStatus()).setEndTime(LocalDateTime.now())
                            .setErrorMessage(StrUtil.maxLength(errorMessage, ERROR_MESSAGE_MAX_LENGTH - 3)));
        } catch (Exception ex) {
            log.error("[finishRunningNodeRuns][运行({}) 结束运行中的节点运行失败]", handle.run.getId(), ex);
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
        // 1.1 分支外的节点（含循环节点、循环体内的节点）
        for (AiWorkflowRunGraph.Node node : graph.getNodeMap().values()) {
            if (branchMap.containsKey(node.getId())) {
                continue;
            }
            AiWorkflowRunGraph.Loop loop = graph.getLoopMap().get(node.getId());
            stateGraph.addNode(node.getId(), loop != null ? buildLoopNodeAction(handle, node, loop)
                    : buildNodeAction(handle, node));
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
            AiWorkflowRunGraph.Loop loop = graph.getLoopMap().get(node.getId());
            if (node.getId().equals(graph.getEndNodeId())) {
                stateGraph.addEdge(node.getId(), StateGraph.END);
            } else if (loop != null) {
                // 循环：按进度进入循环体入口，或离开循环
                Map<String, String> mappings = new LinkedHashMap<>();
                mappings.put(LOOP_HANDLE_BODY, loop.getEntryNodeId());
                mappings.put(LOOP_HANDLE_EXIT, loop.getNextNodeId());
                String loopStateKey = AiWorkflowRunGraph.getLoopStateKey(node.getId());
                stateGraph.addConditionalEdges(node.getId(), AsyncEdgeAction.edge_async(state ->
                        isLoopDone(state.data().get(loopStateKey)) ? LOOP_HANDLE_EXIT : LOOP_HANDLE_BODY), mappings);
            } else if (node.getParentId() != null && outgoing.isEmpty()) {
                // 循环体的出口：回到循环节点
                stateGraph.addEdge(node.getId(), node.getParentId());
            } else if (AiWorkflowRunGraph.isRouteNode(node.getType())) {
                // 条件分支、意图识别：出口（case:分支编号 / default）→ 唯一的下一个节点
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
        // 3. 编译：人工确认节点前中断；递归上限按节点数与循环的最多执行次数放宽，不会真正触达
        List<String> confirmNodeIds = new ArrayList<>();
        for (AiWorkflowRunGraph.Node node : graph.getNodeMap().values()) {
            if (AiWorkflowNodeTypeEnum.CONFIRM.getType().equals(node.getType())) {
                confirmNodeIds.add(node.getId());
            }
        }
        int recursionLimit = graph.getNodeMap().size() + 10;
        for (AiWorkflowRunGraph.Loop loop : graph.getLoopMap().values()) {
            recursionLimit += loop.getMaxIterations() * (loop.getBodyNodeIds().size() + 1);
        }
        return stateGraph.compile(CompileConfig.builder().checkpointSaver(checkpointSaver)
                .interruptsBefore(confirmNodeIds).recursionLimit(recursionLimit).build());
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
     * 构建循环节点的动作：每次进入（首次、每轮结束回到循环节点）推进一轮，见 {@link #runLoopNode}
     */
    private AsyncNodeAction<AgentState> buildLoopNodeAction(RunHandle handle, AiWorkflowRunGraph.Node node,
                                                            AiWorkflowRunGraph.Loop loop) {
        return AsyncNodeAction.node_async(state -> runLoopNode(handle, node, loop, state));
    }

    /**
     * 循环节点：首次进入时插入节点运行、计算要遍历的元素；之后每次（一轮结束回到循环节点）先收集本轮的输出，
     * 再进入下一轮（写入 item、index，清空循环体内节点的上一轮输出），或在全部轮次结束时写入收集的输出、离开循环
     *
     * @return 状态更新：循环节点的输出、循环进度、循环体内节点的清空
     */
    @SuppressWarnings("unchecked")
    private Map<String, Object> runLoopNode(RunHandle handle, AiWorkflowRunGraph.Node node, AiWorkflowRunGraph.Loop loop,
                                            AgentState state) {
        return TenantUtils.execute(handle.run.getTenantId(), () -> {
            // 1. 开始前：检查停止、最长执行时长
            checkContinue(handle);
            String loopStateKey = AiWorkflowRunGraph.getLoopStateKey(node.getId());
            Map<String, Object> progress;
            AiWorkflowNodeRunDO nodeRun;
            Object existing = state.data().get(loopStateKey);
            if (!(existing instanceof Map)) {
                // 2.1 首次进入：插入节点运行，计算要遍历的元素
                LocalDateTime startTime = LocalDateTime.now();
                nodeRun = new AiWorkflowNodeRunDO().setRunId(handle.run.getId()).setNodeKey(node.getId())
                        .setIterationIndex(AiWorkflowNodeRunDO.ITERATION_INDEX_NONE)
                        .setStatus(AiWorkflowNodeRunStatusEnum.RUNNING.getStatus()).setRetryCount(0).setStartTime(startTime);
                workflowRunService.createWorkflowNodeRun(nodeRun);
                List<Object> items;
                try {
                    items = resolveLoopItems(node, loop, state.data());
                } catch (RunFailedException ex) {
                    // 已停止（失败结果未写入）：运行中的节点运行由收尾改为已取消
                    if (finishNodeRun(nodeRun, AiWorkflowNodeRunStatusEnum.FAILED, null, null, ex.getMessage(), 0) == 0) {
                        handle.canceled = true;
                        throw new RunCanceledException();
                    }
                    String runMessage = "节点(" + node.getId() + ")执行失败：" + ex.getMessage();
                    handle.fail(runMessage);
                    throw new RunFailedException(runMessage);
                }
                progress = new LinkedHashMap<>();
                progress.put(LOOP_ITEMS, items);
                progress.put(LOOP_INDEX, -1);
                progress.put(LOOP_COLLECTED, new LinkedHashMap<String, Object>());
                progress.put(LOOP_NODE_RUN_ID, nodeRun.getId());
                progress.put(LOOP_START_TIME, startTime.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli());
            } else {
                // 2.2 一轮结束回到循环节点：按 outputs 收集本轮的值
                progress = deepCopyProgress((Map<String, Object>) existing);
                nodeRun = new AiWorkflowNodeRunDO().setId(((Number) progress.get(LOOP_NODE_RUN_ID)).longValue())
                        .setRunId(handle.run.getId()).setNodeKey(node.getId())
                        .setStartTime(LocalDateTime.ofInstant(Instant.ofEpochMilli(
                                ((Number) progress.get(LOOP_START_TIME)).longValue()), ZoneId.systemDefault()));
                Map<String, Object> collected = (Map<String, Object>) progress.get(LOOP_COLLECTED);
                for (Map.Entry<String, String> output : getLoopOutputs(node).entrySet()) {
                    List<Object> values = (List<Object>) collected.get(output.getKey());
                    if (values == null) {
                        values = new ArrayList<>();
                        collected.put(output.getKey(), values);
                    }
                    values.add(AiWorkflowGraphParser.evaluate(output.getValue(), state.data()));
                }
            }

            // 3.1 下一轮：写入 item、index，清空循环体内节点的上一轮输出
            List<Object> items = (List<Object>) progress.get(LOOP_ITEMS);
            int nextIndex = ((Number) progress.get(LOOP_INDEX)).intValue() + 1;
            Map<String, Object> update = new HashMap<>();
            loop.getBodyNodeIds().forEach(id -> update.put(id, null));
            if (nextIndex < items.size()) {
                progress.put(LOOP_INDEX, nextIndex);
                Map<String, Object> current = new LinkedHashMap<>();
                current.put(AiWorkflowGraphParser.OUTPUT_ITEM, items.get(nextIndex));
                current.put(AiWorkflowGraphParser.OUTPUT_INDEX, nextIndex);
                update.put(node.getId(), current);
                update.put(loopStateKey, progress);
                return update;
            }
            // 3.2 全部轮次结束：输出各收集数组与轮数，节点运行改为成功，离开循环
            Map<String, Object> outputs = new LinkedHashMap<>();
            Map<String, Object> collected = (Map<String, Object>) progress.get(LOOP_COLLECTED);
            for (String name : getLoopOutputs(node).keySet()) {
                outputs.put(name, collected.containsKey(name) ? collected.get(name) : new ArrayList<>());
            }
            outputs.put(AiWorkflowGraphParser.OUTPUT_COUNT, items.size());
            Map<String, Object> inputs = new LinkedHashMap<>();
            inputs.put(AiWorkflowGraphParser.CONFIG_MODE, node.getConfig().getString(AiWorkflowGraphParser.CONFIG_MODE));
            inputs.put(AiWorkflowGraphParser.CONFIG_ITEMS, items);
            inputs.put(AiWorkflowGraphParser.CONFIG_MAX_ITERATIONS, loop.getMaxIterations());
            if (updateNodeRun(nodeRun, AiWorkflowNodeRunStatusEnum.SUCCESS, inputs, outputs, null, 0) == 0) {
                // 已停止（运行或节点运行已不在运行中）：不写成功
                handle.canceled = true;
                throw new RunCanceledException();
            }
            Map<String, Object> doneProgress = new LinkedHashMap<>();
            doneProgress.put(LOOP_DONE, true);
            update.put(node.getId(), outputs);
            update.put(loopStateKey, doneProgress);
            return update;
        });
    }

    /**
     * 计算循环要遍历的元素：ARRAY 模式取 items 的值（数组，或 JSON 数组文本）；COUNT 模式为 0 ~ count-1
     *
     * @throws RunFailedException 不是数组、超过最大轮数
     */
    private static List<Object> resolveLoopItems(AiWorkflowRunGraph.Node node, AiWorkflowRunGraph.Loop loop,
                                                 Map<String, Object> state) {
        // 1. 元素
        List<Object> items = new ArrayList<>();
        String mode = node.getConfig().getString(AiWorkflowGraphParser.CONFIG_MODE);
        if (AiWorkflowGraphParser.LOOP_MODE_COUNT.equals(mode)) {
            int count = node.getConfig().getIntValue(AiWorkflowGraphParser.CONFIG_COUNT);
            for (int i = 0; i < count; i++) {
                items.add(i);
            }
        } else {
            Object value = AiWorkflowGraphParser.evaluate(node.getConfig().getString(AiWorkflowGraphParser.CONFIG_ITEMS), state);
            if (value instanceof String && JSON.isValidArray((String) value)) {
                value = JSON.parseArray((String) value);
            }
            if (!(value instanceof List)) {
                throw new RunFailedException("循环数组的值不是数组：" + StrUtil.maxLength(AiWorkflowGraphParser.formatValue(value), 200));
            }
            items.addAll((List<?>) value);
        }
        // 2. 不超过最大轮数
        if (items.size() > loop.getMaxIterations()) {
            throw new RunFailedException("循环有 " + items.size() + " 轮，超过最大轮数 " + loop.getMaxIterations());
        }
        return items;
    }

    /**
     * 获得循环的输出配置
     *
     * @param node 循环节点
     * @return 输出名 → 值（可以包含引用），按配置顺序
     */
    private static Map<String, String> getLoopOutputs(AiWorkflowRunGraph.Node node) {
        Map<String, String> result = new LinkedHashMap<>();
        Object outputs = node.getConfig().get(AiWorkflowGraphParser.CONFIG_OUTPUTS);
        if (!(outputs instanceof List)) {
            return result;
        }
        for (Object output : (List<?>) outputs) {
            if (!(output instanceof Map)) {
                continue;
            }
            Object name = ((Map<?, ?>) output).get(AiWorkflowGraphParser.CONFIG_NAME);
            Object value = ((Map<?, ?>) output).get(AiWorkflowGraphParser.CONFIG_VALUE);
            if (name instanceof String) {
                result.put((String) name, value instanceof String ? (String) value : null);
            }
        }
        return result;
    }

    /**
     * @param progress 状态中的循环进度
     * @return 循环是否已结束
     */
    private static boolean isLoopDone(Object progress) {
        return progress instanceof Map && Boolean.TRUE.equals(((Map<?, ?>) progress).get(LOOP_DONE));
    }

    /**
     * 复制循环进度：收集的数组逐个复制，避免修改状态中的原对象
     */
    @SuppressWarnings("unchecked")
    private static Map<String, Object> deepCopyProgress(Map<String, Object> progress) {
        Map<String, Object> copy = new LinkedHashMap<>(progress);
        Map<String, Object> collected = new LinkedHashMap<>();
        Object source = progress.get(LOOP_COLLECTED);
        if (source instanceof Map) {
            for (Map.Entry<?, ?> entry : ((Map<?, ?>) source).entrySet()) {
                Object value = entry.getValue();
                collected.put((String) entry.getKey(), value instanceof List ? new ArrayList<>((List<?>) value) : new ArrayList<>());
            }
        }
        copy.put(LOOP_COLLECTED, collected);
        return copy;
    }

    /**
     * 获得节点本次执行的轮次：循环体内为所在循环的当前轮次，否则为 {@link AiWorkflowNodeRunDO#ITERATION_INDEX_NONE}
     */
    private static Integer getIterationIndex(AiWorkflowRunGraph.Node node, Map<String, Object> state) {
        if (node.getParentId() == null) {
            return AiWorkflowNodeRunDO.ITERATION_INDEX_NONE;
        }
        Object progress = state.get(AiWorkflowRunGraph.getLoopStateKey(node.getParentId()));
        Object index = progress instanceof Map ? ((Map<?, ?>) progress).get(LOOP_INDEX) : null;
        return index instanceof Number ? ((Number) index).intValue() : AiWorkflowNodeRunDO.ITERATION_INDEX_NONE;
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
                log.warn("[awaitBranchExecutor][运行({}) 分支线程未在({}) 内退出，强制中断]", handle.run.getId(), BRANCH_AWAIT_TIMEOUT);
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
        if (checkpointSaver == null || runnableConfig == null) {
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
            Integer iterationIndex = getIterationIndex(node, state.data());
            boolean confirm = AiWorkflowNodeTypeEnum.CONFIRM.getType().equals(node.getType());
            AiWorkflowNodeRunDO nodeRun;
            if (confirm) {
                // 人工确认：沿用挂起时插入的节点运行（提交确认时已改为运行中）
                nodeRun = buildConfirmNodeRun(handle, node, iterationIndex, state.data());
            } else {
                nodeRun = new AiWorkflowNodeRunDO().setRunId(handle.run.getId()).setNodeKey(node.getId())
                        .setIterationIndex(iterationIndex)
                        .setStatus(AiWorkflowNodeRunStatusEnum.RUNNING.getStatus()).setRetryCount(0).setStartTime(LocalDateTime.now());
                workflowRunService.createWorkflowNodeRun(nodeRun);
            }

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
                if (updateNodeRun(nodeRun, AiWorkflowNodeRunStatusEnum.SUCCESS, recordInputs, outputs, null, retryCount[0]) == 0) {
                    // 已停止（含其它实例上的停止；运行或节点运行已不在运行中）：不写成功、不写输出，记为已取消，不再推进
                    inputs = recordInputs;
                    handle.canceled = true;
                    throw new RunCanceledException();
                }
                Map<String, Object> update = new HashMap<>();
                update.put(node.getId(), outputs);
                if (confirm) {
                    // 提交内容只用一次，避免循环内下一轮的确认读到
                    update.put(AiWorkflowRunGraph.STATE_CONFIRM_KEY, null);
                }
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
                if (finishNodeRun(nodeRun, AiWorkflowNodeRunStatusEnum.FAILED, inputs, null, message, retryCount[0]) == 0) {
                    // 已停止（含其它实例上的停止）：不写失败，同已取消
                    handle.canceled = true;
                    finishNodeRun(nodeRun, AiWorkflowNodeRunStatusEnum.CANCELED, inputs, null, CANCELED_ERROR_MESSAGE, retryCount[0]);
                    throw new RunCanceledException();
                }
                // 记录首个失败，并取消其它并行分支正在等待的节点
                String runMessage = "节点(" + node.getId() + ")执行失败：" + message;
                handle.fail(runMessage);
                throw new RunFailedException(runMessage);
            }
        });
    }

    /**
     * 人工确认节点的节点运行：取状态中的提交内容，必须对应本节点、本轮次
     *
     * @throws RunFailedException 没有对应的提交内容
     */
    private static AiWorkflowNodeRunDO buildConfirmNodeRun(RunHandle handle, AiWorkflowRunGraph.Node node, Integer iterationIndex,
                                                           Map<String, Object> state) {
        Object value = state.get(AiWorkflowRunGraph.STATE_CONFIRM_KEY);
        Map<?, ?> submission = value instanceof Map ? (Map<?, ?>) value : Collections.emptyMap();
        Object index = submission.get(CONFIRM_ITERATION_INDEX);
        Object nodeRunId = submission.get(CONFIRM_NODE_RUN_ID);
        Object startTime = submission.get(CONFIRM_START_TIME);
        if (!node.getId().equals(submission.get(CONFIRM_NODE_KEY))
                || !(index instanceof Number) || ((Number) index).intValue() != iterationIndex
                || !(nodeRunId instanceof Number) || !(startTime instanceof Number)) {
            String runMessage = "节点(" + node.getId() + ")执行失败：没有对应的确认提交";
            handle.fail(runMessage);
            throw new RunFailedException(runMessage);
        }
        return new AiWorkflowNodeRunDO().setId(((Number) nodeRunId).longValue()).setRunId(handle.run.getId()).setNodeKey(node.getId())
                .setIterationIndex(iterationIndex)
                .setStartTime(LocalDateTime.ofInstant(Instant.ofEpochMilli(((Number) startTime).longValue()), ZoneId.systemDefault()));
    }

    /**
     * 执行节点：没有超时的节点直接在运行线程中执行；否则提交到节点线程，带超时等待，失败按配置重试
     *
     * 业务异常（模型不存在、参数不合法等）重试也不会成功，不重试；模型输出不符合要求的除外，见 {@link #isRetryable(Throwable)}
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
        // 0. 准备输入期间已停止、其它分支已失败：不再执行（例如说生图，提交即计费）
        if (handle.isAborted()) {
            throw new RunCanceledException();
        }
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
                if (!isRetryable(error)) {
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
            log.info("[executeNode][运行({}) 节点({}) 第({}) 次失败，重试，原因({})]", context.getRunId(), context.getNode().getId(),
                    attempt + 1, buildErrorMessage(error));
        }
    }

    /**
     * 判断节点失败能否重试：按异常链上第一个业务异常判断，与 {@link #buildErrorMessage(Throwable)} 取提示的口径一致
     *
     * 1. 没有业务异常（超时、网络、模型服务报错等）：可以重试
     * 2. 模型输出不符合要求（{@link cn.iocoder.yudao.module.ai.enums.ErrorCodeConstants#WORKFLOW_NODE_OUTPUT_INVALID}）：重新调用可能成功，可以重试
     * 3. 其它业务异常（含被包装的）：重试也不会成功，不重试
     *
     * @param error 节点执行的异常
     * @return 是否可以重试
     */
    static boolean isRetryable(Throwable error) {
        ServiceException serviceException = (ServiceException) ExceptionUtil.getCausedBy(error, ServiceException.class);
        return serviceException == null || WORKFLOW_NODE_OUTPUT_INVALID.getCode().equals(serviceException.getCode());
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
     *
     * @return 更新条数，0 表示运行或节点运行已不在运行中（例如说已停止）；写库失败时为 -1
     */
    private int finishNodeRun(AiWorkflowNodeRunDO nodeRun, AiWorkflowNodeRunStatusEnum status, Map<String, Object> inputs,
                              Map<String, Object> outputs, String errorMessage, int retryCount) {
        try {
            return updateNodeRun(nodeRun, status, inputs, outputs, errorMessage, retryCount);
        } catch (Exception ex) {
            // 不抛出：调用方随后会抛出本节点的失败、取消，由运行收尾
            log.error("[finishNodeRun][运行({}) 节点({}) 更新节点运行失败]", nodeRun.getRunId(), nodeRun.getNodeKey(), ex);
            return -1;
        }
    }

    /**
     * 结束节点运行：只在仍为运行中时更新；输入、输出完整保存，不限制大小，写库失败时抛出异常
     *
     * 结果（成功、失败）与运行状态在同一事务中写入（{@link AiWorkflowRunService#finishWorkflowNodeRun}，先运行、再节点运行，
     * 与停止的加锁顺序一致），停止提交之后、或与停止并发时都不会再把节点改为成功、失败；已取消只按节点运行状态条件更新
     *
     * @param nodeRun      节点运行
     * @param status       结束状态
     * @param inputs       输入快照，可为空
     * @param outputs      输出，可为空
     * @param errorMessage 失败、取消的原因，按 {@link #ERROR_MESSAGE_MAX_LENGTH} 截断
     * @param retryCount   重试次数
     * @return 更新条数：0 表示运行或节点运行已不在运行中（例如说已停止）
     */
    private int updateNodeRun(AiWorkflowNodeRunDO nodeRun, AiWorkflowNodeRunStatusEnum status, Map<String, Object> inputs,
                              Map<String, Object> outputs, String errorMessage, int retryCount) {
        LocalDateTime endTime = LocalDateTime.now();
        AiWorkflowNodeRunDO updateObj = new AiWorkflowNodeRunDO().setStatus(status.getStatus())
                .setInputs(inputs).setOutputs(outputs)
                .setErrorMessage(StrUtil.maxLength(errorMessage, ERROR_MESSAGE_MAX_LENGTH - 3))
                .setRetryCount(retryCount).setEndTime(endTime)
                .setDuration(Duration.between(nodeRun.getStartTime(), endTime).toMillis());
        if (status == AiWorkflowNodeRunStatusEnum.CANCELED) {
            return workflowRunService.updateWorkflowNodeRunByIdAndStatus(nodeRun.getId(), AiWorkflowNodeRunStatusEnum.RUNNING.getStatus(), updateObj);
        }
        return workflowRunService.finishWorkflowNodeRun(nodeRun.getRunId(), nodeRun.getId(), updateObj);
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
     * 单节点试跑：用手填的上游输出执行一个节点
     *
     * 不创建运行、不记录节点运行、不重试；配置了超时的节点提交到节点线程按超时等待，与正式运行一致。
     * 失败时返回失败原因，不抛出异常
     *
     * @param tenantId 租户编号
     * @param userId   试跑用户编号
     * @param node     节点
     * @param state    手填的状态：key 为节点编号，value 为该节点的输出
     * @return 试跑结果
     */
    public NodeDebugResult debugNode(Long tenantId, Long userId, AiWorkflowRunGraph.Node node, Map<String, Object> state) {
        AiWorkflowNodeHandler nodeHandler = nodeHandlerMap.get(AiWorkflowNodeTypeEnum.valueOfType(node.getType()));
        AiWorkflowNodeContext context = new AiWorkflowNodeContext(null, tenantId, userId, node, new HashMap<>(state));
        long startTime = System.currentTimeMillis();
        Map<String, Object> inputs = null;
        try {
            // 1. 准备输入
            inputs = nodeHandler.buildInputs(context);
            // 2. 执行：没有超时时直接执行；有超时时提交到节点线程，带超时等待
            AiWorkflowNodeResult result;
            Integer timeoutSeconds = nodeHandler.getTimeoutSeconds(node);
            if (timeoutSeconds == null) {
                result = nodeHandler.execute(context, inputs);
            } else {
                Map<String, Object> finalInputs = inputs;
                Future<AiWorkflowNodeResult> future;
                try {
                    future = nodeExecutor.submit(() -> TenantUtils.execute(tenantId, () -> nodeHandler.execute(context, finalInputs)));
                } catch (RejectedExecutionException ex) {
                    throw new RunFailedException("节点线程已满，请稍后再试");
                }
                try {
                    result = future.get(timeoutSeconds, TimeUnit.SECONDS);
                } catch (TimeoutException ex) {
                    future.cancel(true);
                    throw new RunFailedException("执行超时（" + timeoutSeconds + " 秒）");
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    future.cancel(true);
                    throw new RunFailedException("试跑已中断");
                } catch (ExecutionException ex) {
                    throw ex.getCause() != null ? ex.getCause() : ex;
                }
            }
            // 3. 成功：记录的输入以处理器返回的为准
            return new NodeDebugResult(true, result.getInputs() != null ? result.getInputs() : inputs,
                    result.getOutputs() != null ? result.getOutputs() : new LinkedHashMap<>(), null,
                    System.currentTimeMillis() - startTime);
        } catch (Throwable ex) {
            // 4. 失败：业务异常、已知失败不打堆栈
            if (!(ex instanceof ServiceException) && !(ex instanceof RunFailedException)) {
                log.warn("[debugNode][节点({}) 试跑失败]", node.getId(), ex);
            }
            String message = ex instanceof RunFailedException ? ex.getMessage() : buildErrorMessage(ex);
            return new NodeDebugResult(false, inputs, null, message, System.currentTimeMillis() - startTime);
        }
    }

    /**
     * 单节点试跑的结果
     *
     * @param success      是否成功
     * @param inputs       输入；准备输入就失败时为 null
     * @param outputs      输出；失败时为 null
     * @param errorMessage 失败原因；成功时为 null
     * @param duration     耗时（毫秒）
     */
    @Value
    @Accessors(fluent = true)
    public static class NodeDebugResult {

        /**
         * 是否执行成功
         */
        boolean success;
        /**
         * 节点输入
         */
        Map<String, Object> inputs;
        /**
         * 节点输出
         */
        Map<String, Object> outputs;
        /**
         * 错误信息
         */
        String errorMessage;
        /**
         * 执行耗时，单位：毫秒
         */
        long duration;

    }

    /**
     * 构建失败原因：优先取业务异常（含被包装的）的提示，否则取根因的「类名: 消息」
     */
    private static String buildErrorMessage(Throwable ex) {
        // 1. 业务异常：直接取提示
        if (ex instanceof ServiceException) {
            ServiceException serviceException = (ServiceException) ex;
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

        /**
         * 本次执行的运行
         */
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
        /**
         * 是否已挂起（等待确认）：挂起时保留库中的检查点
         */
        private volatile boolean suspended;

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
     * 提交确认后的恢复请求
     */
    // TODO DONE @AI：lombok 简化？（改为 @Value）
    @Value
    static class ResumeRequest {

        /**
         * 挂起时写库的检查点 JSON
         */
        String checkpointJson;
        /**
         * 提交恢复的时间：恢复执行的截止时间从它起算
         */
        LocalDateTime resumeTime;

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
