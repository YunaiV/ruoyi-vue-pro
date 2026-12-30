package cn.iocoder.yudao.module.tms.controller.admin.md.cert.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY;

@Schema(description = "管理后台 - 运力证照 Response VO")
@Data
public class TmsCertRespVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "归属，参见 TmsCertOwnerTypeEnum 枚举",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer ownerType;

    @Schema(description = "归属对象编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long ownerId;

    @Schema(description = "类型，参见 TmsCertTypeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "11")
    private Integer certificateType;

    @Schema(description = "证号或保单号", example = "NO202612240001")
    private String certificateNo;

    @Schema(description = "发证机关或保险公司", example = "发证机关或保险公司")
    private String issuer;

    @Schema(description = "生效日期", example = "2026-12-25")
    @JsonFormat(pattern = FORMAT_YEAR_MONTH_DAY)
    private LocalDate startDate;

    @Schema(description = "到期日期，为空表示长期有效", example = "2026-12-25")
    @JsonFormat(pattern = FORMAT_YEAR_MONTH_DAY)
    private LocalDate expireDate;

    @Schema(description = "附件地址")
    private List<String> fileUrls;

    @Schema(description = "备注", example = "随便")
    private String remark;

    @Schema(description = "证照状态，参见 TmsCertStateEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "0")
    private Integer state;

    @Schema(description = "剩余天数，过期为负数，长期有效为空", example = "17")
    private Integer remainDays;

    @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime createTime;

}
