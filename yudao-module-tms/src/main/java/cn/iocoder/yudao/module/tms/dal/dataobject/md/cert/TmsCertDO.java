package cn.iocoder.yudao.module.tms.dal.dataobject.md.cert;

import cn.iocoder.yudao.framework.mybatis.core.type.StringListTypeHandler;
import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.md.carrier.TmsCarrierDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.md.driver.TmsDriverDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.md.vehicle.TmsVehicleDO;
import cn.iocoder.yudao.module.tms.enums.md.TmsCertOwnerTypeEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsCertTypeEnum;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDate;
import java.util.List;

/**
 * TMS 运力证照 DO
 *
 * @author 芋道源码
 */
@TableName(value = "tms_cert", autoResultMap = true)
@KeySequence("tms_cert_seq")
@Data
public class TmsCertDO extends TenantBaseDO {

    /**
     * 编号
     */
    @TableId
    private Long id;
    /**
     * 归属
     *
     * 枚举 {@link TmsCertOwnerTypeEnum}
     */
    private Integer ownerType;
    /**
     * 归属对象编号
     *
     * 1. {@link TmsCertOwnerTypeEnum#CARRIER} 时，关联 {@link TmsCarrierDO#getId()}
     * 2. {@link TmsCertOwnerTypeEnum#VEHICLE} 时，关联 {@link TmsVehicleDO#getId()}
     * 3. {@link TmsCertOwnerTypeEnum#DRIVER} 时，关联 {@link TmsDriverDO#getId()}
     */
    private Long ownerId;
    /**
     * 类型
     *
     * 枚举 {@link TmsCertTypeEnum}
     */
    private Integer certificateType;
    /**
     * 证号或保单号
     */
    private String certificateNo;
    /**
     * 发证机关或保险公司
     */
    private String issuer;
    /**
     * 生效日期
     */
    private LocalDate startDate;
    /**
     * 到期日期，为空表示长期有效
     */
    private LocalDate expireDate;
    /**
     * 附件地址
     */
    @TableField(typeHandler = StringListTypeHandler.class)
    private List<String> fileUrls;
    /**
     * 备注
     */
    private String remark;

}
