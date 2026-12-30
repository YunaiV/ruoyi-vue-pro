package cn.iocoder.yudao.module.tms.controller.admin.finance.fee.vo;

import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.tms.enums.finance.TmsFeeDirectionEnum;
import cn.iocoder.yudao.module.tms.enums.finance.TmsFeeTypeEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsPartyTypeEnum;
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
public class TmsFeeCreateReqVO {

    @Schema(description = "方向，参见 TmsFeeDirectionEnum 枚举",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "方向不能为空")
    @InEnum(TmsFeeDirectionEnum.class)
    private Integer direction;

    @Schema(description = "订单编号", example = "1024")
    private Long orderId;

    @Schema(description = "车次编号", example = "1024")
    private Long tripId;

    @Schema(description = "往来方类型，参见 TmsPartyTypeEnum 枚举", example = "1")
    @InEnum(TmsPartyTypeEnum.class)
    private Integer partyType;

    @Schema(description = "往来方编号", example = "1024")
    private Long partyId;

    @Schema(description = "费用类型，参见 TmsFeeTypeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "10")
    @NotNull(message = "费用类型不能为空")
    @InEnum(TmsFeeTypeEnum.class)
    private Integer feeType;

    @Schema(description = "金额，单位：分，扣款为负数", requiredMode = Schema.RequiredMode.REQUIRED, example = "10000")
    @NotNull(message = "金额不能为空")
    private Long amount;

    @Schema(description = "采用的干线应付协议编号", example = "1024")
    private Long priceAgreementId;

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

    @AssertTrue(message = "应收费用只能归属到订单")
    @JsonIgnore
    public boolean isReceivableTargetValid() {
        return ObjUtil.notEqual(direction, TmsFeeDirectionEnum.RECEIVABLE.getDirection())
                || (orderId != null && tripId == null);
    }

    @AssertTrue(message = "应付费用需要在订单、派车单中选择其一")
    @JsonIgnore
    public boolean isPayableTargetValid() {
        return ObjUtil.notEqual(direction, TmsFeeDirectionEnum.PAYABLE.getDirection())
                || (orderId != null && tripId == null) || (orderId == null && tripId != null);
    }

    @AssertTrue(message = "应付费用的往来方不正确")
    @JsonIgnore
    public boolean isPayablePartyValid() {
        return ObjUtil.notEqual(direction, TmsFeeDirectionEnum.PAYABLE.getDirection())
                || (partyType == null && partyId == null)
                || (partyType != null && partyId != null
                && ObjUtil.notEqual(partyType, TmsPartyTypeEnum.CUSTOMER.getType()));
    }

    @AssertTrue(message = "采用协议价时，只能为派车单录入承运商的运费")
    @JsonIgnore
    public boolean isPriceAgreementValid() {
        return priceAgreementId == null || (TmsFeeDirectionEnum.PAYABLE.getDirection().equals(direction)
                && tripId != null && orderId == null && partyType == null && partyId == null
                && TmsFeeTypeEnum.FREIGHT.getType().equals(feeType));
    }

}
