package cn.iocoder.yudao.module.tms.controller.admin.finance.statement.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Schema(description = "管理后台 - 对账单确认 Request VO")
@Data
public class TmsStatementConfirmReqVO {

    @Schema(description = "对账单编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "对账单编号不能为空")
    private Long id;

    @Schema(description = "页面所见净额，单位：分", requiredMode = Schema.RequiredMode.REQUIRED, example = "1650000")
    @NotNull(message = "页面所见净额不能为空")
    private Long expectedNetAmount;

}
