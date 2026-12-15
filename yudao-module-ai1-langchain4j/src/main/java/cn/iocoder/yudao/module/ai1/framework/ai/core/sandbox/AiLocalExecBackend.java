package cn.iocoder.yudao.module.ai1.framework.ai.core.sandbox;

import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.StrUtil;
import lombok.extern.slf4j.Slf4j;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

/**
 * 在本机以子进程执行命令的 {@link AiExecBackend}
 *
 * 1. 命令文本作为 Shell 的最后一个参数（例如 bash -c "命令"），当前目录、环境变量由构造时确定，单次命令可再追加环境变量
 * 2. 标准输出、标准错误各由一个守护线程读取，避免子进程因管道写满而阻塞
 * 3. 超时、被中断时强制结束子进程及其后代进程
 *
 * @author 芋道源码
 */
// TODO @AI：按照我们的习惯，应该是 local 包、docker 包；
// TODO @AI：是不是少了远程？
@Slf4j
public class AiLocalExecBackend implements AiExecBackend {

    /**
     * 强制结束后等待子进程退出的时长
     */
    private static final long KILL_WAIT_MILLIS = 2_000;
    /**
     * 子进程退出后等待输出读完的时长
     */
    private static final long READER_JOIN_MILLIS = 2_000;

    /**
     * 当前目录
     */
    private final Path workingDirectory;
    /**
     * 是否不继承本进程的环境变量
     */
    private final boolean cleanEnvironment;
    /**
     * 环境变量
     */
    private final Map<String, String> environment;
    /**
     * Shell 命令及其参数，命令文本追加在最后
     */
    private final String[] shellCommand;

    public AiLocalExecBackend(Path workingDirectory, boolean cleanEnvironment, Map<String, String> environment,
                              String[] shellCommand) {
        this.workingDirectory = workingDirectory;
        this.cleanEnvironment = cleanEnvironment;
        this.environment = environment != null ? new LinkedHashMap<>(environment) : new LinkedHashMap<>();
        this.shellCommand = shellCommand.clone();
    }

    @Override
    public AiExecResult run(AiExecSpec spec) {
        // 1. 启动子进程
        Process process;
        try {
            process = startProcess(spec);
        } catch (IOException e) {
            return AiExecResult.launchFailed(StrUtil.blankToDefault(e.getMessage(), e.getClass().getSimpleName()));
        }
        // 2. 读取输出，等待结束或超时
        OutputReader stdout = new OutputReader(process.getInputStream());
        OutputReader stderr = new OutputReader(process.getErrorStream());
        try {
            if (!process.waitFor(spec.timeoutMillis(), TimeUnit.MILLISECONDS)) {
                destroy(process);
                return AiExecResult.timedOut(stdout.join(), stderr.join());
            }
            return AiExecResult.completed(process.exitValue(), stdout.join(), stderr.join());
        } catch (InterruptedException e) {
            destroy(process);
            Thread.currentThread().interrupt();
            return AiExecResult.interrupted(stdout.join(), "命令执行被中断");
        }
    }

    @Override
    public AiExecHandle start(AiExecSpec spec) {
        try {
            return new LocalExecHandle(startProcess(spec));
        } catch (IOException e) {
            throw new IllegalStateException("命令启动失败：" + StrUtil.blankToDefault(e.getMessage(),
                    e.getClass().getSimpleName()), e);
        }
    }

    /**
     * 启动子进程：命令文本追加为 Shell 的最后一个参数，单次命令的环境变量覆盖构造时的同名变量
     */
    private Process startProcess(AiExecSpec spec) throws IOException {
        List<String> command = new ArrayList<>(Arrays.asList(shellCommand));
        command.add(spec.command());
        ProcessBuilder builder = new ProcessBuilder(command);
        if (workingDirectory != null) {
            builder.directory(workingDirectory.toFile());
        }
        if (cleanEnvironment) {
            builder.environment().clear();
        }
        builder.environment().putAll(environment);
        builder.environment().putAll(spec.env());
        return builder.start();
    }

    /**
     * 强制结束子进程及其后代进程
     *
     * 1. 先记下后代进程，再先结束子进程，最后结束记下的后代进程：避免后代先被结束时，等待它的 Shell 继续执行后续命令
     * 2. 经 {@link ProcessHandle} 结束而不是 {@link Process#destroyForcibly()}，不主动关闭输出流，已写入管道的输出仍能读完
     */
    private static void destroy(Process process) {
        List<ProcessHandle> descendants = process.descendants().toList();
        process.toHandle().destroyForcibly();
        descendants.forEach(ProcessHandle::destroyForcibly);
        try {
            process.waitFor(KILL_WAIT_MILLIS, TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /**
     * 读取一个输出流的守护线程
     */
    private static final class OutputReader {

        private final StringBuffer output = new StringBuffer();
        private final Thread thread;

        private OutputReader(InputStream stream) {
            this.thread = new Thread(() -> {
                char[] chars = new char[4096];
                try (Reader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
                    for (int length; (length = reader.read(chars)) != -1; ) {
                        output.append(chars, 0, length);
                    }
                } catch (IOException e) {
                    // 子进程被强制结束时流会被关闭，已读取的输出保留
                    log.debug("[run][读取命令输出结束：{}]", e.getMessage());
                }
            }, "ai1-exec-output");
            this.thread.setDaemon(true);
            this.thread.start();
        }

        /**
         * 等待读完并返回全部输出；超时仍未读完时返回已读取的部分
         */
        private String join() {
            try {
                thread.join(READER_JOIN_MILLIS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            return output.toString();
        }

        /**
         * 取出上次调用之后新增的输出
         */
        private synchronized String drain() {
            String text = output.toString();
            output.delete(0, text.length());
            return text;
        }

    }

    /**
     * 后台子进程的句柄：标准输出、标准错误合并为一份增量输出
     */
    private static final class LocalExecHandle implements AiExecHandle {

        private final String id = IdUtil.fastSimpleUUID().substring(0, 8);
        private final Process process;
        private final OutputReader stdout;
        private final OutputReader stderr;

        private LocalExecHandle(Process process) {
            this.process = process;
            this.stdout = new OutputReader(process.getInputStream());
            this.stderr = new OutputReader(process.getErrorStream());
        }

        @Override
        public String id() {
            return id;
        }

        @Override
        public boolean isAlive() {
            return process.isAlive();
        }

        @Override
        public String newOutput(String filterRegex) {
            String text = stdout.drain() + stderr.drain();
            if (StrUtil.isBlank(filterRegex) || text.isEmpty()) {
                return text;
            }
            // 只保留匹配的行
            Pattern pattern = Pattern.compile(filterRegex);
            StringBuilder filtered = new StringBuilder();
            for (String line : text.split("\n", -1)) {
                if (pattern.matcher(line).find()) {
                    filtered.append(line).append('\n');
                }
            }
            return filtered.toString();
        }

        @Override
        public int exitCode() {
            return process.isAlive() ? -1 : process.exitValue();
        }

        @Override
        public void kill() {
            destroy(process);
        }

    }

}
