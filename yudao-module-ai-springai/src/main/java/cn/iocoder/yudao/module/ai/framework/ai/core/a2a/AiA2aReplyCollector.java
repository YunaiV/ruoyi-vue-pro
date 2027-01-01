package cn.iocoder.yudao.module.ai.framework.ai.core.a2a;

import cn.hutool.core.util.StrUtil;
import com.google.common.collect.ImmutableSet;
import lombok.Getter;

import java.util.Set;
import java.util.function.Consumer;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.ai.enums.ErrorCodeConstants.AGENT_A2A_CALL_FAIL;

/**
 * 远端 A2A 回复的收集器：把一次调用收到的任务、产物、状态、消息，折算成正文增量
 *
 * 1. 产物分块、执行中的状态消息：按增量下发；产物接在执行中的状态消息之后时空一行
 * 2. 任务完成：已下发过的产物不再重复；没有下发过产物时，取任务的产物，其次取状态消息，接在执行中的状态消息之后
 * 3. 任务等待输入（input-required、auth-required）：把状态消息（远端的追问）作为回复，本次调用结束
 * 4. 任务失败、取消、被拒绝，或缺少状态：抛出业务异常
 * 5. 远端不建任务、直接回复消息：消息正文就是回复
 * 6. 远端回复结束时任务仍未结束（如 working）：由 {@link #validateFinished()} 抛出业务异常，不把进度或部分产物当作完整回复
 *
 * 只处理文本，状态按 A2A 协议的小写取值传入（completed、failed、input-required 等）；非线程安全，由调用线程串行使用
 *
 * @author 芋道源码
 */
public class AiA2aReplyCollector {

    /**
     * 任务状态：已完成
     */
    private static final String STATE_COMPLETED = "completed";
    /**
     * 等待输入的状态：任务没有结束，但本次调用到此为止
     */
    private static final Set<String> INTERRUPTED_STATES = ImmutableSet.of("input-required", "auth-required");
    /**
     * 失败的终态
     */
    private static final Set<String> FAILED_STATES = ImmutableSet.of("failed", "canceled", "rejected", "unknown");

    /**
     * 正文增量的消费者
     */
    private final Consumer<String> deltaConsumer;
    /**
     * 已下发的正文
     */
    private final StringBuilder reply = new StringBuilder();
    /**
     * 已下发的产物正文：任务快照里的产物只和它比对去重，不和执行中的状态消息比
     */
    private final StringBuilder artifact = new StringBuilder();
    /**
     * 最近连续下发的执行中状态消息：之后的正文与它之间空一行；与它重复的完整正文不再下发
     */
    private final StringBuilder progress = new StringBuilder();
    /**
     * 最近一次收到的任务状态；没有收到任务时为空
     */
    private String state;

    /**
     * 远端的任务编号；远端不建任务时为空
     */
    @Getter
    private String taskId;
    /**
     * 本次调用是否已经结束
     */
    @Getter
    private boolean finished;

    public AiA2aReplyCollector(Consumer<String> deltaConsumer) {
        this.deltaConsumer = deltaConsumer;
    }

    /**
     * 收到任务：流式时是首个事件（一般还没有内容），非流式时是带终态的完整任务
     *
     * @param taskId       任务编号
     * @param state        任务状态
     * @param statusText   状态消息的文本，可为空
     * @param artifactText 任务全部产物的文本，可为空
     */
    public void onTask(String taskId, String state, String statusText, String artifactText) {
        this.taskId = taskId;
        // 缺状态时先拒绝，不下发产物
        validateState(state);
        // 产物：只补发还没有下发的部分。只和已下发的产物比对，执行中的状态消息不影响去重
        if (StrUtil.isNotEmpty(artifactText)) {
            if (artifact.length() == 0) {
                appendArtifact(artifactText);
            } else if (artifactText.startsWith(artifact.toString())) {
                appendArtifact(artifactText.substring(artifact.length()));
            }
        }
        onState(state, statusText);
    }

    /**
     * 收到产物分块
     *
     * @param text 分块的文本，可为空
     */
    public void onArtifactUpdate(String text) {
        appendArtifact(text);
    }

    /**
     * 收到状态更新
     *
     * @param state      任务状态
     * @param statusText 状态消息的文本，可为空
     */
    public void onStatusUpdate(String state, String statusText) {
        validateState(state);
        onState(state, statusText);
    }

    /**
     * 收到消息：远端不建任务，直接回复
     *
     * @param text 消息的文本，可为空
     */
    public void onMessage(String text) {
        append(text);
        finished = true;
    }

    /**
     * 获得已下发的正文
     */
    public String getReply() {
        return reply.toString();
    }

    /**
     * 校验本次调用已经结束：远端回复结束时任务仍未到终态或等待输入（非流式调用返回 working、事件流提前断开），
     * 已下发的只是进度或部分产物，按调用失败处理，不当作完整回复
     */
    public void validateFinished() {
        if (finished) {
            return;
        }
        throw exception(AGENT_A2A_CALL_FAIL, state != null ? "远端任务未完成，当前状态为 " + state : "远端回复未正常结束");
    }

    /**
     * 校验任务状态存在：远端事件缺状态时无法判断成败，按调用失败处理，避免把状态消息当作执行中的正文下发
     */
    private static void validateState(String state) {
        if (StrUtil.isEmpty(state)) {
            throw exception(AGENT_A2A_CALL_FAIL, "远端任务缺少状态");
        }
    }

    /**
     * 按任务状态处理状态消息：失败抛出异常；完成、等待输入时结束；执行中按进度增量下发
     */
    private void onState(String state, String statusText) {
        this.state = state;
        if (FAILED_STATES.contains(state)) {
            throw exception(AGENT_A2A_CALL_FAIL, StrUtil.blankToDefault(statusText, "远端任务状态为 " + state));
        }
        if (STATE_COMPLETED.equals(state)) {
            // 完成：没有下发过产物时，状态消息就是最终正文；执行中的状态消息只是进度，不能挡住它
            if (artifact.length() == 0) {
                appendContent(statusText);
            }
            finished = true;
            return;
        }
        if (INTERRUPTED_STATES.contains(state)) {
            // 等待输入：状态消息是远端的追问，接在已有内容之后
            if (StrUtil.isNotEmpty(statusText) && reply.length() > 0) {
                append("\n\n");
            }
            append(statusText);
            finished = true;
            return;
        }
        // 执行中：状态消息按进度增量下发
        append(statusText);
        if (StrUtil.isNotEmpty(statusText)) {
            progress.append(statusText);
        }
    }

    /**
     * 下发产物，并记入已下发的产物；空文本跳过
     */
    private void appendArtifact(String text) {
        if (StrUtil.isEmpty(text)) {
            return;
        }
        appendContent(text);
        artifact.append(text);
    }

    /**
     * 下发正文（产物、完成时的状态消息）：紧跟执行中的状态消息时，与进度完全相同的不再下发，
     * 以进度开头的只补发其余部分（远端把正文分段放在进度里），其它情况空一行后下发；空文本跳过
     */
    private void appendContent(String text) {
        if (StrUtil.isEmpty(text)) {
            return;
        }
        if (progress.length() > 0) {
            String shown = progress.toString();
            progress.setLength(0);
            if (text.startsWith(shown)) {
                append(text.substring(shown.length()));
                return;
            }
            append("\n\n");
        }
        append(text);
    }

    /**
     * 追加正文并增量下发；空文本跳过
     */
    private void append(String text) {
        if (StrUtil.isEmpty(text)) {
            return;
        }
        reply.append(text);
        deltaConsumer.accept(text);
    }

}
