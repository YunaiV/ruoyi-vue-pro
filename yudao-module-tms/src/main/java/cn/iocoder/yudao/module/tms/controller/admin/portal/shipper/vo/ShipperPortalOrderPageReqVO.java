package cn.iocoder.yudao.module.tms.controller.admin.portal.shipper.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.tms.enums.order.TmsOrderStatusEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDateTime;
import java.util.List;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND;

@Schema(description = "管理后台 - 货主端托运订单分页 Request VO")
@Data
public class ShipperPortalOrderPageReqVO extends PageParam {

    @Schema(description = "订单号或委托单号", example = "TO202612240001")
    private String keyword;

    @Schema(description = "收货方", example = "苏州总装厂")
    private String consigneeName;

    @Schema(description = "订单状态数组，参见 TmsOrderStatusEnum 枚举", example = "20,30")
    @InEnum(TmsOrderStatusEnum.class)
    private List<Integer> statuses;

    @Schema(description = "创建时间")
    @Size(min = 2, max = 2, message = "创建时间范围需要包含开始、结束时间")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    private LocalDateTime[] createTime;

}
