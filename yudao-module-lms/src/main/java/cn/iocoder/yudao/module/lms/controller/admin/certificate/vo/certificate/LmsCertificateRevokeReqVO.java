package cn.iocoder.yudao.module.lms.controller.admin.certificate.vo.certificate;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "管理后台 - LMS 证书撤销 Request VO")
@Data
public class LmsCertificateRevokeReqVO {

    @Schema(description = "证书编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "证书编号不能为空")
    private Long id;

    @Schema(description = "撤销原因", requiredMode = Schema.RequiredMode.REQUIRED, example = "信息有误")
    @NotBlank(message = "撤销原因不能为空")
    @Size(max = 200, message = "撤销原因长度不能超过 200 个字符")
    private String reason;

}
