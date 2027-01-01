package cn.iocoder.yudao.module.survey.controller.admin.share.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "匿名访问 - 公开问卷微信授权验证 Request VO")
@Data
public class SurveyShareWechatVerifyReqVO {

    @Schema(description = "问卷短码", requiredMode = Schema.RequiredMode.REQUIRED, example = "aB3dE6gH")
    @NotBlank(message = "问卷短码不能为空")
    @Size(max = 32, message = "问卷短码不正确")
    private String code;

    @Schema(description = "渠道码", example = "wechat")
    @Size(max = 64, message = "渠道码不正确")
    private String channelCode;

    @Schema(description = "微信授权码", requiredMode = Schema.RequiredMode.REQUIRED, example = "081KpA000HqJ3S1nUq100iYv2T2KpA0p")
    @NotBlank(message = "微信授权码不能为空")
    private String wechatCode;

    @Schema(description = "微信授权的 state", requiredMode = Schema.RequiredMode.REQUIRED, example = "9b2ffbc1-7425-4155-9894-9d5c08541d62")
    @NotBlank(message = "微信授权的 state 不能为空")
    private String wechatState;

    @Schema(description = "发起授权时的回调地址", requiredMode = Schema.RequiredMode.REQUIRED, example = "https://www.iocoder.cn/survey/share/aB3dE6gH")
    @NotBlank(message = "回调地址不能为空")
    private String redirectUri;

}
