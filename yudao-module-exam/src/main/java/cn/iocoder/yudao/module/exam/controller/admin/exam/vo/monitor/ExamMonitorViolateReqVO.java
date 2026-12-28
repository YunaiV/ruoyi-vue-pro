package cn.iocoder.yudao.module.exam.controller.admin.exam.vo.monitor;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "管理后台 - 违纪作废 Request VO")
@Data
public class ExamMonitorViolateReqVO {

    @Schema(description = "答卷编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "答卷编号不能为空")
    private Long answerId;

    @Schema(description = "违纪原因", requiredMode = Schema.RequiredMode.REQUIRED, example = "由他人代考")
    @NotBlank(message = "违纪原因不能为空")
    @Size(max = 200, message = "违纪原因长度不能超过 200 个字符")
    private String reason;

}
