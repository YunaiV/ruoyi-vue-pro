package cn.iocoder.yudao.module.tms.controller.admin.md.cert.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDate;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY;

@Schema(description = "管理后台 - 证照到期预警 Response VO")
@Data
public class TmsCertExpireRespVO {

    @Schema(description = "归属，参见 TmsCertOwnerTypeEnum 枚举",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer ownerType;

    @Schema(description = "归属对象编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long ownerId;

    @Schema(description = "归属对象名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "沪B88210")
    private String ownerName;

    @Schema(description = "类型，参见 TmsCertTypeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "11")
    private Integer certificateType;

    @Schema(description = "证号或保单号", example = "NO202612240001")
    private String certificateNo;

    @Schema(description = "到期日期", example = "2026-12-25")
    @JsonFormat(pattern = FORMAT_YEAR_MONTH_DAY)
    private LocalDate expireDate;

    @Schema(description = "证照状态，参见 TmsCertStateEnum 枚举",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "20")
    private Integer state;

    @Schema(description = "剩余天数，过期为负数", example = "-5")
    private Integer remainDays;

}
