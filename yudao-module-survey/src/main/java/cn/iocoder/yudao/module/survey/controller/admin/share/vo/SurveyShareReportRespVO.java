package cn.iocoder.yudao.module.survey.controller.admin.share.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "匿名访问 - 公开统计报表 Response VO")
@Data
public class SurveyShareReportRespVO {

    @Schema(description = "问卷短码", requiredMode = Schema.RequiredMode.REQUIRED, example = "aB3dE6gH")
    private String code;

    @Schema(description = "问卷标题", requiredMode = Schema.RequiredMode.REQUIRED, example = "满意度调查")
    private String title;

    @Schema(description = "问卷简介", example = "感谢参与")
    private String description;

    @Schema(description = "答卷是否按匿名处理", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
    private Boolean anonymous;

    @Schema(description = "是否需要访问密码", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
    private Boolean hasPassword;

}
