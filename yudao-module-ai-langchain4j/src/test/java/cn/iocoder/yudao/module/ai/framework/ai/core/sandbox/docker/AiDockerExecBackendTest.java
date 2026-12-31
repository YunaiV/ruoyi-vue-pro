package cn.iocoder.yudao.module.ai.framework.ai.core.sandbox.docker;

import cn.hutool.core.io.FileUtil;
import cn.hutool.core.map.MapUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.ai.framework.ai.core.sandbox.AiExecHandle;
import cn.iocoder.yudao.module.ai.framework.ai.core.sandbox.AiExecResult;
import cn.iocoder.yudao.module.ai.framework.ai.core.sandbox.AiExecSpec;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Collections;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link AiDockerExecBackend} 的单元测试：用一个只支持 exec 的假 docker 脚本，把「容器内」的命令放到本机执行，
 * 校验 docker exec 的参数、当前目录、环境变量、退出码，超时、主动结束时「容器内」的命令不再继续，以及不在 /tmp 留下文件
 *
 * @author 芋道源码
 */
@DisabledOnOs(OS.WINDOWS)
public class AiDockerExecBackendTest {

    /**
     * 假 docker：exec [-w 目录] [-e 变量]... 容器编号 命令...；参数记录到 args.log。
     * 同目录存在 delay 文件时，执行命令（非结束脚本）的请求不启动命令，只把包装脚本的参数按 NUL 分隔记录到 late.args，
     * 由测试在结束之后手工启动，模拟结束时命令尚未启动、之后才迟到启动
     */
    private static final String FAKE_DOCKER = String.join("\n",
            "#!/bin/sh",
            "dir=$(dirname \"$0\")",
            "echo \"$*\" >> \"$dir/args.log\"",
            "[ \"$1\" = exec ] || exit 64",
            "shift",
            "while [ $# -gt 0 ]; do",
            "  case \"$1\" in",
            "    -w) cd \"$2\" || exit 65; shift 2;;",
            "    -e) export \"$2\"; shift 2;;",
            "    *) break;;",
            "  esac",
            "done",
            "shift",
            "if [ -e \"$dir/delay\" ] && [ \"$4\" = exec ]; then",
            "  printf '%s\\0' \"$@\" > \"$dir/late.args\"",
            "  exec sleep 30",
            "fi",
            "exec \"$@\"",
            "");
    /**
     * 命令中执行编号的格式
     */
    private static final Pattern EXEC_ID_PATTERN = Pattern.compile("AI1_EXEC_ID=([0-9a-f]{32})");

    @TempDir
    Path tempDir;

    private Path workingDirectory;
    private AiDockerExecBackend backend;

    @BeforeEach
    public void setUp() throws Exception {
        File docker = FileUtil.writeUtf8String(FAKE_DOCKER, tempDir.resolve("docker").toFile());
        assertTrue(docker.setExecutable(true));
        workingDirectory = Files.createDirectory(tempDir.resolve("work"));
        backend = new AiDockerExecBackend(docker.getPath(), "cid-1", workingDirectory.toString());
    }

    @Test
    public void testRun() throws Exception {
        // 调用：当前目录、单次命令的环境变量传入「容器」，标准输出、标准错误、退出码原样返回
        AiExecResult result = backend.run(new AiExecSpec("pwd -P; echo \"$DEMO\"; echo err >&2; exit 3", 10_000,
                MapUtil.builder("DEMO", "a b").put("AI1_EXEC_ID", "fake").build()));
        assertEquals(AiExecResult.Status.COMPLETED, result.status());
        assertEquals(3, result.exitCode());
        assertEquals(workingDirectory.toRealPath() + "\na b\n", result.stdout());
        assertEquals("err\n", result.stderr());
        // 断言：docker exec 的参数，进程标记在单次命令的环境变量之后
        String args = FileUtil.readUtf8String(tempDir.resolve("args.log").toFile());
        String execId = getExecId(args);
        assertTrue(args.startsWith("exec -w " + workingDirectory + " -e "), args);
        assertTrue(args.contains(" -e AI1_EXEC_ID=" + execId + " cid-1 /bin/sh -c "), args);
        // 断言：正常结束不在 /tmp 留下文件，也没有调用结束脚本
        assertFalse(Files.exists(getKillMarkFile(execId)));
        assertEquals(1, StrUtil.count(args, '\n'));
    }

    @Test
    public void testRun_timeout() throws Exception {
        Path marker = tempDir.resolve("marker.txt");

        // 调用：超时后「容器内」的命令被结束，不会继续写入；超时留出假 docker 的启动余量，命令时长大于超时
        AiExecResult result = backend.run(new AiExecSpec("echo start; sleep 8; echo done > " + marker, 3_000, Collections.emptyMap()));
        assertEquals(AiExecResult.Status.TIMED_OUT, result.status());
        assertEquals("start\n", result.stdout());
        // 断言：按同一个进程标记调用了结束脚本
        String args = FileUtil.readUtf8String(tempDir.resolve("args.log").toFile());
        String execId = getExecId(args);
        assertTrue(args.contains("exec cid-1 /bin/sh -c "), args);
        assertTrue(args.trim().endsWith(" kill AI1_EXEC_ID=" + execId + " " + getKillMarkFile(execId)), args);
        Thread.sleep(6_000);
        assertFalse(Files.exists(marker));
        deleteKillMarkFile(execId);
    }

    @Test
    public void testRun_killedBeforeStart() throws Exception {
        Files.createFile(tempDir.resolve("delay"));
        Path marker = tempDir.resolve("marker.txt");

        // 调用：超时时「容器内」的命令尚未启动，结束脚本找不到进程，保留结束标记；超时留出假 docker 记录参数的余量
        AiExecResult result = backend.run(new AiExecSpec("echo done > " + marker, 3_000, Collections.emptyMap()));
        assertEquals(AiExecResult.Status.TIMED_OUT, result.status());
        String execId = getExecId(FileUtil.readUtf8String(tempDir.resolve("args.log").toFile()));
        Path killMarkFile = getKillMarkFile(execId);
        assertTrue(Files.exists(killMarkFile));
        // 调用：包装脚本迟到启动
        Path lateArgs = tempDir.resolve("late.args");
        assertTrue(Files.exists(lateArgs));
        Process process = new ProcessBuilder(FileUtil.readUtf8String(lateArgs.toFile()).split("\0")).start();
        assertTrue(process.waitFor(10, TimeUnit.SECONDS));
        // 断言：见到结束标记即退出，不执行命令，并删除结束标记
        assertEquals(143, process.exitValue());
        assertFalse(Files.exists(marker));
        assertFalse(Files.exists(killMarkFile));
    }

    @Test
    public void testStart() throws Exception {
        Path marker = tempDir.resolve("marker.txt");

        // 调用：后台启动，增量读取输出
        AiExecHandle handle = backend.start(new AiExecSpec("echo ready; sleep 5; echo done > " + marker, 60_000, Collections.emptyMap()));
        // 断言
        assertNotNull(handle.id());
        StringBuilder output = new StringBuilder();
        for (int i = 0; i < 100 && !output.toString().contains("ready"); i++) {
            Thread.sleep(100);
            output.append(handle.newOutput(null));
        }
        assertEquals("ready\n", output.toString());
        assertTrue(handle.isAlive());

        // 调用：主动结束，「容器内」的命令不再继续
        handle.kill();
        // 断言
        assertFalse(handle.isAlive());
        Thread.sleep(5_500);
        assertFalse(Files.exists(marker));
        deleteKillMarkFile(getExecId(FileUtil.readUtf8String(tempDir.resolve("args.log").toFile())));
    }

    @Test
    public void testStart_exitCode() throws Exception {
        // 调用：后台命令正常结束，退出码原样返回
        AiExecHandle handle = backend.start(new AiExecSpec("echo READY; exit 17", 10_000, Collections.emptyMap()));
        StringBuilder output = new StringBuilder();
        for (int i = 0; i < 100 && (handle.isAlive() || !output.toString().contains("READY")); i++) {
            Thread.sleep(100);
            output.append(handle.newOutput(null));
        }
        assertFalse(handle.isAlive());
        assertEquals(17, handle.exitCode());
        assertEquals("READY\n", output.toString());
        // 断言：正常结束不在 /tmp 留下文件
        String execId = getExecId(FileUtil.readUtf8String(tempDir.resolve("args.log").toFile()));
        assertFalse(Files.exists(getKillMarkFile(execId)));
    }

    private static String getExecId(String args) {
        Matcher matcher = EXEC_ID_PATTERN.matcher(args);
        assertTrue(matcher.find(), args);
        return matcher.group(1);
    }

    private static Path getKillMarkFile(String execId) {
        return Paths.get("/tmp/.ai-exec-" + execId + ".killed");
    }

    /**
     * 没有 /proc 的系统（例如说 macOS）上结束脚本找不到进程，会保留结束标记，测试结束时清理
     */
    private static void deleteKillMarkFile(String execId) throws Exception {
        Files.deleteIfExists(getKillMarkFile(execId));
    }

}
