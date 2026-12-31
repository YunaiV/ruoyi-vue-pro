package cn.iocoder.yudao.module.survey.controller.admin.answer.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.Map;

@Schema(description = "管理后台 - 后台编辑答卷 Request VO")
@Data
public class SurveyAnswerUpdateReqVO {

    @Schema(description = "答卷编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "答卷编号不能为空")
    private Long id;

    @Schema(description = "完整答案，Key 为题目 Key；未传入的题目视为未作答", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "{\"q1\":\"张三\"}")
    @NotNull(message = "答案不能为空")
    private Map<String, Object> answers;

    @Schema(description = "审核备注；不传时保持原备注，传空串时清空", example = "电话回访后更正")
    @Size(max = 255, message = "备注不能超过 255 个字符")
    private String reviewRemark;

}
