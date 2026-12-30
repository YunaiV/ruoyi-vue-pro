package cn.iocoder.yudao.module.tms.controller.admin.finance.statement.vo;

import cn.iocoder.yudao.framework.dict.validation.InDict;
import cn.iocoder.yudao.module.tms.enums.DictTypeConstants;
import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "管理后台 - 对账单新增调差 Request VO")
@Data
public class TmsStatementAddAdjustReqVO {

    @Schema(description = "对账单编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "对账单编号不能为空")
    private Long id;

    @Schema(description = "调差金额，单位：分，减免为负数", requiredMode = Schema.RequiredMode.REQUIRED, example = "-20000")
    @NotNull(message = "调差金额不能为空")
    private Long amount;

    @Schema(description = "调差原因，字典 tms_statement_adjust_reason",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "调差原因不能为空")
    @InDict(type = DictTypeConstants.STATEMENT_ADJUST_REASON)
    private Integer adjustReason;

    @Schema(description = "说明", requiredMode = Schema.RequiredMode.REQUIRED, example = "随便")
    @NotBlank(message = "说明不能为空")
    @Size(max = 512, message = "说明长度不能超过 512 个字符")
    private String remark;

    @AssertTrue(message = "调差金额不能为 0")
    @JsonIgnore
    public boolean isAmountValid() {
        return amount == null || amount != 0;
    }

}
