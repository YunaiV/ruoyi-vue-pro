package cn.iocoder.yudao.module.ai1.job.automation;

import cn.iocoder.yudao.framework.quartz.core.handler.JobHandler;
import cn.iocoder.yudao.framework.tenant.core.job.TenantJob;
import cn.iocoder.yudao.module.ai1.service.automation.AiAutomationService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

/**
 * AI 定时任务调度 Job：触发到点的定时任务
 *
 * @author 芋道源码
 */
@Component
public class AiAutomationTriggerJob implements JobHandler {

    @Resource
    private AiAutomationService automationService;

    @Override
    @TenantJob
    public String execute(String param) {
        int count = automationService.triggerDueAutomations();
        return String.format("AI 定时任务调度：触发 %s 个定时任务", count);
    }

}
