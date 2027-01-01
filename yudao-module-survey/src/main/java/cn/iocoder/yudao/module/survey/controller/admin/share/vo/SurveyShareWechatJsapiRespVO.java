package cn.iocoder.yudao.module.survey.controller.admin.share.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "匿名访问 - 公开问卷微信 JS-SDK 签名 Response VO")
@Data
public class SurveyShareWechatJsapiRespVO {

    @Schema(description = "微信公众号的 appId", requiredMode = Schema.RequiredMode.REQUIRED, example = "wx5b23ba7a5589ecbb")
    private String appId;

    @Schema(description = "时间戳，单位：秒", requiredMode = Schema.RequiredMode.REQUIRED, example = "1798761600")
    private Long timestamp;

    @Schema(description = "随机串", requiredMode = Schema.RequiredMode.REQUIRED, example = "Wm3WZYTPz0wzccnW")
    private String nonceStr;

    @Schema(description = "签名", requiredMode = Schema.RequiredMode.REQUIRED, example = "0f9de62fce790f9a083d5c99e95740ceb90c27ed")
    private String signature;

}
