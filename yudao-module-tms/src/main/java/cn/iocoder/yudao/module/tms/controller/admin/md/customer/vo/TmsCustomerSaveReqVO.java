package cn.iocoder.yudao.module.tms.controller.admin.md.customer.vo;

import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsSettlementMethodEnum;
import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "管理后台 - 货主新增/修改 Request VO")
@Data
public class TmsCustomerSaveReqVO {

    @Schema(description = "编号", example = "1024")
    private Long id;

    @Schema(description = "货主编码", example = "货主编码")
    @Size(max = 32, message = "货主编码长度不能超过 32 个字符")
    private String code;

    @Schema(description = "货主名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "华东特种钢材")
    @NotBlank(message = "货主名称不能为空")
    @Size(max = 128, message = "货主名称长度不能超过 128 个字符")
    private String name;

    @Schema(description = "简称", example = "华东特种钢材")
    @Size(max = 64, message = "简称长度不能超过 64 个字符")
    private String shortName;

    @Schema(description = "税号", example = "NO202612240001")
    @Size(max = 32, message = "税号长度不能超过 32 个字符")
    private String taxNo;

    @Schema(description = "主联系人", example = "华东特种钢材")
    @Size(max = 64, message = "主联系人长度不能超过 64 个字符")
    private String contactName;

    @Schema(description = "联系手机", example = "15601691300")
    @Size(max = 20, message = "联系手机长度不能超过 20 个字符")
    private String contactMobile;

    @Schema(description = "默认结算方式，参见 TmsSettlementMethodEnum 枚举",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "默认结算方式不能为空")
    @InEnum(TmsSettlementMethodEnum.class)
    private Integer settlementMethod;

    @Schema(description = "账期天数", example = "30")
    @Min(value = 0, message = "账期天数不能小于 0")
    @Max(value = 365, message = "账期天数不能超过 365")
    private Integer accountPeriodDays;

    @Schema(description = "授信额度，单位：分；空为不控制", example = "10000000")
    @PositiveOrZero(message = "授信额度不能小于 0")
    private Long creditLimit;

    @Schema(description = "负责业务员", example = "1024")
    private Long principalUserId;

    @Schema(description = "备注", example = "随便")
    @Size(max = 500, message = "备注长度不能超过 500 个字符")
    private String remark;

    @AssertTrue(message = "月结时，账期天数需要在 1~365 之间")
    @JsonIgnore
    public boolean isAccountPeriodDaysValid() {
        return ObjUtil.notEqual(settlementMethod, TmsSettlementMethodEnum.MONTHLY.getMethod())
                || (accountPeriodDays != null && accountPeriodDays >= 1 && accountPeriodDays <= 365);
    }

}
