package cn.iocoder.yudao.module.ai1.service.sandbox.runner;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.ai1.dal.dataobject.sandbox.AiSandboxConfigDO;
import cn.iocoder.yudao.module.ai1.enums.sandbox.AiSandboxSshAuthTypeEnum;
import cn.iocoder.yudao.module.ai1.service.sandbox.runner.AiSandboxSshClient.FingerprintHostKeyRepository;
import cn.iocoder.yudao.module.ai1.util.AiSanitizerUtils;
import com.jcraft.jsch.ChannelExec;
import com.jcraft.jsch.ChannelSftp;
import com.jcraft.jsch.HostKeyRepository;
import com.jcraft.jsch.Session;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;

import java.io.OutputStream;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/**
 * {@link AiSandboxSshClient} 的单元测试：会话与通道用 Mock 替代，不依赖真实 SSH 服务
 *
 * @author 芋道源码
 */
public class AiSandboxSshClientTest extends BaseMockitoUnitTest {

    /**
     * 空字节的 SHA-256 摘要，按 OpenSSH 格式（Base64 无填充）
     */
    private static final String EMPTY_FINGERPRINT = "SHA256:47DEQpj8HBSa+/TImW+5JCeuQeRkm5NMpJWZG3hSuFU";
    private static final String PASSWORD = "secret-pass";

    @Mock
    private Session session;
    @Mock
    private ChannelExec channel;

    @Test
    public void testFingerprintHostKeyRepository_check() {
        // 准备参数：ssh-keygen 输出可能带空白，部分工具输出带 Base64 填充
        FingerprintHostKeyRepository matched = new FingerprintHostKeyRepository(" " + EMPTY_FINGERPRINT + "= ");
        FingerprintHostKeyRepository mismatched = new FingerprintHostKeyRepository("SHA256:other");

        // 调用，并断言：只接受指纹一致的主机公钥，并记录服务器实际指纹
        assertEquals(EMPTY_FINGERPRINT, AiSandboxSshClient.computeFingerprint(new byte[0]));
        assertEquals(HostKeyRepository.OK, matched.check("host", new byte[0]));
        assertEquals(HostKeyRepository.CHANGED, mismatched.check("host", new byte[0]));
        assertEquals(EMPTY_FINGERPRINT, mismatched.getActualFingerprint());
    }

    @Test
    public void testConnect_invalidConfig() {
        // 缺少指纹：不发起连接
        RuntimeException exception = assertThrows(RuntimeException.class,
                () -> AiSandboxSshClient.connect(buildConfig(22).setHostKeyFingerprint(null)));
        assertTrue(exception.getMessage().contains("主机指纹"), exception.getMessage());
        // 指纹不是 SHA256 格式
        exception = assertThrows(RuntimeException.class,
                () -> AiSandboxSshClient.connect(buildConfig(22).setHostKeyFingerprint("MD5:aa:bb")));
        assertTrue(exception.getMessage().contains("主机指纹"), exception.getMessage());
        // 口令认证缺少口令
        exception = assertThrows(RuntimeException.class,
                () -> AiSandboxSshClient.connect(buildConfig(22).setPassword(null)));
        assertTrue(exception.getMessage().contains("口令"), exception.getMessage());
        // 不支持的认证方式
        exception = assertThrows(RuntimeException.class,
                () -> AiSandboxSshClient.connect(buildConfig(22).setAuthType("keyboard")));
        assertTrue(exception.getMessage().contains("认证方式"), exception.getMessage());
    }

    @Test
    public void testConnect_refused() throws Exception {
        // 准备参数：本机一个已关闭的端口
        int port;
        try (ServerSocket socket = new ServerSocket(0)) {
            port = socket.getLocalPort();
        }
        AiSandboxConfigDO.BackendConfig config = buildConfig(port);

        // 调用，并断言异常：归类提示，不含凭据
        RuntimeException exception = assertThrows(RuntimeException.class, () -> AiSandboxSshClient.connect(config));
        assertTrue(exception.getMessage().contains("连接被拒绝"), exception.getMessage());
        assertFalse(exception.getMessage().contains(PASSWORD));
        assertNull(exception.getCause());
    }

    @Test
    public void testExecute_success() throws Exception {
        // mock 方法
        mockExecChannel("ok\n", "", 0);

        // 调用
        String result = new AiSandboxSshClient(session, buildConfig(22)).execute("echo ok");
        // 断言
        assertEquals("ok\n", result);
        verify(channel).setCommand("echo ok");
        verify(channel).disconnect();
    }

    @Test
    public void testExecute_nonZeroExit() throws Exception {
        // mock 方法：标准错误回显了口令
        mockExecChannel("", "denied " + PASSWORD, 2);

        // 调用，并断言异常：带退出码，口令被遮盖
        AiSandboxSshClient client = new AiSandboxSshClient(session, buildConfig(22));
        RuntimeException exception = assertThrows(RuntimeException.class, () -> client.execute("false"));
        assertTrue(exception.getMessage().contains("exit code 2"), exception.getMessage());
        assertTrue(exception.getMessage().contains("denied " + AiSanitizerUtils.MASK), exception.getMessage());
        assertFalse(exception.getMessage().contains(PASSWORD));
        // 断言：通道已断开
        verify(channel).disconnect();
    }

    @Test
    public void testSanitize() {
        // 准备参数：私钥认证，远端输出回显了多行私钥，并且超长
        String privateKey = "-----BEGIN OPENSSH PRIVATE KEY-----\nabc\n-----END OPENSSH PRIVATE KEY-----";
        AiSandboxConfigDO.BackendConfig config = buildConfig(22).setPassword(null)
                .setAuthType(AiSandboxSshAuthTypeEnum.PRIVATE_KEY.getType()).setPrivateKey(privateKey);
        String text = "key:\n" + privateKey + StrUtil.repeat('x', 3000);

        // 调用
        String result = AiSandboxSshClient.sanitize(text, config);
        // 断言：私钥被遮盖，换行转为空格，长度受限
        assertTrue(result.startsWith("key: " + AiSanitizerUtils.MASK + "x"), result);
        assertFalse(result.contains("PRIVATE KEY"), result);
        assertTrue(result.length() <= 2003, String.valueOf(result.length()));
        // 断言：没有配置时仍按常见凭证格式脱敏；空白返回空字符串
        assertFalse(AiSandboxSshClient.sanitize("password=abc123", null).contains("abc123"));
        assertEquals("", AiSandboxSshClient.sanitize(null, config));
    }

    @Test
    public void testIsProbeDirectory() {
        assertTrue(AiSandboxSshClient.isProbeDirectory("/tmp/ai1-probe-Ab3dEf9Z"));
        // 非固定模板、多级、带换行或其它输出的返回值都不接受
        assertFalse(AiSandboxSshClient.isProbeDirectory(null));
        assertFalse(AiSandboxSshClient.isProbeDirectory("/"));
        assertFalse(AiSandboxSshClient.isProbeDirectory("/tmp"));
        assertFalse(AiSandboxSshClient.isProbeDirectory("/tmp/tmp.Ab3dEf9Z"));
        assertFalse(AiSandboxSshClient.isProbeDirectory("/tmp/ai1-probe-XXXXXXX"));
        assertFalse(AiSandboxSshClient.isProbeDirectory("/tmp/ai1-probe-Ab3dEf9Z/.."));
        assertFalse(AiSandboxSshClient.isProbeDirectory("/home/ai1/tmp/ai1-probe-Ab3dEf9Z"));
        assertFalse(AiSandboxSshClient.isProbeDirectory("/tmp/ai1-probe-Ab3dEf9Z\n/etc"));
    }

    @Test
    public void testProbe_success() {
        // mock 方法
        AiSandboxSshClient client = spy(new AiSandboxSshClient(session, buildConfig(22)));
        doReturn("Linux\n").when(client).execute("uname -s");
        doReturn("/tmp/ai1-probe-Ab3dEf9Z\n").when(client).execute(AiSandboxSshClient.PROBE_MKTEMP_COMMAND);
        doReturn(mock(ChannelSftp.class)).when(client).openSftp();
        doReturn("ai1-sandbox-probe").when(client).execute("bash -c 'cat -- \"$1\"' probe '/tmp/ai1-probe-Ab3dEf9Z/probe.txt'");
        doNothing().when(client).executeQuietly(anyString());

        // 调用
        client.probe();
        // 断言：只删除本次的探测文件，再 rmdir 本次目录
        verify(client).executeQuietly("rm -f -- '/tmp/ai1-probe-Ab3dEf9Z/probe.txt' && rmdir -- '/tmp/ai1-probe-Ab3dEf9Z'");
    }

    @Test
    public void testProbe_invalidDirectory() {
        // mock 方法：mktemp 的输出混入其它内容
        AiSandboxSshClient client = spy(new AiSandboxSshClient(session, buildConfig(22)));
        doReturn("Linux\n").when(client).execute("uname -s");
        doReturn("motd\n/tmp/ai1-probe-Ab3dEf9Z\n").when(client).execute(AiSandboxSshClient.PROBE_MKTEMP_COMMAND);

        // 调用，并断言异常
        RuntimeException exception = assertThrows(RuntimeException.class, client::probe);
        assertTrue(exception.getMessage().contains("创建临时目录失败"), exception.getMessage());
        // 断言：不写入、不清理主机返回的路径
        verify(client, never()).openSftp();
        verify(client, never()).executeQuietly(anyString());
    }

    /**
     * 模拟命令通道：连接时写入标准输出、标准错误，随即结束并返回退出码
     */
    private void mockExecChannel(String stdout, String stderr, int exitStatus) throws Exception {
        AtomicReference<OutputStream> out = new AtomicReference<>();
        AtomicReference<OutputStream> err = new AtomicReference<>();
        when(session.openChannel("exec")).thenReturn(channel);
        doAnswer(invocation -> {
            out.set(invocation.getArgument(0));
            return null;
        }).when(channel).setOutputStream(any(OutputStream.class));
        doAnswer(invocation -> {
            err.set(invocation.getArgument(0));
            return null;
        }).when(channel).setErrStream(any(OutputStream.class));
        doAnswer(invocation -> {
            out.get().write(stdout.getBytes(StandardCharsets.UTF_8));
            err.get().write(stderr.getBytes(StandardCharsets.UTF_8));
            return null;
        }).when(channel).connect(anyInt());
        when(channel.isClosed()).thenReturn(true);
        when(channel.getExitStatus()).thenReturn(exitStatus);
    }

    private static AiSandboxConfigDO.BackendConfig buildConfig(int port) {
        return new AiSandboxConfigDO.BackendConfig().setHost("127.0.0.1").setPort(port).setUsername("runner")
                .setAuthType(AiSandboxSshAuthTypeEnum.PASSWORD.getType()).setPassword(PASSWORD)
                .setHostKeyFingerprint(EMPTY_FINGERPRINT);
    }

}
