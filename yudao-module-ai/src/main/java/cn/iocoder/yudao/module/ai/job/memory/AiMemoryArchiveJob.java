package cn.iocoder.yudao.module.ai.job.memory;

import cn.iocoder.yudao.framework.quartz.core.handler.JobHandler;
import cn.iocoder.yudao.framework.tenant.core.job.TenantJob;
import cn.iocoder.yudao.module.ai.service.memory.AiAgentMemoryArchiveService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

/**
 * AI 长期记忆归档 Job
 *
 * @author 芋道源码
 */
@Component
public class AiMemoryArchiveJob implements JobHandler {

    @Resource
    private AiAgentMemoryArchiveService memoryArchiveService;

    @Override
    @TenantJob
    public String execute(String param) {
        int count = memoryArchiveService.archiveMemory();
        return String.format("AI 长期记忆归档：归档 %s 个用户", count);
    }

}
