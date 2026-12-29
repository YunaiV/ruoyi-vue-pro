package cn.iocoder.yudao.module.survey.controller.admin.statistics.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - 问卷作答内容 Response VO")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class SurveyTextStatRespVO {

    @Schema(description = "答卷编号；匿名为空", example = "1024")
    private Long answerId;

    @Schema(description = "作答内容", requiredMode = Schema.RequiredMode.REQUIRED, example = "希望增加夜宵")
    private String value;

    @Schema(description = "提交时间；匿名时只精确到天", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime endTime;

}
