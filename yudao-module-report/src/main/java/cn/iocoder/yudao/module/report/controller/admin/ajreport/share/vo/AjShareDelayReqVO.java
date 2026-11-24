package cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Schema(description = "管理后台 - AJ 报表分享延期 Request VO")
@Data
public class AjShareDelayReqVO {

    @Schema(description = "分享编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "分享编号不能为空")
    private Long id;

    @Schema(description = "有效天数：0 永久有效，其他为在原过期时间上顺延的天数", requiredMode = Schema.RequiredMode.REQUIRED, example = "7")
    @NotNull(message = "有效天数不能为空")
    @Min(value = 0, message = "有效天数不能小于 0")
    @Max(value = 3650, message = "有效天数不能超过 3650")
    private Integer validDays;

}
