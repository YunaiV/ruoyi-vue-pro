package cn.iocoder.yudao.module.tms.controller.admin.md.carrier.vo;

import cn.iocoder.yudao.framework.excel.core.annotations.DictFormat;
import cn.iocoder.yudao.framework.excel.core.convert.DictConvert;
import cn.iocoder.yudao.module.tms.enums.DictTypeConstants;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import org.apache.fesod.sheet.annotation.ExcelIgnoreUnannotated;
import org.apache.fesod.sheet.annotation.ExcelProperty;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - 承运商 Response VO")
@ExcelIgnoreUnannotated
@Data
public class TmsCarrierRespVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "承运商编码", requiredMode = Schema.RequiredMode.REQUIRED, example = "承运商编码")
    @ExcelProperty("承运商编码")
    private String code;

    @Schema(description = "承运商名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "华东特种钢材")
    @ExcelProperty("承运商名称")
    private String name;

    @Schema(description = "类型，字典 tms_carrier_type", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @ExcelProperty(value = "类型", converter = DictConvert.class)
    @DictFormat(DictTypeConstants.CARRIER_TYPE)
    private Integer carrierType;

    @Schema(description = "统一社会信用代码", example = "NO202612240001")
    @ExcelProperty("统一社会信用代码")
    private String taxNo;

    @Schema(description = "联系人", requiredMode = Schema.RequiredMode.REQUIRED, example = "华东特种钢材")
    @ExcelProperty("联系人")
    private String contactName;

    @Schema(description = "联系手机", requiredMode = Schema.RequiredMode.REQUIRED, example = "15601691300")
    @ExcelProperty("联系手机")
    private String contactMobile;

    @Schema(description = "默认结算方式，参见 TmsSettlementMethodEnum 枚举",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @ExcelProperty(value = "默认结算方式", converter = DictConvert.class)
    @DictFormat(DictTypeConstants.SETTLEMENT_METHOD)
    private Integer settlementMethod;

    @Schema(description = "账期天数", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @ExcelProperty("账期天数")
    private Integer accountPeriodDays;

    @Schema(description = "收款户名", example = "华东特种钢材")
    @ExcelProperty("收款户名")
    private String bankAccountName;

    @Schema(description = "开户行及支行", example = "华东特种钢材")
    @ExcelProperty("开户行及支行")
    private String bankName;

    @Schema(description = "收款账号", example = "收款账号")
    @ExcelProperty("收款账号")
    private String bankAccount;

    @Schema(description = "状态，参见 CommonStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @ExcelProperty(value = "状态", converter = DictConvert.class)
    @DictFormat(cn.iocoder.yudao.module.system.enums.DictTypeConstants.COMMON_STATUS)
    private Integer status;

    @Schema(description = "名下车辆数", example = "12")
    private Long vehicleCount;

    @Schema(description = "名下司机数", example = "15")
    private Long driverCount;

    @Schema(description = "资质状态，参见 TmsCertStateEnum 枚举", example = "0")
    private Integer certState;

    @Schema(description = "资质剩余天数，过期为负数", example = "12")
    private Integer certRemainDays;

    @Schema(description = "备注", example = "随便")
    private String remark;

    @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("创建时间")
    private LocalDateTime createTime;

}
