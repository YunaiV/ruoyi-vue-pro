package cn.iocoder.yudao.module.tms.controller.admin.transit.receipt.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "管理后台 - 反核收回单 Request VO")
@Data
public class TmsReceiptCancelConfirmReqVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "编号不能为空")
    private Long id;

    @Schema(description = "反核收原因", requiredMode = Schema.RequiredMode.REQUIRED, example = "录入错误")
    @NotBlank(message = "反核收原因不能为空")
    @Size(max = 500, message = "反核收原因长度不能超过 500 个字符")
    private String reason;

}
