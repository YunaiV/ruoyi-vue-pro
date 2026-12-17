package cn.iocoder.yudao.module.ai1.service.sandbox.bo;

import cn.iocoder.yudao.module.ai1.dal.dataobject.sandbox.AiSandboxConfigDO;
import cn.iocoder.yudao.module.ai1.framework.ai.core.sandbox.AiExecHandle;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;

import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * AI 沙箱的本次执行运行信息：执行前确保就绪后得到，供工具装配与本轮执行收尾
 *
 * @author 芋道源码
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AiSandboxRuntimeBO {

    /**
     * 租户编号；关闭多租户时为空
     */
    private Long tenantId;
    /**
     * 会话用户编号：工具每次调用前按它复核配置的可用用户
     */
    private Long userId;
    /**
     * 沙箱配置编号
     */
    private Long sandboxConfigId;
    /**
     * 执行后端
     *
     * 枚举 {@link cn.iocoder.yudao.module.ai1.enums.sandbox.AiSandboxBackendTypeEnum}
     */
    private Integer backendType;
    /**
     * 远程 Runner 的连接配置：含凭据，只在服务内装配 Shell 执行器时使用，不输出到日志与响应；其它后端为空
     */
    @ToString.Exclude
    private AiSandboxConfigDO.BackendConfig remoteConfig;
    /**
     * 远程 Runner 的远端是否是 Windows：提供 Shell 时，生成系统指令前连接判断一次，本轮复用；为空表示未判断或无法连接
     */
    private Boolean remoteWindows;
    /**
     * 沙箱实例编号
     */
    private Long instanceId;
    /**
     * 容器编号；Runner 没有容器，为空
     */
    private String containerId;
    /**
     * 是否共享实例：同一用户在同一 Agent 下的多个会话共用一个容器
     */
    private boolean shared;
    /**
     * 会话编号
     */
    private Long sessionId;
    /**
     * 宿主侧的实例目录：挂载到容器的 /workspace
     */
    private Path workspacePath;
    /**
     * 宿主侧的会话目录（对应容器内的会话工作目录）；独立实例即实例目录，共享实例为其下的会话子目录
     */
    private Path sessionWorkspacePath;
    /**
     * 工具看到的会话工作目录：Shell 的当前目录、Write 的写入范围；Docker 为容器内路径，Runner 为宿主机路径
     */
    private String containerWorkingDirectory;
    /**
     * 是否提供命令执行工具（Bash、BashOutput、KillShell）：取自装配时的沙箱配置
     */
    private boolean shellEnabled;
    /**
     * 是否提供文件读取工具（Read）：取自装配时的沙箱配置；关闭时不同步技能快照，技能改由 read_skill 读取
     */
    private boolean readEnabled;
    /**
     * 是否提供文件写入工具（Write、Edit）：取自装配时的沙箱配置
     */
    private boolean writeEnabled;
    /**
     * 本轮的技能快照：执行前按会话用户同步，本轮的 Read、Bash 都使用这一份；没有可用技能、或本轮同步失败时为空
     */
    private AiSandboxSkillSnapshotBO skillSnapshot;
    /**
     * 本轮技能同步失败的说明：旧快照已移除，本轮不提供技能；为空表示没有失败
     */
    private String skillError;
    /**
     * 本次执行在容器内启动的后台命令：共享实例在本轮执行收尾时只结束这些命令，不影响同一容器内其它会话的进程
     */
    @Builder.Default
    private List<AiExecHandle> backgroundHandles = new CopyOnWriteArrayList<>();

}
