package cn.iocoder.yudao.module.tms.controller.admin.order.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.Map;

@Schema(description = "管理后台 - 订单导入结果 Response VO")
@Data
public class TmsOrderImportRespVO {

    @Schema(description = "成功订单数", requiredMode = Schema.RequiredMode.REQUIRED, example = "28")
    private Integer successOrderCount;

    @Schema(description = "成功货物行数", requiredMode = Schema.RequiredMode.REQUIRED, example = "42")
    private Integer successRowCount;

    @Schema(description = "跳过订单数", requiredMode = Schema.RequiredMode.REQUIRED, example = "3")
    private Integer skipOrderCount;

    @Schema(description = "失败原因，key为行号", requiredMode = Schema.RequiredMode.REQUIRED)
    private Map<Integer, String> failureReasons;

}
