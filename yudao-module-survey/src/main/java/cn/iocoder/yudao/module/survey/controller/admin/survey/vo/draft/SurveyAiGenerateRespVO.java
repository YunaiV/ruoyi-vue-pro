package cn.iocoder.yudao.module.survey.controller.admin.survey.vo.draft;

import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyQuestion;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - AI 生成题目 Response VO")
@Data
public class SurveyAiGenerateRespVO {

    @Schema(description = "题目列表", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<SurveyQuestion> questions;

}
