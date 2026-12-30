package cn.iocoder.yudao.module.tms.controller.admin.portal.shipper.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "管理后台 - 货主端取消订单 Request VO")
@Data
public class ShipperPortalOrderCancelReqVO {

    @Schema(description = "订单编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "订单编号不能为空")
    private Long id;

    @Schema(description = "取消原因", requiredMode = Schema.RequiredMode.REQUIRED, example = "计划变更")
    @NotBlank(message = "取消原因不能为空")
    @Size(max = 200, message = "取消原因长度不能超过 200 个字符")
    private String reason;

}
