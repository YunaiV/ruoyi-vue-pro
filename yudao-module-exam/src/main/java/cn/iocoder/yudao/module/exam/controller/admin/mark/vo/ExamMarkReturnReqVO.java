package cn.iocoder.yudao.module.exam.controller.admin.mark.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "管理后台 - 退回重阅 Request VO")
@Data
public class ExamMarkReturnReqVO {

    @Schema(description = "答卷编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "答卷编号不能为空")
    private Long answerId;

    @Schema(description = "退回原因", requiredMode = Schema.RequiredMode.REQUIRED, example = "第 5 题漏看附件，请重新评阅")
    @NotBlank(message = "退回原因不能为空")
    @Size(max = 500, message = "退回原因长度不能超过 500 个字符")
    private String reason;

    @Schema(description = "是否同时退回领卷池；为空或 false 时，保留原阅卷人重阅", example = "false")
    private Boolean releaseMarker;

}
