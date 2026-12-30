package cn.iocoder.yudao.module.tms.dal.dataobject.md.vehicle;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.md.carrier.TmsCarrierDO;
import cn.iocoder.yudao.module.tms.enums.DictTypeConstants;
import cn.iocoder.yudao.module.tms.enums.md.TmsOwnershipTypeEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsVehicleCategoryEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsVehicleTypeEnum;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;

/**
 * TMS 车辆 DO
 *
 * @author 芋道源码
 */
@TableName("tms_vehicle")
@KeySequence("tms_vehicle_seq")
@Data
public class TmsVehicleDO extends TenantBaseDO {

    /**
     * 编号
     */
    @TableId
    private Long id;
    /**
     * 车牌号
     */
    private String plateNo;
    /**
     * 颜色
     *
     * 字典 {@link DictTypeConstants#PLATE_COLOR}
     */
    private Integer plateColor;
    /**
     * 类别
     *
     * 枚举 {@link TmsVehicleCategoryEnum}
     */
    private Integer vehicleCategory;
    /**
     * 归属
     *
     * 枚举 {@link TmsOwnershipTypeEnum}
     */
    private Integer ownershipType;
    /**
     * 承运商编号
     *
     * 关联 {@link TmsCarrierDO#getId()}
     */
    private Long carrierId;
    /**
     * 车型
     *
     * 枚举 {@link TmsVehicleTypeEnum}
     */
    private Integer vehicleType;
    /**
     * 车长，单位：米
     */
    private BigDecimal vehicleLength;
    /**
     * 核载吨位，单位：吨
     */
    private BigDecimal loadWeight;
    /**
     * 核载方数，单位：方
     */
    private BigDecimal loadVolume;
    /**
     * 总质量，单位：吨
     */
    private BigDecimal grossWeight;
    /**
     * 准牵引总质量，单位：吨
     */
    private BigDecimal tractionWeight;
    /**
     * 默认挂车编号
     *
     * 关联 {@link TmsVehicleDO#getId()}
     */
    private Long defaultTrailerId;
    /**
     * 车辆识别代号
     */
    private String vin;
    /**
     * 状态
     *
     * 枚举 {@link CommonStatusEnum}
     */
    private Integer status;
    /**
     * 备注
     */
    private String remark;

}
