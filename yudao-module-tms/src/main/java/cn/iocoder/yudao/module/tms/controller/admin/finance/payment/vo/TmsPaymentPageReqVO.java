package cn.iocoder.yudao.module.tms.controller.admin.finance.payment.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.tms.enums.finance.TmsFeeDirectionEnum;
import cn.iocoder.yudao.module.tms.enums.finance.TmsPaymentStatusEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsPartyTypeEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDateTime;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND;

@Schema(description = "管理后台 - 收付款单分页 Request VO")
@Data
public class TmsPaymentPageReqVO extends PageParam {

    @Schema(description = "方向，参见 TmsFeeDirectionEnum 枚举", example = "1")
    @InEnum(TmsFeeDirectionEnum.class)
    private Integer direction;

    @Schema(description = "往来方类型，参见 TmsPartyTypeEnum 枚举", example = "1")
    @InEnum(TmsPartyTypeEnum.class)
    private Integer partyType;

    @Schema(description = "往来方编号", example = "1024")
    private Long partyId;

    @Schema(description = "收付款单号", example = "NO202612240001")
    private String no;

    @Schema(description = "银行流水号", example = "NO202612240001")
    private String bankFlowNo;

    @Schema(description = "对账单号", example = "ST202612240001")
    private String statementNo;

    @Schema(description = "状态，参见 TmsPaymentStatusEnum 枚举", example = "10")
    @InEnum(TmsPaymentStatusEnum.class)
    private Integer status;

    @Schema(description = "收付时间")
    @Size(min = 2, max = 2, message = "收付时间范围需要包含开始、结束时间")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    private LocalDateTime[] paymentTime;

}
