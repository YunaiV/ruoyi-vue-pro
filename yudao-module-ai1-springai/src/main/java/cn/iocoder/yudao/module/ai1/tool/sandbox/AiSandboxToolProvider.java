package cn.iocoder.yudao.module.ai1.tool.sandbox;

import cn.iocoder.yudao.module.ai1.service.sandbox.AiSandboxConfigService;
import cn.iocoder.yudao.module.ai1.service.sandbox.bo.AiSandboxRuntimeBO;
import cn.iocoder.yudao.module.ai1.service.sandbox.docker.AiSandboxDockerClient;
import cn.iocoder.yudao.module.ai1.tool.AiToolContext;
import cn.iocoder.yudao.module.ai1.tool.AiToolProvider;
import jakarta.annotation.Resource;
import org.springaicommunity.agent.common.exec.ExecBackend;
import org.springaicommunity.agent.exec.docker.DockerCliExecBackend;
import org.springaicommunity.agent.tools.ShellTools;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 沙箱工具提供者：Agent 绑定沙箱、且本次执行前已确保容器就绪时，只提供容器内执行的 Shell 工具（Bash、BashOutput、KillShell）
 *
 * 1. Shell 经 Agent Utils 的 DockerCliExecBackend 附着模式在容器内执行，当前目录为会话工作目录：
 *    独立实例为 /workspace，共享实例为 /workspace/会话编号；后台命令登记到运行信息，供共享实例在本轮执行收尾时按命令结束
 * 2. 不提供 Agent Utils 的 JVM 侧文件工具（Read、Write、Edit、Glob、Grep）：它们在宿主 JVM 中访问挂载目录，
 *    容器内可以创建指向宿主任意位置的符号链接，Glob、Grep 遍历时会跟随文件链接，Read、Write、Edit 也存在路径检查与打开之间的竞态，
 *    无法保证不越过工作目录；Agent Utils 也没有容器侧的文件工具。文件的读写、查找由模型在容器内通过 Bash 完成
 * 3. 共享实例：Shell 与同一用户、同一 Agent 的其它会话共用容器，能访问兄弟会话的目录与进程，不是会话间隔离
 * 4. 每次调用前按最新的配置状态与可用用户复核，管理员撤销后下一次调用即失效
 * 5. 不向容器传入模型密钥或服务配置
 *
 * @author 芋道源码
 */
@Component
public class AiSandboxToolProvider implements AiToolProvider {

    /**
     * 工具名 → 展示标题
     */
    static final Map<String, String> TOOL_TITLES;

    static {
        Map<String, String> titles = new LinkedHashMap<>();
        titles.put("Bash", "执行命令");
        titles.put("BashOutput", "读取后台命令输出");
        titles.put("KillShell", "终止后台命令");
        TOOL_TITLES = Collections.unmodifiableMap(titles);
    }

    private static final String SYSTEM_PROMPT = """
            ## 沙箱
            你可以在本会话专属的 Linux 容器中工作：
            - 工作目录是 %1$s，本会话的文件都放在这里；文件在本会话的后续回复中保留，其它会话看不到
            - Bash 在容器内以非 root 用户执行命令，可用的命令行工具由镜像决定，能否访问外网由沙箱配置决定（默认禁止）；本次回复结束时，容器内仍在运行的命令会被结束
            - 读写、查找、编辑文件都通过 Bash 完成（例如 cat、ls、find、grep、sed，或用 heredoc 写入文件）
            - 不要尝试访问容器以外的资源，也不要在文件中写入密钥""";

    private static final String SHARED_SYSTEM_PROMPT = """
            ## 沙箱
            你可以在 Linux 容器中工作，该容器由同一用户在同一 Agent 下的多个会话共用：
            - 本会话的工作目录是 %1$s，本会话的文件都放在这里，文件在本会话的后续回复中保留；%2$s 下的其它目录属于其它会话，不要读取或修改
            - Bash 在容器内以非 root 用户执行命令，当前目录为 %1$s，可用的命令行工具由镜像决定，能否访问外网由沙箱配置决定（默认禁止）；本次回复结束时，本次在后台启动的命令会被结束
            - 读写、查找、编辑文件都通过 Bash 完成（例如 cat、ls、find、grep、sed，或用 heredoc 写入文件）
            - 不要结束不属于本会话的进程，不要尝试访问容器以外的资源，也不要在文件中写入密钥""";

    @Resource
    private AiSandboxConfigService sandboxConfigService;

    @Override
    public List<ToolCallback> getToolCallbacks(AiToolContext context) {
        // 1. 未绑定沙箱，或本次不可用（执行入口已把原因告知模型）时不提供
        AiSandboxRuntimeBO sandbox = context.getSandbox();
        if (sandbox == null) {
            return Collections.emptyList();
        }
        // 2. 构建库工具：只有 Shell，附着到本会话使用的容器，当前目录为会话工作目录
        ExecBackend execBackend = new AiSandboxTrackingExecBackend(DockerCliExecBackend.builder()
                .dockerCommand(AiSandboxDockerClient.DOCKER_COMMAND)
                .containerId(sandbox.getContainerId())
                .containerWorkingDirectory(sandbox.getContainerWorkingDirectory())
                .build(), sandbox.getBackgroundHandles());
        List<ToolCallback> delegates = new ArrayList<>();
        Collections.addAll(delegates, ToolCallbacks.from(ShellTools.builder().execBackend(execBackend).build()));
        // 3. 包装：每次调用前复核权限；结果中的宿主目录换回 /workspace
        List<ToolCallback> callbacks = new ArrayList<>(delegates.size());
        for (ToolCallback delegate : delegates) {
            callbacks.add(new AiSandboxToolCallback(delegate, sandbox, sandboxConfigService));
            String title = TOOL_TITLES.get(delegate.getToolDefinition().name());
            if (title != null) {
                context.getToolTitles().put(delegate.getToolDefinition().name(), title);
            }
        }
        return callbacks;
    }

    @Override
    public String getSystemPrompt(AiToolContext context, List<ToolCallback> toolCallbacks) {
        AiSandboxRuntimeBO sandbox = context.getSandbox();
        if (sandbox == null || toolCallbacks.isEmpty()) {
            return null;
        }
        return sandbox.isShared()
                ? String.format(SHARED_SYSTEM_PROMPT, sandbox.getContainerWorkingDirectory(), AiSandboxDockerClient.CONTAINER_WORKSPACE)
                : String.format(SYSTEM_PROMPT, sandbox.getContainerWorkingDirectory());
    }

}
