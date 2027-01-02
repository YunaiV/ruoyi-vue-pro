package cn.iocoder.yudao.module.survey.controller.admin.portal.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "管理后台 - 内部问卷选项搜索 Request VO")
@Data
public class SurveyPortalOptionSearchReqVO {

    @Schema(description = "问卷编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "问卷编号不能为空")
    private Long surveyId;

    @Schema(description = "打开表单时的版本号，为空时使用线上版本", example = "1")
    private Integer version;

    @Schema(description = "题目 Key，须为选择题", requiredMode = Schema.RequiredMode.REQUIRED, example = "q1")
    @NotBlank(message = "题目 Key 不能为空")
    private String questionKey;

    @Schema(description = "关键词，匹配选项文案且不区分大小写；为空时不过滤", example = "北京")
    @Size(max = 100, message = "关键词长度不能超过 100")
    private String keyword;

    @Schema(description = "最多返回的数量", example = "50")
    @Min(value = 1, message = "返回数量不能小于 1")
    @Max(value = 100, message = "返回数量不能大于 100")
    private Integer limit = 50;

}
