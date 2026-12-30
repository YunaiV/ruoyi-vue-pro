package cn.iocoder.yudao.module.survey.controller.admin.webhook.vo;

import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.survey.enums.webhook.SurveyWebhookMethodEnum;
import cn.iocoder.yudao.module.survey.enums.webhook.SurveyWebhookPresetEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "管理后台 - 问卷 Webhook 测试 Request VO")
@Data
public class SurveyWebhookTestReqVO {

    @Schema(description = "问卷编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "问卷编号不能为空")
    private Long surveyId;

    @Schema(description = "订阅编号；地址或密钥为空时，使用该订阅已保存的值", example = "a1b2c3")
    private String webhookId;

    @Schema(description = "渠道预设，参见 SurveyWebhookPresetEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "0")
    @NotNull(message = "渠道预设不能为空")
    @InEnum(SurveyWebhookPresetEnum.class)
    private Integer preset;

    @Schema(description = "请求方式，参见 SurveyWebhookMethodEnum 枚举；为空时使用该订阅已保存的值", example = "POST")
    @InEnum(value = SurveyWebhookMethodEnum.class, message = "请求方式必须是 {value}")
    private String method;

    @Schema(description = "推送地址", example = "https://example.com/hook")
    @Size(max = 500, message = "推送地址长度不能超过 500 个字符")
    private String url;

    @Schema(description = "签名密钥", example = "SEC123")
    @Size(max = 128, message = "签名密钥长度不能超过 128 个字符")
    private String secret;

}
