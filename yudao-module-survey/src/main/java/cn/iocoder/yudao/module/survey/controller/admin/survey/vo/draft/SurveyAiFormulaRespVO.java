package cn.iocoder.yudao.module.survey.controller.admin.survey.vo.draft;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - AI 生成公式 Response VO")
@Data
public class SurveyAiFormulaRespVO {

    @Schema(description = "公式", requiredMode = Schema.RequiredMode.REQUIRED, example = "{q_1} * {q_2} + {q_3}")
    private String expression;

}
