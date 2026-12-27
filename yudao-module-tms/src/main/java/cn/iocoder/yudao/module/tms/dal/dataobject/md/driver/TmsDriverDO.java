package cn.iocoder.yudao.module.tms.dal.dataobject.md.driver;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.md.carrier.TmsCarrierDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.md.vehicle.TmsVehicleDO;
import cn.iocoder.yudao.module.tms.enums.DictTypeConstants;
import cn.iocoder.yudao.module.tms.enums.md.TmsOwnershipTypeEnum;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

/**
 * TMS 司机 DO
 *
 * @author 芋道源码
 */
@TableName("tms_driver")
@KeySequence("tms_driver_seq")
@Data
public class TmsDriverDO extends TenantBaseDO {

    /**
     * 编号
     */
    @TableId
    private Long id;
    /**
     * 姓名
     */
    private String name;
    /**
     * 手机号
     */
    private String mobile;
    /**
     * 身份证号
     */
    private String idCardNo;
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
     * 准驾车型
     *
     * 字典 {@link DictTypeConstants#LICENSE_TYPE}
     */
    private String licenseType;
    /**
     * 默认主车编号
     *
     * 关联 {@link TmsVehicleDO#getId()}
     */
    private Long defaultVehicleId;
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
