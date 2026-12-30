package cn.iocoder.yudao.module.tms.controller.admin.order.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - 货主授信使用情况 Response VO")
@Data
public class TmsOrderCustomerCreditRespVO {

    @Schema(description = "授信额度，单位：分；空为不控制", example = "10000000")
    private Long creditLimit;

    @Schema(description = "未结清应收，单位：分", requiredMode = Schema.RequiredMode.REQUIRED, example = "780000")
    private Long usedAmount;

    @Schema(description = "是否超额，超额只预警", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
    private Boolean exceeded;

}
