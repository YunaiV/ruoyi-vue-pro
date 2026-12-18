package cn.iocoder.yudao.module.pay.controller.admin.order.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - 支付订单分页项 Response VO")
@Data
public class PayOrderPageItemRespVO extends PayOrderRespVO {

    @Schema(description = "应用名称", example = "芋道源码")
    private String appName;

}
