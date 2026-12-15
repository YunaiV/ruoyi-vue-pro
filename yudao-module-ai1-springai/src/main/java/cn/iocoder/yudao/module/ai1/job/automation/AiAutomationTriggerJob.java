package cn.iocoder.yudao.module.ai1.job.automation;

import cn.iocoder.yudao.framework.quartz.core.handler.JobHandler;
import cn.iocoder.yudao.framework.tenant.core.job.TenantJob;
import cn.iocoder.yudao.module.ai1.service.automation.AiAutomationService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

// TODO @AI：这里过度注释了，还是保持下风格哈。
/**
 * AI 定时任务调度 Job：扫描运行中的定时任务，Cron 到点的以「定时触发」异步执行一次
 *
 * 1. 采用固定 Job 扫描、以定时任务表为准：增删改、启停只改业务表，不像 IoT 场景规则那样给每个任务注册 Quartz Job，免去两边同步与不一致
 * 2. 默认每分钟扫描一次，触发精度为分钟；同一任务每次扫描最多触发一次，秒级 Cron 在一分钟内也只执行一次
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
