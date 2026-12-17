package cn.iocoder.yudao.module.ai1.service.workflow.engine;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.ai1.service.workflow.AiWorkflowRunService;
import com.fasterxml.jackson.core.type.TypeReference;
import lombok.extern.slf4j.Slf4j;
import org.bsc.langgraph4j.RunnableConfig;
import org.bsc.langgraph4j.action.InterruptionMetadata;
import org.bsc.langgraph4j.checkpoint.AbstractCheckpointSaver;
import org.bsc.langgraph4j.checkpoint.Checkpoint;
import org.bsc.langgraph4j.state.AgentState;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.LinkedList;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

import static java.util.concurrent.CompletableFuture.completedFuture;

/**
 * AI 工作流检查点 Saver：继承 LangGraph4j 官方 {@link AbstractCheckpointSaver}，list / get / put / release 与加锁都由基类实现，
 * 这里只实现钩子。一个运行一个实例
 *
 * 1. 内存：每一步的检查点只保留最新一个（官方 MemorySaver 会把每一步的整份状态都留到 release）
 * 2. 持久：执行于中断点挂起（{@link #registerInterruption}）时只记录最新检查点，由执行器在改为等待确认的同一事务中
 *    写入 ai1_workflow_run.checkpoint（{@link AiWorkflowRunService#waitWorkflowRun}），不新增表；
 *    恢复时用库中的检查点 JSON 构造新实例，再以 GraphInput.resume() 从检查点继续，可以换实例执行
 * 3. 清理：release / releaseOnError（运行结束、失败）时清空内存；由库中检查点恢复的同时清空库中检查点。
 *    挂起成功（运行改为等待确认）时执行器不调用 release，库中检查点留到恢复执行领取时清空
 * 4. 序列化：JSON（Jackson），状态只应包含 Map / List / 文本 / 数字 / 布尔 / null，不使用 Java 对象序列化落库；
 *    不限制大小，超出 checkpoint 列容量时由数据库拒绝，挂起失败
 *
 * 不支持：回到历史检查点（只有最新一个）、版本标签（{@link #tag} 恒为空）
 *
 * @author 芋道源码
 */
@Slf4j
class AiWorkflowCheckpointSaver extends AbstractCheckpointSaver {

    /**
     * 运行编号：检查点写入该运行的 checkpoint 列
     */
    private final Long runId;
    /**
     * 运行 Service，用于读写 checkpoint 列
     */
    private final AiWorkflowRunService workflowRunService;

    /**
     * 线程编号 → 检查点（只保留最新一个）
     */
    private final Map<String, LinkedList<Checkpoint>> checkpointsByThread = new ConcurrentHashMap<>();
    /**
     * 恢复时从库中读出的检查点，首次加载时放入内存
     */
    private volatile Checkpoint persistedCheckpoint;
    /**
     * 是否由库中的检查点恢复：是时释放时清空库中检查点（领取时通常已清空，这里兜底）
     */
    private volatile boolean persisted;
    /**
     * 最近一次挂起时的检查点：执行器据此得到挂起前的状态与将要执行的节点（人工确认），并在改为等待确认时写库
     */
    private volatile Checkpoint interruptedCheckpoint;

    /**
     * @param runId              运行编号
     * @param workflowRunService 运行 Service，用于读写 checkpoint 列
     * @param checkpointJson     恢复执行时，库中的检查点 JSON；新运行传空
     */
    AiWorkflowCheckpointSaver(Long runId, AiWorkflowRunService workflowRunService, String checkpointJson) {
        this.runId = runId;
        this.workflowRunService = workflowRunService;
        this.persistedCheckpoint = checkpointJson != null ? decode(checkpointJson) : null;
        this.persisted = checkpointJson != null;
    }

    /**
     * 加载线程的检查点列表：首次加载时，恢复场景把库中的检查点放入内存
     */
    @Override
    protected LinkedList<Checkpoint> loadCheckpoints(RunnableConfig config) {
        return checkpointsByThread.computeIfAbsent(threadId(config), threadId -> {
            // 恢复时放入库中的检查点，只放一次；新运行为空列表
            LinkedList<Checkpoint> checkpoints = new LinkedList<>();
            if (persistedCheckpoint != null) {
                checkpoints.add(persistedCheckpoint);
                persistedCheckpoint = null;
            }
            return checkpoints;
        });
    }

    /**
     * 新增检查点后：只保留最新一个
     */
    @Override
    protected void insertedCheckpoint(RunnableConfig config, LinkedList<Checkpoint> checkpoints, Checkpoint checkpoint) {
        // 基类把新检查点放在队首，只保留它
        while (checkpoints.size() > 1) {
            checkpoints.removeLast();
        }
    }

    @Override
    protected void updatedCheckpoint(RunnableConfig config, LinkedList<Checkpoint> checkpoints, Checkpoint checkpoint) {
        // 基类已在列表中原位替换，无需处理
    }

    @Override
    protected Tag releaseCheckpoints(RunnableConfig config, LinkedList<Checkpoint> checkpoints, String message) {
        return release(config, checkpoints);
    }

    @Override
    protected Tag releaseCheckpointsOnError(RunnableConfig config, LinkedList<Checkpoint> checkpoints, Throwable exception) {
        return release(config, checkpoints);
    }

    /**
     * 释放检查点：运行结束、失败时调用，清空内存；写过库时同时清空库中检查点
     *
     * @return 释放的检查点
     */
    private Tag release(RunnableConfig config, LinkedList<Checkpoint> checkpoints) {
        // 1. 清空内存
        String threadId = threadId(config);
        checkpointsByThread.remove(threadId);
        // 2. 清空库中检查点：只在由库中检查点恢复时
        if (persisted) {
            workflowRunService.updateWorkflowRunCheckpoint(runId, null);
            persisted = false;
        }
        return new Tag(threadId, checkpoints);
    }

    /**
     * 执行在中断点挂起：记录最新检查点，由执行器在改为等待确认的同一事务中写库
     * （{@link AiWorkflowRunService#waitWorkflowRun}），之后可以由任意实例恢复。这里不写库：
     * 单独写库后、改为等待确认前中断时，会留下有检查点、却没有等待确认节点运行的运行
     *
     * @throws IllegalStateException 挂起时内存中没有检查点
     */
    @Override
    public <State extends AgentState> CompletableFuture<InterruptionMetadata<State>> registerInterruption(
            RunnableConfig config, InterruptionMetadata<State> interruptionMetadata) {
        LinkedList<Checkpoint> checkpoints = checkpointsByThread.get(threadId(config));
        Checkpoint checkpoint = checkpoints != null ? checkpoints.peek() : null;
        if (checkpoint == null) {
            throw new IllegalStateException("运行(" + runId + ") 挂起时没有检查点");
        }
        interruptedCheckpoint = checkpoint;
        return completedFuture(interruptionMetadata);
    }

    /**
     * @return 最近一次挂起时的检查点，由执行器写库；没有挂起时为 null
     */
    Checkpoint getInterruptedCheckpoint() {
        return interruptedCheckpoint;
    }

    @Override
    public Optional<Tag> tag(RunnableConfig config, Integer version) {
        return Optional.empty();
    }

    // ========== JSON 编解码 ==========

    /**
     * 检查点 → JSON：{id, nodeId, nextNodeId, savedAt（毫秒时间戳，可空）, state}
     *
     * @param checkpoint 检查点
     * @return JSON
     */
    static String encode(Checkpoint checkpoint) {
        // 只取检查点的字段，savedAt 转为毫秒时间戳，避免依赖 Instant 的 JSON 格式
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", checkpoint.getId());
        map.put("nodeId", checkpoint.getNodeId());
        map.put("nextNodeId", checkpoint.getNextNodeId());
        map.put("savedAt", checkpoint.hasSavedAt() ? checkpoint.savedAt().toEpochMilli() : null);
        map.put("state", checkpoint.getState());
        return JsonUtils.toJsonString(map);
    }

    /**
     * JSON → 检查点，见 {@link #encode(Checkpoint)}
     *
     * @param json 库中的检查点 JSON
     * @return 检查点：state 缺省时为空 Map，savedAt 缺省时不设置
     */
    @SuppressWarnings("unchecked")
    static Checkpoint decode(String json) {
        // 1. 解析为 Map，再按字段构建
        Map<String, Object> map = JsonUtils.parseObject(json, new TypeReference<Map<String, Object>>() {});
        Checkpoint.Builder builder = Checkpoint.builder()
                .id((String) map.get("id"))
                .nodeId((String) map.get("nodeId"))
                .nextNodeId((String) map.get("nextNodeId"))
                .state(map.get("state") instanceof Map<?, ?> ? (Map<String, Object>) ((Map<?, ?>) map.get("state")) : new LinkedHashMap<>());
        // 2. savedAt 为毫秒时间戳
        if (map.get("savedAt") instanceof Number) {
            Number savedAt = (Number) map.get("savedAt");
            builder.savedAt(Instant.ofEpochMilli(savedAt.longValue()));
        }
        return builder.build();
    }

}
