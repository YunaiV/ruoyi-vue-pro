package cn.iocoder.yudao.module.survey.controller.admin.survey.vo.respondent;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - 问卷未填人数 Response VO")
@Data
public class SurveyRespondentUnfilledCountRespVO {

    @Schema(description = "应填人数", requiredMode = Schema.RequiredMode.REQUIRED, example = "100")
    private Integer respondentCount;

    @Schema(description = "已填人数", requiredMode = Schema.RequiredMode.REQUIRED, example = "60")
    private Integer filledCount;

    @Schema(description = "未填人数", requiredMode = Schema.RequiredMode.REQUIRED, example = "40")
    private Integer unfilledCount;

    @Schema(description = "未填人数中没有邮箱的人数", requiredMode = Schema.RequiredMode.REQUIRED, example = "2")
    private Integer noMailCount;

    @Schema(description = "是否匿名", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
    private Boolean anonymous;

}
