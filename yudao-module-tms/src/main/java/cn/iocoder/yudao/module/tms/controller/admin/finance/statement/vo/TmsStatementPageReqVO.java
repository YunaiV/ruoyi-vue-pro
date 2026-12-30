package cn.iocoder.yudao.module.tms.controller.admin.finance.statement.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.tms.enums.finance.TmsCustomerConfirmStatusEnum;
import cn.iocoder.yudao.module.tms.enums.finance.TmsFeeDirectionEnum;
import cn.iocoder.yudao.module.tms.enums.finance.TmsSettlementStatusEnum;
import cn.iocoder.yudao.module.tms.enums.finance.TmsStatementStatusEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsPartyTypeEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY;

@Schema(description = "管理后台 - 对账单分页 Request VO")
@Data
public class TmsStatementPageReqVO extends PageParam {

    @Schema(description = "方向，参见 TmsFeeDirectionEnum 枚举", example = "1")
    @InEnum(TmsFeeDirectionEnum.class)
    private Integer direction;

    @Schema(description = "往来方类型，参见 TmsPartyTypeEnum 枚举", example = "1")
    @InEnum(TmsPartyTypeEnum.class)
    private Integer partyType;

    @Schema(description = "往来方编号", example = "1024")
    private Long partyId;

    @Schema(description = "对账单号", example = "NO202612240001")
    private String no;

    @Schema(description = "账单状态，参见 TmsStatementStatusEnum 枚举", example = "10")
    @InEnum(TmsStatementStatusEnum.class)
    private Integer status;

    @Schema(description = "结算状态，参见 TmsSettlementStatusEnum 枚举", example = "0")
    @InEnum(TmsSettlementStatusEnum.class)
    private Integer settlementStatus;

    @Schema(description = "货主确认状态，参见 TmsCustomerConfirmStatusEnum 枚举", example = "0")
    @InEnum(TmsCustomerConfirmStatusEnum.class)
    private Integer customerConfirmStatus;

    @Schema(description = "账期")
    @Size(min = 2, max = 2, message = "账期范围需要包含开始、结束日期")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY)
    private LocalDate[] period;

}
