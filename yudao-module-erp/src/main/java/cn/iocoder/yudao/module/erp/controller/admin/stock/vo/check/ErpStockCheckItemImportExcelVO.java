package cn.iocoder.yudao.module.erp.controller.admin.stock.vo.check;

import cn.iocoder.yudao.module.erp.controller.admin.common.vo.ErpProductItemImportVO;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.apache.fesod.sheet.annotation.ExcelProperty;

import java.math.BigDecimal;

/**
 * 库存盘点单明细 Excel 导入 VO
 *
 * 必填「产品条码」；比出入库类多「实际库存」，不含税率与数量。
 * 盈亏数量由后端按「实际库存 - 账面库存」计算回填。
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class ErpStockCheckItemImportExcelVO extends ErpProductItemImportVO {

    @ExcelProperty("仓库名称")
    private String warehouseName;

    @ExcelProperty("产品条码")
    private String productBarCode;

    @ExcelProperty("产品名称")
    private String productName;

    @ExcelProperty("规格")
    private String standard;

    @ExcelProperty("单位")
    private String productUnitName;

    @ExcelProperty("产品单价")
    private BigDecimal productPrice;

    @ExcelProperty("实际库存")
    private BigDecimal actualCount;

    @ExcelProperty("备注")
    private String remark;

}
