package cn.iocoder.yudao.module.tms.controller.admin.transit.receipt.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.tms.enums.transit.TmsReceiptStatusEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDateTime;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND;

@Schema(description = "管理后台 - 回单分页 Request VO")
@Data
public class TmsReceiptPageReqVO extends PageParam {

    @Schema(description = "订单号", example = "TO202612240001")
    private String orderNo;

    @Schema(description = "派车单号", example = "TR202612240001")
    private String tripNo;

    @Schema(description = "货主编号", example = "1024")
    private Long customerId;

    @Schema(description = "回单状态，参见 TmsReceiptStatusEnum 枚举", example = "0")
    @InEnum(TmsReceiptStatusEnum.class)
    private Integer status;

    @Schema(description = "是否仅看亏吨", example = "true")
    private Boolean lossOnly;

    @Schema(description = "签收时间")
    @Size(min = 2, max = 2, message = "签收时间范围需要包含开始、结束时间")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    private LocalDateTime[] signTime;

}
