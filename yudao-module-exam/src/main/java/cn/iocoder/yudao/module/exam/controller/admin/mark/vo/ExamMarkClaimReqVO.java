package cn.iocoder.yudao.module.exam.controller.admin.mark.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Schema(description = "管理后台 - 领取答卷 Request VO")
@Data
public class ExamMarkClaimReqVO {

    @Schema(description = "考试编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "考试编号不能为空")
    private Long examinationId;

    @Schema(description = "答卷编号；为空时，按交卷时间自动领取 1 份", example = "1024")
    private Long answerId;

}
