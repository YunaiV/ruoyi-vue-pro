package cn.iocoder.yudao.module.wms.dal.dataobject.order.receipt;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import cn.iocoder.yudao.module.wms.dal.dataobject.md.merchant.WmsMerchantDO;
import cn.iocoder.yudao.module.wms.dal.dataobject.md.warehouse.WmsWarehouseDO;
import cn.iocoder.yudao.module.wms.enums.DictTypeConstants;
import cn.iocoder.yudao.module.wms.enums.order.WmsOrderStatusEnum;
import cn.iocoder.yudao.module.wms.enums.order.WmsReceiptOrderTypeEnum;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * WMS 入库单 DO
 *
 * @author 芋道源码
 */
@TableName("wms_receipt_order")
@KeySequence("wms_receipt_order_seq")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class WmsReceiptOrderDO extends BaseDO {

    /**
     * 主键编号
     */
    @TableId
    private Long id;
    /**
     * 入库单号
     */
    private String no;
    /**
     * 入库类型
     *
     * 枚举 {@link WmsReceiptOrderTypeEnum}
     * 字典 {@link DictTypeConstants#RECEIPT_ORDER_TYPE}
     */
    private Integer type;
    /**
     * 单据日期
     */
    private LocalDateTime orderTime;
    /**
     * 入库状态
     *
     * 枚举 {@link WmsOrderStatusEnum}
     * 字典 {@link DictTypeConstants#ORDER_STATUS}
     */
    private Integer status;
    /**
     * 业务订单号
     */
    private String bizOrderNo;
    /**
     * 供应商编号
     *
     * 关联 {@link WmsMerchantDO#getId()}
     */
    private Long merchantId;
    /**
     * 备注
     */
    private String remark;

    // ========= 仓库字段 =========

    /**
     * 仓库编号
     *
     * 关联 {@link WmsWarehouseDO#getId()}
     */
    private Long warehouseId;

    // ========= 汇总金额字段 =========

    /**
     * 总数量
     */
    private BigDecimal totalQuantity;
    /**
     * 总金额
     */
    private BigDecimal totalPrice;

}
