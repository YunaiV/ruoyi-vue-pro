package cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.access;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Schema(description = "匿名访问 - AJ 分享校验 Response VO")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class AjShareVerifyRespVO {

    @Schema(description = "访问令牌，后续请求放在请求头 Aj-Share-Token", example = "example-header.example-payload.example-signature")
    private String accessToken;

    @Schema(description = "访问令牌有效秒数", example = "900")
    private long expiresIn;

}
