package cn.iocoder.yudao.module.survey.controller.admin.survey.vo.draft;

import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyQuestion;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - Excel 导入题目 Response VO")
@Data
public class SurveyQuestionImportRespVO {

    @Schema(description = "解析成功的题目列表", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<SurveyQuestion> questions;

    @Schema(description = "解析失败的行", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<RowError> errors;

    @Schema(description = "行错误")
    @Data
    public static class RowError {

        @Schema(description = "Excel 行号，从 1 开始", requiredMode = Schema.RequiredMode.REQUIRED, example = "3")
        private Integer row;

        @Schema(description = "错误原因", requiredMode = Schema.RequiredMode.REQUIRED, example = "题型不正确")
        private String message;

    }

}
