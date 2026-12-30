package cn.iocoder.yudao.module.tms.controller.admin.dispatch.trip.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

@Schema(description = "管理后台 - 修正实装量 Request VO")
@Data
public class TmsTripUpdateLoadedReqVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "编号不能为空")
    private Long id;

    @Schema(description = "实装量", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "实装量不能为空")
    @Valid
    private List<Order> orders;

    @Schema(description = "修正原因", requiredMode = Schema.RequiredMode.REQUIRED, example = "复磅")
    @NotBlank(message = "修正原因不能为空")
    @Size(max = 255, message = "修正原因长度不能超过 255 个字符")
    private String reason;

    @Schema(description = "管理后台 - 派车单配载订单 Request VO")
    @Data
    public static class Order {

        @Schema(description = "订单编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
        @NotNull(message = "订单编号不能为空")
        private Long orderId;

        @Schema(description = "本车实装主计量", requiredMode = Schema.RequiredMode.REQUIRED, example = "30.000")
        @NotNull(message = "本车实装主计量不能为空")
        @DecimalMin(value = "0", inclusive = false, message = "本车实装主计量必须大于 0")
        @Digits(integer = 9, fraction = 3, message = "本车实装主计量最多 3 位小数")
        private BigDecimal loadedMeasure;

        @Schema(description = "实装重量", example = "10.500")
        @DecimalMin(value = "0", message = "实装重量不能小于 0")
        @Digits(integer = 9, fraction = 3, message = "实装重量最多 3 位小数")
        private BigDecimal loadedWeight;

        @Schema(description = "实装体积", example = "10.500")
        @DecimalMin(value = "0", message = "实装体积不能小于 0")
        @Digits(integer = 9, fraction = 3, message = "实装体积最多 3 位小数")
        private BigDecimal loadedVolume;

        @Schema(description = "实装件数", example = "1")
        @DecimalMin(value = "0", message = "实装件数不能小于 0")
        private Integer loadedCount;

    }

}
