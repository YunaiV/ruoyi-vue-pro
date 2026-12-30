package cn.iocoder.yudao.module.tms.controller.admin.transit.track.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - 签收登记 Request VO")
@Data
public class TmsTrackEventSignReqVO {

    @Schema(description = "车次编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "车次编号不能为空")
    private Long tripId;

    @Schema(description = "订单编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "订单编号不能为空")
    private Long orderId;

    @Schema(description = "签收时间", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "签收时间不能为空")
    private LocalDateTime signTime;

    @Schema(description = "签收人", requiredMode = Schema.RequiredMode.REQUIRED, example = "华东特种钢材")
    @NotBlank(message = "签收人不能为空")
    @Size(max = 64, message = "签收人长度不能超过 64 个字符")
    private String signerName;

    @Schema(description = "回单照片")
    @Size(max = 9, message = "回单照片最多 9 张")
    private List<String> fileUrls;

    @Schema(description = "磅单照片")
    @Size(max = 9, message = "磅单照片最多 9 张")
    private List<String> poundFileUrls;

    @Schema(description = "装货净重", example = "10.500")
    @DecimalMin(value = "0", message = "装货净重不能小于 0")
    @Digits(integer = 9, fraction = 3, message = "装货净重最多 3 位小数")
    private BigDecimal loadWeight;

    @Schema(description = "实收净重", example = "10.500")
    @DecimalMin(value = "0", message = "实收净重不能小于 0")
    @Digits(integer = 9, fraction = 3, message = "实收净重最多 3 位小数")
    private BigDecimal receiveWeight;

    @Schema(description = "实卸主计量，默认本车实装量", example = "6.480")
    @DecimalMin(value = "0", message = "实卸主计量不能小于 0")
    @Digits(integer = 9, fraction = 3, message = "实卸主计量最多 3 位小数")
    private BigDecimal unloadedMeasure;

    @Schema(description = "备注", example = "随便")
    @Size(max = 500, message = "备注长度不能超过 500 个字符")
    private String remark;

}
