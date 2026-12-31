package cn.iocoder.yudao.module.survey.controller.admin.share.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "匿名访问 - 公开问卷门禁 Request VO")
@Data
public class SurveyShareGateReqVO {

    @Schema(description = "问卷短码", requiredMode = Schema.RequiredMode.REQUIRED, example = "aB3dE6gH")
    @NotBlank(message = "问卷短码不能为空")
    @Size(max = 32, message = "问卷短码不正确")
    private String code;

    @Schema(description = "访问密码", example = "123456")
    @Size(max = 32, message = "访问密码长度不能超过 32 个字符")
    private String password;

    @Schema(description = "外部凭证", example = "15601691300")
    @Size(max = 128, message = "凭证长度不能超过 128 个字符")
    private String extKey;

    @Schema(description = "专属链接携带的凭证，优先于 extKey", example = "8KQ2M7XW4TRB")
    @Size(max = 128, message = "专属链接凭证长度不能超过 128 个字符")
    private String k;

    @Schema(description = "渠道码", example = "wechat")
    @Size(max = 64, message = "渠道码不正确")
    private String channelCode;

}
