package cn.iocoder.yudao.module.tms.controller.admin.dispatch.trip.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - 经停站装卸完成 Request VO")
@Data
public class TmsTripStopFinishReqVO {

    @Schema(description = "经停站编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "经停站编号不能为空")
    private Long stopId;

    @Schema(description = "完成时间，默认当前时间")
    private LocalDateTime finishTime;

    @Schema(description = "本站订单装卸量")
    @Valid
    private List<Order> orders;

    @Schema(description = "装卸凭证")
    @Size(max = 9, message = "装卸凭证最多 9 张")
    private List<String> voucherUrls;

    @Schema(description = "备注", example = "随便")
    @Size(max = 500, message = "备注长度不能超过 500 个字符")
    private String remark;

    @Schema(description = "管理后台 - 本站订单装卸量 Request VO")
    @Data
    public static class Order {

        @Schema(description = "订单编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
        @NotNull(message = "订单编号不能为空")
        private Long orderId;

        @Schema(description = "实装或实卸主计量", requiredMode = Schema.RequiredMode.REQUIRED, example = "6.480")
        @NotNull(message = "实装或实卸主计量不能为空")
        @DecimalMin(value = "0", message = "装卸量不能小于 0")
        @Digits(integer = 9, fraction = 3, message = "装卸量最多 3 位小数")
        private BigDecimal measure;

        @Schema(description = "实装重量，单位：吨", example = "6.480")
        @DecimalMin(value = "0", message = "实装重量不能小于 0")
        @Digits(integer = 9, fraction = 3, message = "实装重量最多 3 位小数")
        private BigDecimal weight;

        @Schema(description = "实装体积，单位：方", example = "18.000")
        @DecimalMin(value = "0", message = "实装体积不能小于 0")
        @Digits(integer = 9, fraction = 3, message = "实装体积最多 3 位小数")
        private BigDecimal volume;

        @Schema(description = "实装件数", example = "320")
        @DecimalMin(value = "0", message = "实装件数不能小于 0")
        private Integer count;

    }

}
