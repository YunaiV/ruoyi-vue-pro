package cn.iocoder.yudao.module.survey.controller.admin.survey.vo.draft;

import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyQuestion;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - AI 流式生成题目 Response VO")
@Data
public class SurveyAiGenerateStreamRespVO {

    @Schema(description = "本次新增的正文片段", example = "{\"questions\":[")
    private String delta;

    @Schema(description = "本次新增的思考片段；模型不支持时为空", example = "先确定问卷的目标人群")
    private String reasoning;

    @Schema(description = "是否已结束", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
    private Boolean finished;

    @Schema(description = "完整的题目列表，仅结束时返回")
    private List<SurveyQuestion> questions;

}
