package cn.iocoder.yudao.module.pay.controller.admin.order.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - 支付订单提交 Response VO")
@Data
public class PayOrderSubmitRespVO {

    @Schema(description = "支付状态，参见 PayOrderStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "10")
    private Integer status;

    @Schema(description = "展示模式，参见 PayOrderDisplayModeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "url")
    private String displayMode;
    @Schema(description = "展示内容", requiredMode = Schema.RequiredMode.REQUIRED,
            example = "https://openapi-sandbox.dl.alipaydev.com/gateway.do?sign=EXAMPLE_SIGN")
    private String displayContent;

}
