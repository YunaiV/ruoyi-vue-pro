package cn.iocoder.yudao.module.ai1.service.workflow.engine;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.ai1.dal.mysql.workflow.AiWorkflowRunMapper;
import com.fasterxml.jackson.core.type.TypeReference;
import lombok.extern.slf4j.Slf4j;
import org.bsc.langgraph4j.RunnableConfig;
import org.bsc.langgraph4j.action.InterruptionMetadata;
import org.bsc.langgraph4j.checkpoint.AbstractCheckpointSaver;
import org.bsc.langgraph4j.checkpoint.Checkpoint;
import org.bsc.langgraph4j.state.AgentState;

import java.nio.charset.StandardCharsets;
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
 * 2. 持久：只在执行于中断点挂起（{@link #registerInterruption}）时，把最新检查点写入 ai1_workflow_run.checkpoint，不新增表；
 *    恢复时用库中的检查点 JSON 构造新实例，再以 GraphInput.resume() 从检查点继续，可以换实例执行
 * 3. 清理：release / releaseOnError（运行结束、失败）时清空内存；已写库的同时清空库中检查点
 * 4. 序列化：JSON（Jackson），状态只应包含 Map / List / 文本 / 数字 / 布尔 / null，不使用 Java 对象序列化落库；
 *    超过 {@link #CHECKPOINT_MAX_BYTES} 时挂起失败
 *
 * 不支持：回到历史检查点（只有最新一个）、版本标签（{@link #tag} 恒为空）
 *
 * @author 芋道源码
 */
@Slf4j
class AiWorkflowCheckpointSaver extends AbstractCheckpointSaver {

    // TODO @AI：先不校验；
    /**
     * 检查点 JSON 的最大字节数（UTF-8）
     */
    static final int CHECKPOINT_MAX_BYTES = 8 * 1024 * 1024;

    // TODO @AI：属性；
    private final Long runId;
    // TODO @AI：调用 service
    private final AiWorkflowRunMapper workflowRunMapper;

    /**
     * 线程编号 → 检查点（只保留最新一个）
     */
    private final Map<String, LinkedList<Checkpoint>> checkpointsByThread = new ConcurrentHashMap<>();
    /**
     * 恢复时从库中读出的检查点，首次加载时放入内存
     */
    private volatile Checkpoint persistedCheckpoint;
    /**
     * 库中是否有本运行的检查点
     */
    private volatile boolean persisted;

    /**
     * @param runId             运行编号
     * @param workflowRunMapper 运行 Mapper，用于读写 checkpoint 列
     * @param checkpointJson    恢复执行时，库中的检查点 JSON；新运行传空
     */
    AiWorkflowCheckpointSaver(Long runId, AiWorkflowRunMapper workflowRunMapper, String checkpointJson) {
        this.runId = runId;
        this.workflowRunMapper = workflowRunMapper;
        this.persistedCheckpoint = checkpointJson != null ? decode(checkpointJson) : null;
        this.persisted = checkpointJson != null;
    }

    // TODO @AI：方法内注释；
    @Override
    protected LinkedList<Checkpoint> loadCheckpoints(RunnableConfig config) {
        return checkpointsByThread.computeIfAbsent(threadId(config), threadId -> {
            LinkedList<Checkpoint> checkpoints = new LinkedList<>();
            if (persistedCheckpoint != null) {
                checkpoints.add(persistedCheckpoint);
                persistedCheckpoint = null;
            }
            return checkpoints;
        });
    }

    @Override
    // TODO @AI：方法内注释；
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

    // TODO @AI：方法注释；方法内注释；
    private Tag release(RunnableConfig config, LinkedList<Checkpoint> checkpoints) {
        String threadId = threadId(config);
        checkpointsByThread.remove(threadId);
        if (persisted) {
            workflowRunMapper.updateCheckpointById(runId, null);
            persisted = false;
        }
        return new Tag(threadId, checkpoints);
    }

    /**
     * 执行在中断点挂起：把最新检查点写库，之后可以由任意实例恢复
     */
    // TODO @AI：方法注释；方法内注释；
    @Override
    public <State extends AgentState> CompletableFuture<InterruptionMetadata<State>> registerInterruption(
            RunnableConfig config, InterruptionMetadata<State> interruptionMetadata) {
        LinkedList<Checkpoint> checkpoints = checkpointsByThread.get(threadId(config));
        Checkpoint checkpoint = checkpoints != null ? checkpoints.peek() : null;
        if (checkpoint == null) {
            throw new IllegalStateException("运行(" + runId + ") 挂起时没有检查点");
        }
        workflowRunMapper.updateCheckpointById(runId, encode(checkpoint));
        persisted = true;
        return completedFuture(interruptionMetadata);
    }

    @Override
    public Optional<Tag> tag(RunnableConfig config, Integer version) {
        return Optional.empty();
    }

    // ========== JSON 编解码 ==========

    /**
     * 检查点 → JSON：{id, nodeId, nextNodeId, savedAt（毫秒时间戳，可空）, state}
     *
     * @throws IllegalStateException 超过 {@link #CHECKPOINT_MAX_BYTES}
     */
    // TODO @AI：方法注释；方法内注释；
    static String encode(Checkpoint checkpoint) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", checkpoint.getId());
        map.put("nodeId", checkpoint.getNodeId());
        map.put("nextNodeId", checkpoint.getNextNodeId());
        map.put("savedAt", checkpoint.hasSavedAt() ? checkpoint.savedAt().toEpochMilli() : null);
        map.put("state", checkpoint.getState());
        String json = JsonUtils.toJsonString(map);
        int bytes = json.getBytes(StandardCharsets.UTF_8).length;
        if (bytes > CHECKPOINT_MAX_BYTES) {
            throw new IllegalStateException("检查点(" + bytes + " 字节)超过 " + CHECKPOINT_MAX_BYTES / 1024 / 1024 + " MB");
        }
        return json;
    }

    /**
     * JSON → 检查点，见 {@link #encode(Checkpoint)}
     */
    // TODO @AI：方法注释；方法内注释；
    @SuppressWarnings("unchecked")
    static Checkpoint decode(String json) {
        Map<String, Object> map = JsonUtils.parseObject(json, new TypeReference<Map<String, Object>>() {});
        Checkpoint.Builder builder = Checkpoint.builder()
                .id((String) map.get("id"))
                .nodeId((String) map.get("nodeId"))
                .nextNodeId((String) map.get("nextNodeId"))
                .state(map.get("state") instanceof Map<?, ?> state ? (Map<String, Object>) state : new LinkedHashMap<>());
        if (map.get("savedAt") instanceof Number savedAt) {
            builder.savedAt(Instant.ofEpochMilli(savedAt.longValue()));
        }
        return builder.build();
    }

}
