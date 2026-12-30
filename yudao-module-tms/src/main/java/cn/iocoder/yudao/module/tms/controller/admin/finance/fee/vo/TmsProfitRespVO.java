package cn.iocoder.yudao.module.tms.controller.admin.finance.fee.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - 毛利分析 Response VO")
@Data
public class TmsProfitRespVO {

    @Schema(description = "订单、派车单或货主编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "单号或货主名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "TO202612240001")
    private String no;

    @Schema(description = "货主、车牌等补充信息", example = "华东特种钢材")
    private String name;

    @Schema(description = "业务模式，参见 TmsTransportModeEnum 枚举", example = "1")
    private Integer transportMode;

    @Schema(description = "应收，单位：分", requiredMode = Schema.RequiredMode.REQUIRED, example = "780000")
    private Long receivableAmount;

    @Schema(description = "直属应付，单位：分", requiredMode = Schema.RequiredMode.REQUIRED, example = "-20000")
    private Long directCost;

    @Schema(description = "均摊成本，单位：分", requiredMode = Schema.RequiredMode.REQUIRED, example = "542000")
    private Long allocatedCost;

    @Schema(description = "毛利，单位：分", requiredMode = Schema.RequiredMode.REQUIRED, example = "258000")
    private Long profit;

    @Schema(description = "毛利率，单位：%，应收为0时为空", example = "33.10")
    private BigDecimal profitRate;

    @Schema(description = "成本是否已归集", example = "true")
    private Boolean costed;

}
