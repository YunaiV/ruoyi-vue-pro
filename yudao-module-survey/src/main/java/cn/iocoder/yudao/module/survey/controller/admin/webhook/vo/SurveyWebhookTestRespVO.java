package cn.iocoder.yudao.module.survey.controller.admin.webhook.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - 问卷 Webhook 测试 Response VO")
@Data
public class SurveyWebhookTestRespVO {

    @Schema(description = "是否成功", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
    private Boolean success;

    @Schema(description = "HTTP 状态码", example = "200")
    private Integer httpStatus;

    @Schema(description = "平台返回码，群机器人返回", example = "0")
    private String platformCode;

    @Schema(description = "响应摘要或错误信息", example = "ok")
    private String message;

    @Schema(description = "耗时，单位：毫秒", requiredMode = Schema.RequiredMode.REQUIRED, example = "120")
    private Long costMs;

}
