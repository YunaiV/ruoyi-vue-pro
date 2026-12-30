package cn.iocoder.yudao.module.lms.job.plan;

import cn.iocoder.yudao.framework.quartz.core.handler.JobHandler;
import cn.iocoder.yudao.framework.tenant.core.job.TenantJob;
import cn.iocoder.yudao.module.lms.service.plan.LmsPlanService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

/**
 * LMS 培训计划开班提醒 Job
 *
 * @author 芋道源码
 */
@Component
public class LmsPlanStartRemindJob implements JobHandler {

    @Resource
    private LmsPlanService planService;

    @Override
    @TenantJob
    public String execute(String param) {
        int count = planService.sendStartRemindPlans();
        return String.format("发送开班提醒计划 %s 个", count);
    }

}
