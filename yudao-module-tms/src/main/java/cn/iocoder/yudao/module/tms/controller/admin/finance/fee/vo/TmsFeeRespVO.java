package cn.iocoder.yudao.module.tms.controller.admin.finance.fee.vo;

import cn.iocoder.yudao.framework.excel.core.annotations.DictFormat;
import cn.iocoder.yudao.framework.excel.core.convert.DictConvert;
import cn.iocoder.yudao.module.tms.enums.DictTypeConstants;
import cn.iocoder.yudao.module.tms.framework.excel.core.TmsMoneyConvert;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import org.apache.fesod.sheet.annotation.ExcelIgnoreUnannotated;
import org.apache.fesod.sheet.annotation.ExcelProperty;

import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - 费用流水 Response VO")
@ExcelIgnoreUnannotated
@Data
public class TmsFeeRespVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "方向，参见 TmsFeeDirectionEnum 枚举",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @ExcelProperty(value = "方向", converter = DictConvert.class)
    @DictFormat(DictTypeConstants.FEE_DIRECTION)
    private Integer direction;

    @Schema(description = "订单编号", example = "1024")
    private Long orderId;

    @Schema(description = "订单号", example = "TO202612240001")
    @ExcelProperty("订单号")
    private String orderNo;

    @Schema(description = "车次编号", example = "1024")
    private Long tripId;

    @Schema(description = "派车单号", example = "TR202612240001")
    @ExcelProperty("派车单号")
    private String tripNo;

    @Schema(description = "往来方类型，参见 TmsPartyTypeEnum 枚举", example = "1")
    @ExcelProperty(value = "往来方类型", converter = DictConvert.class)
    @DictFormat(DictTypeConstants.PARTY_TYPE)
    private Integer partyType;

    @Schema(description = "往来方编号", example = "1024")
    private Long partyId;

    @Schema(description = "往来方名称快照", example = "华东特种钢材")
    @ExcelProperty("往来方名称")
    private String partyName;

    @Schema(description = "费用类型，参见 TmsFeeTypeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "10")
    @ExcelProperty(value = "费用类型", converter = DictConvert.class)
    @DictFormat(DictTypeConstants.FEE_TYPE)
    private Integer feeType;

    @Schema(description = "来源，参见 TmsFeeSourceTypeEnum 枚举",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @ExcelProperty(value = "来源", converter = DictConvert.class)
    @DictFormat(DictTypeConstants.FEE_SOURCE_TYPE)
    private Integer sourceType;

    @Schema(description = "来源单编号", example = "1024")
    private Long sourceId;

    @Schema(description = "金额，单位：分", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @ExcelProperty(value = "金额（元）", converter = TmsMoneyConvert.class)
    private Long amount;

    @Schema(description = "是否受电子回单核收闸门限制", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
    private Boolean needReceiptStatus;

    @Schema(description = "生成时快照单价，单位：分", example = "1024")
    private Long unitPrice;

    @Schema(description = "发生时间", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("发生时间")
    private LocalDateTime occurTime;

    @Schema(description = "对账单编号", example = "1024")
    private Long statementId;

    @Schema(description = "对账单号", example = "ST202612240001")
    @ExcelProperty("对账单号")
    private String statementNo;

    @Schema(description = "凭证地址")
    private List<String> voucherUrls;

    @Schema(description = "备注", example = "随便")
    @ExcelProperty("备注")
    private String remark;

    @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime createTime;

}
