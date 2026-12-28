package cn.iocoder.yudao.module.exam.controller.admin.exam.vo.monitor;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "管理后台 - 监考警告 Request VO")
@Data
public class ExamMonitorWarnReqVO {

    @Schema(description = "答卷编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "答卷编号不能为空")
    private Long answerId;

    @Schema(description = "警告内容", requiredMode = Schema.RequiredMode.REQUIRED, example = "请勿切换窗口")
    @NotBlank(message = "警告内容不能为空")
    @Size(max = 200, message = "警告内容长度不能超过 200 个字符")
    private String message;

}
