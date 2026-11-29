package cn.iocoder.yudao.module.erp.controller.admin.purchase.vo.supplier;

import cn.iocoder.yudao.framework.excel.core.annotations.DictFormat;
import cn.iocoder.yudao.framework.excel.core.convert.DictConvert;
import cn.iocoder.yudao.module.system.enums.DictTypeConstants;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.apache.fesod.sheet.annotation.ExcelProperty;

import java.math.BigDecimal;

/**
 * ERP 供应商 Excel 导入 VO
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class ErpSupplierImportExcelVO {

    @ExcelProperty("供应商名称")
    private String name;

    @ExcelProperty("联系人")
    private String contact;

    @ExcelProperty("手机号码")
    private String mobile;

    @ExcelProperty("联系电话")
    private String telephone;

    @ExcelProperty("电子邮箱")
    private String email;

    @ExcelProperty("传真")
    private String fax;

    @ExcelProperty("纳税人识别号")
    private String taxNo;

    @ExcelProperty("税率")
    private BigDecimal taxPercent;

    @ExcelProperty("开户行")
    private String bankName;

    @ExcelProperty("开户账号")
    private String bankAccount;

    @ExcelProperty("开户地址")
    private String bankAddress;

    @ExcelProperty("排序")
    private Integer sort;

    @ExcelProperty(value = "状态", converter = DictConvert.class)
    @DictFormat(DictTypeConstants.COMMON_STATUS)
    private Integer status;

    @ExcelProperty("备注")
    private String remark;

}
