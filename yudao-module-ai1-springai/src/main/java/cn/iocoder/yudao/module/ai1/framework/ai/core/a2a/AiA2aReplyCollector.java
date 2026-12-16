package cn.iocoder.yudao.module.ai1.framework.ai.core.a2a;

import cn.hutool.core.util.StrUtil;
import lombok.Getter;

import java.util.Set;
import java.util.function.Consumer;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.AGENT_A2A_CALL_FAIL;

/**
 * 远端 A2A 回复的收集器：把一次调用收到的任务、产物、状态、消息，折算成正文增量
 *
 * 1. 产物分块、执行中的状态消息：按增量下发
 * 2. 任务完成：已下发过产物时不再重复；没有下发过时，取任务的产物，其次取状态消息
 * 3. 任务等待输入（input-required、auth-required）：把状态消息（远端的追问）作为回复，本次调用结束
 * 4. 任务失败、取消、被拒绝，或缺少状态：抛出业务异常
 * 5. 远端不建任务、直接回复消息：消息正文就是回复
 *
 * 只处理文本，状态按 A2A 协议的小写取值传入（completed、failed、input-required 等）；非线程安全，由调用线程串行使用
 *
 * @author 芋道源码
 */
public class AiA2aReplyCollector {

    private static final String STATE_COMPLETED = "completed";
    /**
     * 等待输入的状态：任务没有结束，但本次调用到此为止
     */
    private static final Set<String> INTERRUPTED_STATES = Set.of("input-required", "auth-required");
    /**
     * 失败的终态
     */
    private static final Set<String> FAILED_STATES = Set.of("failed", "canceled", "rejected", "unknown");

    /**
     * 正文增量的消费者
     */
    private final Consumer<String> deltaConsumer;
    /**
     * 已下发的正文
     */
    private final StringBuilder reply = new StringBuilder();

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
        // 产物：只补发还没有下发的部分
        if (StrUtil.isNotEmpty(artifactText)) {
            if (reply.length() == 0) {
                append(artifactText);
            } else if (artifactText.startsWith(reply.toString())) {
                append(artifactText.substring(reply.length()));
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
        append(text);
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
        if (FAILED_STATES.contains(state)) {
            throw exception(AGENT_A2A_CALL_FAIL, StrUtil.blankToDefault(statusText, "远端任务状态为 " + state));
        }
        if (STATE_COMPLETED.equals(state)) {
            // 完成：没有任何产物时，状态消息就是回复
            if (reply.length() == 0) {
                append(statusText);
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
