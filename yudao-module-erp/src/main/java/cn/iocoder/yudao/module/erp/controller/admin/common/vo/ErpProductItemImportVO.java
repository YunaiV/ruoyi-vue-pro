package cn.iocoder.yudao.module.erp.controller.admin.common.vo;

import java.math.BigDecimal;

/**
 * ERP 单据产品明细 Excel 导入的基础父类 VO
 *
 * 各业务单据的导入 VO 继承本类；公共字段由子类声明（Lombok @Data 生成 getter），
 * 差异字段提供默认实现返回 null，子类按需覆盖。
 * 本类只承载数据契约，不声明 @ExcelProperty 字段，以免影响各业务模板的列定义。
 */
public abstract class ErpProductItemImportVO {

    /**
     * 产品条码（必填，按条码匹配产品）
     */
    public abstract String getProductBarCode();

    /**
     * 产品单价（为空时，销售订单取产品销售价，其它单据取产品采购价）
     */
    public abstract BigDecimal getProductPrice();

    /**
     * 备注
     */
    public abstract String getRemark();

    /**
     * 仓库名称（出入库类、盘点类使用）
     */
    public String getWarehouseName() {
        return null;
    }

    /**
     * 调出仓库名称（调拨类使用）
     */
    public String getFromWarehouseName() {
        return null;
    }

    /**
     * 调入仓库名称（调拨类使用）
     */
    public String getToWarehouseName() {
        return null;
    }

    /**
     * 数量（订单类、出入库类、调拨类使用；盘点类由实际库存减账面库存得出）
     */
    public BigDecimal getCount() {
        return null;
    }

    /**
     * 实际库存（盘点类使用）
     */
    public BigDecimal getActualCount() {
        return null;
    }

    /**
     * 税率（订单类使用）
     */
    public BigDecimal getTaxPercent() {
        return null;
    }

}
