package cn.iocoder.yudao.module.survey.controller.admin.answer.vo;

import cn.iocoder.yudao.module.survey.enums.answer.SurveyAnswerAuditStatusEnum;
import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - 答卷审核 Request VO")
@Data
public class SurveyAnswerAuditReqVO {

    @Schema(description = "答卷编号列表", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "答卷编号列表不能为空")
    @Size(max = 100, message = "单次最多处理 100 份答卷")
    private List<@NotNull(message = "答卷编号不能为空") Long> ids;

    @Schema(description = "审核状态，参见 SurveyAnswerAuditStatusEnum 枚举；2 为通过，3 为不通过",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "2")
    @NotNull(message = "审核状态不能为空")
    private Integer auditStatus;

    @Schema(description = "审核意见，为空时清除原有备注", example = "材料齐全")
    @Size(max = 255, message = "审核意见不能超过 255 个字符")
    private String remark;

    @AssertTrue(message = "审核状态只能为通过或不通过")
    @JsonIgnore
    public boolean isAuditStatusValid() {
        return auditStatus == null || SurveyAnswerAuditStatusEnum.isAudited(auditStatus);
    }

}
