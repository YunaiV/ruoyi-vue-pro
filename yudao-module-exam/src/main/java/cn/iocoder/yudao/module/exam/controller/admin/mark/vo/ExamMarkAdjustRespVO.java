package cn.iocoder.yudao.module.exam.controller.admin.mark.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - 改分结果 Response VO")
@Data
public class ExamMarkAdjustRespVO {

    @Schema(description = "答卷的原总分", requiredMode = Schema.RequiredMode.REQUIRED, example = "58")
    private BigDecimal oldTotalScore;

    @Schema(description = "答卷的新总分", requiredMode = Schema.RequiredMode.REQUIRED, example = "60")
    private BigDecimal newTotalScore;

    @Schema(description = "考生的原考核结果，参见 ExamPassStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "2")
    private Integer oldPassStatus;

    @Schema(description = "考生的新考核结果，参见 ExamPassStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer newPassStatus;

    @Schema(description = "是否影响已颁发的有效证书", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
    private Boolean certificateAffected;

}
