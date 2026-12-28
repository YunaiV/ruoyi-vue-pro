package cn.iocoder.yudao.module.survey.controller.admin.webhook.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - 问卷 Webhook 投递日志 Response VO")
@Data
public class SurveyWebhookLogRespVO {

    @Schema(description = "投递编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "问卷编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long surveyId;

    @Schema(description = "订阅编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "a1b2c3")
    private String webhookId;

    @Schema(description = "渠道预设，参见 SurveyWebhookPresetEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "0")
    private Integer preset;

    @Schema(description = "事件类型，参见 SurveyWebhookEventEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "0")
    private Integer eventType;

    @Schema(description = "答卷编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "2048")
    private Long answerId;

    @Schema(description = "请求地址，已打码", requiredMode = Schema.RequiredMode.REQUIRED, example = "https://example.com/******")
    private String requestUrl;

    @Schema(description = "请求体，仅详情返回", example = "{}")
    private String requestBody;

    @Schema(description = "状态，参见 SurveyWebhookLogStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "20")
    private Integer status;

    @Schema(description = "HTTP 状态码", example = "200")
    private Integer httpStatus;

    @Schema(description = "已发送次数", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer sendCount;

    @Schema(description = "下次重试时间，匿名答卷不返回")
    private LocalDateTime nextRetryTime;

    @Schema(description = "响应结果", example = "ok")
    private String responseBody;

    @Schema(description = "错误信息", example = "连接超时")
    private String errorMessage;

    @Schema(description = "最后发送时间")
    private LocalDateTime lastSendTime;

    @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime createTime;

}
