package cn.iocoder.yudao.module.survey.controller.admin.share.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "匿名访问 - 公开问卷短信验证码发送 Request VO")
@Data
public class SurveyShareSmsCodeSendReqVO extends SurveyShareGateReqVO {

    @Schema(description = "手机号题的 Key", requiredMode = Schema.RequiredMode.REQUIRED, example = "q_mobile")
    @NotBlank(message = "题目不能为空")
    @Size(max = 32, message = "题目不正确")
    private String questionKey;

    @Schema(description = "手机号", requiredMode = Schema.RequiredMode.REQUIRED, example = "15601691300")
    @NotBlank(message = "手机号不能为空")
    @Size(max = 32, message = "手机号格式不正确")
    private String mobile;

}
