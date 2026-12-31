package cn.iocoder.yudao.module.survey.controller.admin.survey.vo.draft;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - 问卷发布检查 Response VO")
@Data
public class SurveyPublishCheckRespVO {

    @Schema(description = "编码", requiredMode = Schema.RequiredMode.REQUIRED, example = "E01")
    private String code;

    @Schema(description = "提示", requiredMode = Schema.RequiredMode.REQUIRED, example = "请至少添加 1 道题目")
    private String message;

    @Schema(description = "定位目标：question、logic、evaluation、setting、booking、respondent、query、survey", requiredMode = Schema.RequiredMode.REQUIRED, example = "question")
    private String target;

    @Schema(description = "题目 Key", example = "q_a1b2c3d4")
    private String questionKey;

    @Schema(description = "逻辑规则编号", example = "r_1")
    private String ruleId;

}
