package cn.iocoder.yudao.module.erp.controller.admin.product.vo.product;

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
 * ERP 产品 Excel 导入 VO
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class ErpProductImportExcelVO {

    @ExcelProperty("产品条码")
    private String barCode;

    @ExcelProperty("产品名称")
    private String name;

    @ExcelProperty("规格")
    private String standard;

    @ExcelProperty("单位")
    private String unitName;

    @ExcelProperty("采购价格")
    private BigDecimal purchasePrice;

    @ExcelProperty("销售价格")
    private BigDecimal salePrice;

    @ExcelProperty("最低价格")
    private BigDecimal minPrice;

    @ExcelProperty("分类编码")
    private String categoryCode;

    @ExcelProperty("分类名称")
    private String categoryName;

    @ExcelProperty("备注")
    private String remark;

    @ExcelProperty(value = "状态", converter = DictConvert.class)
    @DictFormat(DictTypeConstants.COMMON_STATUS)
    private Integer status;

    @ExcelProperty("保质期天数")
    private Integer expiryDay;

    @ExcelProperty("重量kg")
    private BigDecimal weight;

}
