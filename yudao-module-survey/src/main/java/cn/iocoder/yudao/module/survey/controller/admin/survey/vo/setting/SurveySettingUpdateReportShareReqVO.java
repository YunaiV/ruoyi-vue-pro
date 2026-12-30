package cn.iocoder.yudao.module.survey.controller.admin.survey.vo.setting;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "管理后台 - 问卷公开统计报表更新 Request VO")
@Data
public class SurveySettingUpdateReportShareReqVO {

    @Schema(description = "问卷编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "问卷编号不能为空")
    private Long surveyId;

    @Schema(description = "是否开启", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
    @NotNull(message = "是否开启不能为空")
    private Boolean enabled;

    @Schema(description = "访问密码，为空表示无需密码", example = "123456")
    @Size(max = 32, message = "访问密码不能超过 32 个字符")
    private String password;

}
