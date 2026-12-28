package cn.iocoder.yudao.module.survey.controller.admin.survey.vo.survey;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - 问卷状态数量 Response VO")
@Data
public class SurveyStatusCountRespVO {

    @Schema(description = "全部数量", requiredMode = Schema.RequiredMode.REQUIRED, example = "10")
    private Long total;

    @Schema(description = "草稿数量", requiredMode = Schema.RequiredMode.REQUIRED, example = "3")
    private Long draft;

    @Schema(description = "收集中数量", requiredMode = Schema.RequiredMode.REQUIRED, example = "5")
    private Long collecting;

    @Schema(description = "已暂停数量", requiredMode = Schema.RequiredMode.REQUIRED, example = "2")
    private Long paused;

}
