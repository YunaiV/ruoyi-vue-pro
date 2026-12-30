package cn.iocoder.yudao.module.survey.controller.admin.statistics.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Schema(description = "管理后台 - 问卷交叉分析 Request VO")
@Data
public class SurveyStatisticsCrossReqVO {

    @Schema(description = "问卷编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "问卷编号不能为空")
    private Long surveyId;

    @Schema(description = "行变量：题目 Key、题目 Key.行 Key、$channel、$dept 或 $level", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "q_1")
    @NotEmpty(message = "行变量不能为空")
    private String rowKey;

    @Schema(description = "列变量，取值同行变量，不能与行变量是同一道题", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "q_2")
    @NotEmpty(message = "列变量不能为空")
    private String columnKey;

}
