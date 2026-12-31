package cn.iocoder.yudao.module.survey.controller.admin.share.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "匿名访问 - 分享验证 Response VO")
@Data
public class SurveyShareVerifyRespVO {

    @Schema(description = "访问凭证，后续请求通过 Share-Token 请求头携带", requiredMode = Schema.RequiredMode.REQUIRED, example = "0d5f1c7e9a3b4c6d8e2f1a0b9c8d7e6f")
    private String shareToken;

    @Schema(description = "有效时长，单位：秒；每次使用后重新计算", requiredMode = Schema.RequiredMode.REQUIRED, example = "86400")
    private Long expiresIn;

}
