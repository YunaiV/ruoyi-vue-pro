package cn.iocoder.yudao.module.tms.controller.admin.finance.statement.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Schema(description = "管理后台 - 对账单移除明细 Request VO")
@Data
public class TmsStatementItemReqVO {

    @Schema(description = "对账单编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "对账单编号不能为空")
    private Long id;

    @Schema(description = "明细编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "2048")
    @NotNull(message = "明细编号不能为空")
    private Long itemId;

}
