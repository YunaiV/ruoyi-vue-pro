package cn.iocoder.yudao.module.tms.dal.dataobject.dispatch.trip;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.md.carrier.TmsCarrierDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.md.driver.TmsDriverDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.md.vehicle.TmsVehicleDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.order.agreement.TmsPriceAgreementDO;
import cn.iocoder.yudao.module.tms.enums.dispatch.TmsCostAllocateRuleEnum;
import cn.iocoder.yudao.module.tms.enums.dispatch.TmsTripStatusEnum;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * TMS 派车单 DO
 *
 * @author 芋道源码
 */
@TableName("tms_trip")
@KeySequence("tms_trip_seq")
@Data
public class TmsTripDO extends TenantBaseDO {

    /**
     * 编号
     */
    @TableId
    private Long id;
    /**
     * 派车单号
     */
    private String no;
    /**
     * 状态
     *
     * 枚举 {@link TmsTripStatusEnum}
     */
    private Integer status;
    /**
     * 承运商编号
     *
     * 关联 {@link TmsCarrierDO#getId()}
     */
    private Long carrierId;
    /**
     * 命中应付价格协议编号
     *
     * 关联 {@link TmsPriceAgreementDO#getId()}
     */
    private Long priceAgreementId;
    /**
     * 主车编号
     *
     * 关联 {@link TmsVehicleDO#getId()}
     */
    private Long vehicleId;
    /**
     * 主车车牌号
     *
     * 冗余 {@link TmsVehicleDO#getPlateNo()}
     */
    private String vehicleNo;
    /**
     * 挂车编号
     *
     * 关联 {@link TmsVehicleDO#getId()}
     */
    private Long trailerId;
    /**
     * 挂车车牌号
     *
     * 冗余 {@link TmsVehicleDO#getPlateNo()}
     */
    private String trailerNo;
    /**
     * 司机编号
     *
     * 关联 {@link TmsDriverDO#getId()}
     */
    private Long driverId;
    /**
     * 司机姓名
     *
     * 冗余 {@link TmsDriverDO#getName()}
     */
    private String driverName;
    /**
     * 司机电话
     *
     * 冗余 {@link TmsDriverDO#getMobile()}
     */
    private String driverMobile;
    /**
     * 计划发车时间
     */
    private LocalDateTime planDepartTime;
    /**
     * 实际发车时间
     */
    private LocalDateTime departTime;
    /**
     * 是否调度代操作发车
     */
    private Boolean departProxyStatus;
    /**
     * 完成时间
     */
    private LocalDateTime finishTime;
    /**
     * 成本分摊规则
     *
     * 枚举 {@link TmsCostAllocateRuleEnum}
     */
    private Integer costAllocateRule;
    /**
     * 共享应付总额，单位：分
     */
    private Long sharedCost;
    /**
     * 作废时间
     */
    private LocalDateTime cancelTime;
    /**
     * 作废原因
     */
    private String cancelReason;
    /**
     * 备注
     */
    private String remark;

}
