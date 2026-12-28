package cn.iocoder.yudao.module.exam.controller.admin.exam.vo.monitor;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "管理后台 - 监考补时 Request VO")
@Data
public class ExamMonitorExtendReqVO {

    @Schema(description = "答卷编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "答卷编号不能为空")
    private Long answerId;

    @Schema(description = "补时，单位：分钟", requiredMode = Schema.RequiredMode.REQUIRED, example = "10")
    @NotNull(message = "补时不能为空")
    @Min(value = 1, message = "补时不能小于 1 分钟")
    @Max(value = 180, message = "补时不能大于 180 分钟")
    private Integer minutes;

    @Schema(description = "补时原因", requiredMode = Schema.RequiredMode.REQUIRED, example = "网络故障")
    @NotBlank(message = "补时原因不能为空")
    @Size(max = 200, message = "补时原因长度不能超过 200 个字符")
    private String reason;

}
