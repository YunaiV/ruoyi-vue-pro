package cn.iocoder.yudao.module.survey.controller.admin.survey.vo.setting;

import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.survey.enums.webhook.SurveyWebhookEventEnum;
import cn.iocoder.yudao.module.survey.enums.webhook.SurveyWebhookMethodEnum;
import cn.iocoder.yudao.module.survey.enums.webhook.SurveyWebhookPresetEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - 问卷 Webhook 更新 Request VO")
@Data
public class SurveySettingUpdateWebhooksReqVO {

    @Schema(description = "问卷编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "问卷编号不能为空")
    private Long surveyId;

    @Schema(description = "Webhook 列表", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "Webhook 列表不能为空")
    @Valid
    private List<Webhook> webhooks;

    @Schema(description = "Webhook")
    @Data
    public static class Webhook {

        @Schema(description = "Webhook 编号，新增时为空", example = "a1b2c3")
        private String id;

        @Schema(description = "名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "推送到 CRM")
        @NotBlank(message = "Webhook 名称不能为空")
        @Size(max = 50, message = "Webhook 名称长度不能超过 50 个字符")
        private String name;

        @Schema(description = "渠道预设，参见 SurveyWebhookPresetEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "0")
        @NotNull(message = "渠道预设不能为空")
        @InEnum(value = SurveyWebhookPresetEnum.class, message = "渠道预设必须是 {value}")
        private Integer preset;

        @Schema(description = "是否启用", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
        @NotNull(message = "是否启用不能为空")
        private Boolean enabled;

        @Schema(description = "订阅事件，参见 SurveyWebhookEventEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "[0]")
        @NotEmpty(message = "订阅事件不能为空")
        @InEnum(value = SurveyWebhookEventEnum.class, message = "订阅事件必须是 {value}")
        private List<Integer> events;

        @Schema(description = "请求方式，参见 SurveyWebhookMethodEnum 枚举；为空时按 POST 处理，群机器人固定为 POST", example = "POST")
        @InEnum(value = SurveyWebhookMethodEnum.class, message = "请求方式必须是 {value}")
        private String method;

        @Schema(description = "推送地址", requiredMode = Schema.RequiredMode.REQUIRED, example = "https://www.iocoder.cn/webhook")
        @NotBlank(message = "推送地址不能为空")
        @Size(max = 500, message = "推送地址长度不能超过 500 个字符")
        private String url;

        @Schema(description = "签名密钥；通用 JSON 新增时为空则自动生成，修改时沿用原密钥；钉钉、飞书为空时不加签", example = "SEC123456")
        @Size(max = 128, message = "签名密钥长度不能超过 128 个字符")
        private String secret;

        @Schema(description = "是否重新生成签名密钥，仅通用 JSON 使用", example = "false")
        private Boolean resetSecret;

    }

}
