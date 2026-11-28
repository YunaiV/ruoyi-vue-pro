package cn.iocoder.yudao.module.erp.controller.admin.stock.vo.move;

import cn.iocoder.yudao.module.erp.controller.admin.common.vo.ErpProductItemImportVO;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.apache.fesod.sheet.annotation.ExcelProperty;

import java.math.BigDecimal;

/**
 * 库存调拨单明细 Excel 导入 VO
 *
 * 必填「产品条码」；比出入库类多「调入仓库」，不含税率。
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class ErpStockMoveItemImportExcelVO extends ErpProductItemImportVO {

    @ExcelProperty("调出仓库")
    private String fromWarehouseName;

    @ExcelProperty("调入仓库")
    private String toWarehouseName;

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

    @ExcelProperty("数量")
    private BigDecimal count;

    @ExcelProperty("备注")
    private String remark;

}
