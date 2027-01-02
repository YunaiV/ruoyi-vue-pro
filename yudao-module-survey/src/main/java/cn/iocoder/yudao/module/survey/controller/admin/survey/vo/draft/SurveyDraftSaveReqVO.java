package cn.iocoder.yudao.module.survey.controller.admin.survey.vo.draft;

import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveySchema;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "管理后台 - 问卷草稿保存 Request VO")
@Data
public class SurveyDraftSaveReqVO {

    @Schema(description = "问卷编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "问卷编号不能为空")
    private Long id;

    @Schema(description = "问卷标题", requiredMode = Schema.RequiredMode.REQUIRED, example = "员工满意度调查")
    @NotBlank(message = "问卷标题不能为空")
    @Size(max = 200, message = "问卷标题长度不能超过 200 个字符")
    private String title;

    @Schema(description = "问卷简介", example = "用时约 3 分钟")
    @Size(max = 1000, message = "问卷简介长度不能超过 1000 个字符")
    private String description;

    @Schema(description = "问卷内容", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "问卷内容不能为空")
    private SurveySchema content;

    @Schema(description = "编辑所基于的草稿修订号，与最新修订号不一致时拒绝保存", requiredMode = Schema.RequiredMode.REQUIRED, example = "3")
    @NotNull(message = "草稿修订号不能为空")
    private Integer draftRevision;

}
