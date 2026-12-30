package cn.iocoder.yudao.module.tms.controller.admin.home.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDate;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY;

@Schema(description = "管理后台 - TMS 首页证照预警 Response VO")
@Data
public class TmsHomeLicenseRespVO {

    @Schema(description = "归属类型，参见 TmsCertOwnerTypeEnum 枚举",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "2")
    private Integer ownerType;

    @Schema(description = "归属对象名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "沪B88210")
    private String ownerName;

    @Schema(description = "证照类型，参见 TmsCertTypeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "23")
    private Integer licenseType;

    @Schema(description = "到期日期", example = "2026-12-25")
    @JsonFormat(pattern = FORMAT_YEAR_MONTH_DAY)
    private LocalDate expireDate;

    @Schema(description = "剩余天数，过期为负数", example = "17")
    private Integer remainDays;

}
