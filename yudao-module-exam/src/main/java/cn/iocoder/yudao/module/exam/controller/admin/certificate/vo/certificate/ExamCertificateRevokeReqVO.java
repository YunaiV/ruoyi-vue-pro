package cn.iocoder.yudao.module.exam.controller.admin.certificate.vo.certificate;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "管理后台 - 吊销证书 Request VO")
@Data
public class ExamCertificateRevokeReqVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "编号不能为空")
    private Long id;

    @Schema(description = "吊销原因", requiredMode = Schema.RequiredMode.REQUIRED, example = "成绩复核后不及格")
    @NotBlank(message = "吊销原因不能为空")
    @Size(max = 255, message = "吊销原因长度不能超过 255 个字符")
    private String reason;

}
