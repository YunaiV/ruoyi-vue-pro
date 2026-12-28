package cn.iocoder.yudao.module.survey.controller.admin.answer.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

@Schema(description = "管理后台 - 答卷状态更新结果 Response VO")
@Data
public class SurveyAnswerUpdateStatusRespVO {

    @Schema(description = "成功数量", requiredMode = Schema.RequiredMode.REQUIRED, example = "8")
    private Integer success = 0;

    @Schema(description = "跳过数量，已是目标状态", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer skipped = 0;

    @Schema(description = "失败列表", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<Failure> failures = new ArrayList<>();

    @Schema(description = "失败的答卷")
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Failure {

        @Schema(description = "答卷编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
        private Long id;

        @Schema(description = "失败原因", requiredMode = Schema.RequiredMode.REQUIRED, example = "名额已满")
        private String message;

    }

}
