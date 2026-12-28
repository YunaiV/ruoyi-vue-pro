package cn.iocoder.yudao.module.survey.controller.admin.template.vo;

import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.survey.enums.template.SurveyTemplateTypeEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - 问卷另存为模板 Request VO")
@Data
public class SurveyTemplateCreateFromSurveyReqVO {

    @Schema(description = "问卷编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "问卷编号不能为空")
    private Long surveyId;

    @Schema(description = "类型，参见 SurveyTemplateTypeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "模板类型不能为空")
    @InEnum(SurveyTemplateTypeEnum.class)
    private Integer type;

    @Schema(description = "名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "客户满意度调查")
    @NotBlank(message = "模板名称不能为空")
    @Size(max = 100, message = "模板名称长度不能超过 100 个字符")
    private String name;

    @Schema(description = "分类，参见 survey_template_category 字典", example = "general")
    @Size(max = 32, message = "分类长度不能超过 32 个字符")
    private String category;

    @Schema(description = "题目 Key 列表，保存为常用题组时必填")
    @Size(max = 100, message = "常用题组最多 100 道题")
    private List<String> questionKeys;

}
