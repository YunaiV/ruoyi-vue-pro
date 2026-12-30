package cn.iocoder.yudao.module.tms.controller.admin.dispatch.trip.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.tms.enums.dispatch.TmsTripStatusEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDateTime;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND;

@Schema(description = "管理后台 - 派车单分页 Request VO")
@Data
public class TmsTripPageReqVO extends PageParam {

    @Schema(description = "派车单号", example = "NO202612240001")
    private String no;

    @Schema(description = "订单号", example = "TO202612240001")
    private String orderNo;

    @Schema(description = "主车车牌快照", example = "NO202612240001")
    private String vehicleNo;

    @Schema(description = "司机编号", example = "1024")
    private Long driverId;

    @Schema(description = "承运商编号", example = "1024")
    private Long carrierId;

    @Schema(description = "是否仅查自营", example = "false")
    private Boolean selfOperated;

    @Schema(description = "状态，参见 TmsTripStatusEnum 枚举", example = "10")
    @InEnum(TmsTripStatusEnum.class)
    private Integer status;

    @Schema(description = "计划发车时间")
    @Size(min = 2, max = 2, message = "计划发车时间范围需要包含开始、结束时间")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    private LocalDateTime[] planDepartTime;

}
