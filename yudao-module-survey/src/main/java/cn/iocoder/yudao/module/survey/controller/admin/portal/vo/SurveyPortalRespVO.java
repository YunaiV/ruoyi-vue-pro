package cn.iocoder.yudao.module.survey.controller.admin.portal.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - 我的问卷 Response VO")
@Data
public class SurveyPortalRespVO {

    @Schema(description = "问卷编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long surveyId;

    @Schema(description = "问卷标题", requiredMode = Schema.RequiredMode.REQUIRED, example = "员工满意度调查")
    private String title;

    @Schema(description = "是否匿名", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
    private Boolean anonymous;

    @Schema(description = "截止时间")
    private LocalDateTime endTime;

    @Schema(description = "已提交次数", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer submitCount;

    @Schema(description = "每人限填次数", example = "1")
    private Integer perRespondentLimit;

    @Schema(description = "最后提交时间，匿名问卷不返回")
    private LocalDateTime lastSubmitTime;

    @Schema(description = "是否可继续填写", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
    private Boolean canSubmit;

}
