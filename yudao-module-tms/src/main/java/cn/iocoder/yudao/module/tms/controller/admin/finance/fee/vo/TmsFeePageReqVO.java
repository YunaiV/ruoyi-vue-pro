package cn.iocoder.yudao.module.tms.controller.admin.finance.fee.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.tms.enums.finance.TmsFeeDirectionEnum;
import cn.iocoder.yudao.module.tms.enums.finance.TmsFeeSourceTypeEnum;
import cn.iocoder.yudao.module.tms.enums.finance.TmsFeeTypeEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsPartyTypeEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDateTime;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND;

@Schema(description = "管理后台 - 费用流水分页 Request VO")
@Data
public class TmsFeePageReqVO extends PageParam {

    @Schema(description = "方向，参见 TmsFeeDirectionEnum 枚举", example = "1")
    @InEnum(TmsFeeDirectionEnum.class)
    private Integer direction;

    @Schema(description = "订单号", example = "TO202612240001")
    private String orderNo;

    @Schema(description = "派车单号", example = "TR202612240001")
    private String tripNo;

    @Schema(description = "往来方类型，参见 TmsPartyTypeEnum 枚举", example = "1")
    @InEnum(TmsPartyTypeEnum.class)
    private Integer partyType;

    @Schema(description = "往来方编号", example = "1024")
    private Long partyId;

    @Schema(description = "费用类型，参见 TmsFeeTypeEnum 枚举", example = "10")
    @InEnum(TmsFeeTypeEnum.class)
    private Integer feeType;

    @Schema(description = "来源，参见 TmsFeeSourceTypeEnum 枚举", example = "1")
    @InEnum(TmsFeeSourceTypeEnum.class)
    private Integer sourceType;

    @Schema(description = "是否已入账", example = "false")
    private Boolean billed;

    @Schema(description = "发生时间")
    @Size(min = 2, max = 2, message = "发生时间范围需要包含开始、结束时间")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    private LocalDateTime[] occurTime;

}
