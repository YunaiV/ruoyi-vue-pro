package cn.iocoder.yudao.module.tms.controller.admin.md.carrier.vo;

import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.framework.dict.validation.InDict;
import cn.iocoder.yudao.module.tms.enums.DictTypeConstants;
import cn.iocoder.yudao.module.tms.enums.md.TmsSettlementMethodEnum;
import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "管理后台 - 承运商新增/修改 Request VO")
@Data
public class TmsCarrierSaveReqVO {

    @Schema(description = "编号", example = "1024")
    private Long id;

    @Schema(description = "承运商编码", example = "承运商编码")
    @Size(max = 32, message = "承运商编码长度不能超过 32 个字符")
    private String code;

    @Schema(description = "承运商名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "华东特种钢材")
    @NotBlank(message = "承运商名称不能为空")
    @Size(max = 128, message = "承运商名称长度不能超过 128 个字符")
    private String name;

    @Schema(description = "类型，字典 tms_carrier_type", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "类型不能为空")
    @InDict(type = DictTypeConstants.CARRIER_TYPE)
    private Integer carrierType;

    @Schema(description = "统一社会信用代码", example = "NO202612240001")
    @Size(max = 32, message = "统一社会信用代码长度不能超过 32 个字符")
    private String taxNo;

    @Schema(description = "联系人", requiredMode = Schema.RequiredMode.REQUIRED, example = "华东特种钢材")
    @NotBlank(message = "联系人不能为空")
    @Size(max = 64, message = "联系人长度不能超过 64 个字符")
    private String contactName;

    @Schema(description = "联系手机", requiredMode = Schema.RequiredMode.REQUIRED, example = "15601691300")
    @NotBlank(message = "联系手机不能为空")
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

    @Schema(description = "收款户名", example = "华东特种钢材")
    @Size(max = 128, message = "收款户名长度不能超过 128 个字符")
    private String bankAccountName;

    @Schema(description = "开户行及支行", example = "华东特种钢材")
    @Size(max = 128, message = "开户行及支行长度不能超过 128 个字符")
    private String bankName;

    @Schema(description = "收款账号", example = "收款账号")
    @Size(max = 64, message = "收款账号长度不能超过 64 个字符")
    private String bankAccount;

    @Schema(description = "备注", example = "随便")
    @Size(max = 500, message = "备注长度不能超过 500 个字符")
    private String remark;

    @AssertTrue(message = "月结时，账期天数需要在 1~365 之间")
    @JsonIgnore
    public boolean isAccountPeriodDaysValid() {
        return ObjUtil.notEqual(settlementMethod, TmsSettlementMethodEnum.MONTHLY.getMethod())
                || (accountPeriodDays != null && accountPeriodDays >= 1 && accountPeriodDays <= 365);
    }

    @AssertTrue(message = "收款户名、开户行、收款账号需要同时填写或同时为空")
    @JsonIgnore
    public boolean isBankValid() {
        return StrUtil.isAllEmpty(bankAccountName, bankName, bankAccount)
                || StrUtil.isAllNotEmpty(bankAccountName, bankName, bankAccount);
    }

}
