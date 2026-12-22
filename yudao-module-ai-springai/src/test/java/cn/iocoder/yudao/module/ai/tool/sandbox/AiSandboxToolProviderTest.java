package cn.iocoder.yudao.module.ai.tool.sandbox;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.ai.dal.dataobject.sandbox.AiSandboxConfigDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.skill.AiSkillDO;
import cn.iocoder.yudao.module.ai.enums.sandbox.AiSandboxBackendTypeEnum;
import cn.iocoder.yudao.module.ai.service.sandbox.AiSandboxConfigService;
import cn.iocoder.yudao.module.ai.service.sandbox.AiSandboxInstanceService;
import cn.iocoder.yudao.module.ai.service.sandbox.bo.AiSandboxRuntimeBO;
import cn.iocoder.yudao.module.ai.service.sandbox.bo.AiSandboxSkillSnapshotBO;
import cn.iocoder.yudao.module.ai.service.sandbox.docker.AiSandboxDockerClient;
import cn.iocoder.yudao.module.ai.service.sandbox.runner.AiSandboxRunnerShell;
import cn.iocoder.yudao.module.ai.service.sandbox.runner.AiSandboxSshClient;
import cn.iocoder.yudao.module.ai.service.sandbox.runner.AiSandboxSshExecBackend;
import cn.iocoder.yudao.module.ai.tool.AiToolContext;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSet;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedConstruction;
import org.mockito.MockedStatic;
import org.springaicommunity.agent.common.exec.ExecBackend;
import org.springaicommunity.agent.common.exec.ExecHandle;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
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
 * 技能清单提示词、后台命令登记、结果中的宿主路径替换、工具开关与允许执行的命令，以及每次调用前的权限复核
 *
 * @author 芋道源码
 */
public class AiSandboxToolProviderTest {

    private static final Long TENANT_ID = 1L;
    private static final Long USER_ID = 100L;
    private static final Long CONFIG_ID = 10L;

    private static final Set<String> TOOL_NAMES = ImmutableSet.of("Bash", "BashOutput", "KillShell", "Read", "Write", "Edit");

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
                .containerWorkingDirectory("/workspace").shellEnabled(true).readEnabled(true).writeEnabled(true).build());
    }

    @Test
    public void testGetToolCallbacks_withoutSandbox() {
        AiToolContext noSandbox = AiToolContext.builder().tenantId(TENANT_ID).userId(USER_ID).build();
        assertTrue(provider.getToolCallbacks(noSandbox).isEmpty());
        assertNull(provider.getSystemPrompt(noSandbox, ImmutableList.of()));
    }

    @Test
    public void testGetToolCallbacks_docker() {
        // 调用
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
        Path canary = Files.write(tempDir.resolve("canary.txt"), ("ai-canary-" + System.nanoTime()).getBytes(StandardCharsets.UTF_8));
        Files.createSymbolicLink(workspace.resolve("leak.txt"), canary);
        // mock 方法：容器内解析后不在允许的目录（退出码 4）
        when(dockerClient.exec(anyString(), anyString(), any(), any(), anyInt(), anyLong()))
                .thenReturn(new AiSandboxDockerClient.ExecBytesResult(4, new byte[0], false, "", false));

        // 调用：读取经 docker exec 在容器内完成，路径只作为位置参数
        String result = getTools().get("Read").call(JsonUtils.toJsonString(ImmutableMap.of("file_path", "leak.txt")));
        assertTrue(result.startsWith("Error: 路径解析符号链接后不在允许的目录内"), result);
        assertFalse(result.contains("ai-canary-"), result);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<String>> command = ArgumentCaptor.forClass(List.class);
        verify(dockerClient).exec(eq("cid-1"), eq("/workspace"), command.capture(), isNull(), anyInt(), anyLong());
        assertEquals(ImmutableList.of("/bin/sh", "-c", AiSandboxDockerFileToolCallback.READ_SCRIPT, "read", "/workspace/leak.txt"),
                command.getValue().subList(0, 5));
        assertEquals("/workspace", command.getValue().get(6));
        // 调用：越过工作目录的路径在容器外就拒绝，不执行
        clearInvocations(dockerClient);
        String outside = getTools().get("Read").call(JsonUtils.toJsonString(ImmutableMap.of("file_path", "../../etc/passwd")));
        assertTrue(outside.startsWith("Error: 只能读取本会话工作目录"), outside);
        verifyNoInteractions(dockerClient);
        // 断言：canary 未被修改
        assertTrue(new String(Files.readAllBytes(canary), StandardCharsets.UTF_8).startsWith("ai-canary-"));
    }

    @Test
    public void testDockerRead_formatAndBinary() {
        when(dockerClient.exec(anyString(), anyString(), any(), any(), anyInt(), anyLong()))
                .thenReturn(new AiSandboxDockerClient.ExecBytesResult(0, "第一行\r\nsecond\nthird\n".getBytes(StandardCharsets.UTF_8), false, "", false))
                .thenReturn(new AiSandboxDockerClient.ExecBytesResult(0, new byte[]{'a', 0, 'b'}, false, "", false));

        // 调用：cat -n 格式，按 offset、limit 截取
        String result = getTools().get("Read").call(JsonUtils.toJsonString(ImmutableMap.of("file_path", "/workspace/a.txt", "offset", 2, "limit", 1)));
        // 断言
        assertTrue(result.startsWith("     2\tsecond\n"), result);
        assertTrue(result.contains("已显示第 2-2 行"), result);

        // 调用：二进制文件不读取
        String binary = getTools().get("Read").call(JsonUtils.toJsonString(ImmutableMap.of("file_path", "b.bin")));
        // 断言
        assertTrue(binary.contains("不是 UTF-8 文本"), binary);
    }

    @Test
    public void testDockerWrite_contentViaStdin() {
        when(dockerClient.exec(anyString(), anyString(), any(), any(), anyInt(), anyLong()))
                .thenReturn(new AiSandboxDockerClient.ExecBytesResult(0, new byte[0], false, "", false));
        String content = "x'; rm -rf / #\n$(id)\n中文";

        // 调用：内容只经标准输入传入，路径作为位置参数，不拼进命令文本
        String result = getTools().get("Write").call(JsonUtils.toJsonString(ImmutableMap.of("file_path", "out/a.sh", "content", content)));
        // 断言
        assertTrue(result.startsWith("已写入 /workspace/out/a.sh"), result);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<String>> command = ArgumentCaptor.forClass(List.class);
        ArgumentCaptor<byte[]> stdin = ArgumentCaptor.forClass(byte[].class);
        verify(dockerClient).exec(eq("cid-1"), eq("/workspace"), command.capture(), stdin.capture(), anyInt(), anyLong());
        assertEquals(ImmutableList.of("/bin/sh", "-c", AiSandboxDockerFileToolCallback.WRITE_SCRIPT, "write", "/workspace/out/a.sh", "/workspace"),
                command.getValue());
        assertEquals(content, new String(stdin.getValue(), StandardCharsets.UTF_8));

        // 调用：技能目录只读、工作目录外拒绝，不执行
        clearInvocations(dockerClient);
        // 断言
        assertTrue(getTools().get("Write").call(JsonUtils.toJsonString(ImmutableMap.of("file_path", "/skills/34/x/a.txt", "content", "x")))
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
        assertTrue(getTools().get("Edit").call(JsonUtils.toJsonString(ImmutableMap.of("file_path", "c.txt", "old_string", "=1", "new_string", "=2")))
                .contains("出现 2 次"));
        // 调用：唯一匹配时替换并写回
        String result = getTools().get("Edit").call(JsonUtils.toJsonString(ImmutableMap.of("file_path", "c.txt", "old_string", "b=1", "new_string", "b=2")));
        // 断言
        assertTrue(result.startsWith("已编辑 /workspace/c.txt"), result);
        ArgumentCaptor<byte[]> stdin = ArgumentCaptor.forClass(byte[].class);
        verify(dockerClient, times(3)).exec(anyString(), anyString(), any(), stdin.capture(), anyInt(), anyLong());
        assertEquals("a=1\nb=2\n", new String(stdin.getAllValues().get(2), StandardCharsets.UTF_8));
    }

    @Test
    public void testDockerSkillsPrompt() {
        AiSandboxRuntimeBO sandbox = context.getSandbox();
        sandbox.setSkillSnapshot(AiSandboxSkillSnapshotBO.builder().hostPath(tempDir.resolve("skills/12/34/abc"))
                .path("/skills/34/abc").skills(ImmutableList.of(new AiSkillDO().setId(1L).setName("demo")))
                .descriptions(ImmutableMap.of(1L, "演示技能")).build());

        // 调用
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
                .call(JsonUtils.toJsonString(ImmutableMap.of("file_path", "/skills/34/abc/demo/SKILL.md")));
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
                .sessionWorkspacePath(sessionDir).containerWorkingDirectory("/workspace/34")
                .shellEnabled(true).readEnabled(true).writeEnabled(true).build();
        AiToolContext sharedContext = buildContext(sandbox);

        // 调用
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
                .call(JsonUtils.toJsonString(ImmutableMap.of("file_path", "/workspace/35/a.txt", "content", "x"))).startsWith("Error:"));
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
        assertEquals("中", AiSandboxDockerFileToolCallback.decodeText(Arrays.copyOf(bytes, 4), true));
        assertNull(AiSandboxDockerFileToolCallback.decodeText(Arrays.copyOf(bytes, 4), false));
        assertNull(AiSandboxDockerFileToolCallback.decodeText(new byte[]{(byte) 0xff, 'a'}, false));
    }

    @Test
    public void testRunner_tools() throws Exception {
        Path sessionDir = Files.createDirectories(tempDir.resolve("root/1/56"));
        Path snapshot = Files.createDirectories(tempDir.resolve("root/1/skills/56/56/abc/demo/scripts"));
        // 技能脚本按宿主机系统：Windows 为 cmd.exe 的 .cmd，其它为 sh 脚本
        boolean windows = AiSandboxRunnerShell.isWindows();
        Path script = Files.write(snapshot.resolve(windows ? "run.cmd" : "run.sh"), (windows ? "@echo skill-ok" : "echo skill-ok").getBytes(StandardCharsets.UTF_8));
        Path skillRoot = snapshot.getParent().getParent();
        Path outside = Files.write(tempDir.resolve("outside.txt"), "outside".getBytes(StandardCharsets.UTF_8));
        AiSandboxRuntimeBO sandbox = AiSandboxRuntimeBO.builder().tenantId(TENANT_ID).userId(USER_ID).sandboxConfigId(CONFIG_ID)
                .backendType(AiSandboxBackendTypeEnum.RUNNER_LOCAL.getType()).instanceId(56L).sessionId(56L)
                .workspacePath(sessionDir).sessionWorkspacePath(sessionDir).containerWorkingDirectory(sessionDir.toString())
                .skillSnapshot(AiSandboxSkillSnapshotBO.builder().hostPath(skillRoot).path(skillRoot.toString())
                        .skills(ImmutableList.of(new AiSkillDO().setId(1L).setName("demo"))).descriptions(ImmutableMap.of()).build())
                .shellEnabled(true).readEnabled(true).writeEnabled(true).build();
        AiToolContext runnerContext = buildContext(sandbox);

        // 调用
        List<ToolCallback> callbacks = provider.getToolCallbacks(runnerContext);
        Map<String, ToolCallback> tools = convertMap(callbacks, callback -> callback.getToolDefinition().name());
        // 断言：同样的工具名，不访问 Docker
        assertEquals(TOOL_NAMES, tools.keySet());

        // 调用：Bash 在宿主机的会话目录执行（输出当前目录），运行技能脚本，产物写到会话目录。
        // Windows 用 cmd.exe 原生命令，按相对会话目录的路径调用，避免路径含空格时的引号转义
        String bash = tools.get("Bash").call(JsonUtils.toJsonString(ImmutableMap.of("command", windows
                ? "cd && call " + sessionDir.relativize(script) + " > out.txt"
                : "pwd && sh " + script + " > out.txt")));
        assertTrue(bash.contains(sessionDir.toRealPath().toString()) || bash.contains(sessionDir.toString()), bash);
        // 调用：Read 可读产物与技能快照
        assertTrue(tools.get("Read").call(JsonUtils.toJsonString(ImmutableMap.of("filePath", sessionDir.resolve("out.txt").toString())))
                .contains("skill-ok"));
        assertTrue(tools.get("Read").call(JsonUtils.toJsonString(ImmutableMap.of("filePath", script.toString())))
                .contains("echo skill-ok"));
        // 调用：Read 不能读会话目录与快照之外的文件
        assertFalse(tools.get("Read").call(JsonUtils.toJsonString(ImmutableMap.of("filePath", outside.toString()))).contains("outside\n"));
        // 调用：Write 写入会话目录；不能写入技能快照
        tools.get("Write").call(JsonUtils.toJsonString(ImmutableMap.of("filePath", sessionDir.resolve("w.txt").toString(), "content", "中文")));
        assertEquals("中文", new String(Files.readAllBytes(sessionDir.resolve("w.txt")), StandardCharsets.UTF_8));
        tools.get("Write").call(JsonUtils.toJsonString(ImmutableMap.of("filePath", skillRoot.resolve("demo/x.txt").toString(), "content", "x")));
        assertFalse(Files.exists(skillRoot.resolve("demo/x.txt")));
        // 断言：提示词说明宿主机与 Shell，结果不替换宿主路径
        String prompt = provider.getSystemPrompt(runnerContext, callbacks);
        assertTrue(prompt.contains(sessionDir.toString()) && prompt.contains(AiSandboxRunnerShell.getShellName()), prompt);
        assertTrue(prompt.contains(skillRoot.toString()), prompt);
        assertEquals(sessionDir + "/a", ((AiSandboxToolCallback) tools.get("Bash")).toContainerPaths(sessionDir + "/a"));
        verifyNoInteractions(dockerClient);
    }

    @Test
    public void testRemoteRunner_tools() throws Exception {
        Path sessionDir = Files.createDirectories(tempDir.resolve("root/1/78"));
        Path skillRoot = Files.createDirectories(tempDir.resolve("root/1/skills/78/78/abc"));
        Path skillFile = Files.write(Files.createDirectories(skillRoot.resolve("demo")).resolve("SKILL.md"), "skill-doc".getBytes(StandardCharsets.UTF_8));
        AiSandboxConfigDO.BackendConfig remoteConfig = AiSandboxConfigDO.BackendConfig.builder().host("10.0.0.2").port(22)
                .username("runner").authType("password").password("secret-pwd").hostKeyFingerprint("SHA256:abc").build();
        AiSandboxRuntimeBO sandbox = AiSandboxRuntimeBO.builder().tenantId(TENANT_ID).userId(USER_ID).sandboxConfigId(CONFIG_ID)
                .backendType(AiSandboxBackendTypeEnum.RUNNER_REMOTE.getType()).remoteConfig(remoteConfig).instanceId(78L).sessionId(78L)
                .workspacePath(sessionDir).sessionWorkspacePath(sessionDir).containerWorkingDirectory(sessionDir.toString())
                .skillSnapshot(AiSandboxSkillSnapshotBO.builder().hostPath(skillRoot).path(skillRoot.toString())
                        .skills(ImmutableList.of(new AiSkillDO().setId(1L).setName("demo"))).descriptions(ImmutableMap.of()).build())
                .shellEnabled(true).readEnabled(true).writeEnabled(true).build();
        AiToolContext remoteContext = buildContext(sandbox);

        // 调用：Shell 只经 SSH 执行器，执行器拿到连接配置、本机的会话目录与技能快照
        List<List<?>> arguments = new ArrayList<>();
        List<ToolCallback> callbacks;
        try (MockedConstruction<AiSandboxSshExecBackend> construction = mockConstruction(AiSandboxSshExecBackend.class,
                (mock, ctx) -> arguments.add(ctx.arguments()))) {
            callbacks = provider.getToolCallbacks(remoteContext);
            assertEquals(1, construction.constructed().size());
        }
        assertEquals(ImmutableList.of(remoteConfig, sessionDir, skillRoot), arguments.get(0));
        Map<String, ToolCallback> tools = convertMap(callbacks, callback -> callback.getToolDefinition().name());
        assertEquals(TOOL_NAMES, tools.keySet());
        // 调用：Read、Write 访问本机的持久会话目录与技能快照
        assertTrue(tools.get("Read").call(JsonUtils.toJsonString(ImmutableMap.of("filePath", skillFile.toString()))).contains("skill-doc"));
        tools.get("Write").call(JsonUtils.toJsonString(ImmutableMap.of("filePath", sessionDir.resolve("w.txt").toString(), "content", "远程")));
        assertEquals("远程", new String(Files.readAllBytes(sessionDir.resolve("w.txt")), StandardCharsets.UTF_8));
        // 断言：提示词直接说明远程 Linux 与 bash、独立临时目录与同步、路径映射与技能目录环境变量，不按本机主机描述；本轮只连接判断一次系统
        String prompt;
        try (MockedStatic<AiSandboxSshClient> client = mockStatic(AiSandboxSshClient.class)) {
            client.when(() -> AiSandboxSshClient.isWindowsHost(remoteConfig)).thenReturn(false);
            prompt = provider.getSystemPrompt(remoteContext, callbacks);
            assertEquals(prompt, provider.getSystemPrompt(remoteContext, callbacks));
            client.verify(() -> AiSandboxSshClient.isWindowsHost(remoteConfig), times(1));
        }
        assertTrue(prompt.contains("远程 Linux 主机") && prompt.contains(sessionDir.toString()), prompt);
        assertTrue(prompt.contains("通过 bash 执行命令") && !prompt.contains("PowerShell") && !prompt.contains("uname"), prompt);
        assertTrue(prompt.contains("独立的临时目录") && prompt.contains("命令结束后") && prompt.contains("优先使用相对路径"), prompt);
        assertTrue(prompt.contains("AI_SKILLS_DIR") && prompt.contains(skillRoot.toString()), prompt);
        assertFalse(prompt.contains("服务器主机"), prompt);
        // 断言：凭据不出现在运行信息的 toString 中
        assertFalse(sandbox.toString().contains("secret-pwd"), sandbox.toString());
        verifyNoInteractions(dockerClient);
    }

    @Test
    public void testRemoteRunner_promptByRemoteOs() {
        Path sessionDir = tempDir.resolve("root/1/79");
        Path skillRoot = tempDir.resolve("root/1/skills/79/79/abc");
        AiSandboxConfigDO.BackendConfig remoteConfig = AiSandboxConfigDO.BackendConfig.builder().host("10.0.0.3").build();
        List<ToolCallback> callbacks = ImmutableList.of(mock(ToolCallback.class));
        try (MockedStatic<AiSandboxSshClient> client = mockStatic(AiSandboxSshClient.class)) {
            // 1. Windows：直接说明 PowerShell 的语法与技能目录变量，不让模型自行判断系统
            client.when(() -> AiSandboxSshClient.isWindowsHost(remoteConfig)).thenReturn(true);
            String windows = provider.getSystemPrompt(buildContext(buildRemoteSandbox(remoteConfig, sessionDir, skillRoot, true)), callbacks);
            assertTrue(windows.contains("远程 Windows 主机") && windows.contains("通过 Windows PowerShell 5.1 执行命令，请使用 PowerShell 的语法"), windows);
            assertTrue(windows.contains("$env:AI_SKILLS_DIR") && !windows.contains("通过 bash") && !windows.contains("uname"), windows);

            // 2. 无法连接：说明两种系统，不抛出
            client.when(() -> AiSandboxSshClient.isWindowsHost(remoteConfig)).thenThrow(new RuntimeException("连接失败"));
            String unknown = provider.getSystemPrompt(buildContext(buildRemoteSandbox(remoteConfig, sessionDir, skillRoot, true)), callbacks);
            assertTrue(unknown.contains("远程主机上工作") && unknown.contains("暂时无法连接远程主机确认系统"), unknown);
            assertTrue(unknown.contains("Linux 通过 bash 执行") && unknown.contains("Windows 通过 Windows PowerShell 5.1 执行") && !unknown.contains("uname"), unknown);

            // 3. 没有提供 Shell：只有本机的文件工具，不连接远端
            String fileOnly = provider.getSystemPrompt(buildContext(buildRemoteSandbox(remoteConfig, sessionDir, skillRoot, false)), callbacks);
            assertTrue(fileOnly.contains("远程主机上工作") && !fileOnly.contains("Bash 在远程"), fileOnly);
            client.verify(() -> AiSandboxSshClient.isWindowsHost(remoteConfig), times(2));
        }
    }

    @Test
    public void testTrackingExecBackend() {
        ExecBackend delegate = mock(ExecBackend.class);
        ExecHandle handle = mock(ExecHandle.class);
        when(delegate.start(any())).thenReturn(handle);
        List<ExecHandle> handles = new ArrayList<>();
        AiSandboxTrackingExecBackend backend = new AiSandboxTrackingExecBackend(delegate, handles);

        // 调用：前台命令不登记，后台命令登记句柄
        backend.run(null);
        // 断言
        assertTrue(handles.isEmpty());
        assertSame(handle, backend.start(null));
        assertEquals(ImmutableList.of(handle), handles);
    }

    @Test
    public void testCall_recheckEveryCall() {
        Map<String, ToolCallback> tools = getTools();
        // mock 方法：管理员撤销授权
        when(sandboxConfigService.getSandboxConfigUnusableReason(any(), eq(USER_ID))).thenReturn("无权使用沙箱配置");

        // 调用：下一次调用即失效，不执行库工具，也不进入容器读写文件
        String result = tools.get("Bash").call(JsonUtils.toJsonString(ImmutableMap.of("command", "echo hello")));
        assertTrue(result.startsWith("Error: 沙箱当前不可用（无权使用沙箱配置）"), result);
        assertTrue(tools.get("Read").call(JsonUtils.toJsonString(ImmutableMap.of("file_path", "a.txt"))).startsWith("Error: 沙箱当前不可用"));
        verifyNoInteractions(dockerClient);
        // 断言：没有实际执行，不刷新活跃时间
        verifyNoInteractions(sandboxInstanceService);
    }

    @Test
    public void testGetSystemPrompt_allEnabled() {
        // 调用，并断言：三个开关都开启时，独立实例的提示词与增加开关之前一致
        assertEquals("## 沙箱\n"
                + "你可以在本会话专属的 Linux 容器中工作：\n"
                + "- 工作目录是 /workspace，本会话的文件都放在这里；文件在本会话的后续回复中保留，其它会话看不到\n"
                + "- Bash 在容器内以非 root 用户执行命令，可用的命令行工具由镜像决定，能否访问外网由沙箱配置决定（默认禁止）；本次回复结束时，容器内仍在运行的命令会被结束\n"
                + "- Read 读取文本文件（可指定起始行与行数），Write 写入文件、Edit 替换文件中的文本，只能写入工作目录；查找、批量处理文件用 Bash\n"
                + "- 不要尝试访问容器以外的资源，也不要在文件中写入密钥", provider.getSystemPrompt(context, provider.getToolCallbacks(context)));
        // 断言：共享实例
        AiSandboxRuntimeBO sandbox = context.getSandbox();
        sandbox.setShared(true).setContainerWorkingDirectory("/workspace/34");
        assertEquals("## 沙箱\n"
                + "你可以在 Linux 容器中工作，该容器由同一用户在同一 Agent 下的多个会话共用：\n"
                + "- 本会话的工作目录是 /workspace/34，本会话的文件都放在这里，文件在本会话的后续回复中保留；/workspace 下的其它目录属于其它会话，不要读取或修改\n"
                + "- Bash 在容器内以非 root 用户执行命令，当前目录为 /workspace/34，可用的命令行工具由镜像决定，能否访问外网由沙箱配置决定（默认禁止）；本次回复结束时，本次在后台启动的命令会被结束\n"
                + "- Read 读取文本文件（可指定起始行与行数），Write 写入文件、Edit 替换文件中的文本，只能写入本会话的工作目录；查找、批量处理文件用 Bash\n"
                + "- 不要结束不属于本会话的进程，不要尝试访问容器以外的资源，也不要在文件中写入密钥", provider.getSystemPrompt(context, provider.getToolCallbacks(context)));

        // 断言：Runner
        sandbox.setShared(false).setBackendType(AiSandboxBackendTypeEnum.RUNNER_LOCAL.getType()).setContainerWorkingDirectory(workspace.toString());
        assertEquals(String.format("## 执行环境\n"
                + "你可以在服务器主机（%2$s）上工作：\n"
                + "- 工作目录是 %1$s，本会话的文件都放在这里，文件在本会话的后续回复中保留\n"
                + "- Bash 通过 %3$s 执行命令，请使用该 Shell 的语法，当前目录为工作目录；本次回复结束时，本次在后台启动的命令会被结束\n"
                + "- Read 读取文本文件（可指定起始行与行数，使用绝对路径），Write 写入文件、Edit 替换文件中的文本，只能写入工作目录\n"
                + "- 只在工作目录内工作，不要读取或修改工作目录以外的文件，不要结束不是本次启动的进程，也不要在文件中写入密钥",
                workspace, AiSandboxRunnerShell.getOsName(), AiSandboxRunnerShell.getShellName()),
                provider.getSystemPrompt(context, provider.getToolCallbacks(context)));
    }

    @Test
    public void testGetToolCallbacks_toolSwitch() {
        AiSandboxRuntimeBO sandbox = context.getSandbox();
        sandbox.setSkillSnapshot(AiSandboxSkillSnapshotBO.builder().hostPath(tempDir.resolve("skills/12/34/abc"))
                .path("/skills/34/abc").skills(ImmutableList.of(new AiSkillDO().setId(1L).setName("demo"))).descriptions(ImmutableMap.of()).build());

        // 调用：关闭命令执行，只提供文件工具；提示词不介绍 Bash，也不引导运行技能脚本
        sandbox.setShellEnabled(false);
        List<ToolCallback> callbacks = provider.getToolCallbacks(context);
        // 断言
        assertEquals(ImmutableSet.of("Read", "Write", "Edit"), convertSet(callbacks, callback -> callback.getToolDefinition().name()));
        String prompt = provider.getSystemPrompt(context, callbacks);
        assertFalse(prompt.contains("Bash"), prompt);
        assertTrue(prompt.contains("- Read 读取文本文件（可指定起始行与行数），Write 写入文件、Edit 替换文件中的文本，只能写入工作目录\n"), prompt);
        assertTrue(prompt.contains("不能运行其中的脚本"), prompt);

        // 调用：关闭文件写入，提示词只介绍 Bash、Read
        sandbox.setShellEnabled(true).setWriteEnabled(false);
        callbacks = provider.getToolCallbacks(context);
        assertEquals(ImmutableSet.of("Bash", "BashOutput", "KillShell", "Read"), convertSet(callbacks, callback -> callback.getToolDefinition().name()));
        prompt = provider.getSystemPrompt(context, callbacks);
        assertTrue(prompt.contains("- Read 读取文本文件（可指定起始行与行数）；查找、批量处理文件用 Bash\n"), prompt);
        assertFalse(prompt.contains("Write") || prompt.contains("Edit"), prompt);

        // 调用：关闭文件读取，提示词只介绍 Bash、Write、Edit
        sandbox.setWriteEnabled(true).setReadEnabled(false).setSkillSnapshot(null);
        callbacks = provider.getToolCallbacks(context);
        assertEquals(ImmutableSet.of("Bash", "BashOutput", "KillShell", "Write", "Edit"), convertSet(callbacks, callback -> callback.getToolDefinition().name()));
        prompt = provider.getSystemPrompt(context, callbacks);
        assertFalse(prompt.contains("Read"), prompt);
        assertTrue(prompt.contains("- Write 写入文件、Edit 替换文件中的文本，只能写入工作目录；查找、批量处理文件用 Bash\n"), prompt);

        // 调用：只开启命令执行，没有文件工具的说明
        sandbox.setWriteEnabled(false);
        callbacks = provider.getToolCallbacks(context);
        assertEquals(ImmutableSet.of("Bash", "BashOutput", "KillShell"), convertSet(callbacks, callback -> callback.getToolDefinition().name()));
        prompt = provider.getSystemPrompt(context, callbacks);
        assertTrue(prompt.contains("- Bash 在容器内"), prompt);
        assertFalse(prompt.contains("Read") || prompt.contains("Write"), prompt);

        // 调用：全部关闭，不提供工具，也不追加提示词
        sandbox.setShellEnabled(false);
        callbacks = provider.getToolCallbacks(context);
        // 断言
        assertTrue(callbacks.isEmpty());
        assertNull(provider.getSystemPrompt(context, callbacks));
        verifyNoInteractions(dockerClient);
    }

    @Test
    public void testCall_recheckToolSwitch() {
        Map<String, ToolCallback> tools = getTools();
        // mock 方法：管理员在回复期间关闭命令执行与文件写入
        when(sandboxConfigService.getSandboxConfig(CONFIG_ID)).thenReturn(new AiSandboxConfigDO().setId(CONFIG_ID)
                .setShellEnabled(false).setReadEnabled(true).setWriteEnabled(false));
        when(dockerClient.exec(anyString(), anyString(), any(), any(), anyInt(), anyLong()))
                .thenReturn(new AiSandboxDockerClient.ExecBytesResult(0, "hello".getBytes(StandardCharsets.UTF_8), false, "", false));

        // 调用，并断言：已关闭的工具下一次调用即失效，不进入容器
        for (String name : ImmutableList.of("Bash", "BashOutput", "KillShell", "Write", "Edit")) {
            String result = tools.get(name).call(JsonUtils.toJsonString(ImmutableMap.of("command", "echo hello", "file_path", "a.txt")));
            assertTrue(result.startsWith("Error: 沙箱配置已关闭工具 " + name), result);
        }
        verifyNoInteractions(dockerClient);
        verifyNoInteractions(sandboxInstanceService);

        // 调用，并断言：仍开启的工具照常执行
        assertTrue(tools.get("Read").call(JsonUtils.toJsonString(ImmutableMap.of("file_path", "a.txt"))).contains("hello"));
    }

    @Test
    public void testCall_allowedShellCommands() {
        AiSandboxRuntimeBO sandbox = context.getSandbox();
        ToolCallback delegate = mock(ToolCallback.class);
        when(delegate.getToolDefinition()).thenReturn(ToolDefinition.builder().name("Bash").description("").inputSchema("{}").build());
        when(delegate.call(anyString())).thenReturn("ok");
        AiSandboxToolCallback callback = new AiSandboxToolCallback(delegate, sandbox, sandboxConfigService, sandboxInstanceService);
        // mock 方法：只允许 echo、ls
        when(sandboxConfigService.getSandboxConfig(CONFIG_ID)).thenReturn(new AiSandboxConfigDO().setId(CONFIG_ID)
                .setAllowedShellCommands(ImmutableList.of("echo", "ls")));

        // 调用：列表外的命令不执行，原因返回给模型
        String result = callback.call(JsonUtils.toJsonString(ImmutableMap.of("command", "echo hello && rm -rf a")));
        // 断言
        assertEquals("Error: 命令 rm 不在沙箱配置允许执行的命令里，允许的命令：echo、ls", result);
        assertTrue(callback.call(JsonUtils.toJsonString(ImmutableMap.of("command", "echo $(whoami)"))).startsWith("Error: 沙箱配置限制了可执行的命令"));
        verify(delegate, never()).call(anyString());

        // 调用：列表内的命令照常执行；入参不是 JSON 时交给库工具自己报错
        assertEquals("ok", callback.call(JsonUtils.toJsonString(ImmutableMap.of("command", "echo hello | ls -l 2>&1"))));
        assertEquals("ok", callback.call("not-json"));
        verify(delegate, times(2)).call(anyString());

        // 调用：其它工具不受命令列表限制
        when(delegate.getToolDefinition()).thenReturn(ToolDefinition.builder().name("BashOutput").description("").inputSchema("{}").build());
        // 断言
        assertEquals("ok", callback.call(JsonUtils.toJsonString(ImmutableMap.of("command", "rm -rf a"))));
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
        // 调用，并断言异常
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, () -> callback.call("{}"));
        // 断言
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

    private static AiSandboxRuntimeBO buildRemoteSandbox(AiSandboxConfigDO.BackendConfig remoteConfig, Path sessionDir,
                                                         Path skillRoot, boolean shellEnabled) {
        return AiSandboxRuntimeBO.builder().tenantId(TENANT_ID).userId(USER_ID).sandboxConfigId(CONFIG_ID)
                .backendType(AiSandboxBackendTypeEnum.RUNNER_REMOTE.getType()).remoteConfig(remoteConfig).instanceId(79L).sessionId(79L)
                .workspacePath(sessionDir).sessionWorkspacePath(sessionDir).containerWorkingDirectory(sessionDir.toString())
                .skillSnapshot(AiSandboxSkillSnapshotBO.builder().hostPath(skillRoot).path(skillRoot.toString())
                        .skills(ImmutableList.of(new AiSkillDO().setId(1L).setName("demo"))).descriptions(ImmutableMap.of()).build())
                .shellEnabled(shellEnabled).readEnabled(true).writeEnabled(true).build();
    }

}
