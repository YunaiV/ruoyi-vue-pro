package cn.iocoder.yudao.module.ai1.tool.sandbox;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.ai1.dal.dataobject.sandbox.AiSandboxConfigDO;
import cn.iocoder.yudao.module.ai1.service.sandbox.AiSandboxConfigService;
import cn.iocoder.yudao.module.ai1.service.sandbox.bo.AiSandboxRuntimeBO;
import cn.iocoder.yudao.module.ai1.tool.AiToolContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springaicommunity.agent.common.exec.ExecBackend;
import org.springaicommunity.agent.common.exec.ExecHandle;
import org.springframework.ai.tool.ToolCallback;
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
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * {@link AiSandboxToolProvider}、{@link AiSandboxToolCallback} 的单元测试：覆盖只提供容器内 Shell（不提供宿主 JVM 侧的文件工具）、
 * 共享与独立模式的提示词、后台命令登记、结果中的宿主路径替换，以及每次调用前的权限复核
 *
 * @author 芋道源码
 */
public class AiSandboxToolProviderTest {

    private static final Long TENANT_ID = 1L;
    private static final Long USER_ID = 100L;
    private static final Long CONFIG_ID = 10L;

    /**
     * 已移除的宿主 JVM 侧文件工具
     */
    private static final Set<String> REMOVED_FILE_TOOLS = Set.of("Read", "Write", "Edit", "Glob", "Grep", "LS", "ListDirectory");

    @TempDir
    Path tempDir;

    private AiSandboxToolProvider provider;
    private AiSandboxConfigService sandboxConfigService;
    private Path workspace;
    private AiToolContext context;

    @BeforeEach
    public void setUp() throws Exception {
        sandboxConfigService = mock(AiSandboxConfigService.class);
        when(sandboxConfigService.getSandboxConfig(anyLong())).thenReturn(new AiSandboxConfigDO().setId(CONFIG_ID));
        when(sandboxConfigService.getSandboxConfigUnusableReason(any(), any())).thenReturn(null);
        provider = new AiSandboxToolProvider();
        ReflectionTestUtils.setField(provider, "sandboxConfigService", sandboxConfigService);
        workspace = Files.createDirectories(tempDir.resolve("root/1/12"));
        context = AiToolContext.builder().tenantId(TENANT_ID).userId(USER_ID).sandbox(AiSandboxRuntimeBO.builder()
                .tenantId(TENANT_ID).userId(USER_ID).sandboxConfigId(CONFIG_ID).instanceId(12L)
                .containerId("cid-1").workspacePath(workspace).sessionWorkspacePath(workspace).sessionId(34L)
                .containerWorkingDirectory("/workspace").build()).build();
    }

    @Test
    public void testGetToolCallbacks_withoutSandbox() {
        AiToolContext noSandbox = AiToolContext.builder().tenantId(TENANT_ID).userId(USER_ID).build();
        assertTrue(provider.getToolCallbacks(noSandbox).isEmpty());
        assertNull(provider.getSystemPrompt(noSandbox, List.of()));
    }

    @Test
    public void testGetToolCallbacks_shellOnly() {
        List<ToolCallback> callbacks = provider.getToolCallbacks(context);

        // 断言：只有容器内执行的 Shell 工具，均经过包装
        assertEquals(Set.of("Bash", "BashOutput", "KillShell"), convertSet(callbacks, callback -> callback.getToolDefinition().name()));
        assertTrue(callbacks.stream().allMatch(callback -> callback instanceof AiSandboxToolCallback));
        assertEquals("执行命令", context.getToolTitles().get("Bash"));
        // 断言：不提供宿主 JVM 侧的文件工具
        assertTrue(callbacks.stream().noneMatch(callback -> REMOVED_FILE_TOOLS.contains(callback.getToolDefinition().name())));
        assertTrue(context.getToolTitles().keySet().stream().noneMatch(REMOVED_FILE_TOOLS::contains));
        // 断言：提示词只暴露 /workspace，文件操作经 Bash，不再提及文件工具
        String prompt = provider.getSystemPrompt(context, callbacks);
        assertTrue(prompt.contains("/workspace"), prompt);
        assertTrue(prompt.contains("通过 Bash 完成"), prompt);
        assertFalse(prompt.contains("Read") || prompt.contains("Grep") || prompt.contains("Glob"), prompt);
        assertFalse(prompt.contains(workspace.toString()), prompt);
    }

    @Test
    public void testNoHostFileTool_canary() throws Exception {
        // 准备：宿主上工作目录之外的 canary，以及工作目录内指向它的符号链接（容器内的 ln -s 可以做到）
        Path canary = Files.writeString(tempDir.resolve("canary.txt"), "ai1-canary-" + System.nanoTime(), StandardCharsets.UTF_8);
        Files.createSymbolicLink(workspace.resolve("leak.txt"), canary);
        List<ToolCallback> callbacks = provider.getToolCallbacks(context);

        // 断言：没有任何工具在宿主 JVM 侧接收文件路径参数（Read/Write/Edit 的 filePath，Glob/Grep 的 path、pattern）
        for (ToolCallback callback : callbacks) {
            String schema = callback.getToolDefinition().inputSchema();
            assertFalse(schema.contains("\"filePath\"") || schema.contains("\"file_path\"") || schema.contains("\"path\"")
                    || schema.contains("\"pattern\""), callback.getToolDefinition().name() + " → " + schema);
        }
        // 断言：canary 未被读取或修改
        assertTrue(Files.readString(canary, StandardCharsets.UTF_8).startsWith("ai1-canary-"));
    }

    @Test
    public void testSharedPrompt() throws Exception {
        Path mount = Files.createDirectories(tempDir.resolve("root/1/shared/12"));
        Path sessionDir = Files.createDirectories(mount.resolve("34"));
        AiSandboxRuntimeBO sandbox = AiSandboxRuntimeBO.builder().tenantId(TENANT_ID).userId(USER_ID).sandboxConfigId(CONFIG_ID)
                .instanceId(12L).containerId("cid-1").shared(true).sessionId(34L).workspacePath(mount)
                .sessionWorkspacePath(sessionDir).containerWorkingDirectory("/workspace/34").build();
        AiToolContext sharedContext = AiToolContext.builder().tenantId(TENANT_ID).userId(USER_ID).sandbox(sandbox).build();
        List<ToolCallback> callbacks = provider.getToolCallbacks(sharedContext);

        // 断言：同样只有 Shell
        assertEquals(Set.of("Bash", "BashOutput", "KillShell"), convertSet(callbacks, callback -> callback.getToolDefinition().name()));
        // 断言：提示词说明工作目录与共用容器，不宣称会话间隔离
        String prompt = provider.getSystemPrompt(sharedContext, callbacks);
        assertTrue(prompt.contains("/workspace/34"), prompt);
        assertTrue(prompt.contains("共用"), prompt);
        assertFalse(prompt.contains("其它会话看不到"), prompt);
        assertFalse(prompt.contains(mount.toString()), prompt);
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
        assertTrue(handles.isEmpty());
        assertSame(handle, backend.start(null));
        assertEquals(List.of(handle), handles);
    }

    @Test
    public void testCall_recheckEveryCall() {
        Map<String, ToolCallback> tools = getTools();
        // mock：管理员撤销授权
        when(sandboxConfigService.getSandboxConfigUnusableReason(any(), eq(USER_ID))).thenReturn("无权使用沙箱配置");

        // 调用：下一次调用即失效，不执行库工具
        String result = tools.get("Bash").call(JsonUtils.toJsonString(Map.of("command", "echo hello")));
        assertTrue(result.startsWith("Error: 沙箱当前不可用（无权使用沙箱配置）"), result);
        verify(sandboxConfigService).getSandboxConfig(CONFIG_ID);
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

}
