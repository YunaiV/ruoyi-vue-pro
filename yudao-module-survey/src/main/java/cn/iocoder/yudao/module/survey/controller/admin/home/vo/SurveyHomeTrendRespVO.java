package cn.iocoder.yudao.module.survey.controller.admin.home.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - 问卷首页回收趋势 Response VO")
@Data
public class SurveyHomeTrendRespVO {

    @Schema(description = "日期，格式 yyyy-MM-dd", requiredMode = Schema.RequiredMode.REQUIRED, example = "2026-01-01")
    private String date;

    @Schema(description = "有效答卷数量", requiredMode = Schema.RequiredMode.REQUIRED, example = "12")
    private Long count;

}
