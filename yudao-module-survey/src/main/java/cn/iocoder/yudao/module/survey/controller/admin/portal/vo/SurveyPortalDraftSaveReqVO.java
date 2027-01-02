package cn.iocoder.yudao.module.survey.controller.admin.portal.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.List;
import java.util.Map;

@Schema(description = "管理后台 - 内部问卷草稿暂存 Request VO")
@Data
public class SurveyPortalDraftSaveReqVO {

    @Schema(description = "问卷编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "问卷编号不能为空")
    private Long surveyId;

    @Schema(description = "打开表单时的版本号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "版本号不能为空")
    private Integer version;

    @Schema(description = "答案，允许未填完", requiredMode = Schema.RequiredMode.REQUIRED, example = "{\"q1\":\"张三\"}")
    @NotNull(message = "答案不能为空")
    private Map<String, Object> answers;

    @Schema(description = "抽中的题目 Key，问卷开启卷内随机抽题时传回", example = "[\"q1\",\"q3\"]")
    private List<String> drawnQuestionKeys;

    @Schema(description = "作答用时，单位：秒", requiredMode = Schema.RequiredMode.REQUIRED, example = "120")
    @NotNull(message = "作答用时不能为空")
    @Min(value = 0, message = "作答用时不能小于 0")
    private Integer duration;

    @Schema(description = "作答期间切屏次数", example = "0")
    @Min(value = 0, message = "切屏次数不能小于 0")
    @Max(value = 9999, message = "切屏次数不能大于 9999")
    private Integer switchScreenCount = 0;

}
