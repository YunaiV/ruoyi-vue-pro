package cn.iocoder.yudao.module.ai1.service.sandbox.runner;

import cn.iocoder.yudao.module.ai1.dal.dataobject.sandbox.AiSandboxConfigDO;
import cn.iocoder.yudao.module.ai1.framework.ai.core.sandbox.AiExecHandle;
import cn.iocoder.yudao.module.ai1.framework.ai.core.sandbox.AiExecResult;
import cn.iocoder.yudao.module.ai1.framework.ai.core.sandbox.AiExecSpec;
import cn.iocoder.yudao.module.ai1.util.AiSanitizerUtils;
import com.google.common.collect.ImmutableMap;
import com.jcraft.jsch.ChannelExec;
import com.jcraft.jsch.JSchException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;

import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * {@link AiSandboxSshExecBackend} 的单元测试：路径映射、环境变量引用、远端进程收尾、工作目录回写与输出上限
 *
 * @author 芋道源码
 */
public class AiSandboxSshExecBackendTest {

    private static final String REMOTE_DIR = "/tmp/tmp.abc/workspace";
    private static final String REMOTE_SKILLS = "/tmp/tmp.abc/skills";

    private final Path workspace = Paths.get("/data/ai1/ws/1").toAbsolutePath().normalize();
    private final Path skills = Paths.get("/data/ai1/skills/2").toAbsolutePath().normalize();
    private final AiSandboxConfigDO.BackendConfig config = new AiSandboxConfigDO.BackendConfig();
    private final AiSandboxSshClient client = mock(AiSandboxSshClient.class);
    private final AiSandboxSshWorkspace remote = mock(AiSandboxSshWorkspace.class);
    private final ChannelExec channel = mock(ChannelExec.class);
    private final AtomicBoolean closed = new AtomicBoolean();
    private final AtomicInteger exitStatus = new AtomicInteger(-1);
    private final AtomicReference<OutputStream> stdout = new AtomicReference<>();
    private final AtomicReference<OutputStream> stderr = new AtomicReference<>();

    private MockedStatic<AiSandboxSshClient> clientStatic;
    private MockedStatic<AiSandboxSshWorkspace> workspaceStatic;
    private AiSandboxSshExecBackend backend;

    @BeforeEach
    public void setUp() {
        clientStatic = mockStatic(AiSandboxSshClient.class);
        clientStatic.when(() -> AiSandboxSshClient.connect(config)).thenReturn(client);
        clientStatic.when(() -> AiSandboxSshClient.sanitize(any(), any())).thenCallRealMethod();
        workspaceStatic = mockStatic(AiSandboxSshWorkspace.class);
        workspaceStatic.when(() -> AiSandboxSshWorkspace.prepare(eq(client), eq(workspace), eq(skills))).thenReturn(remote);
        when(remote.getDirectory()).thenReturn(REMOTE_DIR);
        when(remote.getSkillsDirectory()).thenReturn(REMOTE_SKILLS);
        when(client.openExec(anyString())).thenReturn(channel);
        // 通道：断开即关闭，关闭后才有退出码
        when(channel.isClosed()).thenAnswer(invocation -> closed.get());
        when(channel.getExitStatus()).thenAnswer(invocation -> closed.get() ? exitStatus.get() : -1);
        doAnswer(invocation -> {
            stdout.set(invocation.getArgument(0));
            return null;
        }).when(channel).setOutputStream(any(OutputStream.class));
        doAnswer(invocation -> {
            stderr.set(invocation.getArgument(0));
            return null;
        }).when(channel).setErrStream(any(OutputStream.class));
        doAnswer(invocation -> {
            closed.set(true);
            return null;
        }).when(channel).disconnect();
        backend = new AiSandboxSshExecBackend(config, workspace, skills);
    }

    @AfterEach
    public void tearDown() {
        clientStatic.close();
        workspaceStatic.close();
    }

    @Test
    public void testRun_success() throws Exception {
        // 准备参数
        AiExecSpec spec = new AiExecSpec("cat " + workspace + "/a.txt && ls " + skills + " " + workspace + "0",
                10_000, ImmutableMap.of("NAME", "it's " + workspace + "/b"));
        // mock 方法（远端输出带远端路径，退出码 3）
        mockChannelFinishOnConnect("pwd: " + REMOTE_DIR + "\n", "warn\n", 3);

        // 调用
        AiExecResult result = backend.run(spec);
        // 断言：结果与输出中的远端路径映射回本地
        assertEquals(AiExecResult.Status.COMPLETED, result.status());
        assertEquals(3, result.exitCode());
        assertEquals("pwd: " + workspace + "\n", result.stdout());
        assertEquals("warn\n", result.stderr());
        // 断言：远端命令进入临时目录，本地路径映射为远端路径（/ws/10 不误替换），环境变量安全引用
        ArgumentCaptor<String> commandCaptor = ArgumentCaptor.forClass(String.class);
        verify(client).openExec(commandCaptor.capture());
        String command = commandCaptor.getValue();
        assertTrue(command.startsWith("cd -- '" + REMOTE_DIR + "' && exec env "), command);
        assertTrue(command.contains("'NAME=it'\\''s " + REMOTE_DIR + "/b'"), command);
        assertTrue(command.contains("'AI1_SKILLS_DIR=" + REMOTE_SKILLS + "'"), command);
        assertTrue(command.endsWith("bash -c 'cat " + REMOTE_DIR + "/a.txt && ls " + REMOTE_SKILLS + " " + workspace + "0'"),
                command);
        // 断言：正常结束只清理遗留进程（不放结束标记），回写后释放远端资源
        String execId = getExecId(command);
        verify(client).execute(argThat(kill -> kill.contains("AI1_EXEC_ID=" + execId) && !kill.endsWith(" 1")));
        verify(channel).connect(anyInt());
        verify(remote).syncBack();
        verify(remote).close();
        verify(client).close();
    }

    @Test
    public void testRun_timeout() {
        // 准备参数
        AiExecSpec spec = new AiExecSpec("sleep 100", 200, ImmutableMap.of());

        // 调用
        AiExecResult result = backend.run(spec);
        // 断言：超时后先放结束标记结束远端命令，再回写与释放
        assertEquals(AiExecResult.Status.TIMED_OUT, result.status());
        ArgumentCaptor<String> commandCaptor = ArgumentCaptor.forClass(String.class);
        verify(client).openExec(commandCaptor.capture());
        String execId = getExecId(commandCaptor.getValue());
        verify(client).execute(argThat(kill -> kill.contains("AI1_EXEC_ID=" + execId) && kill.endsWith(" 1")));
        verify(channel).disconnect();
        verify(remote).syncBack();
        verify(remote).close();
        verify(client).close();
    }

    @Test
    public void testRun_syncBackFailed() throws Exception {
        // 准备参数
        config.setPassword("secret-pass");
        // mock 方法（命令成功，回写失败且异常信息带口令）
        mockChannelFinishOnConnect("ok\n", "", 0);
        doThrow(new RuntimeException("远程工作目录回写失败 secret-pass")).when(remote).syncBack();

        // 调用
        AiExecResult result = backend.run(AiExecSpec.of("echo ok > a.txt"));
        // 断言：原本成功的命令改为失败，提示遮盖口令，远端资源仍释放
        assertEquals(AiExecResult.Status.COMPLETED, result.status());
        assertEquals(AiSandboxSshExecBackend.SYNC_BACK_FAILED_EXIT_CODE, result.exitCode());
        assertEquals("ok\n", result.stdout());
        assertTrue(result.stderr().contains("工作目录回写失败，文件修改未同步到本地：远程工作目录回写失败 " + AiSanitizerUtils.MASK),
                result.stderr());
        assertFalse(result.stderr().contains("secret-pass"), result.stderr());
        verify(remote).close();
        verify(client).close();
    }

    @Test
    public void testRun_syncBackFailedKeepNonZeroExit() throws Exception {
        // mock 方法
        mockChannelFinishOnConnect("", "error\n", 3);
        doThrow(new RuntimeException("远程工作目录回写失败")).when(remote).syncBack();

        // 调用
        AiExecResult result = backend.run(AiExecSpec.of("make"));
        // 断言：保留原命令的非零退出码
        assertEquals(AiExecResult.Status.COMPLETED, result.status());
        assertEquals(3, result.exitCode());
        assertTrue(result.stderr().startsWith("error\n工作目录回写失败"), result.stderr());
    }

    @Test
    public void testRun_syncBackFailedKeepTimeout() {
        // mock 方法
        doThrow(new RuntimeException("远程工作目录回写失败")).when(remote).syncBack();

        // 调用
        AiExecResult result = backend.run(new AiExecSpec("sleep 100", 200, ImmutableMap.of()));
        // 断言：保留超时状态，并提示回写失败
        assertEquals(AiExecResult.Status.TIMED_OUT, result.status());
        assertTrue(result.stderr().contains("工作目录回写失败"), result.stderr());
    }

    @Test
    public void testRun_connectFailed() {
        // mock 方法
        clientStatic.when(() -> AiSandboxSshClient.connect(config)).thenThrow(new RuntimeException("SSH 连接超时（host:22）"));

        // 调用
        AiExecResult result = backend.run(AiExecSpec.of("ls"));
        // 断言：明确失败，不准备工作目录
        assertEquals(AiExecResult.Status.LAUNCH_FAILED, result.status());
        assertEquals("SSH 连接超时（host:22）", result.stderr());
        workspaceStatic.verify(() -> AiSandboxSshWorkspace.prepare(any(), any(), any()), never());
    }

    @Test
    public void testRun_invalidEnvName() {
        // 调用
        AiExecResult result = backend.run(new AiExecSpec("ls", 0, ImmutableMap.of("A;rm", "1")));
        // 断言：启动前拒绝，不连接远端
        assertEquals(AiExecResult.Status.LAUNCH_FAILED, result.status());
        assertTrue(result.stderr().contains("环境变量名不合法"), result.stderr());
        clientStatic.verify(() -> AiSandboxSshClient.connect(any()), never());
    }

    @Test
    public void testRun_channelConnectFailed() throws Exception {
        // mock 方法
        doThrow(new JSchException("timeout")).when(channel).connect(anyInt());

        // 调用
        AiExecResult result = backend.run(AiExecSpec.of("ls"));
        // 断言：执行请求可能已送达，按标记结束远端命令，并清理远端资源
        assertEquals(AiExecResult.Status.LAUNCH_FAILED, result.status());
        assertTrue(result.stderr().contains("timeout"), result.stderr());
        verify(client).execute(argThat(kill -> kill.contains("AI1_EXEC_ID=") && kill.endsWith(" 1")));
        verify(remote, never()).syncBack();
        verify(remote).close();
        verify(client).close();
    }

    @Test
    public void testStart_completed() throws Exception {
        // 调用：启动后台命令
        AiExecHandle handle = backend.start(AiExecSpec.of("make build"));
        // 断言：运行中
        assertEquals(8, handle.id().length());
        assertTrue(handle.isAlive());
        assertEquals(-1, handle.exitCode());

        // 调用：远端输出后结束
        stdout.get().write(("built " + REMOTE_DIR + "/out\n").getBytes(StandardCharsets.UTF_8));
        exitStatus.set(0);
        closed.set(true);
        waitUntil(() -> !handle.isAlive());
        // 断言：结束时回写并释放，输出映射回本地路径
        assertEquals(0, handle.exitCode());
        assertEquals("built " + workspace + "/out\n", handle.newOutput(null));
        verify(remote).syncBack();
        verify(remote).close();
        verify(client).close();
    }

    @Test
    public void testStart_kill() {
        // 准备参数
        AiExecHandle handle = backend.start(AiExecSpec.of("sleep 100"));

        // 调用
        handle.kill();
        // 断言：放结束标记结束远端命令，回写后释放
        assertFalse(handle.isAlive());
        verify(client).execute(argThat(kill -> kill.contains("AI1_EXEC_ID=") && kill.endsWith(" 1")));
        verify(remote).syncBack();
        verify(remote).close();
        verify(client).close();
    }

    @Test
    public void testStart_syncBackFailed() throws Exception {
        // mock 方法
        doThrow(new RuntimeException("远程工作目录回写失败")).when(remote).syncBack();
        AiExecHandle handle = backend.start(AiExecSpec.of("make build"));

        // 调用：远端命令成功结束
        exitStatus.set(0);
        closed.set(true);
        waitUntil(() -> !handle.isAlive());
        // 断言：后台命令同样改为失败，并在输出中提示
        assertEquals(AiSandboxSshExecBackend.SYNC_BACK_FAILED_EXIT_CODE, handle.exitCode());
        assertTrue(handle.newOutput(null).contains("工作目录回写失败"));
    }

    @Test
    public void testBoundedOutput() {
        // 准备参数
        AiSandboxSshExecBackend.BoundedOutput output = new AiSandboxSshExecBackend.BoundedOutput();
        byte[] large = new byte[AiSandboxSshExecBackend.MAX_OUTPUT_BYTES + 10];
        Arrays.fill(large, (byte) 'a');
        byte[] chinese = "中".getBytes(StandardCharsets.UTF_8);

        // 调用：超出上限
        output.write(large, 0, large.length);
        String text = output.drain(false);
        // 断言：只保留最近的输出，并说明省略
        assertTrue(text.startsWith("[较早的输出超过上限，已省略]\n"));
        assertTrue(text.length() < AiSandboxSshExecBackend.MAX_OUTPUT_BYTES);

        // 调用：不完整的 UTF-8 字符留待下次读取
        output.write(chinese, 0, 2);
        assertEquals("", output.drain(false));
        output.write(chinese, 2, 1);
        assertEquals("中", output.drain(false));
    }

    /**
     * 打开通道时模拟远端输出并结束
     */
    private void mockChannelFinishOnConnect(String out, String err, int exit) throws JSchException {
        doAnswer(invocation -> {
            stdout.get().write(out.getBytes(StandardCharsets.UTF_8));
            stderr.get().write(err.getBytes(StandardCharsets.UTF_8));
            exitStatus.set(exit);
            closed.set(true);
            return null;
        }).when(channel).connect(anyInt());
    }

    private static String getExecId(String command) {
        Matcher matcher = Pattern.compile("AI1_EXEC_ID=([0-9a-f]{32})").matcher(command);
        assertTrue(matcher.find(), command);
        return matcher.group(1);
    }

    private static void waitUntil(BooleanSupplier condition) throws InterruptedException {
        long deadline = System.currentTimeMillis() + 5_000;
        while (!condition.getAsBoolean() && System.currentTimeMillis() < deadline) {
            Thread.sleep(20);
        }
        assertTrue(condition.getAsBoolean());
    }

}
