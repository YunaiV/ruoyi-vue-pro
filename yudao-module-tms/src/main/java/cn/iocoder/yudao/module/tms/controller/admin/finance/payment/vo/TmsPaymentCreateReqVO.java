package cn.iocoder.yudao.module.tms.controller.admin.finance.payment.vo;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.util.collection.CollectionUtils;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.framework.dict.validation.InDict;
import cn.iocoder.yudao.module.tms.enums.DictTypeConstants;
import cn.iocoder.yudao.module.tms.enums.finance.TmsFeeDirectionEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsPartyTypeEnum;
import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.anyMatch;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;

@Schema(description = "管理后台 - 收付款单新增/修改 Request VO")
@Data
public class TmsPaymentCreateReqVO {

    @Schema(description = "方向，参见 TmsFeeDirectionEnum 枚举",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "方向不能为空")
    @InEnum(TmsFeeDirectionEnum.class)
    private Integer direction;

    @Schema(description = "往来方类型，参见 TmsPartyTypeEnum 枚举",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "往来方类型不能为空")
    @InEnum(TmsPartyTypeEnum.class)
    private Integer partyType;

    @Schema(description = "往来方编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "往来方编号不能为空")
    private Long partyId;

    @Schema(description = "金额，单位：分", requiredMode = Schema.RequiredMode.REQUIRED, example = "10000000")
    @NotNull(message = "金额不能为空")
    @Positive(message = "金额必须大于 0")
    private Long amount;

    @Schema(description = "收付方式，字典 tms_payment_method",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "收付方式不能为空")
    @InDict(type = DictTypeConstants.PAYMENT_METHOD)
    private Integer paymentMethod;

    @Schema(description = "银行流水号", example = "NO202612240001")
    @Size(max = 64, message = "银行流水号长度不能超过 64 个字符")
    private String bankFlowNo;

    @Schema(description = "收付时间", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "收付时间不能为空")
    private LocalDateTime paymentTime;

    @Schema(description = "水单凭证地址")
    private List<String> voucherUrls;

    @Schema(description = "备注", example = "随便")
    @Size(max = 512, message = "备注长度不能超过 512 个字符")
    private String remark;

    @Schema(description = "核销明细", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "核销明细不能为空")
    @Size(max = 200, message = "单次最多核销 200 张对账单")
    @Valid
    private List<Item> items;

    @AssertTrue(message = "同一对账单不能重复核销")
    @JsonIgnore
    public boolean isItemsValid() {
        return CollUtil.isEmpty(items) || convertSet(items, Item::getStatementId).size() == items.size();
    }

    @AssertTrue(message = "核销金额合计需要等于收付金额")
    @JsonIgnore
    public boolean isAmountValid() {
        if (amount == null || CollUtil.isEmpty(items) || anyMatch(items, item -> item.getAmount() == null)) {
            return true;
        }
        long itemAmount = CollectionUtils.sum(items, Item::getAmount);
        return itemAmount == amount;
    }

    @Schema(description = "管理后台 - 核销明细 Request VO")
    @Data
    public static class Item {

        @Schema(description = "对账单编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
        @NotNull(message = "对账单编号不能为空")
        private Long statementId;

        @Schema(description = "核销金额，单位：分", requiredMode = Schema.RequiredMode.REQUIRED, example = "7140000")
        @NotNull(message = "核销金额不能为空")
        @Positive(message = "核销金额必须大于 0")
        private Long amount;

    }

}
