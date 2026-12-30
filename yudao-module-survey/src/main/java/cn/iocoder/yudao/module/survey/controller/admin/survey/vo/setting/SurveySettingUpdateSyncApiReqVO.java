package cn.iocoder.yudao.module.survey.controller.admin.survey.vo.setting;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Schema(description = "管理后台 - 问卷开放数据同步 API 更新 Request VO")
@Data
public class SurveySettingUpdateSyncApiReqVO {

    @Schema(description = "问卷编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "问卷编号不能为空")
    private Long surveyId;

    @Schema(description = "是否开启；首次开启时自动生成密钥", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
    @NotNull(message = "是否开启不能为空")
    private Boolean enabled;

    @Schema(description = "是否重新生成密钥，原密钥立即失效", example = "false")
    private Boolean resetApiKey;

}
