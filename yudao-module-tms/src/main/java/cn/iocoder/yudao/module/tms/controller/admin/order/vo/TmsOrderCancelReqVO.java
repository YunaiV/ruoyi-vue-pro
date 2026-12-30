package cn.iocoder.yudao.module.tms.controller.admin.order.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "管理后台 - 取消订单或结清余量 Request VO")
@Data
public class TmsOrderCancelReqVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "编号不能为空")
    private Long id;

    @Schema(description = "取消或结清余量原因", requiredMode = Schema.RequiredMode.REQUIRED, example = "现场核实")
    @NotBlank(message = "取消或结清余量原因不能为空")
    @Size(max = 256, message = "取消或结清余量原因长度不能超过 256 个字符")
    private String cancelReason;

}
