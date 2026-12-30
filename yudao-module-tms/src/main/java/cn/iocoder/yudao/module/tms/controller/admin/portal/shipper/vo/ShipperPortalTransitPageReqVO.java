package cn.iocoder.yudao.module.tms.controller.admin.portal.shipper.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.tms.enums.order.TmsOrderStatusEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - 货主端轨迹分页 Request VO")
@Data
public class ShipperPortalTransitPageReqVO extends PageParam {

    @Schema(description = "订单号或委托单号", example = "TO202612240001")
    private String keyword;

    @Schema(description = "订单状态数组，参见 TmsOrderStatusEnum 枚举", example = "20,30")
    @InEnum(TmsOrderStatusEnum.class)
    private List<Integer> statuses;

}
