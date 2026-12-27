package cn.iocoder.yudao.module.tms.dal.dataobject.md.partyuser;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.md.customer.TmsCustomerDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.md.driver.TmsDriverDO;
import cn.iocoder.yudao.module.tms.enums.md.TmsPartyTypeEnum;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

/**
 * TMS 协同账号绑定 DO
 *
 * @author 芋道源码
 */
@TableName("tms_party_user")
@KeySequence("tms_party_user_seq")
@Data
public class TmsPartyUserDO extends TenantBaseDO {

    /**
     * 编号
     */
    @TableId
    private Long id;
    /**
     * 协同方
     *
     * 枚举 {@link TmsPartyTypeEnum}
     */
    private Integer partyType;
    /**
     * 协同方编号
     *
     * 1. {@link TmsPartyTypeEnum#CUSTOMER} 时，关联 {@link TmsCustomerDO#getId()}
     * 2. {@link TmsPartyTypeEnum#DRIVER} 时，关联 {@link TmsDriverDO#getId()}
     */
    private Long partyId;
    /**
     * 系统用户编号
     *
     * 关联 AdminUserDO 的 id 字段
     */
    private Long userId;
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
