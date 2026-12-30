package cn.iocoder.yudao.module.tms.controller.admin.portal.shipper.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "管理后台 - 货主端提出异议 Request VO")
@Data
public class ShipperPortalStatementDisputeReqVO {

    @Schema(description = "对账单编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "对账单编号不能为空")
    private Long id;

    @Schema(description = "页面所见净额，单位：分", requiredMode = Schema.RequiredMode.REQUIRED, example = "4860000")
    @NotNull(message = "页面所见净额不能为空")
    private Long netAmount;

    @Schema(description = "异议说明", requiredMode = Schema.RequiredMode.REQUIRED, example = "单价与合同约定的价格不一致")
    @NotBlank(message = "异议说明不能为空")
    @Size(min = 10, max = 500, message = "异议说明需要 10~500 个字")
    private String reason;

}
