package cn.iocoder.yudao.module.ai1.tool.sandbox;

import cn.iocoder.yudao.module.ai1.enums.sandbox.AiSandboxBackendTypeEnum;
import cn.iocoder.yudao.module.ai1.service.sandbox.AiSandboxConfigService;
import cn.iocoder.yudao.module.ai1.service.sandbox.AiSandboxInstanceService;
import cn.iocoder.yudao.module.ai1.service.sandbox.bo.AiSandboxRuntimeBO;
import cn.iocoder.yudao.module.ai1.service.sandbox.bo.AiSandboxSkillSnapshotBO;
import cn.iocoder.yudao.module.ai1.service.sandbox.docker.AiSandboxDockerClient;
import cn.iocoder.yudao.module.ai1.service.sandbox.runner.AiSandboxRunnerShell;
import cn.iocoder.yudao.module.ai1.tool.AiToolContext;
import cn.iocoder.yudao.module.ai1.tool.AiToolProvider;
import cn.iocoder.yudao.module.ai1.tool.skill.AiSkillToolCallback;
import jakarta.annotation.Resource;
import org.springaicommunity.agent.common.exec.ExecBackend;
import org.springaicommunity.agent.exec.docker.DockerCliExecBackend;
import org.springaicommunity.agent.tools.FileSystemTools;
import org.springaicommunity.agent.tools.ShellTools;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.stereotype.Component;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 沙箱工具提供者：Agent 绑定沙箱、且本次执行前已确保执行环境就绪时，提供 Bash、BashOutput、KillShell 与 Read、Write、Edit
 *
 * 1. Docker：Shell 经 Agent Utils 的 DockerCliExecBackend 附着模式在容器内执行，当前目录为会话工作目录
 *    （独立实例为 /workspace，共享实例为 /workspace/会话编号）；Read、Write、Edit 见 {@link AiSandboxDockerFileToolCallback}，
 *    同样在容器内以容器用户执行，不在宿主 JVM 中访问挂载目录（容器内可以创建指向宿主任意位置的符号链接）
 * 2. Runner（宿主机执行，受信部署显式开启）：Shell 经 Agent Utils 的 LocalExecBackend 在宿主机执行（Linux、macOS 为 bash，
 *    Windows 为 cmd.exe），当前目录为宿主机上的会话目录；Read、Write、Edit 复用 Agent Utils 的 FileSystemTools，
 *    Read 限定在会话目录与技能快照，Write、Edit 只限定在会话目录
 * 3. 后台命令登记到运行信息，本轮执行收尾时按命令结束（Docker 独立实例另外结束容器内全部进程）
 * 4. 技能：有快照时在系统指令里列出技能与快照目录，由 Read 读取、Bash 执行；不再提供 read_skill
 * 5. 共享实例：Shell 与同一用户、同一 Agent 的其它会话共用容器，能访问兄弟会话的目录与进程，不是会话间隔离
 * 6. 每次调用前按最新的配置状态与可用用户复核，管理员撤销后下一次调用即失效
 * 7. 不向执行环境传入模型密钥或服务配置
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
        titles.put(AiSandboxDockerFileToolCallback.READ, "读取文件");
        titles.put(AiSandboxDockerFileToolCallback.WRITE, "写入文件");
        titles.put(AiSandboxDockerFileToolCallback.EDIT, "编辑文件");
        TOOL_TITLES = Collections.unmodifiableMap(titles);
    }

    /**
     * Runner：FileSystemTools 中只取读、写两类工具；Write、Edit 来自只允许会话目录的实例
     */
    private static final Set<String> RUNNER_WRITE_TOOLS = Set.of(AiSandboxDockerFileToolCallback.WRITE, AiSandboxDockerFileToolCallback.EDIT);

    private static final String SYSTEM_PROMPT = "## 沙箱\n"
            + "你可以在本会话专属的 Linux 容器中工作：\n"
            + "- 工作目录是 %1$s，本会话的文件都放在这里；文件在本会话的后续回复中保留，其它会话看不到\n"
            + "- Bash 在容器内以非 root 用户执行命令，可用的命令行工具由镜像决定，能否访问外网由沙箱配置决定（默认禁止）；本次回复结束时，容器内仍在运行的命令会被结束\n"
            + "- Read 读取文本文件（可指定起始行与行数），Write 写入文件、Edit 替换文件中的文本，只能写入工作目录；查找、批量处理文件用 Bash\n"
            + "- 不要尝试访问容器以外的资源，也不要在文件中写入密钥";

    private static final String SHARED_SYSTEM_PROMPT = "## 沙箱\n"
            + "你可以在 Linux 容器中工作，该容器由同一用户在同一 Agent 下的多个会话共用：\n"
            + "- 本会话的工作目录是 %1$s，本会话的文件都放在这里，文件在本会话的后续回复中保留；%2$s 下的其它目录属于其它会话，不要读取或修改\n"
            + "- Bash 在容器内以非 root 用户执行命令，当前目录为 %1$s，可用的命令行工具由镜像决定，能否访问外网由沙箱配置决定（默认禁止）；本次回复结束时，本次在后台启动的命令会被结束\n"
            + "- Read 读取文本文件（可指定起始行与行数），Write 写入文件、Edit 替换文件中的文本，只能写入本会话的工作目录；查找、批量处理文件用 Bash\n"
            + "- 不要结束不属于本会话的进程，不要尝试访问容器以外的资源，也不要在文件中写入密钥";

    private static final String RUNNER_SYSTEM_PROMPT = "## 执行环境\n"
            + "你可以在服务器主机（%2$s）上工作：\n"
            + "- 工作目录是 %1$s，本会话的文件都放在这里，文件在本会话的后续回复中保留\n"
            + "- Bash 通过 %3$s 执行命令，请使用该 Shell 的语法，当前目录为工作目录；本次回复结束时，本次在后台启动的命令会被结束\n"
            + "- Read 读取文本文件（可指定起始行与行数，使用绝对路径），Write 写入文件、Edit 替换文件中的文本，只能写入工作目录\n"
            + "- 只在工作目录内工作，不要读取或修改工作目录以外的文件，不要结束不是本次启动的进程，也不要在文件中写入密钥";

    @Resource
    private AiSandboxConfigService sandboxConfigService;
    @Resource
    private AiSandboxInstanceService sandboxInstanceService;
    @Resource
    private AiSandboxDockerClient dockerClient;

    @Override
    public List<ToolCallback> getToolCallbacks(AiToolContext context) {
        // 1. 未绑定沙箱，或本次不可用（执行入口已把原因告知模型）时不提供
        AiSandboxRuntimeBO sandbox = context.getSandbox();
        if (sandbox == null) {
            return Collections.emptyList();
        }
        // 2. 构建库工具：按执行后端分别构建 Shell 与文件工具
        List<ToolCallback> delegates = AiSandboxBackendTypeEnum.isRunner(sandbox.getBackendType())
                ? buildRunnerToolCallbacks(sandbox) : buildDockerToolCallbacks(sandbox);
        // 3. 包装：每次调用前复核权限、调用后刷新活跃时间；Docker 结果中的宿主目录换回 /workspace
        List<ToolCallback> callbacks = new ArrayList<>(delegates.size());
        for (ToolCallback delegate : delegates) {
            callbacks.add(new AiSandboxToolCallback(delegate, sandbox, sandboxConfigService, sandboxInstanceService));
            String title = TOOL_TITLES.get(delegate.getToolDefinition().name());
            if (title != null) {
                context.getToolTitles().put(delegate.getToolDefinition().name(), title);
            }
        }
        return callbacks;
    }

    /**
     * Docker：Shell 附着到本会话使用的容器；文件工具在容器内执行，Read 额外允许本轮的技能快照
     */
    private List<ToolCallback> buildDockerToolCallbacks(AiSandboxRuntimeBO sandbox) {
        // 1. Shell：附着到容器，当前目录为会话工作目录；后台命令登记到运行信息，供本轮收尾结束
        ExecBackend execBackend = new AiSandboxTrackingExecBackend(DockerCliExecBackend.builder()
                .dockerCommand(AiSandboxDockerClient.DOCKER_COMMAND)
                .containerId(sandbox.getContainerId())
                .containerWorkingDirectory(sandbox.getContainerWorkingDirectory())
                .build(), sandbox.getBackgroundHandles());
        List<ToolCallback> callbacks = new ArrayList<>();
        Collections.addAll(callbacks, ToolCallbacks.from(ShellTools.builder().execBackend(execBackend).build()));
        // 2. 文件工具：在容器内执行，Read 允许会话工作目录与容器内的技能快照目录，Write、Edit 只允许会话工作目录
        AiSandboxSkillSnapshotBO snapshot = sandbox.getSkillSnapshot();
        callbacks.addAll(AiSandboxDockerFileToolCallback.build(dockerClient, sandbox.getContainerId(),
                sandbox.getContainerWorkingDirectory(), snapshot != null ? snapshot.getPath() : null));
        return callbacks;
    }

    /**
     * Runner：Shell 在宿主机的会话目录执行；Read 允许会话目录与本轮的技能快照，Write、Edit 只允许会话目录
     */
    private static List<ToolCallback> buildRunnerToolCallbacks(AiSandboxRuntimeBO sandbox) {
        // 1. Shell：宿主机的默认 Shell，当前目录为会话目录；后台命令登记到运行信息，供本轮收尾结束
        Path workingDirectory = sandbox.getSessionWorkspacePath();
        ExecBackend execBackend = new AiSandboxTrackingExecBackend(AiSandboxRunnerShell.buildExecBackend(workingDirectory),
                sandbox.getBackgroundHandles());
        List<ToolCallback> callbacks = new ArrayList<>();
        Collections.addAll(callbacks, ToolCallbacks.from(ShellTools.builder().execBackend(execBackend).build()));
        // 2.1 Read：会话目录 + 技能快照（宿主路径）
        AiSandboxSkillSnapshotBO snapshot = sandbox.getSkillSnapshot();
        FileSystemTools readTools = snapshot != null
                ? FileSystemTools.builder().workingDirectory(workingDirectory).allowedDirectories(workingDirectory, snapshot.getHostPath()).build()
                : FileSystemTools.builder().workingDirectory(workingDirectory).allowedDirectory(workingDirectory).build();
        for (ToolCallback callback : ToolCallbacks.from(readTools)) {
            if (AiSandboxDockerFileToolCallback.READ.equals(callback.getToolDefinition().name())) {
                callbacks.add(callback);
            }
        }
        // 2.2 Write、Edit：只有会话目录，技能快照只读
        FileSystemTools writeTools = FileSystemTools.builder().workingDirectory(workingDirectory).allowedDirectory(workingDirectory).build();
        for (ToolCallback callback : ToolCallbacks.from(writeTools)) {
            if (RUNNER_WRITE_TOOLS.contains(callback.getToolDefinition().name())) {
                callbacks.add(callback);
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
        // 1. 执行环境说明
        String prompt;
        if (AiSandboxBackendTypeEnum.isRunner(sandbox.getBackendType())) {
            prompt = String.format(RUNNER_SYSTEM_PROMPT, sandbox.getContainerWorkingDirectory(),
                    AiSandboxRunnerShell.getOsName(), AiSandboxRunnerShell.getShellName());
        } else if (sandbox.isShared()) {
            prompt = String.format(SHARED_SYSTEM_PROMPT, sandbox.getContainerWorkingDirectory(), AiSandboxDockerClient.CONTAINER_WORKSPACE);
        } else {
            prompt = String.format(SYSTEM_PROMPT, sandbox.getContainerWorkingDirectory());
        }
        // 2. 技能：同步失败时说明本轮没有技能；有快照时列出技能与快照目录
        if (sandbox.getSkillError() != null) {
            return prompt + "\n\n## 可用技能\n" + sandbox.getSkillError() + "，不要尝试读取或执行之前的技能文件";
        }
        AiSandboxSkillSnapshotBO snapshot = sandbox.getSkillSnapshot();
        if (snapshot == null) {
            return prompt;
        }
        return prompt + "\n\n" + AiSkillToolCallback.buildSkillPrompt(snapshot.getSkills(), snapshot.getDescriptions(), String.format(
                "技能文件在只读目录 %1$s 下，每个技能一个子目录（「技能名/SKILL.md」，脚本在其下的 scripts 目录）："
                        + "需要时先用 Read 读取对应的 SKILL.md，再按说明读取其它文件，或用 Bash 运行其中的脚本；不要修改技能目录，产物写到工作目录。",
                snapshot.getPath()));
    }

}
