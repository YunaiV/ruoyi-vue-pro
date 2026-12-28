package cn.iocoder.yudao.module.survey.controller.admin.webhook.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.survey.enums.webhook.SurveyWebhookLogStatusEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Schema(description = "管理后台 - 问卷 Webhook 投递日志分页 Request VO")
@Data
public class SurveyWebhookLogPageReqVO extends PageParam {

    @Schema(description = "问卷编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "问卷编号不能为空")
    private Long surveyId;

    @Schema(description = "订阅编号", example = "a1b2c3")
    private String webhookId;

    @Schema(description = "状态，参见 SurveyWebhookLogStatusEnum 枚举", example = "20")
    @InEnum(SurveyWebhookLogStatusEnum.class)
    private Integer status;

}
