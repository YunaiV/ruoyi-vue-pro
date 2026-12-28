package cn.iocoder.yudao.module.exam.controller.admin.mark.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - 单题打分 Request VO")
@Data
public class ExamMarkScoreReqVO {

    @Schema(description = "答卷编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "答卷编号不能为空")
    private Long answerId;

    @Schema(description = "答卷试题编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "答卷试题编号不能为空")
    private Long id;

    @Schema(description = "得分", requiredMode = Schema.RequiredMode.REQUIRED, example = "8.5")
    @NotNull(message = "得分不能为空")
    @DecimalMin(value = "0", message = "得分不能小于 0")
    @Digits(integer = 6, fraction = 2, message = "得分最多 2 位小数")
    private BigDecimal score;

    @Schema(description = "评语", example = "要点完整")
    @Size(max = 500, message = "评语长度不能超过 500 个字符")
    private String remark;

}
