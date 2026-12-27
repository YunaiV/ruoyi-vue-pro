package cn.iocoder.yudao.module.tms.dal.dataobject.dispatch.trip;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.order.TmsOrderDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;

/**
 * TMS 派车单配载订单 DO
 *
 * @author 芋道源码
 */
@TableName("tms_trip_order")
@KeySequence("tms_trip_order_seq")
@Data
public class TmsTripOrderDO extends TenantBaseDO {

    /**
     * 编号
     */
    @TableId
    private Long id;
    /**
     * 派车单编号
     *
     * 关联 {@link TmsTripDO#getId()}
     */
    private Long tripId;
    /**
     * 订单编号
     *
     * 关联 {@link TmsOrderDO#getId()}
     */
    private Long orderId;
    /**
     * 装货站编号
     *
     * 关联 {@link TmsTripStopDO#getId()}
     */
    private Long loadStopId;
    /**
     * 卸货站编号
     *
     * 关联 {@link TmsTripStopDO#getId()}
     */
    private Long unloadStopId;
    /**
     * 本车实装主计量
     */
    private BigDecimal loadedMeasure;
    /**
     * 实装重量，单位：吨
     */
    private BigDecimal loadedWeight;
    /**
     * 实装体积，单位：方
     */
    private BigDecimal loadedVolume;
    /**
     * 实装件数
     */
    private Integer loadedCount;
    /**
     * 实卸主计量
     */
    private BigDecimal unloadedMeasure;
    /**
     * 分摊成本，单位：分
     */
    private Long allocatedCost;
    /**
     * 备注
     */
    private String remark;

}
