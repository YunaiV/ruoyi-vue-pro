package cn.iocoder.yudao.module.survey.controller.admin.survey.vo.draft;

import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyQuestion;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - AI 生成题目 Response VO")
@Data
public class SurveyAiGenerateRespVO {

    @Schema(description = "大纲，OUTLINE 阶段返回")
    private List<OutlineItem> outlines;

    @Schema(description = "题目，QUESTIONS 阶段返回")
    private List<SurveyQuestion> questions;

    @Schema(description = "大纲项")
    @Data
    public static class OutlineItem {

        @Schema(description = "题目标题", requiredMode = Schema.RequiredMode.REQUIRED, example = "您对本次服务的总体评价")
        private String title;

        @Schema(description = "题型，参见 SurveyQuestionTypeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "rate")
        private String type;

    }

}
