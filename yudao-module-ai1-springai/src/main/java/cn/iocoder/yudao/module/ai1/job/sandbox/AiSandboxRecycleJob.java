package cn.iocoder.yudao.module.ai1.job.sandbox;

import cn.iocoder.yudao.framework.quartz.core.handler.JobHandler;
import cn.iocoder.yudao.framework.tenant.core.job.TenantJob;
import cn.iocoder.yudao.module.ai1.service.sandbox.AiSandboxInstanceService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

/**
 * AI 沙箱回收 Job：同一 Job 分两段
 *
 * 1. 实例段：回收闲置的容器，只回收容器，不删除会话、消息与目录
 * 2. 目录段：清理已删除会话的目录，与容器回收分开
 *
 * @author 芋道源码
 */
@Component
public class AiSandboxRecycleJob implements JobHandler {

    @Resource
    private AiSandboxInstanceService sandboxInstanceService;

    @Override
    @TenantJob
    public String execute(String param) {
        // TODO @AI：recycleIdleSandboxInstanceList；
        int recycleCount = sandboxInstanceService.recycleIdleSandboxInstances();
        // TODO @AI：cleanDeletedSessionSandboxWorkspaceList；
        int cleanCount = sandboxInstanceService.cleanDeletedSessionSandboxWorkspaces();
        return String.format("AI 沙箱回收：回收 %s 个闲置容器，清理 %s 个已删除会话的目录", recycleCount, cleanCount);
    }

}
