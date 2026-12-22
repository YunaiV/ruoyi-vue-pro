package cn.iocoder.yudao.module.wms.dal.dataobject.order.movement;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import cn.iocoder.yudao.module.wms.dal.dataobject.md.warehouse.WmsWarehouseDO;
import cn.iocoder.yudao.module.wms.enums.DictTypeConstants;
import cn.iocoder.yudao.module.wms.enums.order.WmsOrderStatusEnum;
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
 * WMS 移库单 DO
 *
 * @author 芋道源码
 */
@TableName("wms_movement_order")
@KeySequence("wms_movement_order_seq")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class WmsMovementOrderDO extends BaseDO {

    /**
     * 主键编号
     */
    @TableId
    private Long id;
    /**
     * 移库单号
     */
    private String no;
    /**
     * 单据日期
     */
    private LocalDateTime orderTime;
    /**
     * 移库状态
     *
     * 枚举 {@link WmsOrderStatusEnum}
     * 字典 {@link DictTypeConstants#ORDER_STATUS}
     */
    private Integer status;
    /**
     * 备注
     */
    private String remark;

    // ========= 来源仓库字段 =========

    /**
     * 来源仓库编号
     *
     * 关联 {@link WmsWarehouseDO#getId()}
     */
    private Long sourceWarehouseId;

    // ========= 目标仓库字段 =========

    /**
     * 目标仓库编号
     *
     * 关联 {@link WmsWarehouseDO#getId()}
     */
    private Long targetWarehouseId;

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
