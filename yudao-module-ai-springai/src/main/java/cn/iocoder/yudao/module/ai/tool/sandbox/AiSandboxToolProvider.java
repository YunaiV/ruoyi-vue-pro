package cn.iocoder.yudao.module.ai.tool.sandbox;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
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
import cn.iocoder.yudao.module.ai.tool.AiToolProvider;
import cn.iocoder.yudao.module.ai.tool.skill.AiSkillToolCallback;
import cn.iocoder.yudao.module.ai.util.AiSandboxCommandUtils;
import com.google.common.collect.ImmutableSet;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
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
 *    远程 Runner：Shell 经 {@link AiSandboxSshExecBackend} 在远程 Linux（bash）或 Windows（PowerShell）主机的临时目录执行，执行前后经 SFTP 同步会话目录与技能快照，
 *    远端不可用时直接报错，不回退本机执行；Read、Write、Edit 与本机 Runner 相同，访问本机的持久会话目录。
 *    提供 Shell 时，生成系统指令前连接判断一次远端系统（本轮复用），系统指令直接说明实际的系统与命令语法
 * 3. 后台命令登记到运行信息，本轮执行收尾时按命令结束（Docker 独立实例另外结束容器内全部进程）
 * 4. 技能：有快照时在系统指令里列出技能与快照目录，由 Read 读取、Bash 执行；不再提供 read_skill。
 *    沙箱配置关闭了文件读取时不同步快照，技能仍由 read_skill 读取
 * 5. 共享实例：Shell 与同一用户、同一 Agent 的其它会话共用容器，能访问兄弟会话的目录与进程，不是会话间隔离
 * 6. 每次调用前按最新的配置状态与可用用户复核，管理员撤销后下一次调用即失效
 * 7. 不向执行环境传入模型密钥或服务配置
 * 8. 工具开关：按沙箱配置分别提供命令执行（Bash、BashOutput、KillShell）、文件读取（Read）、文件写入（Write、Edit），
 *    系统指令只介绍实际提供的工具；配置了允许执行的命令时，Bash 逐段校验命令名，见 {@link AiSandboxCommandUtils}
 *
 * @author 芋道源码
 */
@Slf4j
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
     * 命令执行工具的名称
     */
    static final String BASH = "Bash";
    /**
     * 命令执行类工具：由沙箱配置的「命令执行」开关控制
     */
    private static final Set<String> SHELL_TOOLS = ImmutableSet.of(BASH, "BashOutput", "KillShell");
    /**
     * 文件写入类工具：由沙箱配置的「文件写入」开关控制。Runner 的 Write、Edit 来自只允许会话目录的 FileSystemTools 实例
     */
    private static final Set<String> WRITE_TOOLS = ImmutableSet.of(AiSandboxDockerFileToolCallback.WRITE, AiSandboxDockerFileToolCallback.EDIT);

    // ========== 系统指令：独立实例 ==========

    /**
     * 独立实例的环境说明；%1$s 为工作目录
     */
    private static final String SYSTEM_PROMPT = "## 沙箱\n"
            + "你可以在本会话专属的 Linux 容器中工作：\n"
            + "- 工作目录是 %1$s，本会话的文件都放在这里；文件在本会话的后续回复中保留，其它会话看不到";
    /**
     * 独立实例的 Bash 说明
     */
    private static final String SYSTEM_PROMPT_BASH = "- Bash 在容器内以非 root 用户执行命令，可用的命令行工具由镜像决定，"
            + "能否访问外网由沙箱配置决定（默认禁止）；本次回复结束时，容器内仍在运行的命令会被结束";
    /**
     * 独立实例的使用规则
     */
    private static final String SYSTEM_PROMPT_RULE = "- 不要尝试访问容器以外的资源，也不要在文件中写入密钥";

    // ========== 系统指令：共享实例 ==========

    /**
     * 共用实例的环境说明；%1$s 为工作目录
     */
    private static final String SHARED_SYSTEM_PROMPT = "## 沙箱\n"
            + "你可以在 Linux 容器中工作，该容器由同一用户在同一 Agent 下的多个会话共用：\n"
            + "- 本会话的工作目录是 %1$s，本会话的文件都放在这里，文件在本会话的后续回复中保留；%2$s 下的其它目录属于其它会话，不要读取或修改";
    /**
     * 共用实例的 Bash 说明；%1$s 为工作目录
     */
    private static final String SHARED_SYSTEM_PROMPT_BASH = "- Bash 在容器内以非 root 用户执行命令，当前目录为 %1$s，可用的命令行工具由镜像决定，"
            + "能否访问外网由沙箱配置决定（默认禁止）；本次回复结束时，本次在后台启动的命令会被结束";
    /**
     * 共用实例的使用规则
     */
    private static final String SHARED_SYSTEM_PROMPT_RULE = "- 不要结束不属于本会话的进程，不要尝试访问容器以外的资源，也不要在文件中写入密钥";

    // ========== 系统指令：Runner ==========

    /**
     * Runner 执行环境的说明；%1$s 为工作目录，%2$s 为主机系统
     */
    private static final String RUNNER_SYSTEM_PROMPT = "## 执行环境\n"
            + "你可以在服务器主机（%2$s）上工作：\n"
            + "- 工作目录是 %1$s，本会话的文件都放在这里，文件在本会话的后续回复中保留";
    /**
     * Runner 执行环境的 Bash 说明；%1$s 为 Shell 名称
     */
    private static final String RUNNER_SYSTEM_PROMPT_BASH = "- Bash 通过 %1$s 执行命令，请使用该 Shell 的语法，当前目录为工作目录；"
            + "本次回复结束时，本次在后台启动的命令会被结束";
    /**
     * Runner 执行环境的使用规则
     */
    private static final String RUNNER_SYSTEM_PROMPT_RULE = "- 只在工作目录内工作，不要读取或修改工作目录以外的文件，不要结束不是本次启动的进程，也不要在文件中写入密钥";

    // ========== 系统指令：远程 Runner ==========

    /**
     * 远程主机的环境说明；%1$s 为工作目录，%2$s 为主机系统
     */
    private static final String REMOTE_SYSTEM_PROMPT = "## 执行环境\n"
            + "你可以在远程%2$s主机上工作：\n"
            + "- 工作目录是 %1$s，本会话的文件都放在这里，文件在本会话的后续回复中保留";
    /**
     * 远程主机的 Bash 说明；%1$s 为主机与 Shell 的说明
     */
    private static final String REMOTE_SYSTEM_PROMPT_BASH = "- Bash 在远程%1$s：每条命令在独立的临时目录中运行，"
            + "开始时是工作目录与技能文件的快照，命令结束后工作目录内的文件改动才同步回来；工作目录以外的文件、安装的软件、"
            + "环境变量等状态都不保留；命令中工作目录、技能目录的绝对路径由执行器映射，优先使用相对路径；"
            + "本次回复结束时，本次在后台启动的命令会被结束";
    /**
     * 远程主机的系统与 Shell：按连接时判断的结果说明；无法连接时同时说明两种
     */
    private static final String REMOTE_SHELL_LINUX = " Linux 主机上通过 bash 执行命令";
    /**
     * 远程主机与 Shell 的说明：Windows
     */
    private static final String REMOTE_SHELL_WINDOWS = " Windows 主机上通过 Windows PowerShell 5.1 执行命令，请使用 PowerShell 的语法（输出与读写文件默认 UTF-8）";
    /**
     * 远程主机与 Shell 的说明：暂时无法确认系统
     */
    private static final String REMOTE_SHELL_UNKNOWN = "主机上执行命令（暂时无法连接远程主机确认系统：Linux 通过 bash 执行，Windows 通过 Windows PowerShell 5.1 执行）";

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
        // 3. 过滤并包装：只保留沙箱配置开启的工具；每次调用前复核权限、调用后刷新活跃时间；Docker 结果中的宿主目录换回 /workspace
        List<ToolCallback> callbacks = new ArrayList<>(delegates.size());
        for (ToolCallback delegate : delegates) {
            String name = delegate.getToolDefinition().name();
            if (!isToolEnabled(name, sandbox.isShellEnabled(), sandbox.isReadEnabled(), sandbox.isWriteEnabled())) {
                continue;
            }
            callbacks.add(new AiSandboxToolCallback(delegate, sandbox, sandboxConfigService, sandboxInstanceService));
            String title = TOOL_TITLES.get(name);
            if (title != null) {
                context.getToolTitles().put(name, title);
            }
        }
        return callbacks;
    }

    /**
     * 按沙箱配置的工具开关，判断工具是否提供；开关为空（历史配置）按开启处理
     *
     * @param name         工具名
     * @param shellEnabled 是否提供命令执行工具
     * @param readEnabled  是否提供文件读取工具
     * @param writeEnabled 是否提供文件写入工具
     * @return 是否提供
     */
    static boolean isToolEnabled(String name, Boolean shellEnabled, Boolean readEnabled, Boolean writeEnabled) {
        if (SHELL_TOOLS.contains(name)) {
            return ObjUtil.notEqual(shellEnabled, false);
        }
        if (AiSandboxDockerFileToolCallback.READ.equals(name)) {
            return ObjUtil.notEqual(readEnabled, false);
        }
        if (WRITE_TOOLS.contains(name)) {
            return ObjUtil.notEqual(writeEnabled, false);
        }
        return true;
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
     * Runner：Shell 在宿主机或远程 Linux、Windows 主机执行；Read 允许本机的会话目录与本轮的技能快照，Write、Edit 只允许本机的会话目录
     */
    private static List<ToolCallback> buildRunnerToolCallbacks(AiSandboxRuntimeBO sandbox) {
        // 1. Shell：本机为宿主机的默认 Shell，当前目录为会话目录；远程经 SSH 执行，不回退本机。后台命令登记到运行信息，供本轮收尾结束
        Path workingDirectory = sandbox.getSessionWorkspacePath();
        AiSandboxSkillSnapshotBO snapshot = sandbox.getSkillSnapshot();
        ExecBackend shellBackend = AiSandboxBackendTypeEnum.isRunnerRemote(sandbox.getBackendType())
                ? new AiSandboxSshExecBackend(sandbox.getRemoteConfig(), workingDirectory, snapshot != null ? snapshot.getHostPath() : null)
                : AiSandboxRunnerShell.buildExecBackend(workingDirectory);
        ExecBackend execBackend = new AiSandboxTrackingExecBackend(shellBackend, sandbox.getBackgroundHandles());
        List<ToolCallback> callbacks = new ArrayList<>();
        Collections.addAll(callbacks, ToolCallbacks.from(ShellTools.builder().execBackend(execBackend).build()));
        // 2.1 Read：会话目录 + 技能快照（宿主路径）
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
            if (WRITE_TOOLS.contains(callback.getToolDefinition().name())) {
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
        // 1. 执行环境说明：工作目录 + 实际提供的工具 + 约束
        boolean runner = AiSandboxBackendTypeEnum.isRunner(sandbox.getBackendType());
        boolean remote = AiSandboxBackendTypeEnum.isRunnerRemote(sandbox.getBackendType());
        String workingDirectory = sandbox.getContainerWorkingDirectory();
        // 远程且提供 Shell 时才连接判断远端系统；只有文件工具时访问本机目录，不连接
        Boolean remoteWindows = remote && sandbox.isShellEnabled() ? getRemoteWindows(sandbox) : null;
        List<String> lines = new ArrayList<>();
        if (remote) {
            lines.add(String.format(REMOTE_SYSTEM_PROMPT, workingDirectory,
                    remoteWindows == null ? "" : remoteWindows ? " Windows " : " Linux "));
        } else if (runner) {
            lines.add(String.format(RUNNER_SYSTEM_PROMPT, workingDirectory, AiSandboxRunnerShell.getOsName()));
        } else if (sandbox.isShared()) {
            lines.add(String.format(SHARED_SYSTEM_PROMPT, workingDirectory, AiSandboxDockerClient.CONTAINER_WORKSPACE));
        } else {
            lines.add(String.format(SYSTEM_PROMPT, workingDirectory));
        }
        if (sandbox.isShellEnabled()) {
            lines.add(remote ? String.format(REMOTE_SYSTEM_PROMPT_BASH,
                    remoteWindows == null ? REMOTE_SHELL_UNKNOWN : remoteWindows ? REMOTE_SHELL_WINDOWS : REMOTE_SHELL_LINUX)
                    : runner ? String.format(RUNNER_SYSTEM_PROMPT_BASH, AiSandboxRunnerShell.getShellName())
                    : sandbox.isShared() ? String.format(SHARED_SYSTEM_PROMPT_BASH, workingDirectory) : SYSTEM_PROMPT_BASH);
        }
        String filePrompt = buildFilePrompt(sandbox, runner);
        if (filePrompt != null) {
            lines.add(filePrompt);
        }
        lines.add(runner ? RUNNER_SYSTEM_PROMPT_RULE : sandbox.isShared() ? SHARED_SYSTEM_PROMPT_RULE : SYSTEM_PROMPT_RULE);
        String prompt = CollUtil.join(lines, "\n");
        // 2. 技能：同步失败时说明本轮没有技能
        if (sandbox.getSkillError() != null) {
            return prompt + "\n\n## 可用技能\n" + sandbox.getSkillError() + "，不要尝试读取或执行之前的技能文件";
        }
        AiSandboxSkillSnapshotBO snapshot = sandbox.getSkillSnapshot();
        if (snapshot == null) {
            return prompt;
        }
        // 3. 有快照时列出技能与快照目录；没有提供命令执行时不引导运行脚本
        return prompt + "\n\n" + AiSkillToolCallback.buildSkillPrompt(snapshot.getSkills(), snapshot.getDescriptions(), String.format(
                "技能文件在只读目录 %1$s 下，每个技能一个子目录（「技能名/SKILL.md」，脚本在其下的 scripts 目录）："
                        + (sandbox.isShellEnabled()
                        ? "需要时先用 Read 读取对应的 SKILL.md，再按说明读取其它文件，或用 Bash 运行其中的脚本；不要修改技能目录，产物写到工作目录。"
                        + (!remote ? "" : Boolean.TRUE.equals(remoteWindows) ? "Bash 中技能目录也可用环境变量 $env:AI_SKILLS_DIR 引用。"
                        : "Bash 中技能目录也可用环境变量 AI_SKILLS_DIR 引用" + (remoteWindows == null ? "（PowerShell 中为 $env:AI_SKILLS_DIR）。" : "。"))
                        : "需要时先用 Read 读取对应的 SKILL.md，再按说明读取其它文件；本沙箱没有提供命令执行工具，不能运行其中的脚本；不要修改技能目录。"),
                snapshot.getPath()));
    }

    /**
     * 远程 Runner 的远端是否是 Windows：本轮首次需要时连接判断，结果记在运行信息中复用
     *
     * @return 是否是 Windows；无法连接或系统不支持时为 null，具体错误由命令执行时返回
     */
    private static Boolean getRemoteWindows(AiSandboxRuntimeBO sandbox) {
        if (sandbox.getRemoteWindows() == null) {
            try {
                sandbox.setRemoteWindows(AiSandboxSshClient.isWindowsHost(sandbox.getRemoteConfig()));
            } catch (RuntimeException e) {
                log.warn("[getRemoteWindows][沙箱配置({}) 判断远程主机的系统失败({})]", sandbox.getSandboxConfigId(), e.getMessage());
            }
        }
        return sandbox.getRemoteWindows();
    }

    /**
     * 文件工具的说明：只介绍实际提供的 Read 与 Write、Edit；都没有提供时返回 null
     */
    private static String buildFilePrompt(AiSandboxRuntimeBO sandbox, boolean runner) {
        if (!sandbox.isReadEnabled() && !sandbox.isWriteEnabled()) {
            return null;
        }
        List<String> parts = new ArrayList<>();
        if (sandbox.isReadEnabled()) {
            parts.add(runner ? "Read 读取文本文件（可指定起始行与行数，使用绝对路径）" : "Read 读取文本文件（可指定起始行与行数）");
        }
        if (sandbox.isWriteEnabled()) {
            parts.add("Write 写入文件、Edit 替换文件中的文本，只能写入" + (sandbox.isShared() ? "本会话的工作目录" : "工作目录"));
        }
        // Docker 的镜像里有查找、文本处理命令；Runner 的命令由宿主机决定，不做引导
        return "- " + CollUtil.join(parts, "，") + (!runner && sandbox.isShellEnabled() ? "；查找、批量处理文件用 Bash" : "");
    }

}
