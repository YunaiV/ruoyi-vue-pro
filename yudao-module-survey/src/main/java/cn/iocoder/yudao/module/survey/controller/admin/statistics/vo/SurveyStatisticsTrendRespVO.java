package cn.iocoder.yudao.module.survey.controller.admin.statistics.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - 问卷回收趋势 Response VO")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class SurveyStatisticsTrendRespVO {

    @Schema(description = "时间，整点或零点", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime time;

    @Schema(description = "有效答卷数", requiredMode = Schema.RequiredMode.REQUIRED, example = "10")
    private Long count;

}
