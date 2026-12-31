package cn.iocoder.yudao.module.ai.service.sandbox.runner;

import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.digest.DigestUtil;
import cn.iocoder.yudao.module.ai.dal.dataobject.sandbox.AiSandboxConfigDO;
import cn.iocoder.yudao.module.ai.enums.sandbox.AiSandboxSshAuthTypeEnum;
import cn.iocoder.yudao.module.ai.util.AiSanitizerUtils;
import com.jcraft.jsch.ChannelExec;
import com.jcraft.jsch.ChannelSftp;
import com.jcraft.jsch.HostKey;
import com.jcraft.jsch.HostKeyRepository;
import com.jcraft.jsch.JSch;
import com.jcraft.jsch.JSchException;
import com.jcraft.jsch.JSchHostKeyException;
import com.jcraft.jsch.Session;
import com.jcraft.jsch.SftpException;
import com.jcraft.jsch.UserInfo;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.OutputStream;
import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.regex.Pattern;

/**
 * AI 沙箱 Runner 的远程主机连接：基于 JSch 的 SSH 会话，提供 SFTP 与命令执行通道
 *
 * 1. 认证前按配置的 OpenSSH SHA256 指纹校验主机密钥，不读写 known_hosts，指纹不一致直接拒绝
 * 2. 支持口令、私钥（不带口令短语）两种认证；连接、通道打开、控制命令都有超时
 * 3. 口令、私钥只用于建立会话，异常信息统一经 {@link AiSanitizerUtils} 脱敏，不附带原始异常，避免凭据进入响应和日志
 * 4. 连接后自动判断远端系统：Linux 用 bash；Windows（OpenSSH）不论默认 Shell 是 cmd 还是 PowerShell，
 *    都由 {@link #buildPowerShellCommand} 以 -EncodedCommand 调用 Windows PowerShell 5.1，脚本按 UTF-16LE Base64 传入，不经过默认 Shell 的引号解析
 *
 * @author 芋道源码
 */
@Slf4j
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public class AiSandboxSshClient implements AutoCloseable {

    /**
     * SSH 默认端口
     */
    public static final int DEFAULT_PORT = 22;

    /**
     * 探测用临时目录：固定模板，mktemp 的结果必须严格匹配 {@link #PROBE_DIRECTORY_PATTERN} 才允许写入和清理
     */
    static final String PROBE_MKTEMP_COMMAND = "bash -c 'mktemp -d /tmp/ai-probe-XXXXXXXX'";
    /**
     * 探测用临时目录的格式：匹配后才允许写入和清理
     */
    private static final Pattern PROBE_DIRECTORY_PATTERN = Pattern.compile("/tmp/ai-probe-[A-Za-z0-9]{8}");
    /**
     * Windows 探测用临时目录的名称前缀：在远端用户的临时目录下创建，校验见 {@link #isWindowsTempDirectory}
     */
    static final String WINDOWS_PROBE_PREFIX = "ai-probe-";
    /**
     * 探测文件名
     */
    private static final String PROBE_FILE_NAME = "probe.txt";
    /**
     * 探测文件的文本内容
     */
    private static final String PROBE_TEXT = "ai-sandbox-probe";
    /**
     * Windows 的探测文本：带中文，同时校验 PowerShell 的 UTF-8 输出
     */
    private static final String WINDOWS_PROBE_TEXT = PROBE_TEXT + "：中文";

    /**
     * uname 输出为这些前缀时是 Windows 上的 Git Bash、MSYS2、Cygwin 等兼容层，仍按 Windows 处理
     */
    private static final Pattern WINDOWS_UNAME_PATTERN = Pattern.compile("^(?i)(MINGW|MSYS|CYGWIN|Windows)");
    /**
     * Windows 临时目录：本地盘符下的绝对路径；各级目录名不含 Windows 禁用的字符、不是只由点和空格组成（如 . 与 ..），最后一级按固定模板
     */
    private static final String WINDOWS_TEMP_DIRECTORY_REGEX = "[A-Za-z]:\\\\(?:(?![. ]*\\\\)[^\\\\/:*?\"<>|\\x00-\\x1F]+\\\\)*%s[A-Za-z0-9]{8}";
    /**
     * 调用 Windows PowerShell 5.1：不加载配置文件、非交互，允许运行脚本文件（如技能脚本），错误与输出按文本返回
     */
    private static final String POWERSHELL = "powershell.exe -NoLogo -NoProfile -NonInteractive -ExecutionPolicy Bypass -OutputFormat Text -EncodedCommand ";
    /**
     * PowerShell 脚本的公共开头：不输出进度；标准输出、标准错误以及传给外部程序的管道都用 UTF-8（无 BOM），没有控制台时忽略
     */
    private static final String POWERSHELL_PRELUDE = "$ProgressPreference = 'SilentlyContinue'\n"
            + "try { $ai1Utf8 = New-Object Text.UTF8Encoding $false; [Console]::OutputEncoding = $ai1Utf8; $OutputEncoding = $ai1Utf8 } catch {}\n";

    /**
     * 指纹前缀：OpenSSH 的 ssh-keygen -lf 输出格式，例如说 SHA256:nThbg6kXUpJWGl7E1IGOCspRomTxdCARLviKw6E5SY8
     */
    private static final String FINGERPRINT_PREFIX = "SHA256:";
    /**
     * 建立连接（TCP、密钥交换、认证）的超时时间
     */
    private static final int CONNECT_TIMEOUT_MILLIS = 15_000;
    /**
     * 打开通道的超时时间
     */
    private static final int CHANNEL_TIMEOUT_MILLIS = 15_000;
    /**
     * 保活间隔：同时是读超时，连续 {@link #KEEPALIVE_COUNT_MAX} 次无响应即断开，避免死连接一直挂起
     */
    private static final int KEEPALIVE_INTERVAL_MILLIS = 15_000;
    /**
     * 保活最大无响应次数：达到后断开连接
     */
    private static final int KEEPALIVE_COUNT_MAX = 4;
    /**
     * 控制命令的超时时间
     */
    static final long CONTROL_TIMEOUT_MILLIS = 60_000;
    /**
     * 控制命令标准输出的最大字节数：超出时显式失败，不返回截断的结果
     */
    private static final int MAX_STDOUT_BYTES = 4 * 1024 * 1024;
    /**
     * 异常信息保留的最大字符数
     */
    private static final int MAX_ERROR_LENGTH = 2000;

    /**
     * SSH 会话
     */
    private final Session session;
    /**
     * 连接配置：只用于异常信息脱敏
     */
    private final AiSandboxConfigDO.BackendConfig config;
    /**
     * 远端是否是 Windows：连接时判断，之后的命令、路径按它选择 PowerShell 或 bash
     */
    @Getter
    private boolean windows;

    /**
     * 测试连接：校验指纹与认证，并确认远端是 Linux（有 bash）或 Windows（有 PowerShell），SFTP 可写临时目录
     *
     * @param config 连接配置
     * @return 远端系统的说明，例如说 Linux（bash）
     * @throws RuntimeException 任一项不满足，信息已脱敏
     */
    public static String test(AiSandboxConfigDO.BackendConfig config) {
        try (AiSandboxSshClient client = connect(config)) {
            client.probe();
            return client.windows ? "Windows（PowerShell）" : "Linux（bash）";
        }
    }

    /**
     * 判断远端是否是 Windows：建立连接（校验指纹与认证）并判断系统后即断开
     *
     * @param config 连接配置
     * @return 是否是 Windows
     * @throws RuntimeException 连接失败或系统不支持，信息已脱敏
     */
    public static boolean isWindowsHost(AiSandboxConfigDO.BackendConfig config) {
        try (AiSandboxSshClient client = connect(config)) {
            return client.windows;
        }
    }

    /**
     * 探测远端环境：Linux 有 bash，或 Windows 有 PowerShell；SFTP 写入后由远端 Shell 读回
     *
     * 临时目录按固定模板创建，返回值严格匹配模板后才写入；清理只删除本次的探测文件再删除本次的空目录，不递归删除
     */
    void probe() {
        // 1. 系统与临时目录：Windows 已在连接时确认；其它系统只支持 Linux
        String directory;
        if (windows) {
            directory = StrUtil.trim(execute(buildPowerShellCommand(buildWindowsMktempScript(WINDOWS_PROBE_PREFIX))));
        } else {
            String os = StrUtil.trim(execute("uname -s"));
            if (!"Linux".equals(os)) {
                throw new RuntimeException("远程主机不是 Linux 或 Windows：" + sanitize(os));
            }
            directory = StrUtil.trim(execute(PROBE_MKTEMP_COMMAND));
        }
        if (windows ? !isWindowsTempDirectory(directory, WINDOWS_PROBE_PREFIX) : !isProbeDirectory(directory)) {
            throw new RuntimeException("远程主机创建临时目录失败：" + sanitize(directory));
        }
        // 2. SFTP：写入探测文件，再由远端 Shell 读回
        String probeFile = directory + (windows ? "\\" : "/") + PROBE_FILE_NAME;
        String probeText = windows ? WINDOWS_PROBE_TEXT : PROBE_TEXT;
        try {
            ChannelSftp sftp = openSftp();
            try {
                sftp.put(new ByteArrayInputStream(probeText.getBytes(StandardCharsets.UTF_8)), toSftpPath(probeFile));
            } finally {
                sftp.disconnect();
            }
            String content = execute(windows
                    ? buildPowerShellCommand("[Console]::Out.Write([IO.File]::ReadAllText(" + quotePowerShell(probeFile) + ", [Text.Encoding]::UTF8))")
                    : "bash -c 'cat -- \"$1\"' probe " + quote(probeFile));
            if (!probeText.equals(content)) {
                throw new RuntimeException("远程主机 SFTP 写入的文件读回不一致" + (windows ? "，请检查 PowerShell 的 UTF-8 输出" : ""));
            }
        } catch (SftpException e) {
            throw new RuntimeException("远程主机 SFTP 写入失败：" + sanitize(e.getMessage()));
        } finally {
            executeQuietly(windows
                    ? buildPowerShellCommand("[IO.File]::Delete(" + quotePowerShell(probeFile) + "); [IO.Directory]::Delete(" + quotePowerShell(directory) + ")")
                    : "rm -f -- " + quote(probeFile) + " && rmdir -- " + quote(directory));
        }
    }

    /**
     * 判断远端是否是 Windows
     *
     * uname 正常返回、且不是 Windows 上的兼容层时为类 Unix 系统；否则（Windows 默认 Shell 是 cmd 或 PowerShell 时没有 uname）
     * 用 PowerShell 读取系统平台确认是 Windows，同时确认 PowerShell 可用
     *
     * @return 是否是 Windows
     * @throws RuntimeException 两种系统都无法确认
     */
    boolean detectWindows() {
        try {
            if (!WINDOWS_UNAME_PATTERN.matcher(StrUtil.trim(execute("uname -s"))).find()) {
                return false;
            }
        } catch (RuntimeException ignored) {
            // 没有 uname，继续按 Windows 确认
        }
        String platform;
        try {
            platform = StrUtil.trim(execute(buildPowerShellCommand("[Console]::Out.Write([Environment]::OSVersion.Platform)")));
        } catch (RuntimeException e) {
            throw new RuntimeException("远程主机的系统不支持：需要 Linux（bash）或 Windows（OpenSSH + PowerShell）；" + e.getMessage());
        }
        if (!"Win32NT".equals(platform)) {
            throw new RuntimeException("远程主机的系统不支持：需要 Linux（bash）或 Windows（OpenSSH + PowerShell）");
        }
        return true;
    }

    /**
     * 判断 mktemp 的返回值是否是本次按固定模板创建的探测目录
     */
    static boolean isProbeDirectory(String directory) {
        return directory != null && PROBE_DIRECTORY_PATTERN.matcher(directory).matches();
    }

    /**
     * 判断 Windows 临时目录是否是按固定模板创建的目录：盘符开头的绝对路径，最后一级为「前缀 + 8 位字母数字」
     *
     * @param directory 远端返回的目录
     * @param prefix    目录名的前缀
     */
    static boolean isWindowsTempDirectory(String directory, String prefix) {
        return directory != null && directory.matches(String.format(WINDOWS_TEMP_DIRECTORY_REGEX, Pattern.quote(prefix)));
    }

    /**
     * 构建在 Windows 用户临时目录下创建唯一目录的脚本：目录已存在时失败；输出目录的绝对路径
     *
     * @param prefix 目录名的前缀，后接 8 位随机字母数字
     */
    static String buildWindowsMktempScript(String prefix) {
        return "$ErrorActionPreference = 'Stop'\n"
                + "$d = [IO.Path]::Combine([IO.Path]::GetTempPath(), " + quotePowerShell(prefix) + " + [Guid]::NewGuid().ToString('N').Substring(0, 8))\n"
                + "if ([IO.Directory]::Exists($d)) { throw '临时目录已存在' }\n"
                + "[void][IO.Directory]::CreateDirectory($d)\n"
                + "[Console]::Out.Write($d)";
    }

    /**
     * 构建调用 Windows PowerShell 执行脚本的命令：脚本按 UTF-16LE Base64 编码为 -EncodedCommand 参数，
     * 只含字母数字与 + / =，默认 Shell 是 cmd、PowerShell 或 bash 时都按原样传入，中文与引号不受代码页、转义影响
     *
     * cmd 的命令行上限为 8191 个字符，只用于较短的控制脚本；用户命令先经 SFTP 写入脚本文件，见 {@link AiSandboxSshExecBackend}
     *
     * @param script PowerShell 脚本，前面会加上 {@link #POWERSHELL_PRELUDE}
     * @return 命令文本
     */
    static String buildPowerShellCommand(String script) {
        return POWERSHELL + Base64.getEncoder().encodeToString((POWERSHELL_PRELUDE + script).getBytes(StandardCharsets.UTF_16LE));
    }

    /**
     * 是否是 {@link #buildPowerShellCommand} 构建的命令：标准输入重定向且不关闭时，PowerShell 会一直等待输入，需要立即发送 EOF
     */
    static boolean isPowerShellCommand(String command) {
        return command.startsWith(POWERSHELL);
    }

    /**
     * 按 PowerShell 单引号字符串规则引用：PowerShell 把 ‘ ’ ‚ ‛ 也当作单引号，同样双写转义
     */
    static String quotePowerShell(String value) {
        StringBuilder builder = new StringBuilder("'");
        for (char c : value.toCharArray()) {
            if (c == '\'' || c == '\u2018' || c == '\u2019' || c == '\u201A' || c == '\u201B') {
                builder.append(c);
            }
            builder.append(c);
        }
        return builder.append('\'').toString();
    }

    /**
     * 转换为 SFTP 路径：Windows 的 C:\dir\file 转为 OpenSSH SFTP 使用的 /C:/dir/file，其它路径原样返回
     */
    static String toSftpPath(String path) {
        return path.matches("[A-Za-z]:\\\\.*") ? "/" + path.replace('\\', '/') : path;
    }

    /**
     * 建立连接：认证前校验主机指纹，连接后判断远端系统
     *
     * @param config 连接配置
     * @return 已连接的客户端，由调用者关闭
     * @throws RuntimeException 配置不完整、指纹不一致、认证失败、连接失败或超时、系统不支持，信息已脱敏
     */
    public static AiSandboxSshClient connect(AiSandboxConfigDO.BackendConfig config) {
        // 1. 校验配置
        validateConfig(config);
        boolean privateKey = !AiSandboxSshAuthTypeEnum.isPassword(config.getAuthType());
        int port = config.getPort() != null ? config.getPort() : DEFAULT_PORT;
        String target = config.getHost() + ":" + port;
        // 2. 建立会话：每次新建 JSch，指纹与私钥不在连接之间共享
        FingerprintHostKeyRepository hostKeyRepository = new FingerprintHostKeyRepository(config.getHostKeyFingerprint());
        Session session = null;
        try {
            JSch jsch = new JSch();
            jsch.setHostKeyRepository(hostKeyRepository);
            if (privateKey) {
                jsch.addIdentity("ai-sandbox", config.getPrivateKey().getBytes(StandardCharsets.UTF_8), null, null);
            }
            session = jsch.getSession(config.getUsername(), config.getHost(), port);
            if (!privateKey) {
                session.setPassword(config.getPassword());
            }
            session.setConfig("StrictHostKeyChecking", "yes");
            session.setConfig("PreferredAuthentications", privateKey ? "publickey" : "password");
            session.setServerAliveInterval(KEEPALIVE_INTERVAL_MILLIS);
            session.setServerAliveCountMax(KEEPALIVE_COUNT_MAX);
            session.connect(CONNECT_TIMEOUT_MILLIS);
        } catch (JSchException e) {
            if (session != null) {
                session.disconnect();
            }
            throw new RuntimeException(buildConnectError(e, target, hostKeyRepository.getActualFingerprint(), config));
        }
        // 3. 判断远端系统：失败时断开
        AiSandboxSshClient client = new AiSandboxSshClient(session, config);
        try {
            client.windows = client.detectWindows();
            return client;
        } catch (RuntimeException e) {
            client.close();
            throw e;
        }
    }

    /**
     * 打开 SFTP 通道
     *
     * @return 已连接的通道，由调用者断开
     */
    public ChannelSftp openSftp() {
        ChannelSftp channel = null;
        try {
            channel = (ChannelSftp) session.openChannel("sftp");
            channel.connect(CHANNEL_TIMEOUT_MILLIS);
            return channel;
        } catch (JSchException e) {
            if (channel != null) {
                channel.disconnect();
            }
            throw new RuntimeException("打开 SFTP 通道失败：" + sanitize(e.getMessage()));
        }
    }

    /**
     * 打开命令执行通道
     *
     * @param command 命令文本，由远端用户的登录 shell 解释；参数需要调用方转义
     * @return 已设置命令、尚未连接的通道；由调用者设置输入输出流后连接，并负责断开
     */
    public ChannelExec openExec(String command) {
        try {
            ChannelExec channel = (ChannelExec) session.openChannel("exec");
            channel.setCommand(command);
            return channel;
        } catch (JSchException e) {
            throw new RuntimeException("打开命令通道失败：" + sanitize(e.getMessage()));
        }
    }

    /**
     * 同步执行控制命令（例如说创建、清理目录），最长等待 {@link #CONTROL_TIMEOUT_MILLIS}
     *
     * @param command 命令文本，参数需要调用方转义
     * @return 标准输出
     * @throws RuntimeException 退出码非 0、超时、被中断、输出超出上限或连接失败，信息已脱敏
     */
    public String execute(String command) {
        ChannelExec channel = openExec(command);
        BoundedOutputStream stdout = new BoundedOutputStream(MAX_STDOUT_BYTES);
        BoundedOutputStream stderr = new BoundedOutputStream(MAX_ERROR_LENGTH * 4);
        try {
            // 1. 启动：不提供标准输入（PowerShell 立即收到 EOF，避免等待输入），输出直接由会话线程写入有界缓冲
            channel.setInputStream(isPowerShellCommand(command) ? new ByteArrayInputStream(new byte[0]) : null);
            channel.setOutputStream(stdout);
            channel.setErrStream(stderr);
            channel.connect(CHANNEL_TIMEOUT_MILLIS);
            // 2. 等待结束
            long deadline = System.currentTimeMillis() + CONTROL_TIMEOUT_MILLIS;
            while (!channel.isClosed()) {
                if (System.currentTimeMillis() > deadline) {
                    throw new RuntimeException("远程命令执行超时：" + CONTROL_TIMEOUT_MILLIS + "ms");
                }
                Thread.sleep(20);
            }
            // 3. 结果：退出码非 0（被信号结束时为 -1）或输出超出上限都视为失败
            int exitStatus = channel.getExitStatus();
            if (exitStatus != 0) {
                String error = StrUtil.blankToDefault(stderr.toText(), stdout.toText());
                throw new RuntimeException("远程命令执行失败（exit code " + exitStatus + "）：" + sanitize(error));
            }
            if (stdout.isOverflow()) {
                throw new RuntimeException("远程命令输出超过 " + MAX_STDOUT_BYTES + " 字节");
            }
            return stdout.toText();
        } catch (JSchException e) {
            throw new RuntimeException("远程命令启动失败：" + sanitize(e.getMessage()));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RuntimeException("远程命令执行被中断");
        } finally {
            channel.disconnect();
        }
    }

    /**
     * 执行清理命令：失败只记录日志
     */
    void executeQuietly(String command) {
        try {
            execute(command);
        } catch (RuntimeException e) {
            log.warn("[executeQuietly][host({}) 清理命令执行失败({})]", config.getHost(), e.getMessage());
        }
    }

    @Override
    public void close() {
        try {
            session.disconnect();
        } catch (Exception e) {
            log.warn("[close][host({}) 断开 SSH 连接失败，异常类型({})]", config.getHost(), e.getClass().getSimpleName());
        }
    }

    /**
     * 对文本脱敏：遮盖其中出现的口令、私钥
     */
    String sanitize(String text) {
        return sanitize(text, config);
    }

    /**
     * 对文本脱敏：遮盖配置的口令、私钥与常见凭证格式，控制字符转为空格，并限制为 {@link #MAX_ERROR_LENGTH} 个字符
     *
     * @param text   原文，例如异常信息、远端输出
     * @param config 连接配置；为空时只按常见凭证格式脱敏
     * @return 脱敏后的文本；原文为空白时返回空字符串
     */
    static String sanitize(String text, AiSandboxConfigDO.BackendConfig config) {
        return config != null
                ? AiSanitizerUtils.sanitizeMessage(text, MAX_ERROR_LENGTH, config.getPassword(), config.getPrivateKey())
                : AiSanitizerUtils.sanitizeMessage(text, MAX_ERROR_LENGTH);
    }

    /**
     * 单引号转义，作为 POSIX shell 的一个参数
     */
    static String quote(String value) {
        return "'" + value.replace("'", "'\\''") + "'";
    }

    /**
     * 计算主机公钥的 OpenSSH SHA256 指纹：SHA256: 加公钥 blob 摘要的 Base64（无填充）
     */
    static String computeFingerprint(byte[] hostKey) {
        return FINGERPRINT_PREFIX + Base64.getEncoder().withoutPadding().encodeToString(DigestUtil.sha256(hostKey));
    }

    /**
     * 规整指纹：去掉首尾空白和 Base64 填充，便于与 ssh-keygen 输出比较
     */
    private static String normalizeFingerprint(String fingerprint) {
        return StrUtil.nullToEmpty(StrUtil.trim(fingerprint)).replaceAll("=+$", "");
    }

    private static void validateConfig(AiSandboxConfigDO.BackendConfig config) {
        if (config == null || StrUtil.isBlank(config.getHost()) || StrUtil.isBlank(config.getUsername())) {
            throw new RuntimeException("SSH 连接配置不完整：主机、用户名必填");
        }
        if (config.getPort() != null && (config.getPort() < 1 || config.getPort() > 65535)) {
            throw new RuntimeException("SSH 端口不合法：" + config.getPort());
        }
        String fingerprint = StrUtil.trim(config.getHostKeyFingerprint());
        if (!StrUtil.startWith(fingerprint, FINGERPRINT_PREFIX) || fingerprint.length() <= FINGERPRINT_PREFIX.length()) {
            throw new RuntimeException("SSH 主机指纹必填，格式为 OpenSSH 的 SHA256:...（ssh-keygen -lf 输出）");
        }
        if (AiSandboxSshAuthTypeEnum.isPassword(config.getAuthType())) {
            if (StrUtil.isEmpty(config.getPassword())) {
                throw new RuntimeException("SSH 口令认证需要填写口令");
            }
        } else if (AiSandboxSshAuthTypeEnum.PRIVATE_KEY.getType().equals(config.getAuthType())) {
            if (StrUtil.isBlank(config.getPrivateKey())) {
                throw new RuntimeException("SSH 私钥认证需要填写私钥");
            }
        } else {
            throw new RuntimeException("SSH 认证方式不支持：只支持 " + String.join("、", AiSandboxSshAuthTypeEnum.ARRAYS));
        }
    }

    /**
     * 构建连接失败的提示：按原因归类，不透出原始异常
     */
    private static String buildConnectError(JSchException e, String target, String actualFingerprint,
                                            AiSandboxConfigDO.BackendConfig config) {
        if (e instanceof JSchHostKeyException) {
            return "SSH 主机指纹校验失败（" + target + "）：配置的指纹与服务器不一致"
                    + (actualFingerprint != null ? "，服务器指纹为 " + actualFingerprint : "");
        }
        Throwable cause = e.getCause();
        if (cause instanceof UnknownHostException) {
            return "SSH 无法解析主机（" + target + "）";
        }
        if (cause instanceof ConnectException) {
            return "SSH 连接被拒绝（" + target + "）";
        }
        if (cause instanceof SocketTimeoutException || StrUtil.containsIgnoreCase(e.getMessage(), "timeout")) {
            return "SSH 连接超时（" + target + "）";
        }
        String message = StrUtil.nullToEmpty(e.getMessage());
        if (message.startsWith("Auth fail") || message.startsWith("Auth cancel")) {
            return "SSH 认证失败（" + target + "）：请检查用户名与口令或私钥";
        }
        if (message.startsWith("invalid privatekey")) {
            return "SSH 私钥无效：需要未加密的 OpenSSH 或 PEM 格式私钥";
        }
        return "SSH 连接失败（" + target + "）：" + sanitize(message, config);
    }

    /**
     * 按配置的 SHA256 指纹校验主机密钥：不读写 known_hosts，只接受与配置一致的主机公钥
     */
    static class FingerprintHostKeyRepository implements HostKeyRepository {

        /**
         * 配置的指纹，已规整
         */
        private final String expectedFingerprint;
        /**
         * 服务器实际出示的指纹：用于失败提示，便于管理员核对
         */
        @Getter(AccessLevel.PACKAGE)
        private volatile String actualFingerprint;

        /**
         * 构造时规整配置的指纹（去掉首尾空白与 Base64 填充），所以不用 Lombok 生成
         */
        FingerprintHostKeyRepository(String expectedFingerprint) {
            this.expectedFingerprint = normalizeFingerprint(expectedFingerprint);
        }

        @Override
        public int check(String host, byte[] key) {
            actualFingerprint = computeFingerprint(key);
            return expectedFingerprint.equals(actualFingerprint) ? OK : CHANGED;
        }

        @Override
        public void add(HostKey hostkey, UserInfo ui) {
            // 只信任配置的指纹，不记录新主机
        }

        @Override
        public void remove(String host, String type) {
        }

        @Override
        public void remove(String host, String type, byte[] key) {
        }

        @Override
        public String getKnownHostsRepositoryID() {
            return "ai-sandbox-fingerprint";
        }

        @Override
        public HostKey[] getHostKey() {
            return new HostKey[0];
        }

        @Override
        public HostKey[] getHostKey(String host, String type) {
            return new HostKey[0];
        }

    }

    /**
     * 有界输出缓冲：超出上限的部分丢弃并标记，避免远端大量输出占满内存
     */
    @RequiredArgsConstructor
    private static class BoundedOutputStream extends OutputStream {

        /**
         * 已保留的输出
         */
        private final ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        /**
         * 最多保留的字节数
         */
        private final int maxBytes;
        /**
         * 是否有输出因超出上限被丢弃
         */
        @Getter
        private volatile boolean overflow;

        @Override
        public synchronized void write(int b) {
            write(new byte[]{(byte) b}, 0, 1);
        }

        @Override
        public synchronized void write(byte[] bytes, int offset, int length) {
            int remaining = maxBytes - buffer.size();
            if (length > remaining) {
                overflow = true;
            }
            if (remaining > 0) {
                buffer.write(bytes, offset, Math.min(length, remaining));
            }
        }

        synchronized String toText() {
            return new String(buffer.toByteArray(), StandardCharsets.UTF_8);
        }

    }

}
