package cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.access;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.ToString;

@Schema(description = "匿名访问 - AJ 分享校验 Request VO")
@Data
public class AjShareVerifyReqVO {

    @Schema(description = "分享编码", requiredMode = Schema.RequiredMode.REQUIRED, example = "aB3dE5gH")
    @NotBlank(message = "分享编码不能为空")
    @Size(max = 50, message = "分享编码长度不能超过 50")
    private String code;

    @Schema(description = "分享码（口令），没有设置分享码的分享可不填", example = "a1b2")
    @Size(max = 64, message = "分享码长度不能超过 64")
    @ToString.Exclude // 口令，不进日志
    private String password;

}
