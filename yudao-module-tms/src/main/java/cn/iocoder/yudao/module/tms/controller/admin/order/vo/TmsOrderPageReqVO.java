package cn.iocoder.yudao.module.tms.controller.admin.order.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.tms.enums.finance.TmsSettlementStatusEnum;
import cn.iocoder.yudao.module.tms.enums.order.TmsOrderStatusEnum;
import cn.iocoder.yudao.module.tms.enums.order.TmsTransportModeEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDateTime;
import java.util.List;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND;

@Schema(description = "管理后台 - 运输订单分页 Request VO")
@Data
public class TmsOrderPageReqVO extends PageParam {

    @Schema(description = "订单号或外部单号", example = "TO202612240001")
    private String orderNo;

    @Schema(description = "货主客户编号", example = "1024")
    private Long customerId;

    @Schema(description = "业务模式，参见 TmsTransportModeEnum 枚举", example = "1")
    @InEnum(TmsTransportModeEnum.class)
    private Integer transportMode;

    @Schema(description = "执行状态，参见 TmsOrderStatusEnum 枚举", example = "5")
    @InEnum(TmsOrderStatusEnum.class)
    private Integer status;

    @Schema(description = "应收结算状态，参见 TmsSettlementStatusEnum 枚举", example = "0")
    @InEnum(TmsSettlementStatusEnum.class)
    private Integer settlementStatus;

    @Schema(description = "创建时间")
    @Size(min = 2, max = 2, message = "创建时间范围需要包含开始、结束时间")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    private LocalDateTime[] createTime;

    @Schema(description = "订单编号数组", example = "1024")
    private List<Long> ids;

}
