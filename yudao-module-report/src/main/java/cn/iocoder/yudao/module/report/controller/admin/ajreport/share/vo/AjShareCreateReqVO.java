package cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.ToString;

@Schema(description = "管理后台 - AJ 报表分享创建 Request VO")
@Data
public class AjShareCreateReqVO {

    @Schema(description = "报表编码", requiredMode = Schema.RequiredMode.REQUIRED, example = "sales_screen")
    @NotBlank(message = "报表编码不能为空")
    @Size(max = 50, message = "报表编码长度不能超过 50")
    private String reportCode;

    @Schema(description = "有效天数：0 永久有效，其他为有效天数；参见 report_aj_share_valid_days 数据字典", requiredMode = Schema.RequiredMode.REQUIRED, example = "7")
    @NotNull(message = "有效天数不能为空")
    @Min(value = 0, message = "有效天数不能小于 0")
    @Max(value = 3650, message = "有效天数不能超过 3650")
    private Integer validDays;

    @Schema(description = "是否设置分享码（口令）", example = "true")
    private boolean passwordEnabled = false;

    @Schema(description = "自定义分享码：开启分享码时生效，4 ~ 10 位字母或数字，区分大小写；不填时随机生成 4 位", example = "a1b2")
    @Pattern(regexp = "^([0-9a-zA-Z]{4,10})?$", message = "分享码为 4 ~ 10 位字母或数字")
    @ToString.Exclude // 口令，不进日志
    private String password;

}
