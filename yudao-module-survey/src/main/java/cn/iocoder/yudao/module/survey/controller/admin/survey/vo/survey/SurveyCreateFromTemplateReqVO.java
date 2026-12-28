package cn.iocoder.yudao.module.survey.controller.admin.survey.vo.survey;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "管理后台 - 使用模板创建问卷 Request VO")
@Data
public class SurveyCreateFromTemplateReqVO {

    @Schema(description = "模板编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "模板编号不能为空")
    private Long templateId;

    @Schema(description = "问卷标题", requiredMode = Schema.RequiredMode.REQUIRED, example = "员工满意度调查")
    @NotBlank(message = "问卷标题不能为空")
    @Size(max = 200, message = "问卷标题长度不能超过 200 个字符")
    private String title;

    @Schema(description = "分组编号，为空表示未分组", example = "1024")
    private Long groupId;

}
