package cn.iocoder.yudao.module.tms.controller.admin.md.customer.vo;

import cn.iocoder.yudao.framework.excel.core.annotations.DictFormat;
import cn.iocoder.yudao.framework.excel.core.convert.DictConvert;
import cn.iocoder.yudao.module.tms.enums.DictTypeConstants;
import cn.iocoder.yudao.module.tms.framework.excel.core.TmsMoneyConvert;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import org.apache.fesod.sheet.annotation.ExcelIgnoreUnannotated;
import org.apache.fesod.sheet.annotation.ExcelProperty;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - 货主 Response VO")
@ExcelIgnoreUnannotated
@Data
public class TmsCustomerRespVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "货主编码", requiredMode = Schema.RequiredMode.REQUIRED, example = "货主编码")
    @ExcelProperty("货主编码")
    private String code;

    @Schema(description = "货主名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "华东特种钢材")
    @ExcelProperty("货主名称")
    private String name;

    @Schema(description = "简称", example = "华东特种钢材")
    @ExcelProperty("简称")
    private String shortName;

    @Schema(description = "税号", example = "NO202612240001")
    @ExcelProperty("税号")
    private String taxNo;

    @Schema(description = "主联系人", example = "华东特种钢材")
    @ExcelProperty("主联系人")
    private String contactName;

    @Schema(description = "联系手机", example = "15601691300")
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

    @Schema(description = "授信额度，单位：分", example = "1024")
    @ExcelProperty(value = "授信额度（元）", converter = TmsMoneyConvert.class)
    private Long creditLimit;

    @Schema(description = "负责业务员", example = "1024")
    private Long principalUserId;

    @Schema(description = "负责业务员名称", example = "芋道")
    @ExcelProperty("负责业务员名称")
    private String principalUserName;

    @Schema(description = "状态，参见 CommonStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @ExcelProperty(value = "状态", converter = DictConvert.class)
    @DictFormat(cn.iocoder.yudao.module.system.enums.DictTypeConstants.COMMON_STATUS)
    private Integer status;

    @Schema(description = "绑定账号数", example = "2")
    private Long partyUserCount;

    @Schema(description = "备注", example = "随便")
    private String remark;

    @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("创建时间")
    private LocalDateTime createTime;

}
