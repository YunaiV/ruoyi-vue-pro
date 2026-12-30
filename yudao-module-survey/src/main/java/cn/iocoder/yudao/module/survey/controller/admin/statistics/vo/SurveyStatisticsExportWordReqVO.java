package cn.iocoder.yudao.module.survey.controller.admin.statistics.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.Map;

@Schema(description = "管理后台 - 问卷统计报告 Word 导出 Request VO")
@Data
public class SurveyStatisticsExportWordReqVO {

    @Schema(description = "问卷编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "问卷编号不能为空")
    private Long surveyId;

    @Schema(description = "是否隐藏没有人选的选项，为空表示不隐藏", example = "false")
    private Boolean hideEmpty;

    @Schema(description = "是否包含已删除的题目，为空表示包含", example = "true")
    private Boolean showRemoved;

    @Schema(description = "图表图片，Key 为 $trend、$evaluation 或题目 Key，Value 为 PNG 的 Data URL 或 Base64；不合法的图片会被忽略")
    @Size(max = 100, message = "图表图片不能超过 100 张")
    private Map<String, String> chartImages;

}
