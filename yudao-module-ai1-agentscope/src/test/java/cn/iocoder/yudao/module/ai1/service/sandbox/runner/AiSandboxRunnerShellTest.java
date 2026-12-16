package cn.iocoder.yudao.module.ai1.service.sandbox.runner;

import cn.hutool.core.util.ObjUtil;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link AiSandboxRunnerShell} 的单元测试：按宿主机系统选择 Shell，环境变量只保留必需的几项
 *
 * @author 芋道源码
 */
public class AiSandboxRunnerShellTest {

    @TempDir
    Path tempDir;

    @Test
    public void testGetOsName() {
        String osName = System.getProperty("os.name");
        assertEquals(osName, AiSandboxRunnerShell.getOsName());
        assertEquals(osName.startsWith("Windows"), AiSandboxRunnerShell.isWindows());
    }

    @Test
    public void testGetShellCommand() {
        // 调用
        String[] command = AiSandboxRunnerShell.getShellCommand();
        // 断言：Windows 为 cmd.exe /c，其它为 /bin/bash -c；bash 缺失时说明不可用
        if (AiSandboxRunnerShell.isWindows()) {
            assertTrue(command[0].toLowerCase().endsWith("cmd.exe"), command[0]);
            assertEquals("/c", command[1]);
            assertEquals("cmd.exe", AiSandboxRunnerShell.getShellName());
            return;
        }
        assertArrayEquals(new String[]{"/bin/bash", "-c"}, command);
        assertEquals("bash", AiSandboxRunnerShell.getShellName());
        assertEquals(Files.isExecutable(Paths.get("/bin/bash")) ? null : "宿主机缺少 /bin/bash，Runner 需要 bash",
                AiSandboxRunnerShell.getUnavailableReason());
    }

    @Test
    public void testBuildEnvironment() {
        boolean windows = AiSandboxRunnerShell.isWindows();

        // 调用
        Map<String, String> env = AiSandboxRunnerShell.buildEnvironment(tempDir);
        // 断言：只保留白名单内的变量，不继承 JAVA_HOME、密钥等其它变量
        List<String> allowed = windows
                ? Arrays.asList("PATH", "PATHEXT", "SystemRoot", "SystemDrive", "WINDIR", "ComSpec", "TEMP", "TMP")
                : Arrays.asList("PATH", "LANG", "LC_ALL", "TZ", "HOME");
        assertTrue(allowed.containsAll(env.keySet()), env.keySet().toString());
        // 断言：当前进程有的变量都按名称取到，取值一致（Windows 按名称不区分大小写）
        assertEquals(System.getenv("PATH") != null, env.containsKey("PATH"));
        for (Map.Entry<String, String> entry : env.entrySet()) {
            if (!windows && Arrays.asList("HOME", "LANG").contains(entry.getKey())) {
                continue;
            }
            assertEquals(System.getenv(entry.getKey()), entry.getValue(), entry.getKey());
        }
        // 断言：类 Unix 系统的 HOME 指向会话工作目录，LANG 缺省为 C.UTF-8
        if (!windows) {
            assertEquals(tempDir.toString(), env.get("HOME"));
            assertEquals(ObjUtil.defaultIfNull(System.getenv("LANG"), "C.UTF-8"), env.get("LANG"));
        }
    }

}
