package cn.iocoder.yudao.module.ai.service.sandbox.runner;

import cn.hutool.core.io.IoUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.ai.dal.dataobject.sandbox.AiSandboxConfigDO;
import cn.iocoder.yudao.module.ai.enums.sandbox.AiSandboxSshAuthTypeEnum;
import cn.iocoder.yudao.module.ai.service.sandbox.runner.AiSandboxSshClient.FingerprintHostKeyRepository;
import cn.iocoder.yudao.module.ai.util.AiSanitizerUtils;
import com.jcraft.jsch.ChannelExec;
import com.jcraft.jsch.ChannelSftp;
import com.jcraft.jsch.HostKeyRepository;
import com.jcraft.jsch.Session;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.InputStream;
import java.io.OutputStream;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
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
    /**
     * 登录口令，用于校验异常信息不回显凭据
     */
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
        // 断言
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
        // 断言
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
        assertTrue(AiSandboxSshClient.isProbeDirectory("/tmp/ai-probe-Ab3dEf9Z"));
        // 非固定模板、多级、带换行或其它输出的返回值都不接受
        assertFalse(AiSandboxSshClient.isProbeDirectory(null));
        assertFalse(AiSandboxSshClient.isProbeDirectory("/"));
        assertFalse(AiSandboxSshClient.isProbeDirectory("/tmp"));
        assertFalse(AiSandboxSshClient.isProbeDirectory("/tmp/tmp.Ab3dEf9Z"));
        assertFalse(AiSandboxSshClient.isProbeDirectory("/tmp/ai-probe-XXXXXXX"));
        assertFalse(AiSandboxSshClient.isProbeDirectory("/tmp/ai-probe-Ab3dEf9Z/.."));
        assertFalse(AiSandboxSshClient.isProbeDirectory("/home/ai/tmp/ai-probe-Ab3dEf9Z"));
        assertFalse(AiSandboxSshClient.isProbeDirectory("/tmp/ai-probe-Ab3dEf9Z\n/etc"));
    }

    @Test
    public void testProbe_success() {
        // mock 方法
        AiSandboxSshClient client = spy(new AiSandboxSshClient(session, buildConfig(22)));
        doReturn("Linux\n").when(client).execute("uname -s");
        doReturn("/tmp/ai-probe-Ab3dEf9Z\n").when(client).execute(AiSandboxSshClient.PROBE_MKTEMP_COMMAND);
        doReturn(mock(ChannelSftp.class)).when(client).openSftp();
        doReturn("ai-sandbox-probe").when(client).execute("bash -c 'cat -- \"$1\"' probe '/tmp/ai-probe-Ab3dEf9Z/probe.txt'");
        doNothing().when(client).executeQuietly(anyString());

        // 调用
        client.probe();
        // 断言：只删除本次的探测文件，再 rmdir 本次目录
        verify(client).executeQuietly("rm -f -- '/tmp/ai-probe-Ab3dEf9Z/probe.txt' && rmdir -- '/tmp/ai-probe-Ab3dEf9Z'");
    }

    @Test
    public void testProbe_invalidDirectory() {
        // mock 方法：mktemp 的输出混入其它内容
        AiSandboxSshClient client = spy(new AiSandboxSshClient(session, buildConfig(22)));
        doReturn("Linux\n").when(client).execute("uname -s");
        doReturn("motd\n/tmp/ai-probe-Ab3dEf9Z\n").when(client).execute(AiSandboxSshClient.PROBE_MKTEMP_COMMAND);

        // 调用，并断言异常
        RuntimeException exception = assertThrows(RuntimeException.class, client::probe);
        // 断言
        assertTrue(exception.getMessage().contains("创建临时目录失败"), exception.getMessage());
        // 断言：不写入、不清理主机返回的路径
        verify(client, never()).openSftp();
        verify(client, never()).executeQuietly(anyString());
    }

    @Test
    public void testIsWindowsTempDirectory() {
        assertTrue(AiSandboxSshClient.isWindowsTempDirectory("C:\\Users\\张 三\\AppData\\Local\\Temp\\ai-probe-ab12cd34", "ai-probe-"));
        assertTrue(AiSandboxSshClient.isWindowsTempDirectory("D:\\ai-probe-AB12cd34", "ai-probe-"));
        // 非盘符绝对路径、带 . 或 ..、带换行或其它输出、非固定模板的返回值都不接受
        assertFalse(AiSandboxSshClient.isWindowsTempDirectory(null, "ai-probe-"));
        assertFalse(AiSandboxSshClient.isWindowsTempDirectory("\\\\server\\share\\ai-probe-ab12cd34", "ai-probe-"));
        assertFalse(AiSandboxSshClient.isWindowsTempDirectory("C:\\Temp\\..\\ai-probe-ab12cd34", "ai-probe-"));
        assertFalse(AiSandboxSshClient.isWindowsTempDirectory("C:\\Temp\\ . \\ai-probe-ab12cd34", "ai-probe-"));
        assertFalse(AiSandboxSshClient.isWindowsTempDirectory("C:/Temp/ai-probe-ab12cd34", "ai-probe-"));
        assertFalse(AiSandboxSshClient.isWindowsTempDirectory("C:\\Temp\\ai-probe-abc", "ai-probe-"));
        assertFalse(AiSandboxSshClient.isWindowsTempDirectory("C:\\Temp\\ai-probe-ab12cd34\\x", "ai-probe-"));
        assertFalse(AiSandboxSshClient.isWindowsTempDirectory("motd\nC:\\Temp\\ai-probe-ab12cd34", "ai-probe-"));
        assertFalse(AiSandboxSshClient.isWindowsTempDirectory("C:\\Temp\\ai-sandbox-ab12cd34", "ai-probe-"));
    }

    @Test
    public void testBuildPowerShellCommand() {
        // 准备参数：脚本带中文、单双引号、换行与 cmd 的特殊字符
        String script = "Write-Output '中文 \"q\" & | % ^'\nexit 3";

        // 调用
        String command = AiSandboxSshClient.buildPowerShellCommand(script);
        // 断言：只有固定的参数与 Base64，默认 Shell 是 cmd、PowerShell、bash 时都不需要转义
        assertTrue(AiSandboxSshClient.isPowerShellCommand(command));
        String encoded = command.substring(command.lastIndexOf(' ') + 1);
        assertTrue(encoded.matches("[A-Za-z0-9+/=]+"), encoded);
        // 断言：解码后是 UTF-8 输出设置加原脚本
        String decoded = decodePowerShell(command);
        assertTrue(decoded.contains("[Console]::OutputEncoding"), decoded);
        assertTrue(decoded.endsWith(script), decoded);
        assertFalse(AiSandboxSshClient.isPowerShellCommand("uname -s"));
    }

    @Test
    public void testQuotePowerShell() {
        assertEquals("'C:\\a b\\x'", AiSandboxSshClient.quotePowerShell("C:\\a b\\x"));
        // PowerShell 也把弯引号当作单引号
        assertEquals("'it''s ‘‘x’’ $a'", AiSandboxSshClient.quotePowerShell("it's ‘x’ $a"));
    }

    @Test
    public void testToSftpPath() {
        assertEquals("/C:/Users/u/Temp/a.txt", AiSandboxSshClient.toSftpPath("C:\\Users\\u\\Temp\\a.txt"));
        assertEquals("/tmp/ai-sandbox-ab12cd34/a.txt", AiSandboxSshClient.toSftpPath("/tmp/ai-sandbox-ab12cd34/a.txt"));
    }

    @Test
    public void testDetectWindows() {
        AiSandboxSshClient client = spy(new AiSandboxSshClient(session, buildConfig(22)));
        // 情况一：uname 返回 Linux，不再探测 PowerShell
        doReturn("Linux\n").when(client).execute("uname -s");
        assertFalse(client.detectWindows());
        verify(client, never()).execute(argThat(AiSandboxSshClient::isPowerShellCommand));
        // 情况二：没有 uname（默认 Shell 为 cmd 或 PowerShell），PowerShell 确认是 Windows
        doThrow(new RuntimeException("'uname' 不是内部或外部命令")).when(client).execute("uname -s");
        doReturn("Win32NT").when(client).execute(argThat(AiSandboxSshClient::isPowerShellCommand));
        assertTrue(client.detectWindows());
        // 情况三：Git Bash 等兼容层的 uname，仍按 Windows 确认
        doReturn("MINGW64_NT-10.0-19045\n").when(client).execute("uname -s");
        assertTrue(client.detectWindows());
        // 情况四：其它类 Unix 系统不按 Windows 处理，测试连接时再要求是 Linux
        doReturn("Darwin\n").when(client).execute("uname -s");
        assertFalse(client.detectWindows());
        // 情况五：两者都无法确认
        doThrow(new RuntimeException("not found")).when(client).execute("uname -s");
        doThrow(new RuntimeException("powershell.exe: not found")).when(client).execute(argThat(AiSandboxSshClient::isPowerShellCommand));
        RuntimeException exception = assertThrows(RuntimeException.class, client::detectWindows);
        assertTrue(exception.getMessage().contains("需要 Linux（bash）或 Windows（OpenSSH + PowerShell）"), exception.getMessage());
    }

    @Test
    public void testProbe_windows() throws Exception {
        // mock 方法：远端是 Windows，按脚本内容分别返回临时目录、读回 SFTP 写入的内容
        String directory = "C:\\Users\\张三\\AppData\\Local\\Temp\\ai-probe-ab12cd34";
        AiSandboxSshClient client = spy(new AiSandboxSshClient(session, buildConfig(22)));
        ReflectionTestUtils.setField(client, "windows", true);
        ChannelSftp sftp = mock(ChannelSftp.class);
        AtomicReference<String> written = new AtomicReference<>();
        doAnswer(invocation -> {
            written.set(IoUtil.readUtf8(invocation.<InputStream>getArgument(0)));
            return null;
        }).when(sftp).put(any(InputStream.class), anyString());
        doReturn(sftp).when(client).openSftp();
        doAnswer(invocation -> {
            String script = decodePowerShell(invocation.getArgument(0));
            return script.contains("GetTempPath") ? directory + "\r\n" : written.get();
        }).when(client).execute(argThat(AiSandboxSshClient::isPowerShellCommand));
        doNothing().when(client).executeQuietly(anyString());

        // 调用
        client.probe();
        // 断言：不执行 uname；SFTP 按 /C:/... 写入带中文的探测文本，并由 PowerShell 读回
        verify(client, never()).execute("uname -s");
        verify(sftp).put(any(InputStream.class), eq("/C:/Users/张三/AppData/Local/Temp/ai-probe-ab12cd34/probe.txt"));
        assertTrue(written.get().contains("中文"), written.get());
        // 断言：只删除本次的探测文件，再删除本次的空目录
        ArgumentCaptor<String> cleanup = ArgumentCaptor.forClass(String.class);
        verify(client).executeQuietly(cleanup.capture());
        assertTrue(decodePowerShell(cleanup.getValue()).endsWith("[IO.File]::Delete('" + directory + "\\probe.txt'); [IO.Directory]::Delete('"
                + directory + "')"), cleanup.getValue());
    }

    @Test
    public void testProbe_windowsInvalidDirectory() {
        // mock 方法：临时目录不是固定模板（含 ..）
        AiSandboxSshClient client = spy(new AiSandboxSshClient(session, buildConfig(22)));
        ReflectionTestUtils.setField(client, "windows", true);
        doReturn("C:\\Temp\\..\\ai-probe-ab12cd34").when(client).execute(argThat(AiSandboxSshClient::isPowerShellCommand));

        // 调用，并断言异常：不写入、不清理主机返回的路径
        RuntimeException exception = assertThrows(RuntimeException.class, client::probe);
        // 断言
        assertTrue(exception.getMessage().contains("创建临时目录失败"), exception.getMessage());
        verify(client, never()).openSftp();
        verify(client, never()).executeQuietly(anyString());
    }

    @Test
    public void testExecute_powerShellInputEof() throws Exception {
        // mock 方法
        mockExecChannel("ok", "", 0);
        AiSandboxSshClient client = new AiSandboxSshClient(session, buildConfig(22));

        // 调用：PowerShell 命令提供空输入（立即 EOF），其它命令不提供输入
        client.execute(AiSandboxSshClient.buildPowerShellCommand("'ok'"));
        client.execute("echo ok");
        // 断言
        ArgumentCaptor<InputStream> captor = ArgumentCaptor.forClass(InputStream.class);
        verify(channel, times(2)).setInputStream(captor.capture());
        assertNotNull(captor.getAllValues().get(0));
        assertEquals(-1, captor.getAllValues().get(0).read());
        assertNull(captor.getAllValues().get(1));
    }

    /**
     * 解码 {@link AiSandboxSshClient#buildPowerShellCommand} 构建的命令中的脚本
     */
    static String decodePowerShell(String command) {
        assertTrue(AiSandboxSshClient.isPowerShellCommand(command), command);
        return new String(Base64.getDecoder().decode(command.substring(command.lastIndexOf(' ') + 1)), StandardCharsets.UTF_16LE);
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
