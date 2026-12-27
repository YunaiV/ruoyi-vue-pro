package cn.iocoder.yudao.module.survey.job;

import cn.iocoder.yudao.framework.quartz.core.handler.JobHandler;
import cn.iocoder.yudao.framework.tenant.core.job.TenantJob;
import cn.iocoder.yudao.module.survey.service.webhook.SurveyWebhookSendService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

/**
 * 问卷 Webhook 补偿 Job：重发到期未成功、以及发送途中宕机的投递
 *
 * @author 芋道源码
 */
@Component
public class SurveyWebhookRetryJob implements JobHandler {

    @Resource
    private SurveyWebhookSendService webhookSendService;

    @Override
    @TenantJob
    public String execute(String param) {
        int count = webhookSendService.retryWebhookList();
        return String.format("重发 Webhook 投递 %s 条", count);
    }

}
