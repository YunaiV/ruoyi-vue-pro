package cn.iocoder.yudao.module.survey.controller.admin.home.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - 问卷首页概要 Response VO")
@Data
public class SurveyHomeSummaryRespVO {

    @Schema(description = "我负责或协作的问卷数量", requiredMode = Schema.RequiredMode.REQUIRED, example = "10")
    private Long surveyCount;

    @Schema(description = "收集中的问卷数量", requiredMode = Schema.RequiredMode.REQUIRED, example = "3")
    private Long collectingCount;

    @Schema(description = "累计有效答卷数量，不含仅可编辑的问卷", requiredMode = Schema.RequiredMode.REQUIRED, example = "200")
    private Long answerCount;

    @Schema(description = "今日有效答卷数量，不含仅可编辑的问卷", requiredMode = Schema.RequiredMode.REQUIRED, example = "12")
    private Long todayAnswerCount;

}
