package cn.iocoder.yudao.module.survey.controller.admin.survey.vo.quota;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Schema(description = "管理后台 - 问卷名额列表 Request VO")
@Data
public class SurveyOptionQuotaListReqVO {

    @Schema(description = "问卷编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "问卷编号不能为空")
    private Long surveyId;

    @Schema(description = "题目 Key", example = "q_1")
    private String questionKey;

}
