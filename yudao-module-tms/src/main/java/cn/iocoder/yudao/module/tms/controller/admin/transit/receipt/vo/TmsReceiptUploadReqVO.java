package cn.iocoder.yudao.module.tms.controller.admin.transit.receipt.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

@Schema(description = "管理后台 - 上传回单 Request VO")
@Data
public class TmsReceiptUploadReqVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "编号不能为空")
    private Long id;

    @Schema(description = "回单照片", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "回单照片不能为空")
    @Size(min = 1, max = 9, message = "回单照片需要 1~9 张")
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

    @Schema(description = "备注", example = "随便")
    @Size(max = 500, message = "备注长度不能超过 500 个字符")
    private String remark;

}
