package cn.iocoder.yudao.module.survey.controller.admin.answer.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - 回收站答卷 Response VO")
@Data
public class SurveyAnswerRecycleRespVO extends SurveyAnswerRespVO {

    @Schema(description = "删除时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime deleteTime;

}
