package cn.iocoder.yudao.module.survey.controller.admin.share.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.Map;

@Schema(description = "匿名访问 - 公开答卷草稿暂存 Request VO")
@Data
public class SurveyShareDraftSaveReqVO extends SurveyShareGateReqVO {

    @Schema(description = "打开表单时的版本号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "版本号不能为空")
    private Integer version;

    @Schema(description = "答案，允许未填完", requiredMode = Schema.RequiredMode.REQUIRED, example = "{\"q1\":\"张三\"}")
    @NotNull(message = "答案不能为空")
    private Map<String, Object> answers;

    @Schema(description = "作答用时，单位：秒", requiredMode = Schema.RequiredMode.REQUIRED, example = "120")
    @NotNull(message = "作答用时不能为空")
    @Min(value = 0, message = "作答用时不能小于 0")
    private Integer duration;

}
