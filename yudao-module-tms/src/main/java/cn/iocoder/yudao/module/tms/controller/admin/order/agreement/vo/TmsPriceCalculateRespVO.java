package cn.iocoder.yudao.module.tms.controller.admin.order.agreement.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - 价格试算 Response VO")
@Data
public class TmsPriceCalculateRespVO {

    @Schema(description = "金额，单位：分", requiredMode = Schema.RequiredMode.REQUIRED, example = "780000")
    private Long price;

    @Schema(description = "协议编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long agreementId;

    @Schema(description = "协议单号", requiredMode = Schema.RequiredMode.REQUIRED, example = "PA-2026-08")
    private String agreementNo;

    @Schema(description = "协议明细编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long itemId;

    @Schema(description = "计价方式，参见 TmsPriceTypeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "2")
    private Integer priceType;

    @Schema(description = "单价，单位：分", requiredMode = Schema.RequiredMode.REQUIRED, example = "7800")
    private Long unitPrice;

    @Schema(description = "计算公式", example = "78.00×100.000")
    private String formula;

}
