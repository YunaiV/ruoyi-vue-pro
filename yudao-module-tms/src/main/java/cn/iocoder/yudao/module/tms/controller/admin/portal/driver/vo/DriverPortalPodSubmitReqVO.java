package cn.iocoder.yudao.module.tms.controller.admin.portal.driver.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

@Schema(description = "管理后台 - 司机端提交回单 Request VO")
@Data
public class DriverPortalPodSubmitReqVO {

    @Schema(description = "任务编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "任务编号不能为空")
    private Long tripId;

    @Schema(description = "站点编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "站点编号不能为空")
    private Long stopId;

    @Schema(description = "订单编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "订单编号不能为空")
    private Long orderId;

    @Schema(description = "签收回单照片地址", requiredMode = Schema.RequiredMode.REQUIRED, example = "https://www.iocoder.cn/1.jpg")
    @NotEmpty(message = "签收回单照片不能为空")
    @Size(max = 9, message = "照片最多 9 张")
    private List<@NotBlank(message = "照片地址不能为空") String> fileUrls;

    @Schema(description = "签收人", example = "李经理")
    @Size(max = 64, message = "签收人长度不能超过 64 个字符")
    private String signerName;

    @Schema(description = "磅单照片地址，大宗订单必填", example = "https://www.iocoder.cn/1.jpg")
    @Size(max = 9, message = "照片最多 9 张")
    private List<@NotBlank(message = "照片地址不能为空") String> poundFileUrls;

    @Schema(description = "装货净重，单位：吨；大宗订单必填", example = "30.000")
    @DecimalMin(value = "0", inclusive = false, message = "装货净重必须大于 0")
    @Digits(integer = 9, fraction = 3, message = "装货净重最多 3 位小数")
    private BigDecimal loadWeight;

    @Schema(description = "实收净重，单位：吨；大宗订单必填", example = "29.850")
    @DecimalMin(value = "0", message = "实收净重不能小于 0")
    @Digits(integer = 9, fraction = 3, message = "实收净重最多 3 位小数")
    private BigDecimal receiveWeight;

}
