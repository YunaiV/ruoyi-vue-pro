package cn.iocoder.yudao.module.survey.controller.admin.survey.vo.setting;

import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyEvaluationConfig;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Schema(description = "管理后台 - 问卷测评设置更新 Request VO")
@Data
public class SurveySettingUpdateEvaluationReqVO {

    @Schema(description = "问卷编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "问卷编号不能为空")
    private Long surveyId;

    @Schema(description = "测评设置", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "测评设置不能为空")
    private SurveyEvaluationConfig evaluation;

}
