package cn.iocoder.yudao.module.survey.controller.admin.share.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "匿名访问 - 公开统计报表验证 Request VO")
@Data
public class SurveyShareReportVerifyReqVO {

    @Schema(description = "问卷短码", requiredMode = Schema.RequiredMode.REQUIRED, example = "aB3dE6gH")
    @NotBlank(message = "问卷短码不能为空")
    @Size(max = 64, message = "问卷短码不能超过 64 个字符")
    private String code;

    @Schema(description = "访问密码，未设置密码时可为空", example = "123456")
    @Size(max = 32, message = "访问密码不能超过 32 个字符")
    private String password;

}
