package cn.iocoder.yudao.module.ai.tool.sandbox;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.ai.framework.ai.core.sandbox.AiExecBackend;
import cn.iocoder.yudao.module.ai.framework.ai.core.sandbox.AiExecHandle;
import cn.iocoder.yudao.module.ai.framework.ai.core.sandbox.AiExecResult;
import cn.iocoder.yudao.module.ai.framework.ai.core.sandbox.AiExecSpec;
import cn.iocoder.yudao.module.ai.tool.AiAgentTool;
import com.google.common.collect.ImmutableMap;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.PatternSyntaxException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * {@link AiSandboxShellToolCallback} 的单元测试：Bash 的前台、后台执行与结果格式，BashOutput、KillShell 对后台命令的读取与结束
 *
 * @author 芋道源码
 */
public class AiSandboxShellToolCallbackTest {

    private AiExecBackend execBackend;
    private Map<String, AiAgentTool> tools;

    @BeforeEach
    public void setUp() {
        execBackend = mock(AiExecBackend.class);
        tools = new LinkedHashMap<>();
        for (AiAgentTool tool : AiSandboxShellToolCallback.build(execBackend)) {
            tools.put(tool.getToolDefinition().name(), tool);
        }
    }

    @Test
    public void testBuild() {
        // 断言：按 Bash、BashOutput、KillShell 的顺序构建
        assertEquals("[Bash, BashOutput, KillShell]", tools.keySet().toString());
        // 断言：参数结构是合法 JSON，Bash 的必填参数是 command
        Map<String, Object> schema = JsonUtils.parseMap(tools.get("Bash").getToolDefinition().inputSchema());
        assertEquals("[command]", String.valueOf(schema.get("required")));
        assertNotNull(JsonUtils.parseMap(tools.get("BashOutput").getToolDefinition().inputSchema()));
        assertNotNull(JsonUtils.parseMap(tools.get("KillShell").getToolDefinition().inputSchema()));
    }

    @Test
    public void testBash_foreground() {
        when(execBackend.run(any())).thenReturn(AiExecResult.completed(0, "hello\n", ""),
                AiExecResult.completed(2, "out", "bad\n"), AiExecResult.completed(0, "", ""),
                AiExecResult.timedOut("partial\n", ""), AiExecResult.launchFailed("no shell"),
                AiExecResult.completed(0, StrUtil.repeat("x", 40_000), ""));

        // 调用：成功时只返回输出；默认超时 2 分钟
        assertEquals("hello\n", call("Bash", ImmutableMap.of("command", "echo hello")));
        ArgumentCaptor<AiExecSpec> spec = ArgumentCaptor.forClass(AiExecSpec.class);
        verify(execBackend).run(spec.capture());
        assertEquals("echo hello", spec.getValue().command());
        assertEquals(AiExecSpec.DEFAULT_TIMEOUT_MILLIS, spec.getValue().timeoutMillis());
        // 调用：标准错误、非 0 退出码单独标出
        assertEquals("out\nSTDERR:\nbad\nExit code: 2", call("Bash", ImmutableMap.of("command", "false", "timeout", 5000)));
        // 调用：没有输出
        assertEquals("（命令执行完成，没有输出）", call("Bash", ImmutableMap.of("command", "true")));
        // 调用：超时带上已有的输出；启动失败
        assertEquals("Error: 命令执行超过 120000 毫秒，已结束\npartial\n", call("Bash", ImmutableMap.of("command", "sleep 999")));
        assertEquals("Error: 命令启动失败：no shell", call("Bash", ImmutableMap.of("command", "x")));
        // 调用：输出过长时截断
        String truncated = call("Bash", ImmutableMap.of("command", "yes"));
        // 断言
        assertTrue(truncated.endsWith("...（输出过长，已截断）"), truncated.substring(truncated.length() - 30));
        assertTrue(truncated.length() < 30_100);
    }

    @Test
    public void testBash_invalidInput() {
        assertEquals("Error: 参数格式不正确", tools.get("Bash").call("not-json"));
        assertEquals("Error: command 不能为空", call("Bash", ImmutableMap.of("command", " ")));
        verifyNoInteractions(execBackend);
    }

    @Test
    public void testBackground() {
        AiExecHandle handle = mock(AiExecHandle.class);
        when(handle.id()).thenReturn("abc12345");
        when(execBackend.start(any())).thenReturn(handle);

        // 调用：后台启动，返回编号
        String started = call("Bash", ImmutableMap.of("command", "sleep 100", "runInBackground", true));
        // 断言
        assertTrue(started.startsWith("bash_id: abc12345\n"), started);
        verify(execBackend, never()).run(any());

        // 调用：读取新增的输出；运行中不带退出码
        when(handle.isAlive()).thenReturn(true);
        when(handle.newOutput("ok")).thenReturn("ok 1\n");
        assertEquals("Shell ID: abc12345\nStatus: Running\n\nNew output:\nok 1\n",
                call("BashOutput", ImmutableMap.of("bash_id", "abc12345", "filter", "ok")));
        // 调用：filter 不是合法的正则
        when(handle.newOutput("[")).thenThrow(new PatternSyntaxException("Unclosed character class", "[", 0));
        // 断言
        assertTrue(call("BashOutput", ImmutableMap.of("bash_id", "abc12345", "filter", "[")).startsWith("Error: filter 不是合法的正则表达式"));

        // 调用：结束后带退出码，没有新输出
        when(handle.isAlive()).thenReturn(false);
        when(handle.exitCode()).thenReturn(1);
        when(handle.newOutput(null)).thenReturn("");
        assertEquals("Shell ID: abc12345\nStatus: Completed\nExit code: 1\n\n上次读取之后没有新的输出",
                call("BashOutput", ImmutableMap.of("bash_id", "abc12345")));
        // 调用：编号不存在
        assertEquals("Error: 找不到后台命令：none", call("BashOutput", ImmutableMap.of("bash_id", "none")));
        assertEquals("Error: 找不到后台命令：none", call("KillShell", ImmutableMap.of("bash_id", "none")));
    }

    @Test
    public void testKillShell() {
        AiExecHandle handle = mock(AiExecHandle.class);
        when(handle.id()).thenReturn("abc12345");
        when(handle.isAlive()).thenReturn(true);
        when(execBackend.start(any())).thenReturn(handle);
        call("Bash", ImmutableMap.of("command", "sleep 100", "runInBackground", true));

        // 调用：结束后从后台命令表移除
        assertEquals("已结束后台命令 abc12345", call("KillShell", ImmutableMap.of("bash_id", "abc12345")));
        verify(handle).kill();
        assertEquals("Error: 找不到后台命令：abc12345", call("KillShell", ImmutableMap.of("bash_id", "abc12345")));
        // 调用：启动失败
        when(execBackend.start(any())).thenThrow(new IllegalStateException("命令启动失败：no shell"));
        // 断言
        assertEquals("Error: 命令启动失败：命令启动失败：no shell", call("Bash", ImmutableMap.of("command", "x", "runInBackground", true)));
    }

    private String call(String name, Map<String, Object> args) {
        return tools.get(name).call(JsonUtils.toJsonString(args));
    }

}
