package cn.iocoder.yudao.module.ai1.framework.ai.core.sandbox;

import cn.hutool.core.util.IdUtil;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

/**
 * 经 docker exec 在已有容器内执行命令的 {@link AiExecBackend}
 *
 * 1. 命令由容器内的 /bin/sh -c 执行，当前目录为构造时给定的容器内目录；本机只启动 docker 客户端进程，由 {@link AiLocalExecBackend} 读取输出
 * 2. 结束 docker 客户端进程不会结束容器内的命令：每次执行以环境变量 {@link #EXEC_ID_ENV} 标记一个唯一编号，命令及其子进程都会继承，
 *    超时、被中断、主动结束时按该编号在容器内查找进程，先发 TERM、等待片刻后再发 KILL，不影响同一容器内的其它命令
 * 3. 结束时先在 /tmp 放结束标记，命令此时尚未启动的，稍后启动时见到标记即删除标记并退出；正常执行不在容器内留下文件
 * 4. 容器由调用方创建与回收，这里不管理容器的生命周期
 *
 * @author 芋道源码
 */
public class AiDockerExecBackend implements AiExecBackend {

    /**
     * 容器内执行命令的 Shell
     */
    private static final String SHELL = "/bin/sh";
    /**
     * 标记命令进程的环境变量名，值为每次执行的唯一编号
     */
    private static final String EXEC_ID_ENV = "AI1_EXEC_ID";
    /**
     * 包装脚本：$1 结束标记文件，其后为实际命令。标记已存在说明启动前已被结束，删除标记后退出；否则 exec 成实际命令（退出码不变）
     */
    private static final String EXEC_WRAPPER = "[ ! -e \"$1\" ] || { rm -f \"$1\"; exit 143; }; shift; exec \"$@\"";
    /**
     * 结束脚本：$1 进程标记（变量名=编号），$2 结束标记文件。先放结束标记，再按进程标记查找进程：
     * 先发 TERM，最多等待 2 秒仍未退出时发 KILL；找到过进程说明命令已启动，最后删除结束标记，否则保留给稍后启动的包装脚本
     */
    private static final String KILL_SCRIPT = String.join("\n",
            ": > \"$2\"",
            "pids() { for f in /proc/[0-9]*/environ; do grep -qF \"$1\" \"$f\" 2>/dev/null && { p=${f#/proc/}; echo \"${p%/environ}\"; }; done; }",
            "p=$(pids \"$1\"); [ -n \"$p\" ] || exit 0",
            "kill -TERM $p 2>/dev/null",
            "for i in 1 2; do p=$(pids \"$1\"); [ -n \"$p\" ] || break; sleep 1; done",
            "p=$(pids \"$1\"); [ -z \"$p\" ] || kill -KILL $p 2>/dev/null",
            "rm -f \"$2\"",
            "exit 0");
    /**
     * 结束容器内命令的超时时间
     */
    private static final long KILL_TIMEOUT_MILLIS = 30_000;

    /**
     * docker 命令
     */
    private final String dockerCommand;
    /**
     * 容器编号
     */
    private final String containerId;
    /**
     * 容器内的当前目录；为空时使用容器的默认目录
     */
    private final String workingDirectory;

    public AiDockerExecBackend(String dockerCommand, String containerId, String workingDirectory) {
        this.dockerCommand = dockerCommand;
        this.containerId = containerId;
        this.workingDirectory = workingDirectory;
    }

    @Override
    public AiExecResult run(AiExecSpec spec) {
        String execId = IdUtil.fastSimpleUUID();
        AiExecResult result = buildBackend(spec, execId).run(toLocalSpec(spec));
        // 超时、被中断时本机只结束了 docker 客户端，容器内的命令需要另行结束
        if (result.status() == AiExecResult.Status.TIMED_OUT || result.status() == AiExecResult.Status.INTERRUPTED) {
            killInContainer(execId);
        }
        return result;
    }

    @Override
    public AiExecHandle start(AiExecSpec spec) {
        String execId = IdUtil.fastSimpleUUID();
        return new DockerExecHandle(buildBackend(spec, execId).start(toLocalSpec(spec)), execId);
    }

    /**
     * 构建启动 docker exec 的本机执行后端：命令文本由 {@link AiLocalExecBackend} 追加为最后一个参数
     */
    private AiLocalExecBackend buildBackend(AiExecSpec spec, String execId) {
        List<String> argv = new ArrayList<>(Arrays.asList(dockerCommand, "exec"));
        if (workingDirectory != null) {
            argv.addAll(Arrays.asList("-w", workingDirectory));
        }
        // 单次命令的环境变量传入容器，而不是 docker 客户端进程；进程标记放在最后，不被同名变量覆盖
        spec.env().forEach((name, value) -> argv.addAll(Arrays.asList("-e", name + "=" + value)));
        argv.addAll(Arrays.asList("-e", EXEC_ID_ENV + "=" + execId));
        argv.addAll(Arrays.asList(containerId, SHELL, "-c", EXEC_WRAPPER, "exec", buildKillMarkFile(execId), SHELL, "-c"));
        // docker 客户端继承本进程的环境变量（PATH、DOCKER_HOST 等）
        return new AiLocalExecBackend(null, false, null, argv.toArray(new String[0]));
    }

    /**
     * 转换为本机 docker 客户端的执行参数：环境变量已通过 -e 传入容器，这里不再传给客户端进程
     */
    private static AiExecSpec toLocalSpec(AiExecSpec spec) {
        return new AiExecSpec(spec.command(), spec.timeoutMillis(), Map.of());
    }

    /**
     * 生成容器内的结束标记文件路径
     */
    private static String buildKillMarkFile(String execId) {
        return "/tmp/.ai1-exec-" + execId + ".killed";
    }

    /**
     * 按进程标记结束容器内的命令；当前线程已被中断时先清除中断标记，避免结束命令本身被打断，结束后恢复
     */
    private void killInContainer(String execId) {
        boolean interrupted = Thread.interrupted();
        try {
            new AiLocalExecBackend(null, false, null, new String[]{dockerCommand, "exec", containerId, SHELL, "-c", KILL_SCRIPT,
                    "kill", EXEC_ID_ENV + "=" + execId})
                    .run(new AiExecSpec(buildKillMarkFile(execId), KILL_TIMEOUT_MILLIS, Map.of()));
        } finally {
            if (interrupted) {
                Thread.currentThread().interrupt();
            }
        }
    }

    // TODO @AI：分包后，handle 感觉可以抽出来哈；
    /**
     * 容器内后台命令的句柄：输出、状态取自 docker 客户端进程，结束时先结束容器内的命令
     */
    private final class DockerExecHandle implements AiExecHandle {

        private final AiExecHandle delegate;
        private final String execId;

        private DockerExecHandle(AiExecHandle delegate, String execId) {
            this.delegate = delegate;
            this.execId = execId;
        }

        @Override
        public String id() {
            return delegate.id();
        }

        @Override
        public boolean isAlive() {
            return delegate.isAlive();
        }

        @Override
        public String newOutput(String filterRegex) {
            return delegate.newOutput(filterRegex);
        }

        @Override
        public int exitCode() {
            return delegate.exitCode();
        }

        @Override
        public void kill() {
            killInContainer(execId);
            delegate.kill();
        }

    }

}
