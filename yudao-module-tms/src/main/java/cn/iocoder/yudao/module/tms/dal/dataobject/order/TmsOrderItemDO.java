package cn.iocoder.yudao.module.tms.dal.dataobject.order;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;

/**
 * TMS 运输订单货物明细 DO
 *
 * @author 芋道源码
 */
@TableName("tms_order_item")
@KeySequence("tms_order_item_seq")
@Data
public class TmsOrderItemDO extends TenantBaseDO {

    /**
     * 编号
     */
    @TableId
    private Long id;
    /**
     * 运输订单编号
     *
     * 关联 {@link TmsOrderDO#getId()}
     */
    private Long orderId;
    /**
     * 外部物料编码
     */
    private String goodsCode;
    /**
     * 货物名称
     */
    private String goodsName;
    /**
     * 规格型号
     */
    private String goodsStandard;
    /**
     * 包装方式
     */
    private String packageType;
    /**
     * 件数
     */
    private Integer count;
    /**
     * 重量，单位：吨
     */
    private BigDecimal weight;
    /**
     * 体积，单位：方
     */
    private BigDecimal volume;
    /**
     * 参考单价，单位：分
     */
    private Long unitPrice;
    /**
     * 行金额，单位：分
     */
    private Long amount;
    /**
     * 货物备注
     */
    private String remark;

}
