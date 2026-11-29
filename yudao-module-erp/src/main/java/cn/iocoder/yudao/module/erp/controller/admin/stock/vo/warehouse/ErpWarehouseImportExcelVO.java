package cn.iocoder.yudao.module.erp.controller.admin.stock.vo.warehouse;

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
 * ERP 仓库 Excel 导入 VO
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class ErpWarehouseImportExcelVO {

    @ExcelProperty("仓库名称")
    private String name;

    @ExcelProperty("仓库地址")
    private String address;

    @ExcelProperty("负责人")
    private String principal;

    @ExcelProperty("排序")
    private Long sort;

    @ExcelProperty("仓储费")
    private BigDecimal warehousePrice;

    @ExcelProperty("搬运费")
    private BigDecimal truckagePrice;

    @ExcelProperty("是否默认")
    private Boolean defaultStatus;

    @ExcelProperty(value = "状态", converter = DictConvert.class)
    @DictFormat(DictTypeConstants.COMMON_STATUS)
    private Integer status;

    @ExcelProperty("备注")
    private String remark;

}
