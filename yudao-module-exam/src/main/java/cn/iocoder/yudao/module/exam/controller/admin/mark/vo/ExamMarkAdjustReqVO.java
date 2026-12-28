package cn.iocoder.yudao.module.exam.controller.admin.mark.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - 改分 Request VO")
@Data
public class ExamMarkAdjustReqVO {

    @Schema(description = "答卷编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "答卷编号不能为空")
    private Long answerId;

    @Schema(description = "答卷试题编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "答卷试题编号不能为空")
    private Long id;

    @Schema(description = "新的得分", requiredMode = Schema.RequiredMode.REQUIRED, example = "9")
    @NotNull(message = "得分不能为空")
    @DecimalMin(value = "0", message = "得分不能小于 0")
    @Digits(integer = 6, fraction = 2, message = "得分最多 2 位小数")
    private BigDecimal score;

    @Schema(description = "改分原因", requiredMode = Schema.RequiredMode.REQUIRED, example = "核查附件后补分")
    @NotBlank(message = "改分原因不能为空")
    @Size(max = 500, message = "改分原因长度不能超过 500 个字符")
    private String reason;

}
