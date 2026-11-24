package cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "管理后台 - AJ 报表分享创建 Request VO")
@Data
public class AjShareCreateReqVO {

    @Schema(description = "报表编码", requiredMode = Schema.RequiredMode.REQUIRED, example = "sales_screen")
    @NotBlank(message = "报表编码不能为空")
    @Size(max = 50, message = "报表编码长度不能超过 50")
    private String reportCode;

    @Schema(description = "有效天数：0 永久有效，其他为有效天数（常用 1、7、30）", requiredMode = Schema.RequiredMode.REQUIRED, example = "7")
    @NotNull(message = "有效天数不能为空")
    @Min(value = 0, message = "有效天数不能小于 0")
    @Max(value = 3650, message = "有效天数不能超过 3650")
    private Integer validDays;

    @Schema(description = "分享链接前缀，由前端给出，形如 http://主机/report/aj/share-link/，服务端拼上分享编码",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "http://localhost/report/aj/share-link/")
    @NotBlank(message = "分享链接前缀不能为空")
    @Size(max = 500, message = "分享链接前缀长度不能超过 500")
    private String urlPrefix;

    @Schema(description = "是否设置分享码（4 位口令）", example = "true")
    private boolean passwordEnabled = false;

}
