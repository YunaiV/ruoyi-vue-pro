package cn.iocoder.yudao.module.survey.controller.admin.open.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import lombok.ToString;

import java.util.Map;

@Schema(description = "管理后台 - 公开查询修改答卷 Request VO")
@Data
public class SurveyPublicQueryUpdateReqVO extends SurveyPublicQueryReqVO {

    @Schema(description = "答卷编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "答卷编号不能为空")
    private Long answerId;

    @Schema(description = "答案，仅含可修改题目；缺省的题目不修改，值为 null 时清空", requiredMode = Schema.RequiredMode.REQUIRED, example = "{\"q1\":\"李四\"}")
    @NotEmpty(message = "答案不能为空")
    @ToString.Exclude
    private Map<String, Object> answers;

}
