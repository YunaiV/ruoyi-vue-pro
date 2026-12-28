package cn.iocoder.yudao.module.lms.job.plan;

import cn.iocoder.yudao.framework.quartz.core.handler.JobHandler;
import cn.iocoder.yudao.framework.tenant.core.job.TenantJob;
import cn.iocoder.yudao.module.lms.service.plan.LmsPlanService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

/**
 * LMS 培训计划到期结算 Job
 *
 * @author 芋道源码
 */
@Component
public class LmsPlanExpireJob implements JobHandler {

    @Resource
    private LmsPlanService planService;

    @Override
    @TenantJob
    public String execute(String param) {
        int count = planService.finishExpiredPlans();
        return String.format("结算到期计划 %s 个", count);
    }

}
