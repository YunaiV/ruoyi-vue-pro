package cn.iocoder.yudao.module.tms.controller.admin.finance.fee.vo;

import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.tms.enums.finance.TmsFeeTypeEnum;
import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - 费用流水新增/修改 Request VO")
@Data
public class TmsFeeUpdateReqVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "编号不能为空")
    private Long id;

    @Schema(description = "费用类型，参见 TmsFeeTypeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "10")
    @NotNull(message = "费用类型不能为空")
    @InEnum(TmsFeeTypeEnum.class)
    private Integer feeType;

    @Schema(description = "金额，单位：分，扣款为负数", requiredMode = Schema.RequiredMode.REQUIRED, example = "10000")
    @NotNull(message = "金额不能为空")
    private Long amount;

    @Schema(description = "发生时间", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "发生时间不能为空")
    private LocalDateTime occurTime;

    @Schema(description = "凭证地址")
    private List<String> voucherUrls;

    @Schema(description = "备注", requiredMode = Schema.RequiredMode.REQUIRED, example = "随便")
    @NotBlank(message = "备注不能为空")
    @Size(max = 512, message = "备注长度不能超过 512 个字符")
    private String remark;

    @AssertTrue(message = "费用金额不能为 0")
    @JsonIgnore
    public boolean isAmountValid() {
        return amount == null || amount != 0;
    }

}
