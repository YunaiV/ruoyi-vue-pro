package cn.iocoder.yudao.module.tms.controller.admin.portal.shipper.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Schema(description = "管理后台 - 货主端确认对账单 Request VO")
@Data
public class ShipperPortalStatementConfirmReqVO {

    @Schema(description = "对账单编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "对账单编号不能为空")
    private Long id;

    @Schema(description = "页面所见净额，单位：分", requiredMode = Schema.RequiredMode.REQUIRED, example = "4860000")
    @NotNull(message = "页面所见净额不能为空")
    private Long netAmount;

}
