package cn.iocoder.yudao.module.ai1.service.sandbox.runner;

import cn.hutool.core.util.RandomUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.ai1.dal.dataobject.sandbox.AiSandboxConfigDO;
import cn.iocoder.yudao.module.ai1.enums.sandbox.AiSandboxSshAuthTypeEnum;
import cn.iocoder.yudao.module.ai1.framework.ai.core.sandbox.AiExecHandle;
import cn.iocoder.yudao.module.ai1.framework.ai.core.sandbox.AiExecResult;
import cn.iocoder.yudao.module.ai1.framework.ai.core.sandbox.AiExecSpec;
import com.google.common.collect.ImmutableMap;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 远程 Runner 的真实 SSH、SFTP 联调测试：默认跳过，连接由调用方搭建的 Linux 或 Windows（OpenSSH）主机，系统自动判断
 *
 * <pre>
 * mvn test -Dtest=AiSandboxSshRemoteIntegrationTest -Dsurefire.failIfNoSpecifiedTests=false \
 *     -Dai1.sandbox.ssh-it.host=127.0.0.1 -Dai1.sandbox.ssh-it.port=2222 -Dai1.sandbox.ssh-it.username=runner \
 *     -Dai1.sandbox.ssh-it.password=口令 | -Dai1.sandbox.ssh-it.private-key-file=/绝对路径/id_ed25519（不带口令短语） \
 *     -Dai1.sandbox.ssh-it.fingerprint=SHA256:...（ssh-keyscan -p 2222 127.0.0.1 | ssh-keygen -lf -） \
 *     [-Dai1.sandbox.ssh-it.os=linux|windows]（指定时断言自动判断的结果）
 * </pre>
 *
 * 覆盖：连接测试与系统判断、工作目录与技能的上传和回写、中文与引号（命令、环境变量、文件名、输出）、退出码、
 * 超过 cmd 命令行上限的长命令、超时结束命令及其子进程、后台命令的结束不影响其它命令的进程
 *
 * @author 芋道源码
 */
@EnabledIfSystemProperty(named = "ai1.sandbox.ssh-it.host", matches = ".+")
public class AiSandboxSshRemoteIntegrationTest {

    private static final String PREFIX = "ai1.sandbox.ssh-it.";

    @TempDir
    Path tempDir;

    private Path workspace;
    private Path skills;
    private AiSandboxConfigDO.BackendConfig config;
    private boolean windows;

    @BeforeEach
    public void setUp() throws IOException {
        workspace = Files.createDirectory(tempDir.resolve("workspace"));
        skills = Files.createDirectory(tempDir.resolve("skills"));
        String privateKeyFile = System.getProperty(PREFIX + "private-key-file");
        config = new AiSandboxConfigDO.BackendConfig().setHost(System.getProperty(PREFIX + "host"))
                .setPort(Integer.valueOf(System.getProperty(PREFIX + "port", "22")))
                .setUsername(System.getProperty(PREFIX + "username"))
                .setHostKeyFingerprint(System.getProperty(PREFIX + "fingerprint"));
        if (StrUtil.isNotBlank(privateKeyFile)) {
            config.setAuthType(AiSandboxSshAuthTypeEnum.PRIVATE_KEY.getType())
                    .setPrivateKey(new String(Files.readAllBytes(Paths.get(privateKeyFile)), StandardCharsets.UTF_8));
        } else {
            config.setAuthType(AiSandboxSshAuthTypeEnum.PASSWORD.getType()).setPassword(System.getProperty(PREFIX + "password"));
        }
        try (AiSandboxSshClient client = AiSandboxSshClient.connect(config)) {
            windows = client.isWindows();
        }
        String os = System.getProperty(PREFIX + "os");
        if (StrUtil.isNotBlank(os)) {
            assertEquals("windows".equalsIgnoreCase(os), windows, "自动判断的远端系统与 " + PREFIX + "os 不一致");
        }
    }

    @Test
    public void testConnection() {
        // 调用：连接测试（指纹、认证、系统、SFTP 写入后由远端 Shell 读回）
        String os = AiSandboxSshClient.test(config);
        // 断言
        assertEquals(windows ? "Windows（PowerShell）" : "Linux（bash）", os);
    }

    @Test
    public void testRun_syncAndEncoding() throws Exception {
        // 准备参数：中文文件名与内容、待删除的文件、技能；环境变量带引号与 Shell 特殊字符
        write(workspace.resolve("输入.txt"), "你好");
        write(workspace.resolve("删除.txt"), "x");
        write(skills.resolve("demo/SKILL.md"), "skill-doc");
        String value = "it's \"引号\" & | ; $HOME %PATH% `x`";
        String command = windows
                ? "Get-Content 输入.txt; Set-Content env.txt $env:NAME -NoNewline; '中文输出'; "
                + "Get-Content (Join-Path $env:AI1_SKILLS_DIR 'demo\\SKILL.md'); Set-Content 输出.txt '结果'; Remove-Item 删除.txt; exit 3"
                : "cat 输入.txt; echo; printf '%s' \"$NAME\" > env.txt; echo 中文输出; "
                + "cat \"$AI1_SKILLS_DIR/demo/SKILL.md\"; echo 结果 > 输出.txt; rm 删除.txt; exit 3";

        // 调用
        AiExecResult result = new AiSandboxSshExecBackend(config, workspace, skills)
                .run(new AiExecSpec(command, 60_000, ImmutableMap.of("NAME", value)));
        // 断言：退出码与中文输出
        assertEquals(AiExecResult.Status.COMPLETED, result.status(), result.stderr());
        assertEquals(3, result.exitCode(), result.stderr());
        assertTrue(result.stdout().contains("你好") && result.stdout().contains("中文输出") && result.stdout().contains("skill-doc"),
                result.stdout());
        // 断言：工作目录的新增、删除回写本地，环境变量原样传入；技能不回写
        assertEquals(value, read(workspace.resolve("env.txt")));
        assertTrue(read(workspace.resolve("输出.txt")).contains("结果"));
        assertFalse(Files.exists(workspace.resolve("删除.txt")));
        assertEquals("skill-doc", read(skills.resolve("demo/SKILL.md")));
    }

    @Test
    public void testRun_exitCodeAndLongCommand() {
        AiSandboxSshExecBackend backend = new AiSandboxSshExecBackend(config, workspace, null);
        // 外部程序的退出码
        assertEquals(5, run(backend, windows ? "cmd /c exit 5" : "sh -c 'exit 5'").exitCode());
        // 最后一条命令失败
        AiExecResult result = run(backend, windows ? "Get-Item C:\\ai1-not-exists" : "ls /ai1-not-exists");
        assertNotEquals(0, result.exitCode());
        assertFalse(result.stderr().isEmpty());
        // 成功
        assertEquals(0, run(backend, windows ? "Write-Output ok" : "echo ok").exitCode());
        // 超过 cmd 命令行上限（8191）的命令
        String text = StrUtil.repeat("长", 9000);
        result = run(backend, windows ? "Write-Output '" + text + "'" : "echo " + text);
        assertEquals(0, result.exitCode(), result.stderr());
        assertTrue(result.stdout().contains(text));
    }

    @Test
    public void testRun_timeoutKillsChildren() throws Exception {
        // 准备参数：命令启动子进程后一直等待，用随机秒数标记子进程
        String marker = String.valueOf(RandomUtil.randomInt(30000, 40000));
        AiSandboxSshExecBackend backend = new AiSandboxSshExecBackend(config, workspace, null);

        // 调用
        AiExecResult result = backend.run(new AiExecSpec(windows
                ? "Start-Process -NoNewWindow powershell.exe -ArgumentList '-NoProfile','-Command','Start-Sleep -Seconds " + marker + "'; Start-Sleep 300"
                : "sleep " + marker + " & sleep 300", 5_000, Collections.emptyMap()));
        // 断言：超时，子进程也被结束
        assertEquals(AiExecResult.Status.TIMED_OUT, result.status());
        assertEquals(0, countProcesses(backend, marker));
    }

    @Test
    public void testStart_killOnlyOwnProcesses() throws Exception {
        // 准备参数：两条后台命令各自运行带标记的进程
        String first = String.valueOf(RandomUtil.randomInt(30000, 35000));
        String second = String.valueOf(RandomUtil.randomInt(35000, 40000));
        AiSandboxSshExecBackend backend = new AiSandboxSshExecBackend(config, workspace, null);
        AiExecHandle firstHandle = backend.start(AiExecSpec.of(buildSleep(first)));
        AiExecHandle secondHandle = backend.start(AiExecSpec.of(buildSleep(second)));
        try {
            waitForProcess(backend, first);
            waitForProcess(backend, second);

            // 调用：结束第二条
            secondHandle.kill();
            // 断言：只结束第二条命令的进程
            assertFalse(secondHandle.isAlive());
            assertEquals(0, countProcesses(backend, second));
            assertEquals(1, countProcesses(backend, first));
        } finally {
            firstHandle.kill();
            secondHandle.kill();
        }
        assertEquals(0, countProcesses(backend, first));
    }

    // ==================== 工具 ====================

    /**
     * 构建前台运行带标记的子进程的命令：Windows 的标记在子进程命令行中，便于按命令行统计
     */
    private String buildSleep(String marker) {
        return windows ? "powershell.exe -NoProfile -Command 'Start-Sleep -Seconds " + marker + "'" : "sleep " + marker;
    }

    /**
     * 统计远端命令行中带标记的进程数；统计命令本身不计入（Linux 用 [s] 排除 grep，Windows 的统计命令经 -EncodedCommand 传入）
     */
    private int countProcesses(AiSandboxSshExecBackend backend, String marker) {
        AiExecResult result = run(backend, windows
                ? "@(Get-CimInstance Win32_Process | Where-Object { $_.CommandLine -like '*Start-Sleep -Seconds " + marker + "*' }).Count"
                : "ps -eo args | grep -c '[s]leep " + marker + "' || true");
        assertEquals(0, result.exitCode(), result.stderr());
        return Integer.parseInt(StrUtil.trim(result.stdout()));
    }

    private void waitForProcess(AiSandboxSshExecBackend backend, String marker) throws InterruptedException {
        long deadline = System.currentTimeMillis() + 30_000;
        while (countProcesses(backend, marker) == 0) {
            assertTrue(System.currentTimeMillis() < deadline, "后台命令没有启动：" + marker);
            Thread.sleep(500);
        }
    }

    private static AiExecResult run(AiSandboxSshExecBackend backend, String command) {
        AiExecResult result = backend.run(new AiExecSpec(command, 60_000, Collections.emptyMap()));
        assertEquals(AiExecResult.Status.COMPLETED, result.status(), result.stderr());
        return result;
    }

    private static void write(Path file, String content) throws IOException {
        Files.createDirectories(file.getParent());
        Files.write(file, content.getBytes(StandardCharsets.UTF_8));
    }

    /**
     * 读取文本，去掉 Windows PowerShell 5.1 写 UTF-8 时带的 BOM
     */
    private static String read(Path file) throws IOException {
        return StrUtil.removePrefix(new String(Files.readAllBytes(file), StandardCharsets.UTF_8), "\uFEFF");
    }

}
