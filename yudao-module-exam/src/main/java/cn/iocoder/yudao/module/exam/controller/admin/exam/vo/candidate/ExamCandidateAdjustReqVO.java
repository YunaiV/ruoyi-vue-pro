package cn.iocoder.yudao.module.exam.controller.admin.exam.vo.candidate;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - 考试考生个人调整 Request VO")
@Data
public class ExamCandidateAdjustReqVO {

    @Schema(description = "考试编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "考试编号不能为空")
    private Long examinationId;

    @Schema(description = "考生编号列表", requiredMode = Schema.RequiredMode.REQUIRED, example = "1,2")
    @NotEmpty(message = "考生不能为空")
    @Size(max = 500, message = "单次最多调整 500 个考生")
    private List<Long> ids;

    @Schema(description = "个人加时，单位：分钟；是调整后的值，不是增量；为空表示不调整", example = "10")
    @Min(value = 0, message = "个人加时不能小于 0")
    @Max(value = 1440, message = "个人加时不能大于 1440 分钟")
    private Integer extraMinutes;

    @Schema(description = "个人加考次数；是调整后的值，不是增量；为空表示不调整", example = "1")
    @Min(value = 0, message = "个人加考次数不能小于 0")
    @Max(value = 10, message = "个人加考次数不能大于 10")
    private Integer extraAttempts;

    @Schema(description = "是否调整个人截止时间", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
    @NotNull(message = "是否调整个人截止时间不能为空")
    private Boolean updateCustomEndTime;

    @Schema(description = "个人截止时间，为空表示使用考试的截止时间")
    private LocalDateTime customEndTime;

    @Schema(description = "调整原因", requiredMode = Schema.RequiredMode.REQUIRED, example = "设备故障")
    @NotBlank(message = "调整原因不能为空")
    @Size(max = 255, message = "调整原因长度不能超过 255 个字符")
    private String reason;

}
