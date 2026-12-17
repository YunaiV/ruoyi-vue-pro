package cn.iocoder.yudao.module.ai1.service.sandbox.runner;

import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.ai1.dal.dataobject.sandbox.AiSandboxConfigDO;
import cn.iocoder.yudao.module.ai1.framework.ai.core.sandbox.AiExecBackend;
import cn.iocoder.yudao.module.ai1.framework.ai.core.sandbox.AiExecHandle;
import cn.iocoder.yudao.module.ai1.framework.ai.core.sandbox.AiExecResult;
import cn.iocoder.yudao.module.ai1.framework.ai.core.sandbox.AiExecSpec;
import cn.iocoder.yudao.module.ai1.util.AiCommonUtils;
import com.jcraft.jsch.ChannelExec;
import com.jcraft.jsch.JSchException;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 经 SSH 在远程 Linux、Windows 执行命令的 {@link AiExecBackend}
 *
 * 1. 每条命令新建 SSH 连接，并把本地工作目录、Skills 经 SFTP 同步到远端独立的临时目录，命令在其中由 bash 执行；
 *    命令结束（含超时、主动结束）后把工作目录的变更取回本地，再清理远端临时目录。远端不可用时明确失败，不改在本机执行
 * 2. 命令文本、环境变量值中的本地工作目录、Skills 绝对路径映射为远端路径，输出中的远端路径映射回本地路径；
 *    环境变量 {@link #SKILLS_DIR_ENV} 指向远端 Skills 目录
 * 3. 结束 SSH 通道不会结束远端命令：每条命令以环境变量 {@link #EXEC_ID_ENV} 标记唯一编号，命令结束时按编号查找遗留的后代进程，
 *    超时、被中断、主动结束时先放结束标记再结束进程（先 TERM，片刻后 KILL），与 Docker 执行后端一致
 * 4. 标准输出、标准错误各自只保留最近 {@link #MAX_OUTPUT_BYTES} 字节，超出时省略较早的输出
 * 5. 远端是 Windows 时（连接时自动判断，调用方无需区分）：命令按 Windows PowerShell 5.1 语法执行。命令与环境变量按 Base64 写进脚本，
 *    经 SFTP 放在远程临时根下，由 -EncodedCommand 引导执行，不经过 cmd、PowerShell 的引号解析与命令行长度限制；输出为 UTF-8。
 *    脚本把自身放进 Job Object（退出或被结束时一并结束全部子进程），并登记进程编号与启动时间；结束时只按登记且启动时间一致的进程处理，
 *    不按进程名或命令行匹配；Job Object 不可用时，按父进程编号与创建时间找出仍在进程树上的后代一并结束
 *
 * @author 芋道源码
 */
@Slf4j
public class AiSandboxSshExecBackend implements AiExecBackend {

    /**
     * 远端 Skills 目录的环境变量名
     */
    static final String SKILLS_DIR_ENV = "AI1_SKILLS_DIR";
    /**
     * 标记命令进程的环境变量名，值为每次执行的唯一编号
     */
    static final String EXEC_ID_ENV = "AI1_EXEC_ID";
    /**
     * 包装脚本：$1 结束标记文件，其后为实际命令。标记已存在说明启动前已被结束，删除标记后退出；
     * 否则 exec 成实际命令（退出码不变），标准输入接 /dev/null，避免读取输入的命令一直等待
     */
    private static final String EXEC_WRAPPER = "[ ! -e \"$1\" ] || { rm -f \"$1\"; exit 143; }; shift; exec \"$@\" </dev/null";
    /**
     * 结束脚本：$1 进程标记（变量名=编号），$2 结束标记文件，$3 为 1 时先放结束标记（命令可能尚未启动）。
     * 按进程标记查找进程，先发 TERM，最多等待 2 秒仍未退出时发 KILL；找到过进程说明命令已启动，最后删除结束标记
     */
    private static final String KILL_SCRIPT = String.join("\n",
            "[ \"$3\" != 1 ] || : > \"$2\"",
            "pids() { for f in /proc/[0-9]*/environ; do grep -qF \"$1\" \"$f\" 2>/dev/null && { p=${f#/proc/}; echo \"${p%/environ}\"; }; done; }",
            "p=$(pids \"$1\"); [ -n \"$p\" ] || exit 0",
            "kill -TERM $p 2>/dev/null",
            "for i in 1 2; do p=$(pids \"$1\"); [ -n \"$p\" ] || break; sleep 1; done",
            "p=$(pids \"$1\"); [ -z \"$p\" ] || kill -KILL $p 2>/dev/null",
            "rm -f \"$2\"",
            "exit 0");
    /**
     * Windows 执行脚本的文件名：放在远程临时根下，不在工作目录内
     */
    static final String WINDOWS_SCRIPT_NAME = "exec.ps1";
    /**
     * Windows 把当前进程放进 Job Object 的 C# 代码：作业设置为最后一个句柄关闭时结束其中全部进程，
     * 句柄只由脚本进程持有，所以脚本退出或被结束时子进程一并结束。JOBOBJECT_EXTENDED_LIMIT_INFORMATION 的 LimitFlags 偏移为 16
     */
    private static final String WINDOWS_JOB_TYPE = String.join("\n",
            "using System;",
            "using System.Runtime.InteropServices;",
            "public static class Ai1ExecJob {",
            "    [DllImport(\"kernel32.dll\")] static extern IntPtr CreateJobObjectW(IntPtr attributes, IntPtr name);",
            "    [DllImport(\"kernel32.dll\")] static extern bool SetInformationJobObject(IntPtr job, int type, IntPtr info, int length);",
            "    [DllImport(\"kernel32.dll\")] static extern bool AssignProcessToJobObject(IntPtr job, IntPtr process);",
            "    [DllImport(\"kernel32.dll\")] static extern IntPtr GetCurrentProcess();",
            "    public static bool Bind() {",
            "        IntPtr job = CreateJobObjectW(IntPtr.Zero, IntPtr.Zero);",
            "        if (job == IntPtr.Zero) return false;",
            "        int length = IntPtr.Size == 8 ? 144 : 112;",
            "        IntPtr info = Marshal.AllocHGlobal(length);",
            "        try {",
            "            for (int i = 0; i < length; i++) Marshal.WriteByte(info, i, 0);",
            "            Marshal.WriteInt32(info, 16, 0x2000);",
            "            return SetInformationJobObject(job, 9, info, length) && AssignProcessToJobObject(job, GetCurrentProcess());",
            "        } finally {",
            "            Marshal.FreeHGlobal(info);",
            "        }",
            "    }",
            "}");
    /**
     * Windows 执行脚本：%1$s 远程临时根，%2$s 工作目录，%3$s 设置环境变量的语句，%4$s 命令文本的表达式
     *
     * 1. 先绑定 Job Object，再登记「进程编号 启动时间 是否绑定」到 exec.pid，之后才检查结束标记 exec.killed，
     *    与结束脚本「先放标记再读登记」配合，保证启动前、启动中被结束的命令不会漏掉
     * 2. 读写文件的 cmdlet 与 > 重定向默认 UTF-8（Windows PowerShell 5.1 默认写 UTF-16、按 ANSI 读无 BOM 的文件）
     * 3. 退出码：命令里 exit 的值；最后一条语句失败时为外部程序的退出码，没有时为 1；未捕获的终止错误为 1；否则为 0
     */
    private static final String WINDOWS_EXEC_SCRIPT = String.join("\n",
            "$ErrorActionPreference = 'Continue'",
            "$PSDefaultParameterValues['Out-File:Encoding'] = 'utf8'",
            "$PSDefaultParameterValues['Set-Content:Encoding'] = 'utf8'",
            "$PSDefaultParameterValues['Add-Content:Encoding'] = 'utf8'",
            "$PSDefaultParameterValues['Get-Content:Encoding'] = 'utf8'",
            "$ai1Root = %1$s",
            "$ai1Job = 0",
            // C# 代码不含单引号，直接作为单引号字符串
            "try { Add-Type -ErrorAction Stop -TypeDefinition '" + WINDOWS_JOB_TYPE + "'; if ([Ai1ExecJob]::Bind()) { $ai1Job = 1 } } catch {}",
            "[IO.File]::WriteAllText($ai1Root + '\\exec.pid', [string]$PID + ' ' + (Get-Process -Id $PID).StartTime.ToFileTimeUtc() + ' ' + $ai1Job)",
            "if ([IO.File]::Exists($ai1Root + '\\exec.killed')) { exit 143 }",
            "Set-Location -LiteralPath %2$s",
            "[Environment]::CurrentDirectory = (Get-Location).ProviderPath",
            "%3$s$global:LASTEXITCODE = 0",
            "$ai1Ok = $true",
            "try { . ([ScriptBlock]::Create(%4$s + \"`n\" + '$ai1Ok = $?')) } catch { [Console]::Error.WriteLine(($_ | Out-String).Trim()); exit 1 }",
            "if ($ai1Ok) { exit 0 }",
            "if ($LASTEXITCODE) { exit $LASTEXITCODE }",
            "exit 1");
    /**
     * Windows 结束脚本：%1$s 远程临时根，%2$s 为 1 时先放结束标记（命令可能尚未启动）
     *
     * 只处理 exec.pid 登记的进程，且启动时间一致（防止进程编号被复用）。已绑定 Job Object 时结束脚本进程即可；
     * 未绑定时按父进程编号找后代，子进程的创建时间不早于父进程（防止误认复用编号的进程），编号已被复用时只认复用前创建的子进程
     */
    private static final String WINDOWS_KILL_SCRIPT = String.join("\n",
            "$ErrorActionPreference = 'SilentlyContinue'",
            "$root = %1$s",
            "if (%2$s) { [IO.File]::WriteAllText($root + '\\exec.killed', '') }",
            "$file = $root + '\\exec.pid'",
            "if (-not [IO.File]::Exists($file)) { exit 0 }",
            "$v = [IO.File]::ReadAllText($file).Trim().Split(' ')",
            "if ($v.Length -ne 3) { exit 0 }",
            "$p = Get-Process -Id ([int]$v[0])",
            "$alive = $p -and $p.StartTime.ToFileTimeUtc() -eq [long]$v[1]",
            "$ids = @()",
            "if ($v[2] -ne '1') {",
            "    $limit = if ($p -and -not $alive) { $p.StartTime.ToUniversalTime() } else { [DateTime]::MaxValue }",
            "    $all = @(Get-CimInstance Win32_Process)",
            "    $queue = New-Object Collections.Queue",
            "    $queue.Enqueue(@([int]$v[0], [DateTime]::FromFileTimeUtc([long]$v[1]), $limit))",
            "    while ($queue.Count -gt 0) {",
            "        $n = $queue.Dequeue()",
            "        foreach ($c in $all) {",
            "            $t = $c.CreationDate.ToUniversalTime()",
            "            if ($c.ParentProcessId -eq $n[0] -and $c.ProcessId -ne $n[0] -and $t -ge $n[1] -and $t -lt $n[2]) {",
            "                $ids += $c.ProcessId",
            "                $queue.Enqueue(@($c.ProcessId, $t, [DateTime]::MaxValue))",
            "            }",
            "        }",
            "    }",
            "}",
            "if ($alive) { Stop-Process -Id $p.Id -Force }",
            "foreach ($id in $ids) { Stop-Process -Id $id -Force }",
            "if ($alive) { Wait-Process -Id $p.Id -Timeout 5 }",
            "exit 0");
    /**
     * 环境变量名的格式
     */
    private static final Pattern ENV_NAME_PATTERN = Pattern.compile("[A-Za-z_][A-Za-z0-9_]*");
    /**
     * 每个输出流保留的字节数上限
     */
    static final int MAX_OUTPUT_BYTES = 1024 * 1024;
    /**
     * 打开执行通道的超时时间，单位：毫秒
     */
    private static final int CONNECT_TIMEOUT_MILLIS = 10_000;
    /**
     * 检查命令是否结束的间隔，单位：毫秒
     */
    private static final long POLL_MILLIS = 50;
    /**
     * 收到退出码后等待剩余输出的时长，单位：毫秒
     */
    private static final long EXIT_GRACE_MILLIS = 2_000;
    /**
     * 工作目录回写失败、而命令本身成功时返回的退出码
     */
    static final int SYNC_BACK_FAILED_EXIT_CODE = 1;
    /**
     * 返回给调用方的异常提示的最大长度
     */
    private static final int MAX_MESSAGE_LENGTH = 300;

    /**
     * 远程连接配置
     */
    private final AiSandboxConfigDO.BackendConfig config;
    /**
     * 本地持久工作目录
     */
    private final Path workspace;
    /**
     * 本地 Skills 目录；为空时不同步
     */
    private final Path skills;

    /**
     * 构造时把本地路径转为规整的绝对路径，路径映射按它们的文本替换，所以不用 Lombok 生成
     */
    public AiSandboxSshExecBackend(AiSandboxConfigDO.BackendConfig config, Path workspace, Path skills) {
        this.config = config;
        this.workspace = workspace.toAbsolutePath().normalize();
        this.skills = skills != null ? skills.toAbsolutePath().normalize() : null;
    }

    @Override
    public AiExecResult run(AiExecSpec spec) {
        // 1. 连接远端并启动命令
        RemoteCommand command;
        try {
            command = launch(spec);
        } catch (RuntimeException e) {
            return AiExecResult.launchFailed(getMessage(e));
        }
        // 2. 等待结束或超时；无论如何结束，都先结束远端进程、取回工作目录变更
        boolean completed = false;
        boolean interrupted = false;
        try {
            completed = command.await(spec.timeoutMillis());
        } catch (InterruptedException e) {
            // 中断标记已清除，结束远端命令时不会被打断，返回前恢复
            interrupted = true;
        }
        command.finish();
        if (interrupted) {
            Thread.currentThread().interrupt();
            return AiExecResult.interrupted(command.readStdout(), "命令执行被中断");
        }
        if (!completed) {
            return AiExecResult.timedOut(command.readStdout(), command.readStderr());
        }
        return AiExecResult.completed(command.exitCode, command.readStdout(), command.readStderr());
    }

    @Override
    public AiExecHandle start(AiExecSpec spec) {
        RemoteCommand command;
        try {
            command = launch(spec);
        } catch (RuntimeException e) {
            throw new IllegalStateException("命令启动失败：" + getMessage(e), e);
        }
        // 后台命令结束时立即取回工作目录变更并释放连接
        Thread watcher = new Thread(() -> {
            try {
                command.await(Long.MAX_VALUE);
            } catch (InterruptedException ignored) {
                // 被中断时直接结束命令
            }
            command.finish();
        }, "ai1-ssh-exec");
        watcher.setDaemon(true);
        watcher.start();
        return command;
    }

    /**
     * 连接远端、准备临时工作目录并启动命令；任一步失败时清理已建立的资源
     */
    private RemoteCommand launch(AiExecSpec spec) {
        spec.env().keySet().forEach(name -> {
            if (!ENV_NAME_PATTERN.matcher(name).matches()) {
                throw new IllegalArgumentException("环境变量名不合法：" + name);
            }
        });
        String id = IdUtil.fastSimpleUUID();
        AiSandboxSshClient client = AiSandboxSshClient.connect(config);
        AiSandboxSshWorkspace remote = null;
        ChannelExec channel = null;
        try {
            remote = AiSandboxSshWorkspace.prepare(client, workspace, skills);
            boolean windows = client.isWindows();
            Map<Pattern, String> toRemote = buildPathMapping(workspace.toString(), remote.getDirectory(),
                    skills != null ? skills.toString() : null, remote.getSkillsDirectory(), false);
            Map<Pattern, String> toLocal = buildPathMapping(remote.getDirectory(), workspace.toString(),
                    remote.getSkillsDirectory(), skills != null ? skills.toString() : null, windows);
            channel = client.openExec(windows ? buildWindowsCommand(spec, remote, toRemote)
                    : buildRemoteCommand(spec, id, remote, toRemote));
            RemoteCommand command = new RemoteCommand(id, client, remote, channel, toLocal);
            if (windows) {
                // 立即发送 EOF：PowerShell 与读取输入的命令不会一直等待
                channel.setInputStream(new ByteArrayInputStream(new byte[0]));
            }
            channel.setOutputStream(command.stdout);
            channel.setErrStream(command.stderr);
            channel.connect(CONNECT_TIMEOUT_MILLIS);
            return command;
        } catch (JSchException | RuntimeException e) {
            // 执行请求可能已送达远端，按标记结束，避免遗留远端命令
            if (channel != null) {
                channel.disconnect();
                killRemote(client, remote, id, true);
            }
            closeQuietly(remote, id);
            closeQuietly(client, id);
            throw e instanceof RuntimeException ? ((RuntimeException) e)
                    : new IllegalStateException("远端命令启动失败：" + getMessage(e), e);
        }
    }

    /**
     * 构建远端执行的命令：进入远端临时工作目录，以安全引用的环境变量经包装脚本由 bash 执行；进程标记放在最后，不被同名变量覆盖
     */
    private static String buildRemoteCommand(AiExecSpec spec, String id, AiSandboxSshWorkspace remote,
                                             Map<Pattern, String> toRemote) {
        List<String> args = new ArrayList<>(Arrays.asList("exec", "env"));
        spec.env().forEach((name, value) -> args.add(quote(name + "=" + replacePaths(value, toRemote))));
        if (remote.getSkillsDirectory() != null) {
            args.add(quote(SKILLS_DIR_ENV + "=" + remote.getSkillsDirectory()));
        }
        args.add(quote(EXEC_ID_ENV + "=" + id));
        args.addAll(Arrays.asList("bash", "-c", quote(EXEC_WRAPPER), "exec", quote(buildKillMarkFile(id)),
                "bash", "-c", quote(replacePaths(spec.command(), toRemote))));
        return "cd -- " + quote(remote.getDirectory()) + " && " + String.join(" ", args);
    }

    /**
     * 构建 Windows 远端执行的命令：执行脚本经 SFTP 写入远程临时根，命令只负责由 PowerShell 读取并执行它
     */
    private static String buildWindowsCommand(AiExecSpec spec, AiSandboxSshWorkspace remote, Map<Pattern, String> toRemote) {
        StringBuilder env = new StringBuilder();
        spec.env().forEach((name, value) -> env.append(buildWindowsEnv(name, replacePaths(value, toRemote))));
        if (remote.getSkillsDirectory() != null) {
            env.append(buildWindowsEnv(SKILLS_DIR_ENV, remote.getSkillsDirectory()));
        }
        String script = String.format(WINDOWS_EXEC_SCRIPT, AiSandboxSshClient.quotePowerShell(remote.getRoot()),
                AiSandboxSshClient.quotePowerShell(remote.getDirectory()), env, toPowerShellText(replacePaths(spec.command(), toRemote)));
        String path = remote.writeRootFile(WINDOWS_SCRIPT_NAME, script);
        return AiSandboxSshClient.buildPowerShellCommand(". ([ScriptBlock]::Create([IO.File]::ReadAllText("
                + AiSandboxSshClient.quotePowerShell(path) + ")))");
    }

    /**
     * 构建 Windows 设置环境变量的语句：变量名已按 {@link #ENV_NAME_PATTERN} 校验，值按 Base64 传入
     */
    private static String buildWindowsEnv(String name, String value) {
        return "[Environment]::SetEnvironmentVariable('" + name + "', " + toPowerShellText(value) + ")\n";
    }

    /**
     * 把任意文本转为 PowerShell 表达式：按 UTF-8 Base64 嵌入，不受引号、换行、中文影响
     */
    static String toPowerShellText(String value) {
        return "[Text.Encoding]::UTF8.GetString([Convert]::FromBase64String('"
                + Base64.getEncoder().encodeToString(value.getBytes(StandardCharsets.UTF_8)) + "'))";
    }

    /**
     * 结束远端命令及其后代进程：Linux 按进程标记，Windows 按执行脚本登记的进程；原连接不可用时（例如网络中断）另建连接再结束
     *
     * @param remote  远程工作目录：Windows 的登记文件、结束标记在其临时根下
     * @param running 命令是否可能仍在运行；是时先放结束标记，防止尚未启动的命令稍后启动
     * @return 失败原因；成功时为 null
     */
    private String killRemote(AiSandboxSshClient client, AiSandboxSshWorkspace remote, String id, boolean running) {
        String command = client.isWindows()
                ? AiSandboxSshClient.buildPowerShellCommand(String.format(WINDOWS_KILL_SCRIPT,
                        AiSandboxSshClient.quotePowerShell(remote.getRoot()), running ? 1 : 0))
                : "bash -c " + quote(KILL_SCRIPT) + " kill " + quote(EXEC_ID_ENV + "=" + id)
                + " " + quote(buildKillMarkFile(id)) + (running ? " 1" : "");
        try {
            client.execute(command);
            return null;
        } catch (RuntimeException e) {
            log.warn("[killRemote][命令({}) 经原连接结束失败，改用新连接 message({})]", id, getMessage(e));
        }
        try (AiSandboxSshClient another = AiSandboxSshClient.connect(config)) {
            another.execute(command);
            return null;
        } catch (RuntimeException e) {
            log.error("[killRemote][命令({}) 结束失败 message({})]", id, getMessage(e));
            return "远端命令可能仍在运行，结束失败：" + getMessage(e);
        }
    }

    /**
     * 生成远端的结束标记文件路径
     */
    private static String buildKillMarkFile(String id) {
        return "/tmp/.ai1-exec-" + id + ".killed";
    }

    /**
     * 构建路径映射，较长的源路径在前，避免嵌套目录被较短的路径先替换；只匹配完整的路径段，例如 /ws/1 不匹配 /ws/10
     *
     * @param windowsFrom 源路径是否是 Windows 路径：是时忽略大小写，并同时匹配正斜杠的写法
     */
    private static Map<Pattern, String> buildPathMapping(String workspaceFrom, String workspaceTo,
                                                         String skillsFrom, String skillsTo, boolean windowsFrom) {
        Map<String, String> mapping = new LinkedHashMap<>();
        mapping.put(workspaceFrom, workspaceTo);
        if (skillsFrom != null && skillsTo != null) {
            mapping.put(skillsFrom, skillsTo);
        }
        if (windowsFrom) {
            for (Map.Entry<String, String> entry : new ArrayList<>(mapping.entrySet())) {
                mapping.put(entry.getKey().replace('\\', '/'), entry.getValue());
            }
        }
        int flags = windowsFrom ? Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE : 0;
        Map<Pattern, String> sorted = new LinkedHashMap<>();
        mapping.entrySet().stream().sorted(Comparator.comparingInt(entry -> -entry.getKey().length()))
                .forEach(entry -> sorted.put(Pattern.compile(Pattern.quote(entry.getKey()) + "(?![\\w.-])", flags),
                        entry.getValue()));
        return sorted;
    }

    /**
     * 替换文本中的路径
     */
    static String replacePaths(String text, Map<Pattern, String> mapping) {
        for (Map.Entry<Pattern, String> entry : mapping.entrySet()) {
            text = entry.getKey().matcher(text).replaceAll(Matcher.quoteReplacement(entry.getValue()));
        }
        return text;
    }

    /**
     * 按 POSIX Shell 单引号规则引用
     */
    static String quote(String value) {
        return "'" + value.replace("'", "'\\''") + "'";
    }

    /**
     * 获得异常的简短提示：遮盖其中的口令、私钥，并限制长度
     */
    private String getMessage(Exception e) {
        String message = AiCommonUtils.getErrorMessage(e);
        return StrUtil.maxLength(AiSandboxSshClient.sanitize(message, config), MAX_MESSAGE_LENGTH);
    }

    private void closeQuietly(AutoCloseable closeable, String id) {
        if (closeable == null) {
            return;
        }
        try {
            closeable.close();
        } catch (Exception e) {
            log.warn("[closeQuietly][命令({}) 释放远端资源失败 message({})]", id, getMessage(e));
        }
    }

    /**
     * 一条远端命令：同步执行时由调用线程等待，后台执行时作为句柄返回
     */
    @RequiredArgsConstructor(access = AccessLevel.PRIVATE)
    private final class RemoteCommand implements AiExecHandle {

        /**
         * 唯一编号：远端进程标记与结束标记文件都用它
         */
        private final String id;
        /**
         * 本条命令独占的 SSH 连接，收尾时关闭
         */
        private final AiSandboxSshClient client;
        /**
         * 远端临时工作目录，收尾时回写并清理
         */
        private final AiSandboxSshWorkspace remote;
        /**
         * 命令执行通道
         */
        private final ChannelExec channel;
        /**
         * 远端路径到本地路径的映射，用于输出
         */
        private final Map<Pattern, String> toLocal;
        /**
         * 标准输出
         */
        private final BoundedOutput stdout = new BoundedOutput();
        /**
         * 标准错误
         */
        private final BoundedOutput stderr = new BoundedOutput();
        /**
         * 收尾时的提示（回写失败等），需要让模型知道
         */
        private final StringBuffer notice = new StringBuffer();
        /**
         * 是否已收尾：结束远端进程、回写工作目录并释放连接之后才为 true
         */
        private volatile boolean finished;
        /**
         * 退出码：收尾时取自通道，回写失败时可能改为 {@link #SYNC_BACK_FAILED_EXIT_CODE}；没有退出码时为 -1
         */
        private volatile int exitCode = -1;

        /**
         * 等待远端命令结束：通道关闭，或已收到退出码且等待 {@link #EXIT_GRACE_MILLIS} 读取剩余输出
         * （命令留下的后台进程仍占用输出时通道不会关闭，由收尾结束这些进程）
         *
         * @return 是否在超时前结束
         */
        private boolean await(long timeoutMillis) throws InterruptedException {
            long timeoutNanos = TimeUnit.MILLISECONDS.toNanos(timeoutMillis);
            long start = System.nanoTime();
            long exitedAt = -1;
            while (!channel.isClosed()) {
                long now = System.nanoTime();
                if (channel.getExitStatus() >= 0) {
                    if (exitedAt < 0) {
                        exitedAt = now;
                    } else if (now - exitedAt >= TimeUnit.MILLISECONDS.toNanos(EXIT_GRACE_MILLIS)) {
                        return true;
                    }
                }
                if (now - start >= timeoutNanos) {
                    return false;
                }
                Thread.sleep(POLL_MILLIS);
            }
            return true;
        }

        /**
         * 收尾：结束远端进程、取回工作目录变更、清理远端临时目录并断开连接；只执行一次
         */
        private synchronized void finish() {
            if (finished) {
                return;
            }
            try {
                // 1. 结束远端命令；已正常结束时只清理它遗留的后台进程
                boolean running = !channel.isClosed() && channel.getExitStatus() < 0;
                appendNotice(killRemote(client, remote, id, running));
                channel.disconnect();
                exitCode = channel.getExitStatus();
                if (!running && exitCode < 0) {
                    appendNotice("远端命令没有返回退出码，可能连接中断或被信号结束");
                }
                // 2. 取回工作目录变更；失败时原本成功的命令改为失败，非零退出码保留
                try {
                    remote.syncBack();
                } catch (RuntimeException e) {
                    String message = getMessage(e);
                    log.warn("[finish][命令({}) 工作目录回写失败 message({})]", id, message);
                    appendNotice("工作目录回写失败，文件修改未同步到本地：" + message);
                    if (exitCode == 0) {
                        exitCode = SYNC_BACK_FAILED_EXIT_CODE;
                    }
                }
            } finally {
                closeQuietly(remote, id);
                closeQuietly(client, id);
                finished = true;
            }
        }

        private void appendNotice(String message) {
            if (message != null) {
                notice.append(notice.length() > 0 ? "\n" : "").append(message);
            }
        }

        private String readStdout() {
            return replacePaths(stdout.drain(true), toLocal);
        }

        private String readStderr() {
            String text = replacePaths(stderr.drain(true), toLocal);
            if (notice.length() == 0) {
                return text;
            }
            return text + (text.isEmpty() || text.endsWith("\n") ? "" : "\n") + notice;
        }

        @Override
        public String id() {
            return id.substring(0, 8);
        }

        @Override
        public boolean isAlive() {
            // 回写完成前仍视为运行中，避免读到未同步的工作目录
            return !finished;
        }

        @Override
        public String newOutput(String filterRegex) {
            boolean done = finished;
            String text = replacePaths(stdout.drain(done) + stderr.drain(done), toLocal);
            if (done && notice.length() > 0) {
                text += (text.isEmpty() || text.endsWith("\n") ? "" : "\n") + notice + "\n";
                notice.setLength(0);
            }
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
            return finished ? exitCode : -1;
        }

        @Override
        public void kill() {
            finish();
        }

    }

    /**
     * 有上限的输出缓冲：超出 {@link #MAX_OUTPUT_BYTES} 时只保留最近一半，读取时说明省略
     */
    static final class BoundedOutput extends OutputStream {

        /**
         * 尚未读取的输出
         */
        private final ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        /**
         * 上次读取后是否省略过较早的输出：下次读取时在开头说明，随后复位
         */
        private boolean truncated;

        @Override
        public synchronized void write(int b) {
            write(new byte[]{(byte) b}, 0, 1);
        }

        @Override
        public synchronized void write(byte[] bytes, int offset, int length) {
            buffer.write(bytes, offset, length);
            if (buffer.size() <= MAX_OUTPUT_BYTES) {
                return;
            }
            byte[] all = buffer.toByteArray();
            int from = all.length - MAX_OUTPUT_BYTES / 2;
            // 跳过被截断的 UTF-8 多字节字符的后续字节
            while (from < all.length && (all[from] & 0xC0) == 0x80) {
                from++;
            }
            buffer.reset();
            buffer.write(all, from, all.length - from);
            truncated = true;
        }

        /**
         * 取出已缓冲的输出
         *
         * @param complete 是否全部取出；否时保留末尾不完整的 UTF-8 字符，留待下次读取
         */
        synchronized String drain(boolean complete) {
            byte[] all = buffer.toByteArray();
            int end = complete ? all.length : getCompleteLength(all);
            buffer.reset();
            buffer.write(all, end, all.length - end);
            String text = new String(all, 0, end, StandardCharsets.UTF_8);
            if (truncated) {
                truncated = false;
                text = "[较早的输出超过上限，已省略]\n" + text;
            }
            return text;
        }

        /**
         * 计算去掉末尾不完整 UTF-8 字符后的长度
         */
        private static int getCompleteLength(byte[] bytes) {
            int index = bytes.length - 1;
            while (index >= 0 && bytes.length - index <= 3 && (bytes[index] & 0xC0) == 0x80) {
                index--;
            }
            if (index < 0) {
                return bytes.length;
            }
            int lead = bytes[index] & 0xFF;
            int need = lead >= 0xF0 ? 4 : lead >= 0xE0 ? 3 : lead >= 0xC0 ? 2 : 1;
            return bytes.length - index < need ? index : bytes.length;
        }

    }

}
