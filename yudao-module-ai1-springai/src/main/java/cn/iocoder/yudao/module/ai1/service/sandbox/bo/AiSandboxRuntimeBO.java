package cn.iocoder.yudao.module.ai1.service.sandbox.bo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springaicommunity.agent.common.exec.ExecHandle;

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
     * 沙箱实例编号
     */
    private Long instanceId;
    /**
     * 容器编号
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
     * 容器内的会话工作目录：Shell 的当前目录
     */
    private String containerWorkingDirectory;
    /**
     * 本次执行在容器内启动的后台命令：共享实例在本轮执行收尾时只结束这些命令，不影响同一容器内其它会话的进程
     */
    @Builder.Default
    private List<ExecHandle> backgroundHandles = new CopyOnWriteArrayList<>();

}
