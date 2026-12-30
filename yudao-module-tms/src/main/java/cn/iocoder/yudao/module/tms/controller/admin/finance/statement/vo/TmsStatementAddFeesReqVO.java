package cn.iocoder.yudao.module.tms.controller.admin.finance.statement.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDate;
import java.util.List;

@Schema(description = "管理后台 - 对账单追加费用 Request VO")
@Data
public class TmsStatementAddFeesReqVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "编号不能为空")
    private Long id;

    @Schema(description = "费用编号数组", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotEmpty(message = "费用编号数组不能为空")
    @Size(max = 2000, message = "单次最多入账 2000 笔")
    private List<Long> feeIds;

    @Schema(description = "账期截止", example = "2026-12-25")
    private LocalDate periodEnd;

}
