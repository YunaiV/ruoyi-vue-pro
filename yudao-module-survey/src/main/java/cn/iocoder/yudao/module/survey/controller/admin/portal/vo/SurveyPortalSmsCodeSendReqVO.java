package cn.iocoder.yudao.module.survey.controller.admin.portal.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "管理后台 - 内部问卷短信验证码发送 Request VO")
@Data
public class SurveyPortalSmsCodeSendReqVO {

    @Schema(description = "问卷编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "问卷编号不能为空")
    private Long surveyId;

    @Schema(description = "手机号题的 Key", requiredMode = Schema.RequiredMode.REQUIRED, example = "q_mobile")
    @NotBlank(message = "题目不能为空")
    @Size(max = 32, message = "题目不正确")
    private String questionKey;

    @Schema(description = "手机号", requiredMode = Schema.RequiredMode.REQUIRED, example = "15601691300")
    @NotBlank(message = "手机号不能为空")
    @Size(max = 32, message = "手机号格式不正确")
    private String mobile;

}
