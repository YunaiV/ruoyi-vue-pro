package cn.iocoder.yudao.module.survey.controller.admin.answer.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.Map;

@Schema(description = "管理后台 - 后台补录答卷 Request VO")
@Data
public class SurveyAnswerCreateReqVO {

    @Schema(description = "问卷编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "问卷编号不能为空")
    private Long surveyId;

    @Schema(description = "答案，Key 为题目 Key", requiredMode = Schema.RequiredMode.REQUIRED, example = "{\"q1\":\"张三\"}")
    @NotNull(message = "答案不能为空")
    private Map<String, Object> answers;

    @Schema(description = "渠道码；为空或未配置时归为默认渠道", example = "default")
    @Size(max = 16, message = "渠道码不能超过 16 个字符")
    private String channelCode;

    @Schema(description = "审核备注", example = "纸质问卷补录")
    @Size(max = 255, message = "备注不能超过 255 个字符")
    private String reviewRemark;

}
