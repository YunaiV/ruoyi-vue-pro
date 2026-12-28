package cn.iocoder.yudao.module.lms.controller.admin.certificate.vo.certificate;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - LMS 证书验真 Response VO")
@Data
public class LmsCertificateVerifyRespVO {

    @Schema(description = "证书状态，参见 LmsCertificateStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer status;

    @Schema(description = "脱敏后的持证人姓名", requiredMode = Schema.RequiredMode.REQUIRED, example = "张*")
    private String userName;

    @Schema(description = "证书主标题", requiredMode = Schema.RequiredMode.REQUIRED, example = "结业证书")
    private String certificateTitle;

    @Schema(description = "课程或计划标题", requiredMode = Schema.RequiredMode.REQUIRED, example = "信息安全必修课")
    private String sourceTitle;

    @Schema(description = "颁发机构名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "芋道科技")
    private String issuerName;

    @Schema(description = "发证时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime issueTime;

    @Schema(description = "到期时间，为空表示永久有效")
    private LocalDateTime expireTime;

}
