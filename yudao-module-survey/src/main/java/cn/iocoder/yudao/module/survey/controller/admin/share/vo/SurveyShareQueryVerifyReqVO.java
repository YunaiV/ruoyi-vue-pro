package cn.iocoder.yudao.module.survey.controller.admin.share.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "匿名访问 - 公开查询页验证 Request VO")
@Data
public class SurveyShareQueryVerifyReqVO {

    @Schema(description = "查询码", requiredMode = Schema.RequiredMode.REQUIRED, example = "aB3dE6gH_a1b2c3d4e5")
    @NotBlank(message = "查询码不能为空")
    @Size(max = 64, message = "查询码不正确")
    private String queryCode;

    @Schema(description = "查询密码，未设置密码时可为空", example = "123456")
    @Size(max = 32, message = "查询密码长度不能超过 32 个字符")
    private String password;

}
