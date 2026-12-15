package cn.iocoder.yudao.module.ai1.framework.ai.core.sandbox;

/**
 * 命令执行结果
 *
 * @param status   结束状态
 * @param exitCode 退出码；没有正常结束时为 -1
 * @param stdout   标准输出
 * @param stderr   标准错误；启动失败、被中断时为原因
 * @author 芋道源码
 */
// TODO @AI：jdk 兼容性；
public record AiExecResult(Status status, int exitCode, String stdout, String stderr) {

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

    public AiExecResult {
        stdout = stdout != null ? stdout : "";
        stderr = stderr != null ? stderr : "";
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

}
