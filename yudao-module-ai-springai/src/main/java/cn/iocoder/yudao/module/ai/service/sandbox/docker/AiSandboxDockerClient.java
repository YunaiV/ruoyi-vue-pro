package cn.iocoder.yudao.module.ai.service.sandbox.docker;

import cn.hutool.core.util.StrUtil;
import lombok.Builder;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * AI 沙箱的 Docker 容器供应层：通过本机 docker CLI 创建、检查、删除沙箱容器
 *
 * 1. 只拼 argv，不经过宿主 shell；容器管理的参数都来自管理员配置与服务生成的路径，
 *    容器内文件工具的路径、内容只作为 docker exec 的参数与标准输入传入，不拼进命令文本
 * 2. docker run 时统一加固：非 root、默认 --network none、CPU / 内存 / pids 上限、--cap-drop ALL、no-new-privileges，
 *    只 bind mount 本实例目录到 /workspace、本实例的技能目录只读挂到 /skills，/tmp 保持可写（超时 kill 需要写 PID 文件）；
 *    这些不是 Agent Utils builder 的默认行为
 * 3. 容器标签只写租户编号、实例编号、挂载目录、创建时间，不写 Agent 或会话；按标签查找残留容器时同时匹配挂载目录，
 *    同一 Docker daemon 上的其它环境（其它数据库、测试库）即使实例编号、租户编号相同，也不会被误删
 * 4. 命令在容器里经 Agent Utils 的 DockerCliExecBackend 附着模式（containerId）执行，不挂 Docker socket
 *
 * @author 芋道源码
 */
@Component
@Slf4j
public class AiSandboxDockerClient {

    /**
     * docker CLI 可执行文件：按执行 worker 的 PATH 解析
     */
    public static final String DOCKER_COMMAND = "docker";
    /**
     * 容器内的工作目录：本实例目录挂载到这里
     */
    public static final String CONTAINER_WORKSPACE = "/workspace";
    /**
     * 容器内的技能目录：本实例的技能目录只读挂载到这里，其下按会话存放技能快照
     */
    public static final String CONTAINER_SKILLS = "/skills";

    /**
     * 标签前缀
     */
    public static final String LABEL_PREFIX = "cn.iocoder.yudao.ai.sandbox";
    /**
     * 标签：租户编号；关闭多租户（租户编号为空）时不写该标签
     */
    public static final String LABEL_TENANT_ID = LABEL_PREFIX + ".tenant-id";
    /**
     * 标签：实例编号
     */
    public static final String LABEL_INSTANCE_ID = LABEL_PREFIX + ".instance-id";
    /**
     * 标签：创建时间，毫秒时间戳
     */
    public static final String LABEL_CREATE_TIME = LABEL_PREFIX + ".create-time";
    /**
     * 标签：挂载到 /workspace 的宿主目录；查找残留容器时同时匹配，避免误删其它环境的同号实例
     */
    public static final String LABEL_WORKSPACE = LABEL_PREFIX + ".workspace";

    /**
     * 默认 CPU 上限
     */
    public static final double DEFAULT_CPUS = 1;
    /**
     * 默认内存上限，单位：MB
     */
    public static final int DEFAULT_MEMORY_MB = 1024;
    /**
     * 默认进程数上限
     */
    public static final int DEFAULT_PIDS_LIMIT = 256;
    /**
     * nobody 的 uid、gid：JVM 以 root 运行时，容器改用它
     */
    private static final long NOBODY_ID = 65534;

    /**
     * 控制命令（inspect、rm、ps、version、exec 清理）的超时时间
     */
    private static final long CONTROL_TIMEOUT_MILLIS = 30_000;
    /**
     * 创建容器的超时时间：可能需要拉取镜像
     */
    private static final long CREATE_TIMEOUT_MILLIS = 300_000;
    /**
     * 输出保留的最大字符数
     */
    private static final int MAX_OUTPUT_LENGTH = 4000;
    /**
     * 容器编号列表保留的最大字符数：每个编号连同换行 65 个字符，约 1.5 万个容器；超出时显式失败，不返回截断的列表
     */
    private static final int MAX_LIST_OUTPUT_LENGTH = 1_000_000;

    /**
     * 获得 Docker 服务端版本，用于测试连通
     *
     * @return 版本号
     * @throws AiSandboxDockerException docker 不可用时
     */
    public String getServerVersion() {
        CommandResult result = execute(Arrays.asList(DOCKER_COMMAND, "version", "--format", "{{.Server.Version}}"),
                CONTROL_TIMEOUT_MILLIS);
        if (!result.isSuccess()) {
            throw new AiSandboxDockerException("Docker 不可用：" + result.getError(), true);
        }
        return result.getStdout().trim();
    }

    /**
     * 创建并启动沙箱容器：入口为 sleep 常驻，命令之后经 docker exec 执行
     *
     * @param spec 容器参数
     * @return 容器编号
     * @throws AiSandboxDockerException 创建失败；{@link AiSandboxDockerException#isDefinite()} 为 true 表示已确认没有残留容器
     */
    public String createContainer(ContainerSpec spec) {
        // 1. 固定名称：docker run 启动失败时，daemon 可能已创建容器但没有返回编号，按名称清理
        String name = "ai-sandbox-" + spec.getInstanceId() + "-" + System.currentTimeMillis();
        List<String> argv = new ArrayList<>(Arrays.asList(DOCKER_COMMAND, "run", "-d", "--name", name));
        argv.addAll(buildLabelArgs(spec.getTenantId(), spec.getInstanceId(), spec.getHostDirectory()));
        argv.addAll(buildHardeningArgs(spec));
        argv.addAll(Arrays.asList("--mount", "type=bind,source=" + spec.getHostDirectory() + ",target=" + CONTAINER_WORKSPACE));
        // 技能目录只读挂载：挂载的是稳定的父目录，会话快照在宿主侧原地增删，容器无需重建即可看到
        if (spec.getSkillsDirectory() != null) {
            argv.addAll(Arrays.asList("--mount", "type=bind,source=" + spec.getSkillsDirectory() + ",target=" + CONTAINER_SKILLS + ",readonly"));
        }
        argv.addAll(Arrays.asList("-w", CONTAINER_WORKSPACE, "--entrypoint", "sleep", spec.getImage(), "2147483647"));
        CommandResult result = execute(argv, CREATE_TIMEOUT_MILLIS);
        // 执行线程被中断（例如说用户停止回复）时，暂时清除中断标志，保证下面的核对与清理命令能执行完，结束后恢复
        boolean interrupted = Thread.interrupted();
        try {
            if (!result.isSuccess()) {
                // 2. 失败：按名称删除可能已创建的容器；删除成功（或不存在）才算确认没有残留
                boolean definite = removeContainer(name);
                throw new AiSandboxDockerException("创建容器失败：" + result.getError(), definite);
            }
            // 3. 启动后立即退出（例如说镜像没有 sleep）或无法确认运行状态的容器直接删除，避免孤儿容器与之后每条命令都失败
            String containerId = result.getStdout().trim();
            sleepQuietly(250);
            interrupted |= Thread.interrupted();
            Boolean running = isContainerRunning(containerId);
            if (!Boolean.TRUE.equals(running)) {
                boolean definite = removeContainer(containerId);
                throw new AiSandboxDockerException(running == null ? "容器创建后无法确认运行状态：docker container inspect 失败或超时"
                        : "容器启动后未保持运行：镜像需要提供 POSIX shell 与 sleep（例如 alpine、debian；distroless 不满足）", definite);
            }
            return containerId;
        } finally {
            if (interrupted) {
                Thread.currentThread().interrupt();
            }
        }
    }

    /**
     * 判断容器是否运行中
     *
     * @return true 运行中；false 已停止或不存在；null 无法确认（docker 不可用）
     */
    public Boolean isContainerRunning(String containerId) {
        // 用 docker container inspect：容器不存在时报「No such container」（docker inspect 报「No such object」）
        CommandResult result = execute(Arrays.asList(DOCKER_COMMAND, "container", "inspect", "-f", "{{.State.Running}}", containerId),
                CONTROL_TIMEOUT_MILLIS);
        if (result.isSuccess()) {
            return "true".equals(result.getStdout().trim());
        }
        return isNoSuchContainer(result) ? Boolean.FALSE : null;
    }

    /**
     * 判断容器是否挂载了技能目录：早于技能快照创建的容器没有该挂载，需要重建
     *
     * @return true 已挂载；false 未挂载或容器不存在；null 无法确认（docker 不可用）
     */
    public Boolean isSkillsMounted(String containerId) {
        CommandResult result = execute(Arrays.asList(DOCKER_COMMAND, "container", "inspect", "-f",
                "{{range .Mounts}}{{println .Destination}}{{end}}", containerId), CONTROL_TIMEOUT_MILLIS);
        if (result.isSuccess()) {
            return StrUtil.splitTrim(result.getStdout(), '\n').contains(CONTAINER_SKILLS);
        }
        return isNoSuchContainer(result) ? Boolean.FALSE : null;
    }

    /**
     * 在容器内执行固定命令（docker exec，只拼 argv、不经过宿主 shell），按字节读写标准输入输出：
     * 供容器内的文件工具使用，路径、内容都作为参数或标准输入传入，不拼进命令文本
     *
     * @param containerId      容器编号
     * @param workingDirectory 容器内的当前目录
     * @param command          容器内的命令及参数
     * @param stdin            标准输入；为空时不传入
     * @param maxStdoutBytes   最多保留的标准输出字节数，超出部分丢弃并标记截断
     * @param timeoutMillis    超时时间
     * @return 执行结果
     */
    public ExecBytesResult exec(String containerId, String workingDirectory, List<String> command, byte[] stdin,
                                int maxStdoutBytes, long timeoutMillis) {
        // 1. 启动 docker exec：有标准输入时加 -i；以容器创建时的用户执行
        List<String> argv = new ArrayList<>(Arrays.asList(DOCKER_COMMAND, "exec"));
        if (stdin != null) {
            argv.add("-i");
        }
        argv.addAll(Arrays.asList("-w", workingDirectory, containerId));
        argv.addAll(command);
        Process process;
        try {
            process = new ProcessBuilder(argv).start();
        } catch (IOException e) {
            return new ExecBytesResult(-1, new byte[0], false, e.getMessage(), false);
        }
        // 2. 读取输出：标准输出多保留 1 字节，用于判断是否截断
        OutputReader stdout = new OutputReader(process.getInputStream(), maxStdoutBytes + 1);
        OutputReader stderr = new OutputReader(process.getErrorStream(), MAX_OUTPUT_LENGTH);
        stdout.start();
        stderr.start();
        // 3. 标准输入：在单独的线程写完即关闭，容器内命令不读取时也不阻塞超时判断；提前退出时忽略管道错误，以退出码为准
        Thread writer = new Thread(() -> {
            try (OutputStream in = process.getOutputStream()) {
                if (stdin != null) {
                    in.write(stdin);
                }
            } catch (IOException ignored) {
                // 进程已结束
            }
        }, "ai-sandbox-exec-stdin");
        writer.setDaemon(true);
        writer.start();
        try {
            // 4.1 等待结束：超时强制结束，结果不明
            if (!process.waitFor(timeoutMillis, TimeUnit.MILLISECONDS)) {
                process.destroyForcibly();
                return new ExecBytesResult(-1, new byte[0], false, "执行超时：" + timeoutMillis + "ms", true);
            }
            // 4.2 正常结束：等输出读完，超出上限时截断
            stdout.join(1000);
            stderr.join(1000);
            byte[] bytes = stdout.getBytes();
            boolean truncated = bytes.length > maxStdoutBytes;
            return new ExecBytesResult(process.exitValue(), truncated ? Arrays.copyOf(bytes, maxStdoutBytes) : bytes,
                    truncated, stderr.getText(), false);
        } catch (InterruptedException e) {
            // 4.3 调用线程被中断（例如说本轮执行被停止）：结束进程，结果不明
            Thread.currentThread().interrupt();
            process.destroyForcibly();
            return new ExecBytesResult(-1, new byte[0], false, "执行被中断", true);
        }
    }

    /**
     * 删除容器（docker rm -f）
     *
     * @return true 已删除或本来就不存在；false 删除失败，容器可能仍在
     */
    public boolean removeContainer(String containerIdOrName) {
        CommandResult result = execute(Arrays.asList(DOCKER_COMMAND, "rm", "-f", containerIdOrName), CONTROL_TIMEOUT_MILLIS);
        if (result.isSuccess() || isNoSuchContainer(result)) {
            return true;
        }
        log.warn("[removeContainer][容器({}) 删除失败，原因({})]", containerIdOrName, result.getError());
        return false;
    }

    /**
     * 按标签查询实例的全部容器（含已停止）：初始化结果不明时，接管前核对残留容器
     *
     * @param tenantId      租户编号；关闭多租户时为空
     * @param instanceId    实例编号
     * @param hostDirectory 实例目录（挂载目录）：区分同一 daemon 上的不同环境
     * @return 容器编号列表：完整列表
     * @throws AiSandboxDockerException docker 不可用，或编号列表超出 MAX_LIST_OUTPUT_LENGTH 时
     */
    public List<String> listContainerIds(Long tenantId, Long instanceId, Path hostDirectory) {
        List<String> argv = new ArrayList<>(Arrays.asList(DOCKER_COMMAND, "ps", "-a", "-q", "--no-trunc",
                "--filter", "label=" + LABEL_INSTANCE_ID + "=" + instanceId,
                "--filter", "label=" + LABEL_WORKSPACE + "=" + hostDirectory));
        if (tenantId != null) {
            argv.addAll(Arrays.asList("--filter", "label=" + LABEL_TENANT_ID + "=" + tenantId));
        }
        // 不按 MAX_OUTPUT_LENGTH 截断：截断的列表会漏删容器，最后一个编号也可能不完整；多保留 1 个字符，用于判断是否超出上限
        CommandResult result = execute(argv, CONTROL_TIMEOUT_MILLIS, MAX_LIST_OUTPUT_LENGTH + 1);
        if (!result.isSuccess()) {
            throw new AiSandboxDockerException("查询容器失败：" + result.getError(), false);
        }
        if (result.getStdout().length() > MAX_LIST_OUTPUT_LENGTH) {
            throw new AiSandboxDockerException("查询容器失败：容器编号列表超过 " + MAX_LIST_OUTPUT_LENGTH + " 个字符", false);
        }
        return StrUtil.splitTrim(result.getStdout(), '\n');
    }

    /**
     * 结束容器内除 1 号进程（sleep 常驻入口）以外的全部进程：独立实例在本次执行结束时清理本任务在容器里启动的后台进程
     *
     * 容器内 1 号进程不接收未注册处理的信号，kill -1 不会结束容器本身；独立实例只属于一个会话，且同一会话的执行串行，
     * 执行结束时容器里的其余进程都属于本次执行。共享实例不能使用：会结束同一容器内其它会话的进程
     */
    public void killContainerProcesses(String containerId) {
        CommandResult result = execute(Arrays.asList(DOCKER_COMMAND, "exec", containerId, "/bin/sh", "-c",
                "kill -9 -1 2>/dev/null; true"), CONTROL_TIMEOUT_MILLIS);
        if (!result.isSuccess()) {
            log.warn("[killContainerProcesses][容器({}) 清理进程失败，原因({})]", containerId, result.getError());
        }
    }

    /**
     * 用临时容器探测配置：同样的加固参数，挂载探测目录到 /workspace，写入并读回探测文件，结束后自动删除容器
     *
     * @param spec        容器参数（实例编号可为空）
     * @param probeFile   探测文件名，位于挂载目录下
     * @param probeText   写入的内容
     * @return 命令结果
     */
    public CommandResult runProbeContainer(ContainerSpec spec, String probeFile, String probeText) {
        List<String> argv = new ArrayList<>(Arrays.asList(DOCKER_COMMAND, "run", "--rm"));
        argv.addAll(buildHardeningArgs(spec));
        argv.addAll(Arrays.asList("--mount", "type=bind,source=" + spec.getHostDirectory() + ",target=" + CONTAINER_WORKSPACE,
                "-w", CONTAINER_WORKSPACE, "--entrypoint", "/bin/sh", spec.getImage(), "-c",
                "printf '%s' \"$1\" > " + CONTAINER_WORKSPACE + "/" + probeFile + " && cat " + CONTAINER_WORKSPACE + "/" + probeFile
                        + " && command -v sleep >/dev/null && command -v realpath >/dev/null", "probe", probeText));
        return execute(argv, CREATE_TIMEOUT_MILLIS);
    }

    /**
     * 确定容器内的运行用户，并让它能读写挂载目录
     *
     * JVM 以普通用户运行时，容器使用同一 uid:gid，容器与 JVM 创建的目录归属一致；
     * JVM 以 root 运行时，容器改用 nobody（65534），并把挂载目录交给它；容器内始终不是 root
     *
     * @param hostDirectory 挂载目录
     * @return uid:gid
     */
    public String prepareContainerUser(Path hostDirectory) throws IOException {
        long uid = NOBODY_ID;
        long gid = NOBODY_ID;
        try {
            com.sun.security.auth.module.UnixSystem unixSystem = new com.sun.security.auth.module.UnixSystem();
            uid = unixSystem.getUid();
            gid = unixSystem.getGid();
        } catch (Throwable e) {
            log.warn("[prepareContainerUser][无法读取当前进程的 uid，容器使用 nobody 运行]", e);
        }
        if (uid != 0) {
            return uid + ":" + gid;
        }
        Files.setAttribute(hostDirectory, "unix:uid", (int) NOBODY_ID, LinkOption.NOFOLLOW_LINKS);
        Files.setAttribute(hostDirectory, "unix:gid", (int) NOBODY_ID, LinkOption.NOFOLLOW_LINKS);
        return NOBODY_ID + ":" + NOBODY_ID;
    }

    /**
     * 构建加固参数：非 root、资源上限、去掉全部 capability、禁止提权；默认禁止网络
     */
    List<String> buildHardeningArgs(ContainerSpec spec) {
        List<String> args = new ArrayList<>(Arrays.asList(
                "--user", spec.getUser(),
                "--cap-drop", "ALL",
                "--security-opt", "no-new-privileges",
                "--cpus", String.valueOf(spec.getCpus() != null ? spec.getCpus() : DEFAULT_CPUS),
                "--memory", (spec.getMemoryMb() != null ? spec.getMemoryMb() : DEFAULT_MEMORY_MB) + "m",
                "--pids-limit", String.valueOf(spec.getPidsLimit() != null ? spec.getPidsLimit() : DEFAULT_PIDS_LIMIT)));
        if (!Boolean.TRUE.equals(spec.getNetworkEnabled())) {
            args.addAll(Arrays.asList("--network", "none"));
        }
        return args;
    }

    /**
     * 构建容器标签参数：租户编号（关闭多租户时不写）、实例编号、挂载目录、创建时间
     */
    private static List<String> buildLabelArgs(Long tenantId, Long instanceId, Path hostDirectory) {
        List<String> args = new ArrayList<>();
        if (tenantId != null) {
            args.addAll(Arrays.asList("--label", LABEL_TENANT_ID + "=" + tenantId));
        }
        args.addAll(Arrays.asList("--label", LABEL_INSTANCE_ID + "=" + instanceId,
                "--label", LABEL_WORKSPACE + "=" + hostDirectory,
                "--label", LABEL_CREATE_TIME + "=" + System.currentTimeMillis()));
        return args;
    }

    /**
     * 判断命令失败是否因为容器不存在；超时、被中断时结果不明，不算不存在
     */
    private static boolean isNoSuchContainer(CommandResult result) {
        return !result.isTimedOut() && StrUtil.containsAnyIgnoreCase(result.getStderr(), "No such container", "No such object");
    }

    /**
     * 执行本机命令并等待结束；超时后强制结束客户端进程
     */
    CommandResult execute(List<String> argv, long timeoutMillis) {
        return execute(argv, timeoutMillis, MAX_OUTPUT_LENGTH);
    }

    /**
     * 执行本机命令并等待结束；超时后强制结束客户端进程
     *
     * @param maxStdoutLength 标准输出最多保留的字符数；标准错误仍最多保留 MAX_OUTPUT_LENGTH 个字符
     */
    CommandResult execute(List<String> argv, long timeoutMillis, int maxStdoutLength) {
        Process process;
        try {
            process = new ProcessBuilder(argv).start();
        } catch (IOException e) {
            return new CommandResult(-1, "", e.getMessage(), false);
        }
        OutputReader stdout = new OutputReader(process.getInputStream(), maxStdoutLength * 4);
        OutputReader stderr = new OutputReader(process.getErrorStream());
        stdout.start();
        stderr.start();
        try {
            if (!process.waitFor(timeoutMillis, TimeUnit.MILLISECONDS)) {
                process.destroyForcibly();
                return new CommandResult(-1, stdout.getText(), "执行超时：" + timeoutMillis + "ms", true, maxStdoutLength);
            }
            stdout.join(1000);
            stderr.join(1000);
            return new CommandResult(process.exitValue(), stdout.getText(), stderr.getText(), false, maxStdoutLength);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            process.destroyForcibly();
            return new CommandResult(-1, stdout.getText(), "执行被中断", true, maxStdoutLength);
        }
    }

    /**
     * 等待指定时长；被中断时恢复中断标记后返回，由调用方处理
     */
    private static void sleepQuietly(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /**
     * 容器参数
     */
    @Getter
    @Builder
    public static class ContainerSpec {

        /**
         * 租户编号；关闭多租户时为空
         */
        private final Long tenantId;
        /**
         * 实例编号
         */
        private final Long instanceId;
        /**
         * 镜像
         */
        private final String image;
        /**
         * 挂载到 /workspace 的宿主目录
         */
        private final Path hostDirectory;
        /**
         * 只读挂载到 /skills 的宿主目录；为空时不挂载（例如说配置测试的临时容器）
         */
        private final Path skillsDirectory;
        /**
         * 容器内的运行用户，格式为 uid:gid，不能是 root
         */
        private final String user;
        /**
         * CPU 上限；为空时为 {@link #DEFAULT_CPUS}
         */
        private final Double cpus;
        /**
         * 内存上限，单位：MB；为空时为 {@link #DEFAULT_MEMORY_MB}
         */
        private final Integer memoryMb;
        /**
         * 进程数上限；为空时为 {@link #DEFAULT_PIDS_LIMIT}
         */
        private final Integer pidsLimit;
        /**
         * 是否允许访问网络；不为 true 时 --network none
         */
        private final Boolean networkEnabled;

    }

    /**
     * 命令结果
     */
    @Getter
    public static class CommandResult {

        /**
         * 退出码；启动失败、超时、被中断时为 -1
         */
        private final int exitCode;
        /**
         * 标准输出，默认最多保留 MAX_OUTPUT_LENGTH 个字符；容器编号列表按 MAX_LIST_OUTPUT_LENGTH
         */
        private final String stdout;
        /**
         * 标准错误，最多保留 MAX_OUTPUT_LENGTH 个字符；启动失败、超时、被中断时为原因说明
         */
        private final String stderr;
        /**
         * 是否超时或被中断：结果不明
         */
        private final boolean timedOut;

        public CommandResult(int exitCode, String stdout, String stderr, boolean timedOut) {
            this(exitCode, stdout, stderr, timedOut, MAX_OUTPUT_LENGTH);
        }

        CommandResult(int exitCode, String stdout, String stderr, boolean timedOut, int maxStdoutLength) {
            this.exitCode = exitCode;
            this.stdout = StrUtil.maxLength(StrUtil.nullToEmpty(stdout), maxStdoutLength);
            this.stderr = StrUtil.maxLength(StrUtil.nullToEmpty(stderr), MAX_OUTPUT_LENGTH);
            this.timedOut = timedOut;
        }

        public boolean isSuccess() {
            return !timedOut && exitCode == 0;
        }

        /**
         * 获得错误摘要：用于异常信息与日志，最多 MAX_OUTPUT_LENGTH 个字符
         */
        public String getError() {
            String error = StrUtil.isNotBlank(stderr) ? stderr : stdout;
            return StrUtil.isNotBlank(error) ? StrUtil.maxLength(error.trim(), MAX_OUTPUT_LENGTH) : "exit code " + exitCode;
        }

    }

    /**
     * 字节形式的命令结果：供容器内的文件工具使用
     */
    @Getter
    public static class ExecBytesResult {

        /**
         * 退出码；启动失败、超时、被中断时为 -1
         */
        private final int exitCode;
        /**
         * 标准输出的原始字节，最多保留调用方指定的字节数
         */
        private final byte[] stdout;
        /**
         * 标准输出是否超出保留上限而被截断
         */
        private final boolean truncated;
        /**
         * 标准错误（UTF-8 文本，最多保留 MAX_OUTPUT_LENGTH 个字符）；启动失败、超时、被中断时为原因说明
         */
        private final String stderr;
        /**
         * 是否超时或被中断：结果不明
         */
        private final boolean timedOut;

        public ExecBytesResult(int exitCode, byte[] stdout, boolean truncated, String stderr, boolean timedOut) {
            this.exitCode = exitCode;
            this.stdout = stdout;
            this.truncated = truncated;
            this.stderr = StrUtil.maxLength(StrUtil.nullToEmpty(stderr), MAX_OUTPUT_LENGTH);
            this.timedOut = timedOut;
        }

    }

    /**
     * 读取进程输出的线程：超出上限的部分继续读出丢弃，避免进程因管道写满而阻塞
     */
    private static class OutputReader extends Thread {

        /**
         * 进程的输出流：标准输出或标准错误
         */
        private final InputStream stream;
        /**
         * 最多保留的字节数
         */
        private final int maxBytes;
        /**
         * 已保留的输出；读取线程与调用方并发访问，按它加锁
         */
        private final ByteArrayOutputStream buffer = new ByteArrayOutputStream();

        OutputReader(InputStream stream) {
            this(stream, MAX_OUTPUT_LENGTH * 4);
        }

        OutputReader(InputStream stream, int maxBytes) {
            this.stream = stream;
            this.maxBytes = maxBytes;
            setDaemon(true);
        }

        @Override
        public void run() {
            try (InputStream in = stream) {
                byte[] bytes = new byte[4096];
                int read;
                while ((read = in.read(bytes)) != -1) {
                    synchronized (buffer) {
                        int remaining = maxBytes - buffer.size();
                        if (remaining > 0) {
                            buffer.write(bytes, 0, Math.min(read, remaining));
                        }
                    }
                }
            } catch (IOException ignored) {
                // 进程已结束
            }
        }

        String getText() {
            synchronized (buffer) {
                return new String(buffer.toByteArray(), StandardCharsets.UTF_8);
            }
        }

        byte[] getBytes() {
            synchronized (buffer) {
                return buffer.toByteArray();
            }
        }

    }

}
