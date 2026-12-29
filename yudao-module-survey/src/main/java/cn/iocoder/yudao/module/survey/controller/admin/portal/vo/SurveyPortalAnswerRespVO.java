package cn.iocoder.yudao.module.survey.controller.admin.portal.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - 我的答卷 Response VO")
@Data
public class SurveyPortalAnswerRespVO {

    @Schema(description = "提交标识", requiredMode = Schema.RequiredMode.REQUIRED, example = "3f2504e0-4f89-41d3-9a0c-0305e82c3301")
    private String clientAnswerId;

    @Schema(description = "提交时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime endTime;

    @Schema(description = "总分，仅结果页为测评结果时返回", example = "86")
    private BigDecimal totalScore;

    @Schema(description = "状态", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer status;

}
