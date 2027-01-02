package cn.iocoder.yudao.module.survey.controller.admin.template.vo;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.survey.enums.template.SurveyTemplateTypeEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Schema(description = "管理后台 - 问卷模板分页 Request VO")
@Data
public class SurveyTemplatePageReqVO extends PageParam {

    @Schema(description = "类型，参见 SurveyTemplateTypeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "模板类型不能为空")
    @InEnum(SurveyTemplateTypeEnum.class)
    private Integer type;

    @Schema(description = "名称，模糊匹配", example = "满意度")
    private String name;

    @Schema(description = "分类，参见 survey_template_category 字典", example = "general")
    private String category;

    @Schema(description = "标签，精确匹配", example = "满意度")
    private String tag;

    @Schema(description = "状态，参见 CommonStatusEnum 枚举", example = "0")
    @InEnum(CommonStatusEnum.class)
    private Integer status;

}
