package cn.iocoder.yudao.module.survey.controller.admin.template.vo;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.survey.enums.template.SurveyTemplateTypeEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;
import java.util.Map;

@Schema(description = "管理后台 - 问卷模板新增/修改 Request VO")
@Data
public class SurveyTemplateSaveReqVO {

    @Schema(description = "模板编号，修改时必填", example = "1024")
    private Long id;

    @Schema(description = "类型，参见 SurveyTemplateTypeEnum 枚举；修改时不能变更", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "模板类型不能为空")
    @InEnum(SurveyTemplateTypeEnum.class)
    private Integer type;

    @Schema(description = "分类，参见 survey_template_category 字典", example = "general")
    @Size(max = 32, message = "分类长度不能超过 32 个字符")
    private String category;

    @Schema(description = "名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "客户满意度调查")
    @NotBlank(message = "模板名称不能为空")
    @Size(max = 100, message = "模板名称长度不能超过 100 个字符")
    private String name;

    @Schema(description = "简介", example = "了解客户对产品与服务的评价")
    @Size(max = 500, message = "模板简介长度不能超过 500 个字符")
    private String description;

    @Schema(description = "封面地址", example = "https://www.iocoder.cn/cover.png")
    @Size(max = 500, message = "封面地址长度不能超过 500 个字符")
    private String coverUrl;

    @Schema(description = "标签")
    @Size(max = 5, message = "标签最多 5 个")
    private List<@NotBlank(message = "标签不能为空") @Size(max = 20, message = "标签长度不能超过 20 个字符")
            @Pattern(regexp = "^[^,]*$", message = "标签不能包含英文逗号") String> tags;

    @Schema(description = "内容，结构由类型决定", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "模板内容不能为空")
    private Map<String, Object> content;

    @Schema(description = "状态，参见 CommonStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "0")
    @NotNull(message = "状态不能为空")
    @InEnum(CommonStatusEnum.class)
    private Integer status;

    @Schema(description = "排序", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "排序不能为空")
    private Integer sort;

}
