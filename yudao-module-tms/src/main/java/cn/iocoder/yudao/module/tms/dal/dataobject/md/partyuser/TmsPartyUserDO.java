package cn.iocoder.yudao.module.tms.dal.dataobject.md.partyuser;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.yudao.module.tms.enums.md.TmsPartyRoleEnum;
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
     * 按协同方类型，关联货主、承运商或司机的编号
     */
    private Long partyId;
    /**
     * 系统用户编号
     *
     * 关联 AdminUserDO 的 id 字段
     */
    private Long userId;
    // TODO @AI：角色也手动分配，不用自动噢，简化一点；
    /**
     * 账号角色
     *
     * 枚举 {@link TmsPartyRoleEnum}
     */
    private Integer partyRole;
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
