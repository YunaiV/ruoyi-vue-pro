package cn.iocoder.yudao.module.survey.controller.admin.survey.vo.draft;

import cn.iocoder.yudao.module.survey.framework.engine.core.logic.SurveyFormulaEngine;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - AI 生成公式 Request VO")
@Data
public class SurveyAiFormulaReqVO {

    @Schema(description = "问卷编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "问卷编号不能为空")
    private Long surveyId;

    @Schema(description = "公式需求", requiredMode = Schema.RequiredMode.REQUIRED, example = "单价乘以数量再加运费")
    @NotBlank(message = "公式需求不能为空")
    @Size(max = 500, message = "公式需求长度不能超过 500 个字符")
    private String prompt;

    @Schema(description = "可引用的前置题目列表", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "可引用的题目不能为空")
    @Size(max = 1000, message = "可引用的题目不能超过 1000 个")
    @Valid
    private List<Reference> references;

    @Schema(description = "可引用的题目或子项")
    @Data
    public static class Reference {

        @Schema(description = "引用标记", requiredMode = Schema.RequiredMode.REQUIRED, example = "{q_1.r_1}")
        @NotBlank(message = "引用标记不能为空")
        @Pattern(regexp = SurveyFormulaEngine.REFERENCE_REGEX, message = "引用标记格式不正确")
        private String token;

        @Schema(description = "标题", requiredMode = Schema.RequiredMode.REQUIRED, example = "单价")
        @NotBlank(message = "引用标题不能为空")
        @Size(max = 500, message = "引用标题长度不能超过 500 个字符")
        private String label;

        @Schema(description = "是否为多行列表，只能放在聚合函数内", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
        @NotNull(message = "是否为多行列表不能为空")
        private Boolean list;

    }

}
