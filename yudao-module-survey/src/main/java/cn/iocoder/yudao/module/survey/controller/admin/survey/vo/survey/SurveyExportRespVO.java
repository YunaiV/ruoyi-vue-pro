package cn.iocoder.yudao.module.survey.controller.admin.survey.vo.survey;

import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveySchema;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - 问卷 JSON 导出 Response VO")
@Data
public class SurveyExportRespVO {

    @Schema(description = "格式标识", requiredMode = Schema.RequiredMode.REQUIRED, example = "yudao-survey")
    private String format;

    @Schema(description = "格式版本", requiredMode = Schema.RequiredMode.REQUIRED, example = "3")
    private Integer formatVersion;

    @Schema(description = "问卷标题", requiredMode = Schema.RequiredMode.REQUIRED, example = "员工满意度调查")
    private String title;

    @Schema(description = "问卷简介", example = "用时约 3 分钟")
    private String description;

    @Schema(description = "问卷内容", requiredMode = Schema.RequiredMode.REQUIRED)
    private SurveySchema content;

}
