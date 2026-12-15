package cn.iocoder.yudao.module.ai1.service.sandbox.runner;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.ai1.dal.dataobject.sandbox.AiSandboxConfigDO;
import cn.iocoder.yudao.module.ai1.enums.sandbox.AiSandboxSshAuthTypeEnum;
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
import lombok.extern.slf4j.Slf4j;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.OutputStream;
import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;
import java.util.regex.Pattern;

/**
 * AI 沙箱 Runner 的远程 Linux 连接：基于 JSch 的 SSH 会话，提供 SFTP 与命令执行通道
 *
 * 1. 认证前按配置的 OpenSSH SHA256 指纹校验主机密钥，不读写 known_hosts，指纹不一致直接拒绝
 * 2. 支持口令、私钥（不带口令短语）两种认证；连接、通道打开、控制命令都有超时
 * 3. 口令、私钥只用于建立会话，异常信息统一脱敏，不附带原始异常，避免凭据进入响应和日志
 *
 * @author 芋道源码
 */
@Slf4j
public class AiSandboxSshClient implements AutoCloseable {

    public static final int DEFAULT_PORT = 22;

    /**
     * 探测用临时目录：固定模板，mktemp 的结果必须严格匹配 {@link #PROBE_DIRECTORY_PATTERN} 才允许写入和清理
     */
    static final String PROBE_MKTEMP_COMMAND = "bash -c 'mktemp -d /tmp/ai1-probe-XXXXXXXX'";
    private static final Pattern PROBE_DIRECTORY_PATTERN = Pattern.compile("/tmp/ai1-probe-[A-Za-z0-9]{8}");
    private static final String PROBE_FILE_NAME = "probe.txt";
    private static final String PROBE_TEXT = "ai1-sandbox-probe";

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
    private static final int KEEPALIVE_COUNT_MAX = 4;
    /**
     * 控制命令的超时时间
     */
    static final long CONTROL_TIMEOUT_MILLIS = 60_000;
    /**
     * 控制命令标准输出的最大字节数：超出时显式失败，不返回截断的结果
     */
    private static final int MAX_STDOUT_BYTES = 4 * 1024 * 1024;
    // TODO @AI：异常信息的处理，是不是保持风格对齐噢？有个 utils 统一处理掉？
    /**
     * 异常信息保留的最大字符数
     */
    private static final int MAX_ERROR_LENGTH = 2000;
    private static final String MASK = "******";

    private final Session session;
    /**
     * 连接配置：只用于异常信息脱敏
     */
    private final AiSandboxConfigDO.BackendConfig config;

    // TODO @AI：lomobok
    AiSandboxSshClient(Session session, AiSandboxConfigDO.BackendConfig config) {
        this.session = session;
        this.config = config;
    }

    /**
     * 测试连接：校验指纹与认证，并确认远端是 Linux、有 bash、SFTP 可写临时目录
     *
     * @param config 连接配置
     * @throws RuntimeException 任一项不满足，信息已脱敏
     */
    public static void test(AiSandboxConfigDO.BackendConfig config) {
        try (AiSandboxSshClient client = connect(config)) {
            client.probe();
        }
    }

    /**
     * 探测远端环境：Linux、bash、SFTP 写入后 bash 读回
     *
     * 临时目录按固定模板创建，返回值严格匹配模板后才写入；清理只删除本次的探测文件再 rmdir 本次目录，不递归删除
     */
    void probe() {
        // 1. 系统与 bash
        String os = StrUtil.trim(execute("uname -s"));
        if (!"Linux".equals(os)) {
            throw new RuntimeException("远程主机不是 Linux：" + sanitize(os));
        }
        String directory = StrUtil.trim(execute(PROBE_MKTEMP_COMMAND));
        if (!isProbeDirectory(directory)) {
            throw new RuntimeException("远程主机创建临时目录失败：" + StrUtil.maxLength(sanitize(directory), MAX_ERROR_LENGTH));
        }
        // 2. SFTP：写入探测文件，再用 bash 读回
        String probeFile = directory + "/" + PROBE_FILE_NAME;
        try {
            ChannelSftp sftp = openSftp();
            try {
                sftp.put(new ByteArrayInputStream(PROBE_TEXT.getBytes(StandardCharsets.UTF_8)), probeFile);
            } finally {
                sftp.disconnect();
            }
            String content = execute("bash -c 'cat -- \"$1\"' probe " + quote(probeFile));
            if (!PROBE_TEXT.equals(content)) {
                throw new RuntimeException("远程主机 SFTP 写入的文件读回不一致");
            }
        } catch (SftpException e) {
            throw new RuntimeException("远程主机 SFTP 写入失败：" + sanitize(e.getMessage()));
        } finally {
            executeQuietly("rm -f -- " + quote(probeFile) + " && rmdir -- " + quote(directory));
        }
    }

    /**
     * 判断 mktemp 的返回值是否是本次按固定模板创建的探测目录
     */
    static boolean isProbeDirectory(String directory) {
        return directory != null && PROBE_DIRECTORY_PATTERN.matcher(directory).matches();
    }

    /**
     * 建立连接：认证前校验主机指纹
     *
     * @param config 连接配置
     * @return 已连接的客户端，由调用者关闭
     * @throws RuntimeException 配置不完整、指纹不一致、认证失败、连接失败或超时，信息已脱敏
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
                jsch.addIdentity("ai1-sandbox", config.getPrivateKey().getBytes(StandardCharsets.UTF_8), null, null);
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
            return new AiSandboxSshClient(session, config);
        } catch (JSchException e) {
            if (session != null) {
                session.disconnect();
            }
            throw new RuntimeException(buildConnectError(e, target, hostKeyRepository.getActualFingerprint(), config));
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
            // 1. 启动：不提供标准输入，输出直接由会话线程写入有界缓冲
            channel.setInputStream(null);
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
                throw new RuntimeException("远程命令执行失败（exit code " + exitStatus + "）："
                        + StrUtil.maxLength(sanitize(StrUtil.trim(error)), MAX_ERROR_LENGTH));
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
            log.warn("[executeQuietly][host({}) 清理命令执行失败：{}]", config.getHost(), e.getMessage());
        }
    }

    @Override
    public void close() {
        try {
            session.disconnect();
        } catch (Exception e) {
            log.warn("[close][host({}) 断开 SSH 连接失败：{}]", config.getHost(), e.getClass().getSimpleName());
        }
    }

    /**
     * 对文本脱敏：遮盖其中出现的口令、私钥
     */
    String sanitize(String text) {
        return sanitize(text, config);
    }

    static String sanitize(String text, AiSandboxConfigDO.BackendConfig config) {
        if (StrUtil.isEmpty(text) || config == null) {
            return StrUtil.nullToEmpty(text);
        }
        String result = text;
        if (StrUtil.isNotEmpty(config.getPrivateKey())) {
            result = result.replace(config.getPrivateKey(), MASK);
        }
        if (StrUtil.isNotEmpty(config.getPassword())) {
            result = result.replace(config.getPassword(), MASK);
        }
        return result;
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
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(hostKey);
            return FINGERPRINT_PREFIX + Base64.getEncoder().withoutPadding().encodeToString(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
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
        return "SSH 连接失败（" + target + "）：" + StrUtil.maxLength(sanitize(message, config), MAX_ERROR_LENGTH);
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
        private volatile String actualFingerprint;

        // TODO @AI：lombok 简化？
        FingerprintHostKeyRepository(String expectedFingerprint) {
            this.expectedFingerprint = normalizeFingerprint(expectedFingerprint);
        }

        @Override
        public int check(String host, byte[] key) {
            actualFingerprint = computeFingerprint(key);
            return expectedFingerprint.equals(actualFingerprint) ? OK : CHANGED;
        }

        String getActualFingerprint() {
            return actualFingerprint;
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
            return "ai1-sandbox-fingerprint";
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
    private static class BoundedOutputStream extends OutputStream {

        private final ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        private final int maxBytes;
        private volatile boolean overflow;

        BoundedOutputStream(int maxBytes) {
            this.maxBytes = maxBytes;
        }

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

        boolean isOverflow() {
            return overflow;
        }

        synchronized String toText() {
            return new String(buffer.toByteArray(), StandardCharsets.UTF_8);
        }

    }

}
