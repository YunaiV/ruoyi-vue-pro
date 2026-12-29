package cn.iocoder.yudao.module.survey.controller.admin.survey.vo.respondent;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

@Schema(description = "管理后台 - 问卷外部填报对象导入 Response VO")
@Data
public class SurveyRespondentImportRespVO {

    @Schema(description = "新增数量", requiredMode = Schema.RequiredMode.REQUIRED, example = "10")
    private Integer createCount = 0;

    @Schema(description = "更新数量", requiredMode = Schema.RequiredMode.REQUIRED, example = "2")
    private Integer updateCount = 0;

    @Schema(description = "跳过数量", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer skipCount = 0;

    @Schema(description = "失败的行", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<Failure> failures = new ArrayList<>();

    @Schema(description = "失败的行")
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Failure {

        @Schema(description = "Excel 行号", requiredMode = Schema.RequiredMode.REQUIRED, example = "2")
        private Integer row;

        @Schema(description = "原因", requiredMode = Schema.RequiredMode.REQUIRED, example = "凭证格式不正确")
        private String message;

    }

}
