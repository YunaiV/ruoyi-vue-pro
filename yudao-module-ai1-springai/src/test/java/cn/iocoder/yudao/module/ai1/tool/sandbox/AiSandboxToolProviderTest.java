package cn.iocoder.yudao.module.ai1.tool.sandbox;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.ai1.dal.dataobject.sandbox.AiSandboxConfigDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.skill.AiSkillDO;
import cn.iocoder.yudao.module.ai1.enums.sandbox.AiSandboxBackendTypeEnum;
import cn.iocoder.yudao.module.ai1.service.sandbox.AiSandboxConfigService;
import cn.iocoder.yudao.module.ai1.service.sandbox.AiSandboxInstanceService;
import cn.iocoder.yudao.module.ai1.service.sandbox.bo.AiSandboxRuntimeBO;
import cn.iocoder.yudao.module.ai1.service.sandbox.bo.AiSandboxSkillSnapshotBO;
import cn.iocoder.yudao.module.ai1.service.sandbox.docker.AiSandboxDockerClient;
import cn.iocoder.yudao.module.ai1.service.sandbox.runner.AiSandboxRunnerShell;
import cn.iocoder.yudao.module.ai1.tool.AiToolContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.springaicommunity.agent.common.exec.ExecBackend;
import org.springaicommunity.agent.common.exec.ExecHandle;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * {@link AiSandboxToolProvider}、{@link AiSandboxToolCallback}、{@link AiSandboxDockerFileToolCallback} 的单元测试：
 * 覆盖 Docker 与 Runner 的工具集合、Docker 文件工具在容器内执行（不在宿主 JVM 中访问挂载目录）、读写范围、
 * 技能清单提示词、后台命令登记、结果中的宿主路径替换，以及每次调用前的权限复核
 *
 * @author 芋道源码
 */
public class AiSandboxToolProviderTest {

    private static final Long TENANT_ID = 1L;
    private static final Long USER_ID = 100L;
    private static final Long CONFIG_ID = 10L;

    private static final Set<String> TOOL_NAMES = Set.of("Bash", "BashOutput", "KillShell", "Read", "Write", "Edit");

    @TempDir
    Path tempDir;

    private AiSandboxToolProvider provider;
    private AiSandboxConfigService sandboxConfigService;
    private AiSandboxInstanceService sandboxInstanceService;
    private AiSandboxDockerClient dockerClient;
    private Path workspace;
    private AiToolContext context;

    @BeforeEach
    public void setUp() throws Exception {
        sandboxConfigService = mock(AiSandboxConfigService.class);
        when(sandboxConfigService.getSandboxConfig(anyLong())).thenReturn(new AiSandboxConfigDO().setId(CONFIG_ID));
        when(sandboxConfigService.getSandboxConfigUnusableReason(any(), any())).thenReturn(null);
        dockerClient = mock(AiSandboxDockerClient.class);
        sandboxInstanceService = mock(AiSandboxInstanceService.class);
        provider = new AiSandboxToolProvider();
        ReflectionTestUtils.setField(provider, "sandboxConfigService", sandboxConfigService);
        ReflectionTestUtils.setField(provider, "sandboxInstanceService", sandboxInstanceService);
        ReflectionTestUtils.setField(provider, "dockerClient", dockerClient);
        workspace = Files.createDirectories(tempDir.resolve("root/1/12"));
        context = buildContext(AiSandboxRuntimeBO.builder().tenantId(TENANT_ID).userId(USER_ID).sandboxConfigId(CONFIG_ID)
                .backendType(AiSandboxBackendTypeEnum.DOCKER.getType()).instanceId(12L)
                .containerId("cid-1").workspacePath(workspace).sessionWorkspacePath(workspace).sessionId(34L)
                .containerWorkingDirectory("/workspace").build());
    }

    @Test
    public void testGetToolCallbacks_withoutSandbox() {
        AiToolContext noSandbox = AiToolContext.builder().tenantId(TENANT_ID).userId(USER_ID).build();
        assertTrue(provider.getToolCallbacks(noSandbox).isEmpty());
        assertNull(provider.getSystemPrompt(noSandbox, List.of()));
    }

    // ========== Docker ==========

    @Test
    public void testGetToolCallbacks_docker() {
        List<ToolCallback> callbacks = provider.getToolCallbacks(context);

        // 断言：Shell 与容器内的文件工具，均经过包装；没有 Glob、Grep 等宿主侧遍历工具
        assertEquals(TOOL_NAMES, convertSet(callbacks, callback -> callback.getToolDefinition().name()));
        assertTrue(callbacks.stream().allMatch(callback -> callback instanceof AiSandboxToolCallback));
        assertEquals("执行命令", context.getToolTitles().get("Bash"));
        assertEquals("读取文件", context.getToolTitles().get("Read"));
        assertEquals("写入文件", context.getToolTitles().get("Write"));
        // 断言：提示词只暴露 /workspace，介绍 Read、Write，没有技能时不列技能
        String prompt = provider.getSystemPrompt(context, callbacks);
        assertTrue(prompt.contains("/workspace"), prompt);
        assertTrue(prompt.contains("Read") && prompt.contains("Write"), prompt);
        assertFalse(prompt.contains(workspace.toString()), prompt);
        assertFalse(prompt.contains("可用技能"), prompt);
    }

    @Test
    public void testDockerRead_executedInContainer() throws Exception {
        // 准备参数：宿主上工作目录之外的 canary，以及工作目录内指向它的符号链接（容器内的 ln -s 可以做到）
        Path canary = Files.writeString(tempDir.resolve("canary.txt"), "ai1-canary-" + System.nanoTime(), StandardCharsets.UTF_8);
        Files.createSymbolicLink(workspace.resolve("leak.txt"), canary);
        // mock 方法：容器内解析后不在允许的目录（退出码 4）
        when(dockerClient.exec(anyString(), anyString(), any(), any(), anyInt(), anyLong()))
                .thenReturn(new AiSandboxDockerClient.ExecBytesResult(4, new byte[0], false, "", false));

        // 调用：读取经 docker exec 在容器内完成，路径只作为位置参数
        String result = getTools().get("Read").call(JsonUtils.toJsonString(Map.of("file_path", "leak.txt")));
        assertTrue(result.startsWith("Error: 路径解析符号链接后不在允许的目录内"), result);
        assertFalse(result.contains("ai1-canary-"), result);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<String>> command = ArgumentCaptor.forClass(List.class);
        verify(dockerClient).exec(eq("cid-1"), eq("/workspace"), command.capture(), isNull(), anyInt(), anyLong());
        assertEquals(List.of("/bin/sh", "-c", AiSandboxDockerFileToolCallback.READ_SCRIPT, "read", "/workspace/leak.txt"),
                command.getValue().subList(0, 5));
        assertEquals("/workspace", command.getValue().get(6));
        // 调用：越过工作目录的路径在容器外就拒绝，不执行
        clearInvocations(dockerClient);
        String outside = getTools().get("Read").call(JsonUtils.toJsonString(Map.of("file_path", "../../etc/passwd")));
        assertTrue(outside.startsWith("Error: 只能读取本会话工作目录"), outside);
        verifyNoInteractions(dockerClient);
        // 断言：canary 未被修改
        assertTrue(Files.readString(canary, StandardCharsets.UTF_8).startsWith("ai1-canary-"));
    }

    @Test
    public void testDockerRead_formatAndBinary() {
        when(dockerClient.exec(anyString(), anyString(), any(), any(), anyInt(), anyLong()))
                .thenReturn(new AiSandboxDockerClient.ExecBytesResult(0, "第一行\r\nsecond\nthird\n".getBytes(StandardCharsets.UTF_8), false, "", false))
                .thenReturn(new AiSandboxDockerClient.ExecBytesResult(0, new byte[]{'a', 0, 'b'}, false, "", false));

        // 调用：cat -n 格式，按 offset、limit 截取
        String result = getTools().get("Read").call(JsonUtils.toJsonString(Map.of("file_path", "/workspace/a.txt", "offset", 2, "limit", 1)));
        assertTrue(result.startsWith("     2\tsecond\n"), result);
        assertTrue(result.contains("已显示第 2-2 行"), result);
        // 调用：二进制文件不读取
        String binary = getTools().get("Read").call(JsonUtils.toJsonString(Map.of("file_path", "b.bin")));
        assertTrue(binary.contains("不是 UTF-8 文本"), binary);
    }

    @Test
    public void testDockerWrite_contentViaStdin() {
        when(dockerClient.exec(anyString(), anyString(), any(), any(), anyInt(), anyLong()))
                .thenReturn(new AiSandboxDockerClient.ExecBytesResult(0, new byte[0], false, "", false));
        String content = "x'; rm -rf / #\n$(id)\n中文";

        // 调用：内容只经标准输入传入，路径作为位置参数，不拼进命令文本
        String result = getTools().get("Write").call(JsonUtils.toJsonString(Map.of("file_path", "out/a.sh", "content", content)));
        assertTrue(result.startsWith("已写入 /workspace/out/a.sh"), result);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<String>> command = ArgumentCaptor.forClass(List.class);
        ArgumentCaptor<byte[]> stdin = ArgumentCaptor.forClass(byte[].class);
        verify(dockerClient).exec(eq("cid-1"), eq("/workspace"), command.capture(), stdin.capture(), anyInt(), anyLong());
        assertEquals(List.of("/bin/sh", "-c", AiSandboxDockerFileToolCallback.WRITE_SCRIPT, "write", "/workspace/out/a.sh", "/workspace"),
                command.getValue());
        assertEquals(content, new String(stdin.getValue(), StandardCharsets.UTF_8));
        // 调用：技能目录只读、工作目录外拒绝，不执行
        clearInvocations(dockerClient);
        assertTrue(getTools().get("Write").call(JsonUtils.toJsonString(Map.of("file_path", "/skills/34/x/a.txt", "content", "x")))
                .startsWith("Error: 只能写入本会话工作目录"));
        verifyNoInteractions(dockerClient);
    }

    @Test
    public void testDockerEdit() {
        AiSandboxDockerClient.ExecBytesResult file = new AiSandboxDockerClient.ExecBytesResult(0,
                "a=1\nb=1\n".getBytes(StandardCharsets.UTF_8), false, "", false);
        when(dockerClient.exec(anyString(), anyString(), any(), any(), anyInt(), anyLong()))
                .thenReturn(file, file, new AiSandboxDockerClient.ExecBytesResult(0, new byte[0], false, "", false));

        // 调用：多处匹配时要求 replace_all
        assertTrue(getTools().get("Edit").call(JsonUtils.toJsonString(Map.of("file_path", "c.txt", "old_string", "=1", "new_string", "=2")))
                .contains("出现 2 次"));
        // 调用：唯一匹配时替换并写回
        String result = getTools().get("Edit").call(JsonUtils.toJsonString(Map.of("file_path", "c.txt", "old_string", "b=1", "new_string", "b=2")));
        assertTrue(result.startsWith("已编辑 /workspace/c.txt"), result);
        ArgumentCaptor<byte[]> stdin = ArgumentCaptor.forClass(byte[].class);
        verify(dockerClient, times(3)).exec(anyString(), anyString(), any(), stdin.capture(), anyInt(), anyLong());
        assertEquals("a=1\nb=2\n", new String(stdin.getAllValues().get(2), StandardCharsets.UTF_8));
    }

    @Test
    public void testDockerSkillsPrompt() {
        AiSandboxRuntimeBO sandbox = context.getSandbox();
        sandbox.setSkillSnapshot(AiSandboxSkillSnapshotBO.builder().hostPath(tempDir.resolve("skills/12/34/abc"))
                .path("/skills/34/abc").skills(List.of(new AiSkillDO().setId(1L).setName("demo")))
                .descriptions(Map.of(1L, "演示技能")).build());
        List<ToolCallback> callbacks = provider.getToolCallbacks(context);

        // 断言：技能清单指向容器内的只读快照，用 Read、Bash，不再提 read_skill，不暴露宿主路径
        String prompt = provider.getSystemPrompt(context, callbacks);
        assertTrue(prompt.contains("/skills/34/abc"), prompt);
        assertTrue(prompt.contains("- demo：演示技能"), prompt);
        assertFalse(prompt.contains("read_skill"), prompt);
        assertFalse(prompt.contains(tempDir.toString()), prompt);
        // 断言：Read 允许快照目录
        when(dockerClient.exec(anyString(), anyString(), any(), any(), anyInt(), anyLong()))
                .thenReturn(new AiSandboxDockerClient.ExecBytesResult(0, "skill".getBytes(StandardCharsets.UTF_8), false, "", false));
        String result = convertMap(callbacks, callback -> callback.getToolDefinition().name()).get("Read")
                .call(JsonUtils.toJsonString(Map.of("file_path", "/skills/34/abc/demo/SKILL.md")));
        assertTrue(result.contains("skill"), result);
        // 断言：同步失败时说明本轮没有技能
        sandbox.setSkillSnapshot(null).setSkillError("技能同步失败，本轮暂不提供技能");
        assertTrue(provider.getSystemPrompt(context, callbacks).contains("技能同步失败，本轮暂不提供技能"));
    }

    @Test
    public void testSharedPrompt() throws Exception {
        Path mount = Files.createDirectories(tempDir.resolve("root/1/shared/12"));
        Path sessionDir = Files.createDirectories(mount.resolve("34"));
        AiSandboxRuntimeBO sandbox = AiSandboxRuntimeBO.builder().tenantId(TENANT_ID).userId(USER_ID).sandboxConfigId(CONFIG_ID)
                .backendType(AiSandboxBackendTypeEnum.DOCKER.getType())
                .instanceId(12L).containerId("cid-1").shared(true).sessionId(34L).workspacePath(mount)
                .sessionWorkspacePath(sessionDir).containerWorkingDirectory("/workspace/34").build();
        AiToolContext sharedContext = buildContext(sandbox);
        List<ToolCallback> callbacks = provider.getToolCallbacks(sharedContext);

        // 断言：同样的工具集合
        assertEquals(TOOL_NAMES, convertSet(callbacks, callback -> callback.getToolDefinition().name()));
        // 断言：提示词说明工作目录与共用容器，不宣称会话间隔离
        String prompt = provider.getSystemPrompt(sharedContext, callbacks);
        assertTrue(prompt.contains("/workspace/34"), prompt);
        assertTrue(prompt.contains("共用"), prompt);
        assertFalse(prompt.contains("其它会话看不到"), prompt);
        assertFalse(prompt.contains(mount.toString()), prompt);
        // 断言：Write 只允许本会话的子目录
        assertTrue(convertMap(callbacks, callback -> callback.getToolDefinition().name()).get("Write")
                .call(JsonUtils.toJsonString(Map.of("file_path", "/workspace/35/a.txt", "content", "x"))).startsWith("Error:"));
        verifyNoInteractions(dockerClient);
    }

    @Test
    public void testDockerFileHelpers() {
        // 路径规范化：相对路径按工作目录解析，.. 不越过根；拒绝控制字符
        assertEquals("/workspace/a/b.txt", AiSandboxDockerFileToolCallback.normalizePath("a/./c/../b.txt", "/workspace"));
        assertEquals("/etc/passwd", AiSandboxDockerFileToolCallback.normalizePath("../../../etc/passwd", "/workspace"));
        assertNull(AiSandboxDockerFileToolCallback.normalizePath("a\nb", "/workspace"));
        assertNull(AiSandboxDockerFileToolCallback.normalizePath(" ", "/workspace"));
        // 范围：按路径边界判断
        assertTrue(AiSandboxDockerFileToolCallback.isUnder("/workspace/34/a", "/workspace/34"));
        assertFalse(AiSandboxDockerFileToolCallback.isUnder("/workspace/345/a", "/workspace/34"));
        // 解码：截断在多字节字符中间时丢弃残缺部分；非 UTF-8 返回空
        byte[] bytes = "中文".getBytes(StandardCharsets.UTF_8);
        assertEquals("中", AiSandboxDockerFileToolCallback.decodeText(java.util.Arrays.copyOf(bytes, 4), true));
        assertNull(AiSandboxDockerFileToolCallback.decodeText(java.util.Arrays.copyOf(bytes, 4), false));
        assertNull(AiSandboxDockerFileToolCallback.decodeText(new byte[]{(byte) 0xff, 'a'}, false));
    }

    // ========== Runner ==========

    @Test
    public void testRunner_tools() throws Exception {
        Path sessionDir = Files.createDirectories(tempDir.resolve("root/1/56"));
        Path snapshot = Files.createDirectories(tempDir.resolve("root/1/skills/56/56/abc/demo/scripts"));
        // 技能脚本按宿主机系统：Windows 为 cmd.exe 的 .cmd，其它为 sh 脚本
        boolean windows = AiSandboxRunnerShell.isWindows();
        Path script = Files.writeString(snapshot.resolve(windows ? "run.cmd" : "run.sh"),
                windows ? "@echo skill-ok" : "echo skill-ok", StandardCharsets.UTF_8);
        Path skillRoot = snapshot.getParent().getParent();
        Path outside = Files.writeString(tempDir.resolve("outside.txt"), "outside", StandardCharsets.UTF_8);
        AiSandboxRuntimeBO sandbox = AiSandboxRuntimeBO.builder().tenantId(TENANT_ID).userId(USER_ID).sandboxConfigId(CONFIG_ID)
                .backendType(AiSandboxBackendTypeEnum.RUNNER.getType()).instanceId(56L).sessionId(56L)
                .workspacePath(sessionDir).sessionWorkspacePath(sessionDir).containerWorkingDirectory(sessionDir.toString())
                .skillSnapshot(AiSandboxSkillSnapshotBO.builder().hostPath(skillRoot).path(skillRoot.toString())
                        .skills(List.of(new AiSkillDO().setId(1L).setName("demo"))).descriptions(Map.of()).build())
                .build();
        AiToolContext runnerContext = buildContext(sandbox);
        List<ToolCallback> callbacks = provider.getToolCallbacks(runnerContext);
        Map<String, ToolCallback> tools = convertMap(callbacks, callback -> callback.getToolDefinition().name());

        // 断言：同样的工具名，不访问 Docker
        assertEquals(TOOL_NAMES, tools.keySet());

        // 调用：Bash 在宿主机的会话目录执行（输出当前目录），运行技能脚本，产物写到会话目录。
        // Windows 用 cmd.exe 原生命令，按相对会话目录的路径调用，避免路径含空格时的引号转义
        String bash = tools.get("Bash").call(JsonUtils.toJsonString(Map.of("command", windows
                ? "cd && call " + sessionDir.relativize(script) + " > out.txt"
                : "pwd && sh " + script + " > out.txt")));
        assertTrue(bash.contains(sessionDir.toRealPath().toString()) || bash.contains(sessionDir.toString()), bash);
        // 调用：Read 可读产物与技能快照
        assertTrue(tools.get("Read").call(JsonUtils.toJsonString(Map.of("filePath", sessionDir.resolve("out.txt").toString())))
                .contains("skill-ok"));
        assertTrue(tools.get("Read").call(JsonUtils.toJsonString(Map.of("filePath", script.toString())))
                .contains("echo skill-ok"));
        // 调用：Read 不能读会话目录与快照之外的文件
        assertFalse(tools.get("Read").call(JsonUtils.toJsonString(Map.of("filePath", outside.toString()))).contains("outside\n"));
        // 调用：Write 写入会话目录；不能写入技能快照
        tools.get("Write").call(JsonUtils.toJsonString(Map.of("filePath", sessionDir.resolve("w.txt").toString(), "content", "中文")));
        assertEquals("中文", Files.readString(sessionDir.resolve("w.txt"), StandardCharsets.UTF_8));
        tools.get("Write").call(JsonUtils.toJsonString(Map.of("filePath", skillRoot.resolve("demo/x.txt").toString(), "content", "x")));
        assertFalse(Files.exists(skillRoot.resolve("demo/x.txt")));
        // 断言：提示词说明宿主机与 Shell，结果不替换宿主路径
        String prompt = provider.getSystemPrompt(runnerContext, callbacks);
        assertTrue(prompt.contains(sessionDir.toString()) && prompt.contains(AiSandboxRunnerShell.getShellName()), prompt);
        assertTrue(prompt.contains(skillRoot.toString()), prompt);
        assertEquals(sessionDir + "/a", ((AiSandboxToolCallback) tools.get("Bash")).toContainerPaths(sessionDir + "/a"));
        verifyNoInteractions(dockerClient);
    }

    // ========== 公共 ==========

    @Test
    public void testTrackingExecBackend() {
        ExecBackend delegate = mock(ExecBackend.class);
        ExecHandle handle = mock(ExecHandle.class);
        when(delegate.start(any())).thenReturn(handle);
        List<ExecHandle> handles = new ArrayList<>();
        AiSandboxTrackingExecBackend backend = new AiSandboxTrackingExecBackend(delegate, handles);

        // 调用：前台命令不登记，后台命令登记句柄
        backend.run(null);
        assertTrue(handles.isEmpty());
        assertSame(handle, backend.start(null));
        assertEquals(List.of(handle), handles);
    }

    @Test
    public void testCall_recheckEveryCall() {
        Map<String, ToolCallback> tools = getTools();
        // mock 方法：管理员撤销授权
        when(sandboxConfigService.getSandboxConfigUnusableReason(any(), eq(USER_ID))).thenReturn("无权使用沙箱配置");

        // 调用：下一次调用即失效，不执行库工具，也不进入容器读写文件
        String result = tools.get("Bash").call(JsonUtils.toJsonString(Map.of("command", "echo hello")));
        assertTrue(result.startsWith("Error: 沙箱当前不可用（无权使用沙箱配置）"), result);
        assertTrue(tools.get("Read").call(JsonUtils.toJsonString(Map.of("file_path", "a.txt"))).startsWith("Error: 沙箱当前不可用"));
        verifyNoInteractions(dockerClient);
        // 断言：没有实际执行，不刷新活跃时间
        verifyNoInteractions(sandboxInstanceService);
    }

    @Test
    public void testCall_updateActiveTimeAfterEveryCall() {
        AiSandboxRuntimeBO sandbox = context.getSandbox();
        ToolCallback delegate = mock(ToolCallback.class);
        when(delegate.getToolDefinition()).thenReturn(ToolDefinition.builder().name("Bash").description("").inputSchema("{}").build());
        AiSandboxToolCallback callback = new AiSandboxToolCallback(delegate, sandbox, sandboxConfigService, sandboxInstanceService);

        // 调用：执行完成后刷新
        when(delegate.call(anyString())).thenReturn("ok");
        assertEquals("ok", callback.call("{}"));
        verify(sandboxInstanceService).updateSandboxActiveTime(same(sandbox));
        // 调用：刷新失败不影响工具结果
        doThrow(new IllegalStateException("db error")).when(sandboxInstanceService).updateSandboxActiveTime(any());
        assertEquals("ok", callback.call("{}"));
        // 调用：工具抛出异常时同样刷新，且抛出的是工具的异常，不被刷新失败覆盖
        when(delegate.call(anyString())).thenThrow(new IllegalArgumentException("tool error"));
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, () -> callback.call("{}"));
        assertEquals("tool error", ex.getMessage());
        verify(sandboxInstanceService, times(3)).updateSandboxActiveTime(same(sandbox));
    }

    @Test
    public void testToContainerPaths() {
        AiSandboxToolCallback callback = (AiSandboxToolCallback) getTools().get("Bash");
        String host = workspace.toAbsolutePath().normalize().toString();

        // 结果：宿主目录换回 /workspace，按路径边界，不误伤相邻实例的目录
        assertEquals("/workspace/a.txt\n/workspace", callback.toContainerPaths(host + "/a.txt\n" + host));
        assertEquals(host + "3/a.txt", callback.toContainerPaths(host + "3/a.txt"));
    }

    private Map<String, ToolCallback> getTools() {
        return convertMap(provider.getToolCallbacks(context), callback -> callback.getToolDefinition().name());
    }

    private static AiToolContext buildContext(AiSandboxRuntimeBO sandbox) {
        return AiToolContext.builder().tenantId(TENANT_ID).userId(USER_ID).sandbox(sandbox).build();
    }

}
