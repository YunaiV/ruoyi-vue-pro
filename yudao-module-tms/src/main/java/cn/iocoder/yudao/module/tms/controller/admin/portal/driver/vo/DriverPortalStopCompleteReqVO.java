package cn.iocoder.yudao.module.tms.controller.admin.portal.driver.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

@Schema(description = "管理后台 - 司机端完成本站 Request VO")
@Data
public class DriverPortalStopCompleteReqVO {

    @Schema(description = "任务编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "任务编号不能为空")
    private Long tripId;

    @Schema(description = "站点编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "站点编号不能为空")
    private Long stopId;

    @Schema(description = "本站货物装卸数量")
    @Valid
    private List<Cargo> cargos;

    @Schema(description = "管理后台 - 本站货物装卸数量 Request VO")
    @Data
    public static class Cargo {

        @Schema(description = "订单编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
        @NotNull(message = "订单编号不能为空")
        private Long orderId;

        @Schema(description = "实装或实卸主计量", requiredMode = Schema.RequiredMode.REQUIRED, example = "6.480")
        @NotNull(message = "实装或实卸主计量不能为空")
        @DecimalMin(value = "0", message = "装卸数量不能小于 0")
        @Digits(integer = 9, fraction = 3, message = "装卸数量最多 3 位小数")
        private BigDecimal quantity;

    }

}
