package cn.iocoder.yudao.module.erp.controller.admin.purchase.vo.order;

import cn.iocoder.yudao.module.erp.controller.admin.common.vo.ErpProductItemImportVO;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.apache.fesod.sheet.annotation.ExcelProperty;

import java.math.BigDecimal;

/**
 * 采购订单明细 Excel 导入 VO
 *
 * 必填「产品条码」；订单类含税率、不含仓库。
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class ErpPurchaseOrderItemImportExcelVO extends ErpProductItemImportVO {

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

    @ExcelProperty("税率（%）")
    private BigDecimal taxPercent;

    @ExcelProperty("备注")
    private String remark;

}
