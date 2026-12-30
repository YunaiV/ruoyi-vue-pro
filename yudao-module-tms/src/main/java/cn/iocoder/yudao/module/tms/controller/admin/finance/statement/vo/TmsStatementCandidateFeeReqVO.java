package cn.iocoder.yudao.module.tms.controller.admin.finance.statement.vo;

import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.tms.enums.finance.TmsFeeDirectionEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsPartyTypeEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY;

@Schema(description = "管理后台 - 待出账费用列表 Request VO")
@Data
public class TmsStatementCandidateFeeReqVO {

    @Schema(description = "方向，参见 TmsFeeDirectionEnum 枚举",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "方向不能为空")
    @InEnum(TmsFeeDirectionEnum.class)
    private Integer direction;

    @Schema(description = "往来方类型，参见 TmsPartyTypeEnum 枚举",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "往来方类型不能为空")
    @InEnum(TmsPartyTypeEnum.class)
    private Integer partyType;

    @Schema(description = "往来方编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "往来方编号不能为空")
    private Long partyId;

    @Schema(description = "账期截止", requiredMode = Schema.RequiredMode.REQUIRED, example = "2026-12-31")
    @NotNull(message = "账期截止不能为空")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY)
    private LocalDate periodEnd;

}
