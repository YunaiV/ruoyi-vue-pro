package cn.iocoder.yudao.module.ai1.framework.ai.core.sandbox;

import cn.hutool.core.util.StrUtil;
import lombok.EqualsAndHashCode;
import lombok.ToString;

/**
 * 命令执行结果：创建后不可修改
 *
 * @author 芋道源码
 */
@EqualsAndHashCode
@ToString
public final class AiExecResult {

    /**
     * 结束状态
     */
    public enum Status {

        /**
         * 正常结束
         */
        COMPLETED,
        /**
         * 超时
         */
        TIMED_OUT,
        /**
         * 启动失败
         */
        LAUNCH_FAILED,
        /**
         * 被中断
         */
        INTERRUPTED

    }

    /**
     * 结束状态
     */
    private final Status status;
    /**
     * 退出码；没有正常结束时为 -1
     */
    private final int exitCode;
    /**
     * 标准输出
     */
    private final String stdout;
    /**
     * 标准错误；启动失败、被中断时为原因
     */
    private final String stderr;

    public AiExecResult(Status status, int exitCode, String stdout, String stderr) {
        this.status = status;
        this.exitCode = exitCode;
        this.stdout = StrUtil.nullToEmpty(stdout);
        this.stderr = StrUtil.nullToEmpty(stderr);
    }

    public static AiExecResult completed(int exitCode, String stdout, String stderr) {
        return new AiExecResult(Status.COMPLETED, exitCode, stdout, stderr);
    }

    public static AiExecResult timedOut(String stdout, String stderr) {
        return new AiExecResult(Status.TIMED_OUT, -1, stdout, stderr);
    }

    public static AiExecResult launchFailed(String reason) {
        return new AiExecResult(Status.LAUNCH_FAILED, -1, "", reason);
    }

    public static AiExecResult interrupted(String stdout, String reason) {
        return new AiExecResult(Status.INTERRUPTED, -1, stdout, reason);
    }

    public Status status() {
        return status;
    }

    public int exitCode() {
        return exitCode;
    }

    public String stdout() {
        return stdout;
    }

    public String stderr() {
        return stderr;
    }

}
